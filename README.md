# PulseLens — Smartphone Camera-Based Heart Rate Monitor

An educational and general-wellness Android application that estimates heart rate using **smartphone rear-camera photoplethysmography (PPG)** and flashlight illumination, built locally-first with Kotlin, Jetpack Compose, CameraX, Room, DataStore, and Hilt.

> **Important Notice:** PulseLens is intended strictly for **educational and general wellness use**. It is **NOT** a diagnostic medical device, does not measure ECG, detect arrhythmia or heart attacks, measure blood pressure, or measure SpO₂, and has **not** undergone clinical validation. Never rely on it for medical decisions. If the signal is inadequate, PulseLens refuses to invent a number and explains why.

---

## Core Architecture

- **Presentation (`ui/`, `navigation/`):** Jetpack Compose Material 3 (Light & Dark themes), unidirectional `StateFlow`, TalkBack semantics, reduced-motion support, `48dp+` touch targets.
- **Domain (`domain/`):** Clean interfaces (`MeasurementRepository`, `UserPreferencesRepository`, `CameraSessionController`), use cases, and measurement status/quality models.
- **Pure-Kotlin PPG Signal Engine (`signal/`):** Zero Android dependencies; ROI frame quality gate, monotonic timestamp validation & 30 Hz resampling, independent R/G/B channel selection, detrending & Butterworth bandpass filtering (causal live + zero-phase offline), artifact & motion rejection, **dual independent BPM estimators** (FFT PSD + time-domain inter-beat intervals) with strict cross-check tolerance, 9-factor Signal Quality Index (`Poor` / `Fair` / `Good`), and rolling stabilizer.
- **Camera & Hardware (`camera/`):** CameraX `ImageAnalysis` (`YUV_420_888`, `STRATEGY_KEEP_ONLY_LATEST`), `Camera2Interop` target FPS probing, `Yuv420RoiExtractor`, torch lifecycle management, and thermal/duration safety cutoff.
- **Local Persistence (`data/`):** Room SQLite (`measurements` table) + Preferences DataStore, zero `INTERNET` permission, `android:allowBackup="false"`, raw frames discarded immediately after processing.

---

## Requirements & Setup

- **JDK:** Java 17 or Java 21 (verified on Microsoft OpenJDK `21.0.13.0.2`)
- **Android SDK:** `compileSdk = 37` (`minorApiLevel = 2`, `platforms;android-37.2`), `minSdk = 26` (Android 8.0+), `targetSdk = 37`, `build-tools;36.0.0`
- **Gradle:** Wrapper configured (`9.6.0`) with AGP `9.5.3`

### Setup Instructions
1. Clone this repository and open it in Android Studio (or build from the CLI).
2. Ensure `local.properties` points to your local Android SDK:
   ```properties
   sdk.dir=/path/to/Android/Sdk
   ```
3. Run unit, synthetic signal, Room, and Compose UI tests:
   ```powershell
   .\gradlew.bat testDebugUnitTest
   ```
4. Run Android Lint:
   ```powershell
   .\gradlew.bat lintDebug
   ```
5. Build the debug APK:
   ```powershell
   .\gradlew.bat assembleDebug
   ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`

---

## Documentation Index

- [Requirements & Acceptance Criteria](docs/requirements.md)
- [Engineering Assumptions](docs/assumptions.md)
- [System Architecture](docs/architecture.md)
- [PPG Signal Processing Methodology](docs/signal-processing.md)
- [Camera & Flashlight Implementation](docs/camera-implementation.md)
- [Database & Preferences Design](docs/database-design.md)
- [Privacy, Security & STRIDE Threat Model](docs/privacy-security.md)
- [Safety & FMEA Risk Analysis](docs/safety-risk-analysis.md)
- [Testing & Validation Protocol](docs/testing-validation.md)
- [Device Compatibility](docs/device-compatibility.md)
- [Implementation Roadmap](docs/implementation-roadmap.md)
- [Known Issues & Limitations](docs/known-issues.md)
- [Phase 2 iOS Plan](docs/ios-future-plan.md)
- [Agent Progress Log](AGENT_PROGRESS.md)
