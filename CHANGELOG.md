# Changelog

All notable changes to PulseLens Heart Rate Monitor are documented in this file.

## [1.0.0] - 2026-12-15
### Added
- Android-first Clean Architecture + MVVM foundation (`Kotlin`, `Jetpack Compose`, `Material 3`, `Hilt`, `CameraX`, `Room`, `DataStore`).
- CameraX + Torch controller (`CameraXPpgController`) with `YUV_420_888` ROI RGB extraction, monotonic frame timestamps, device capability probing, lifecycle pause release, and thermal + 45s torch cutoff watchdog.
- Pure-Kotlin PPG signal processing engine (`ppg-dual-v1.0.0`): frame quality gating, timestamp validation & 30 Hz resampling, dynamic R/G/B channel selector, linear detrending + moving-average drift removal, 4th-order Butterworth bandpass (causal live + zero-phase offline), artifact detector, dual independent estimators (Hann zero-padded FFT + adaptive prominence IBI peaks) with cross-check tolerance, 9-factor Signal Quality Index (`Poor` / `Fair` / `Good`), and rolling stabilizer.
- Full Material 3 Light/Dark UI: Onboarding safety disclaimer, Dashboard, Preparation guide with visual finger-placement diagram & permission flow, Live Measurement waveform screen, Results screen, History list & trend chart with confirmation dialogs, and Settings/Privacy/About.
- Unit, synthetic signal, Robolectric Room, ViewModel integration, and Compose UI tests plus complete engineering documentation in `docs/`.
