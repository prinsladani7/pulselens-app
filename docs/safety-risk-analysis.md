# Safety & FMEA Risk Analysis

**Last Updated:** 2026-12-15T16:25:00Z  

---

## 1. Intended Use & Regulatory Framing

PulseLens is an **educational and general wellness** optical heart-rate estimator.
- **Not a medical device.** Does not diagnose cardiac conditions, measure ECG, detect heart attacks, detect arrhythmias, measure blood pressure, or measure SpO₂.
- **No clinical accuracy claims** are made without independent controlled validation against a qualified ECG reference instrument.
- **Emergency guidance:** Users experiencing concerning symptoms (chest pain, dizziness, palpitations, shortness of breath) are directed to seek qualified medical care rather than relying on this app.

---

## 2. FMEA Risk Register (Prioritized by Severity)

| ID | Risk | Severity | Potential Consequence | Mitigation Implemented | Verification Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `RISK-01` | **Excessive flashlight heat** | High | Fingertip thermal discomfort or burn risk | Pre-session warning; max 45s torch watchdog; `PowerManager` thermal status cutoff (`>= SEVERE` API 29+); instant torch-off on pause/cancel/completion. | Unit/code review (`CameraXPpgController`); thermal behavior on physical phone `NOT VERIFIED`. |
| `RISK-02` | **Misleading health claims / false reassurance** | High | User delays care or treats app as clinical ECG | Mandatory onboarding disclaimer; "Estimated heart rate" wording; zero "normal/abnormal" labels; explicit failure states instead of guesses. | Verified in Compose UI tests (`ScreensComposeTest`). |
| `RISK-03` | **Incorrect peak detection / harmonic lock** | High | Wrong BPM (e.g., 2x or 0.5x heart rate) | Dual independent estimators (FFT PSD + Time-domain IBI); sub-harmonic check; cross-check tolerance (`<= 8 BPM` / `10%`). | Verified across deterministic synthetic signals (`SignalProcessingEngineTest`). |
| `RISK-04` | **Low signal quality / noise / motion artifacts** | High | Unreliable BPM displayed | 9-factor SQI + step-jump + optical spike + optional accelerometer check; `POOR` forces rejection with null BPM. | Verified in `SignalProcessingEngineTest` & `MeasurementAndHistoryViewModelTest`. |
| `RISK-05` | **Overexposed or dark/uncovered frames** | Medium | Clipped flat signal or room-light noise | Per-frame ROI `saturationRatio` & `clippedDarkRatio` evaluation; automatic Green/Blue channel fallback when Red clips; hard rejection if overall window saturates. | Verified in `Yuv420RoiExtractorTest` & `SignalProcessingEngineTest`. |
| `RISK-06` | **Poor finger placement** | Medium | Weak or missing optical modulation | Visual placement guide diagram + step-by-step instructions + live frame guidance messages (`"Place your fingertip gently..."`, `"Loosen pressure..."`). | UI implemented; optical placement on physical device `NOT VERIFIED`. |
| `RISK-07` | **Camera permission denied / hardware unavailable** | Medium | App crash or blank screen | Pre-permission rationale; runtime permission sync on resume; Settings intent on permanent denial; `CameraCapabilityDetector` probe. | Code-reviewed; physical permission dialog `NOT VERIFIED`. |
| `RISK-08` | **Database read/write failure** | Low-Med | History loss or UI crash | Room `Flow.catch` & `runCatching` returning `Result.failure`; inline error banners; null/invalid BPM save guard (`require`). | Verified in `RoomMeasurementRepositoryTest`. |
| `RISK-09` | **Irregular camera frame timestamps** | Medium | Skewed BPM from dropped frames | Uses hardware monotonic `imageInfo.timestamp`, resamples onto uniform 30 Hz grid, rejects gaps > 20% or FPS < 14 Hz. | Verified in `SignalProcessingEngineTest`. |
