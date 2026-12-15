# Testing & Independent Validation Strategy

**Last Updated:** 2026-12-15T16:28:00Z  

---

## 1. Automated Verification Pyramid

| Tier | Scope | Location |
| :--- | :--- | :--- |
| **Unit Tests** | Frame quality, YUV-to-RGB ROI math, Butterworth bandpass, FFT, IBI peaks, channel selector, SQI, stabilizer | `app/src/test/.../signal/` & `.../camera/` |
| **Synthetic Signal Tests** | Deterministic PPG across 48–162 BPM, drift, random noise, 24 FPS jitter, saturated Red->Green fallback, motion bursts, brightness jumps, missing frames, flat/short inputs | `SignalProcessingEngineTest.kt` |
| **Integration Tests** | In-memory Room SQLite CRUD + reactive Flows (Robolectric) and `MeasurementViewModel` + `PpgEngine` + `ResultsViewModel` + `HistoryViewModel` with fake camera stream | `RoomMeasurementRepositoryTest.kt`, `MeasurementAndHistoryViewModelTest.kt` |
| **Compose UI Tests** | Onboarding disclaimer, Dashboard empty/populated states, Results failure vs estimate rendering, History delete confirmations | `ScreensComposeTest.kt` |
| **Static Security & Lint** | Android Lint, `AndroidManifest.xml` checks, `check-secrets.py` secret scan | Gradle `lintDebug` & Python scanner |

> **Honesty Rule:** Passing unit and synthetic signal tests establishes **software correctness only**. It does **NOT** establish real-world or clinical accuracy across human physiology and smartphone optics.

---

## 2. Independent Real-World Validation Protocol (Physical Device Study Plan)

Before making any external accuracy claim (for example, a preliminary engineering goal such as `MAE <= 5 BPM` under stationary indoor rest), conduct a documented validation study:

1. **Reference Instrument:** Simultaneous 3-lead or single-lead medical-grade ECG (or validated clinical pulse oximeter reference for exploratory engineering benchmarking; ECG required for serious accuracy claims) with synchronized timestamps.
2. **Participant Protocol:** Document informed consent, skin tone diversity (Fitzpatrick scale distribution), ambient lighting, room/finger temperature, resting vs post-activity heart-rate range (`45–160 BPM`), and repeated trials per subject.
3. **Hardware Matrix:** Test across >= 5 physical phone models (varying flash-to-lens distance, Camera2 hardware levels, and Android 8–16 builds).
4. **Statistical Metrics:**
   - **MAE** (Mean Absolute Error, BPM)
   - **MAPE** (Mean Absolute Percentage Error, %)
   - **RMSE** (Root Mean Square Error, BPM)
   - **Bland-Altman** mean bias and 95% limits of agreement (`bias ± 1.96 SD`)
   - **Valid Measurement Rate** (% sessions passing SQI without rejection) & **Repeatability** (back-to-back variance at rest)
5. **Failure & Safety Audit:** Record rejection rates, skin/flash warmth observations, thermal cutoff events, and device-specific camera dropouts.

---

## 3. Quality Gates Summary (per `pro-web-app-builder`)

| Gate | Status | Notes |
| :--- | :--- | :--- |
| **Gate A — Requirements** | `PASS` | `docs/requirements.md` & `docs/assumptions.md` complete with `Given/When/Then` ACs. |
| **Gate B — Architecture** | `PASS` | Clean Architecture + MVVM + pure-Kotlin DSP engine + ADRs documented. |
| **Gate C — Security** | `PASS` (Static) | Zero `INTERNET` permission, `allowBackup=false`, zero hardcoded secrets. |
| **Gate D — Legal & Privacy** | `PASS` (MVP Scope) | Local-only wellness framing + explicit disclaimers; clinical regulatory review `NOT APPLICABLE` unless claiming diagnostic/medical use. |
| **Gate E — Functionality** | `PASS` (JVM/Fake Cam) / `NOT VERIFIED` (Physical Camera) | End-to-end ViewModel + Room verified on JVM; live physical CameraX hardware pending physical phone testing. |
| **Gate F — Accessibility & UX** | `PASS` (Design + Component Tests) | Contrast tokens, `48dp` targets, TalkBack labels, reduced motion, Light/Dark themes; manual TalkBack walkthrough on physical Android device `NOT VERIFIED`. |
| **Gate G — Testing** | `PASS` (JVM/Robolectric/Compose) / `NOT VERIFIED` (Physical Camera) | `testDebugUnitTest`: `24/24 PASS` (`0` failed, `0` skipped); `lintDebug`: `PASS` (`0` errors, `3` informational items); `assembleDebug` & `compileDebugAndroidTestKotlin`: `PASS`. Physical device instrumentation (`connectedDebugAndroidTest`) requires physical smartphone hardware. |
| **Gate H — Operations** | `PASS` (Build) / `NOT APPLICABLE` (Cloud Ops) | Reproducible Gradle wrapper + debug APK build (`25.62 MB`, SHA-256 `6C33522C105372EBE8EDA221411B708950C5A50F58FEEDD824F7124A7A9366CC`); zero cloud infra/RTO required for local-first app. |
