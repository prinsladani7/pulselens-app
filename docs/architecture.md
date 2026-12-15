# System Architecture

**Project:** PulseLens — Smartphone Camera-Based Heart Rate Monitor  
**Architecture Style:** Clean Architecture + MVVM (Single-Module Layered Android App + Pure-Kotlin DSP Package)  
**Last Updated:** 2026-12-15T16:15:00Z  

---

## 1. Architectural Overview & Dependency Rule

Dependencies strictly point inward toward `domain/` and `signal/`:
- **`ui/` + `navigation/` (Presentation):** Jetpack Compose Material 3 screens, unidirectional state flows (`StateFlow<UiState>`), ViewModels, accessibility & theme tokens. Depends on `domain` and `core`. Never imports CameraX or Room directly.
- **`domain/` (Business Logic & Contracts):** Pure Kotlin domain models (`HeartRateMeasurement`, `MeasurementSessionState`, `SignalQualityCategory`, `UserPreferences`, `FailureReason`), repository interfaces (`MeasurementRepository`, `PreferencesRepository`, `CameraSignalSource`), and use cases (`ObserveLatestMeasurementUseCase`, `RunMeasurementUseCase`, `SaveMeasurementUseCase`, etc.).
- **`signal/` (Pure-Kotlin PPG Signal Processing Engine):** Zero Android framework imports (`android.*` forbidden). Receives `PpgSample(timestampNanos, redMean, greenMean, blueMean, ...)` and optional `MotionSample`, executes preprocessing, channel selection, filtering, dual BPM estimation, SQI scoring, artifact rejection, and stabilization. Easily unit-tested on JVM with deterministic synthetic signals.
- **`camera/` (Hardware Acquisition Layer):** CameraX `ProcessCameraProvider`, `ImageAnalysis` (`YUV_420_888`), `Camera2Interop` capability probe, torch controller, `Yuv420ToRgbRoiExtractor`, thermal guard (`PowerManager`), and optional accelerometer motion monitor. Implements `CameraSignalSource`.
- **`data/` (Local Persistence):** Room SQLite (`AppDatabase`, `MeasurementDao`, `MeasurementEntity`), Preferences DataStore (`UserPreferencesDataStore`), and repository implementations.
- **`di/` & `core/`:** Hilt dependency injection modules, structured dispatchers, error mapping, and privacy-safe logging (redacting sensitive paths/frames).

```mermaid
flowchart TB
    subgraph Presentation["Presentation Layer (Compose + MVVM)"]
        Dash[DashboardScreen & VM]
        Prep[PreparationScreen]
        Meas[MeasurementScreen & VM]
        Res[ResultsScreen & VM]
        Hist[HistoryScreen & Detail & VM]
        Set[Settings / Privacy / Safety Screens]
    end

    subgraph Domain["Domain Layer (Pure Kotlin)"]
        UC[Use Cases & Session Coordinator]
        Models[Domain Models & Failure Reasons]
        Repos[Repository & Sensor Interfaces]
    end

    subgraph Signal["Signal Processing Engine (Pure Kotlin, Zero Android Deps)"]
        TS[Timestamp & FPS Validator]
        CS[RGB Channel Selector]
        FLT[Detrender + Bandpass Filters]
        EST[Dual Estimators: FFT PSD + Time IBI]
        SQI[Signal Quality Index + Rejection]
        STB[Rolling Stabilizer]
    end

    subgraph Hardware["Camera & Sensor Layer (AndroidX CameraX)"]
        CAM[CameraX Controller + Torch]
        ROI[YUV_420_888 ROI RGB Extractor]
        THM[Thermal & Lifecycle Guard]
        ACC[Optional Accelerometer Monitor]
    end

    subgraph Data["Data Layer (Room + DataStore)"]
        ROOM[(Room SQLite DB)]
        DS[(Preferences DataStore)]
    end

    Presentation --> Domain
    Domain --> Signal
    Hardware -. implements .-> Repos
    Data -. implements .-> Repos
    Hardware --> ROI
    THM --> CAM
```

---

## 2. Measurement Workflow State Machine

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> CheckingCapabilities: Start measurement
    CheckingCapabilities --> PermissionRequired: Camera permission missing
    CheckingCapabilities --> HardwareUnsupported: No rear camera or no flash
    CheckingCapabilities --> ThermalBlocked: Thermal status >= SEVERE
    CheckingCapabilities --> Ready: Capabilities OK
    Ready --> InitializingCamera: User begins capture
    InitializingCamera --> SignalAcquiring: Camera bound + Torch ON
    InitializingCamera --> Failed: Camera bind / Torch error
    SignalAcquiring --> SignalStabilizing: Finger detected + FPS valid
    SignalAcquiring --> SignalPausedGuidance: No finger / Overexposed / Too dark
    SignalPausedGuidance --> SignalAcquiring: Signal recovers
    SignalPausedGuidance --> Failed: Timeout without valid finger
    SignalStabilizing --> Estimating: Warm-up elapsed + buffer ready
    Estimating --> CompletedValid: Window complete + SQI >= Fair + Dual agreement OK
    Estimating --> Failed: Window complete + SQI Poor / Artifact / Disagreement
    SignalAcquiring --> Cancelled: User cancel / Lifecycle pause / Thermal cutoff
    SignalStabilizing --> Cancelled: User cancel / Lifecycle pause / Thermal cutoff
    Estimating --> Cancelled: User cancel / Lifecycle pause / Thermal cutoff
    CompletedValid --> [*]
    Failed --> [*]
    Cancelled --> [*]
```

---

## 3. Architecture Decision Records (ADRs)

### ADR-001: Pure-Kotlin Signal Engine Separated from CameraX
- **Context:** Heart-rate estimation algorithms require exhaustive testing across deterministic sine waves, drift, noise bursts, irregular timestamps, and clipping without requiring a physical camera on CI or developer desktops.
- **Decision:** Keep the `signal/` package free of `android.*` dependencies; exchange immutable `PpgSample` structs across the boundary.
- **Consequences:** 100% of DSP algorithms run in millisecond JVM unit tests; future iOS (`Swift`) port can translate the exact stateless/stateful pipeline cleanly.

### ADR-002: Local-First Storage with Zero Network Permissions
- **Context:** Pulse and wellness data is sensitive; MVP requires no user accounts or cloud sync.
- **Decision:** Omit `android.permission.INTERNET` completely from `AndroidManifest.xml`, disable OS cloud auto-backup (`android:allowBackup="false"`), and persist only compact derived summaries (`MeasurementEntity`) in Room SQLite, discarding all raw pixel buffers and time-series RGB samples upon session completion.
- **Consequences:** Eliminates remote exfiltration surface, third-party tracker leaks, and backend auth complexity by design.

### ADR-003: Dual Independent BPM Estimators with Hard Cross-Check Rejection
- **Context:** Single-method peak detectors can lock onto dicrotic notches or motion harmonics; single-method FFT can pick sub-harmonics under drift.
- **Decision:** Run both a Hamming-windowed, zero-padded Radix-2 FFT + parabolic spectral interpolation estimator and a refractory-guarded time-domain Inter-Beat Interval (IBI) median estimator. Require both estimators to produce valid estimates within configurable tolerance (`<= 8 BPM` or `10%`), plus SQI >= `Fair`, before emitting any BPM result.
- **Consequences:** Slightly stricter rejection rate on shaky hands in exchange for dramatically fewer false/fabricated BPM numbers.

### ADR-004: Build Toolchain Alignment (AGP 9.5.3 + Built-in Kotlin + KSP 2.3.15 + Hilt 2.61 + Room 2.8.5)
- **Context:** Verified live Google Maven and Maven Central metadata as of December 2026. AGP 9.5.3 enforces built-in Kotlin and new DSL; Hilt >= 2.59.2 and KSP 2.3.x support AGP 9 without legacy `kapt` or `kotlin-android` conflicts.
- **Decision:** Standardize on Gradle 9.6.0 wrapper, AGP 9.5.3, Compose Compiler plugin, Compose BOM `2026.12.00`, CameraX `1.7.0`, Room `2.8.5`, DataStore `1.3.0`, Navigation Compose `2.10.2`, Hilt `2.61`, and KSP `2.3.15`.
- **Consequences:** Up-to-date official APIs with zero deprecated `kapt` or legacy `setTargetResolution` usage.
