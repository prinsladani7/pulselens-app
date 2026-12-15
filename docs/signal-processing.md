# PPG Signal Processing Methodology & Parameters

**Algorithm Version:** `ppg-dual-v1.0.0`  
**Package:** `com.pulselens.heartratemonitor.signal` (pure Kotlin, zero `android.*` dependencies)  
**Last Updated:** 2026-12-15T16:25:00Z  

---

## 1. End-to-End DSP Pipeline

```mermaid
flowchart LR
    F[CameraX YUV_420_888 Frame] --> ROI[Central 50x50% ROI RGB Extraction]
    ROI --> FQ[Frame Quality Gate: Dark / Overexposed / Coverage]
    FQ --> BUF[Monotonic Timestamped PpgSample Buffer]
    BUF --> TV[Timestamp & FPS Validator + 30 Hz Uniform Resampling]
    TV --> CS[Independent R/G/B Channel Selector]
    CS --> DET[Linear Detrend + 1.5s Moving-Average Drift Removal]
    DET --> FLT{Filtering Mode}
    FLT -->|Live Preview Waveform| CAUSAL[Causal 4th-Order Butterworth Bandpass]
    FLT -->|Final Window Analysis| ZP[Zero-Phase Forward-Backward Bandpass]
    ZP --> ART[Step-Jump + Optical + Accelerometer Artifact Detector]
    ZP --> M1[Method 1: Hann + Zero-Padded FFT + Parabolic Peak]
    ZP --> M2[Method 2: Prominence Peak + Refractory IBI Median]
    ART --> SQI[9-Factor Signal Quality Index]
    M1 --> SQI
    M2 --> SQI
    SQI -->|Quality >= Fair & Agreement OK| STB[Rolling-Window Median & MAD Stabilizer]
    SQI -->|Any Gate Fails| REJ[Honest Rejection: Null BPM + Guidance]
```

---

## 2. Region of Interest (ROI) & RGB Extraction

- **ROI Geometry (`RoiConfig`):** Default `50%` width × `50%` height centered on the `640×480` `ImageAnalysis` frame, sampled at pixel stride `2` (~`19,200` pixels evaluated per frame).
- **Reasoning:** Center pixels minimize optical vignetting and edge light leakage around the fingertip perimeter, while multi-pixel statistical averaging reduces single-pixel shot noise without slowing the analysis thread (`< 2–3 ms` per frame).
- **Configurable Bounds:** `RoiConfig` exposes `widthFraction`, `heightFraction`, and `sampleStride` for future device-specific calibration (since flash-to-lens separation differs across phone models).
- **Per-Frame Gate (`FrameQualityEvaluator`):**
  - Overexposure: `saturationRatio > 0.45` or `(redMean > 251.5 && greenMean > 245.0)`
  - Too dark / uncovered lens: `clippedDarkRatio > 0.65` or `(redMean < 25 && greenMean < 20 && blueMean < 20)`
  - Ambient uncovered view: `redMean < 50`, or high blue/red ratio with high spatial variance (`redStdDev > 28` or `redStdDev > 55`)

---

## 3. Channel Selection (`ChannelSelector`)

Under a smartphone white LED flash pressed against skin, Red frequently gives strong perfusion contrast on darker tissue or low illumination, whereas Red can clip near `255` on bright flashes while **Green** (strong hemoglobin absorption near ~530 nm) or **Blue** preserves crisp AC modulation.

Therefore, `ChannelSelector` evaluates **Red**, **Green**, and **Blue** independently after resampling and zero-phase filtering:
- Discards flat (`acStdDev < 0.008`) or heavily saturated (`dcMean >= 249.5`) channels.
- Computes normalized spectral SNR (`snrDb`), normalized autocorrelation periodicity (`[0.33s, 1.50s]` lag), and AC/DC modulation index.
- Composite channel score: `0.45 * snrNorm + 0.35 * periodicity + 0.20 * modNorm`.
- Selects the top-scoring channel and logs a concise diagnostic rationale (e.g., `"Selected Green over Red; skipped saturated channel(s)"`).

---

## 4. Timestamp Validation & Uniform Resampling (`TimestampValidator`)

- Uses actual hardware `ImageProxy.imageInfo.timestamp` (monotonic nanoseconds).
- Rejects non-finite RGB values and non-monotonic timestamps (`dt <= 0`).
- Computes `effectiveFps = 1000.0 / medianDtMs` and rejects FPS outside `[14.0, 65.0] Hz`.
- Flags frame drops (`dt > 180 ms`); rejects capture if gap fraction `> 20%` or stability score `< 0.30`.
- Linearly interpolates RGB values onto an exact uniform `30.0 Hz` grid so digital IIR filters and FFT bin frequencies match physical time accurately even when OEM cameras exhibit variable frame intervals.

---

## 5. Detrending & Digital Filter Design (`ButterworthBandpassFilter`)

### 5.1 Preprocessing
1. **Linear Detrending:** Subtracts least-squares linear slope over the window.
2. **Baseline Drift Removal:** Subtracts a centered `1.5s` (`±0.75s`) moving average to suppress low-frequency respiratory wander and fingertip pressure drift.

### 5.2 Digital Filter Equations & Latency
- **Architecture:** 2nd-order Butterworth High-Pass (`fc_hp ≈ 0.616 Hz` at default `0.67 Hz` search lower bound) cascaded with 2nd-order Butterworth Low-Pass (`fc_lp ≈ 3.24 Hz` at default `3.0 Hz` search upper bound), forming an effective **4th-order bandpass**.
- **Bilinear Transform Coefficients (at `fs = 30.0 Hz`, `Q = 1/sqrt(2)`):**
  - `K = tan(π * fc / fs)`
  - `norm = 1 / (1 + √2 * K + K²)`
  - Low-pass: `b0 = K² * norm`, `b1 = 2 * K² * norm`, `b2 = K² * norm`, `a1 = 2 * (K² - 1) * norm`, `a2 = (1 - √2 * K + K²) * norm`
  - High-pass: `b0 = norm`, `b1 = -2 * norm`, `b2 = norm`, same `a1`, `a2`
- **Causal Mode (`filterCausal`):** Forward-only Direct Form II Transposed processing for the real-time UI waveform. Steady-state DC initialization minimizes initial step ringing; nominal causal group delay is **~0.22 s** at 1.2 Hz.
- **Zero-Phase Offline Mode (`filterZeroPhase`):** Forward-backward (`filtfilt`) pass over odd-symmetric reflection padding (`padLen = 1.5s = 45 samples` at 30 Hz) to suppress boundary transients and guarantee **zero phase distortion** (8th-order effective magnitude roll-off) before FFT and peak-interval extraction.

---

## 6. Dual Independent BPM Estimators

Search band: **`0.67 Hz – 3.0 Hz` (`40 – 180 BPM`)** — an initial engineering search range, never used to clamp invalid readings.

1. **Method 1 (`FrequencyDomainEstimator`):**
   - Applies Hann window to zero-mean filtered signal, zero-pads to `max(2048, nextPow2(4 * N))` (`Δf ≤ 0.0146 Hz`, `< 0.88 BPM` grid spacing at 30 Hz).
   - Pure-Kotlin Radix-2 Cooley-Tukey FFT -> Power Spectral Density `|X(k)|²`.
   - Checks fundamental vs `0.5×` sub-harmonic prominence, refines peak location via parabolic interpolation, and requires `prominenceRatio >= 3.2` and `snrDb >= 1.5 dB`.
   - `BPM_freq = 60 × f_peak_Hz`.
2. **Method 2 (`TimeDomainEstimator`):**
   - Robust scale via `MAD = 1.4826 * median(|x - median(x)|)`.
   - Local peak detection requiring peak prominence `>= 0.40 * MAD` within `±0.28 s` and physiological refractory distance `>= 0.30 s`.
   - Rejects IBIs outside `[0.333 s, 1.50 s]` and rejects MAD outlier intervals deviating `> 28%` from median IBI.
   - `BPM_time = 60 / median_IBI_seconds`.
3. **Cross-Check Gate:** Both estimators must succeed AND satisfy `|BPM_freq - BPM_time| <= max(8.0, 0.10 * min(BPM_freq, BPM_time))`. Disagreement triggers `REJECTED_ESTIMATOR_MISMATCH`.

---

## 7. Signal Quality Index (SQI) & Stabilization

`SignalQualityAssessor` evaluates all 9 metrics:
1. AC/DC modulation amplitude (`modulationIndex`)
2. In-band spectral SNR (`snrDb`)
3. Autocorrelation periodicity
4. Dominant spectral peak prominence
5. Peak-to-peak IBI consistency
6. Camera frame-rate stability
7. Non-saturation frame ratio
8. Artifact & optional accelerometer motion cleanliness
9. Dual-estimator agreement

Maps strictly to **`Poor`**, **`Fair`**, or **`Good`** (never presented as a clinical probability). Any hard threshold violation forces `Poor` and rejects the reading. `BpmStabilizer` cross-checks rolling sub-window estimates (outlier rejection + MAD spread `<= 8.0 BPM` + bounded EMA) before outputting the final `Int` BPM.

---

## 8. Configurable Parameters Summary

| Parameter | Default | Purpose |
| :--- | :--- | :--- |
| `minBpmSearch` / `maxBpmSearch` | `40.0` / `180.0` BPM | Frequency search window (`0.67–3.0 Hz`) |
| `targetResampleHz` | `30.0` Hz | Uniform resampling rate for DSP |
| `warmupSeconds` | `4.0` s | Initial transient / AE settling exclusion |
| `minValidDurationSeconds` | `12.0` s | Minimum post-warmup valid span |
| `minFps` / `maxFps` | `14.0` / `65.0` Hz | Valid camera cadence range |
| `maxFrameGapMs` | `180.0` ms | Gap threshold flagging dropped frames |
| `maxIrregularGapFraction` | `0.20` | Max allowed gap fraction |
| `maxArtifactFraction` | `0.30` | Max allowed motion/step artifact fraction |
| `estimatorAgreementToleranceBpm` | `8.0` BPM (or `10%`) | Max FFT vs IBI divergence |
