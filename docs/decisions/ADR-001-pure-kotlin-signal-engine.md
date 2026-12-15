# ADR-001: Pure-Kotlin Signal Engine Decoupled from CameraX

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
Photoplethysmography signal processing (detrending, Butterworth IIR filtering, FFT PSD, IBI peak picking, SQI scoring, and artifact rejection) must be deterministically tested against known synthetic frequencies, drift, jitter, and noise without requiring physical camera hardware.

## Decision
Isolate all DSP components in `com.pulselens.heartratemonitor.signal` with zero `android.*` dependencies, communicating strictly via `PpgSample`, `MotionSample`, `PpgConfig`, and `PpgAnalysisResult`.

## Consequences
- Positive: Fast millisecond JVM unit tests; straightforward future extraction to Kotlin Multiplatform (`shared/`).
- Negative: Requires thin adapter mapping (`Yuv420RoiExtractor`) in `camera/`.
