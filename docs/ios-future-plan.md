# Phase 2: Future iOS Implementation Plan (Evaluation)

**Status:** Deferred (Phase 2 — Android MVP First)  
**Last Updated:** 2026-12-15T16:28:00Z  

---

## 1. Recommended iOS Architecture

Once the Android MVP completes physical-device validation, a native iOS companion can be built with clean parity:

- **UI Layer:** SwiftUI (`NavigationStack`, `@Observable` ViewModels, adaptive Light/Dark dynamic colors, VoiceOver accessibility labels).
- **Camera & Torch Layer:** `AVFoundation` (`AVCaptureSession`, `AVCaptureDevice` rear wide camera, `AVCaptureVideoDataOutput` delivering `kCVPixelFormatType_32BGRA` or `kCVPixelFormatType_420YpCbCr8BiPlanarFullRange`, `CMSampleBufferGetPresentationTimeStamp` monotonic timestamps, `device.setTorchModeOn(level:)` with thermal state observer `ProcessInfo.thermalStateDidChangeNotification`).
- **Signal Processing Sharing Strategy:**
  - **Option A (Kotlin Multiplatform / KMP):** Extract `com.pulselens.heartratemonitor.signal` and `domain` models into a pure-Kotlin KMP shared module (`shared/`) compiled to an Apple `XCFramework`. Zero duplicate DSP logic!
  - **Option B (Native Swift / Accelerate vDSP):** Port the exact tested algorithm constants, Butterworth bilinear transform equations, Radix-2 FFT (using Apple `Accelerate`/`vDSP`), time-domain IBI, 9-factor SQI, and `BpmStabilizer` using identical test fixtures exported from Android synthetic tests.
- **Persistence:** `SwiftData` or `GRDB.swift` mirroring the exact `MeasurementEntity` schema and local-first zero-network privacy guarantees.
