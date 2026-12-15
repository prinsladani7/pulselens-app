# Implementation Roadmap

**Last Updated:** 2026-12-15T16:15:00Z  

This roadmap mirrors Section 17 of the Master Development Prompt while enforcing vertical-slice verification and exit criteria at every phase.

---

## Phase 1 — Repository, Toolchain & Foundation
- **Goals:** Inspect workspace, author core planning docs (`requirements.md`, `assumptions.md`, `architecture.md`, `implementation-roadmap.md`), bootstrap Android SDK & Gradle 9.6.0 wrapper, configure AGP 9.5.3 + Hilt + Compose + Room dependencies, establish Material 3 design system (Light/Dark tokens, typography, spacing, reusable primitives) and navigation shell.
- **Exit Criteria:** `./gradlew assembleDebug` and `./gradlew testDebugUnitTest` succeed cleanly; app shell opens to Dashboard.

## Phase 2 — Camera & Flashlight Controller
- **Goals:** Implement permission rationale & runtime request handler, device capability detection (rear camera + flash unit + FPS ranges), CameraX `ProcessCameraProvider` + `Preview` + `ImageAnalysis` (`STRATEGY_KEEP_ONLY_LATEST`), torch activation/deactivation, monotonic `imageInfo.timestamp` extraction, lifecycle observer cleanup, thermal status monitor, and failure mapping.
- **Exit Criteria:** Camera module compiles, unit tests verify capability/thermal/error state transitions, and CameraX resource release is verified under lifecycle cancellation.

## Phase 3 — PPG Frame Acquisition & ROI Extraction
- **Goals:** Implement fast `YUV_420_888` BT.601 ROI RGB extraction (`Yuv420RoiExtractor`), configurable center ROI bounds, dark/overexposed/saturation/coverage frame-quality classification, timestamped ring buffer (`PpgSample`), and live waveform state emission.
- **Exit Criteria:** Unit tests validate YUV-to-RGB math, clipping/saturation detection, dark-frame rejection, and ROI boundary bounds without allocating excessive per-frame garbage.

## Phase 4 — Signal-Processing Engine
- **Goals:** Implement timestamp jitter & effective FPS evaluator, dynamic R/G/B channel selector, linear detrending + moving-average baseline drift removal, causal 2nd-order Butterworth bandpass IIR filter (live preview) + zero-phase forward-backward IIR bandpass filter (measurement window), artifact & motion spike detector, Method 1 (Hanning/Hamming + zero-padded FFT + prominence + parabolic peak), Method 2 (adaptive threshold + refractory IBI median), cross-check tolerance validator, Signal Quality Index (`Poor`/`Fair`/`Good`), and rolling stabilizer.
- **Exit Criteria:** Comprehensive deterministic synthetic signal unit tests pass (known BPMs 45/60/72/95/130/165, baseline drift, additive noise, motion bursts, sudden step brightness, missing frames, irregular timestamps, saturated frames, flat/weak signals, estimator disagreement).

## Phase 5 — End-to-End Measurement Workflow
- **Goals:** Build Preparation screen (visual finger placement guide, readiness checklist, permission & capability gating), Measurement screen (live camera thumbnail/coverage indicator, live PPG waveform canvas, quality badge, progress ring, guidance messages, thermal guard, cancel button), and seamless handoff to Results or Failure screen.
- **Exit Criteria:** Full state machine wired through `MeasurementViewModel` & `RunMeasurementUseCase`; ViewModel unit tests verify start, guidance, cancellation, failure rejection, and valid completion flows.

## Phase 6 — Results & Room Measurement History
- **Goals:** Implement `MeasurementEntity`, `MeasurementDao`, `AppDatabase`, `RoomMeasurementRepository`, `UserPreferencesDataStore`; build Results screen (honest BPM, timestamp, duration, quality, save/retry/dashboard), History screen (trend line chart + summary stats + record list + detail sheet + single delete + clear-all confirmation + empty/error states), and Settings/Privacy/Safety/About screens.
- **Exit Criteria:** Repository, DAO (Robolectric/in-memory Room), and ViewModel tests pass; zero raw frame persistence verified.

## Phase 7 — UI/UX Polish & Accessibility
- **Goals:** Refine typography (`tabular-nums` for BPM & timestamps), dark & light color contrast verification, restrained pulse/progress animations respecting reduced-motion settings, complete TalkBack `contentDescription` & live announcements, onboarding disclaimer persistence, and 10-state UI audit across all screens.
- **Exit Criteria:** Compose UI component tests pass across light/dark, empty, error, confirmation dialog, and results states.

## Phase 8 — QA, Hardening & APK Verification
- **Goals:** Run full Gradle test suite (`testDebugUnitTest`), Android Lint (`lintDebug`), secret hygiene scan, AndroidManifest security audit (`allowBackup=false`, zero `INTERNET` permission, zero debuggable release flags), and build debug APK (`assembleDebug`) with SHA-256 checksum recorded.
- **Exit Criteria:** All local automated checks pass; honest reporting of physical-device validation gaps.

## Phase 9 — Final Documentation & Release Readiness
- **Goals:** Author remaining technical documents (`signal-processing.md`, `camera-implementation.md`, `database-design.md`, `privacy-security.md`, `safety-risk-analysis.md`, `testing-validation.md`, `device-compatibility.md`, `ios-future-plan.md`, `decisions/` ADRs, `README.md`, `CONTRIBUTING.md`, `CHANGELOG.md`), update `AGENT_PROGRESS.md`, verify internal links, and present final delivery report.
