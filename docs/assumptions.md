# Engineering Assumptions & Open Questions Register

**Last Updated:** 2026-12-15T16:15:00Z  

---

## 1. Explicit Assumptions Recorded (per Master Prompt Rule 10 & Section 3)

| ID | Area | Assumption & Rationale | Impact / Reversible? |
| :--- | :--- | :--- | :--- |
| `ASM-01` | UI Screenshot Absence | No external UI screenshot file was provided alongside the 17-page PDF prompt. The UI design system and screen layouts are engineered directly from PDF Sections 5, 7, 8, 9, and 10 without inventing screenshot claims. | Reversible in UI layer without touching domain/signal code. |
| `ASM-02` | Minimum & Target Android SDK | `minSdk = 26` (Android 8.0 Oreo), `compileSdk = 37` (`minorApiLevel = 2`), and `targetSdk = 37`. API 26+ covers >97% active devices, supports `java.time` / adaptive icons / reliable Camera2 & CameraX pipelines cleanly, and `compileSdk 37.2` satisfies Jetpack Compose BOM `2026.12.00` & AndroidX `2026` AAR metadata. `PowerManager.getCurrentThermalStatus()` is gated behind `Build.VERSION.SDK_INT >= 29` with graceful duration fallback on API 26–28. | Configurable in `app/build.gradle.kts`. |
| `ASM-03` | Package Namespace | `com.pulselens.heartratemonitor` chosen as a clean, original, non-trademark-infringing application ID and Kotlin root namespace. | Configurable in `app/build.gradle.kts` & source tree. |
| `ASM-04` | Default Measurement Window | Configurable between `20s`, `25s`, and `30s` in Settings, defaulting to `25s` (midpoint of PDF Section 7's 20–30s recommendation) with a `4s` initial signal warm-up/stabilization discard period. | User-configurable via DataStore (`UserPreferencesRepository`). |
| `ASM-05` | Search Band & Estimator Tolerance | Initial heart-rate search band set to `0.67 Hz – 3.0 Hz` (`40 – 180 BPM`) per PDF Section 6.D, with dual-estimator (FFT/Welch PSD vs Time-domain IBI) cross-check tolerance of `±8 BPM` (or `±10%`, configurable in `PpgConfig`). Results outside quality thresholds or exceeding tolerance are rejected rather than silently averaged. | Configurable via `PpgConfig`. |
| `ASM-06` | ROI Geometry & YUV Decoding | `ImageAnalysis` operates in `ImageFormat.YUV_420_888` at ~`640x480` (via `ResolutionSelector`), reading a configurable central ROI (default `50%` width × `50%` height, sub-sampled by configurable stride `2` for `<3 ms` CPU processing) and converting BT.601 YUV -> RGB per pixel before computing per-channel mean, std-dev, saturation %, and clipping metrics. | Configurable in `RoiConfig` / `YuvRgbExtractor`. |
| `ASM-07` | Physical Device Validation Environment | Automated builds and JVM/Robolectric/Compose tests execute in this Windows dev environment; real optical fingertip PPG tests against physical smartphone camera/flash hardware require sideloading the generated debug APK onto a physical Android device (emulators lack live vascular fingertip optics). | Explicitly reported as `NOT VERIFIED (Requires physical Android device)` in QA & validation reports. |
| `ASM-08` | Skill Mapping (`/pro-web-app-builder`, `/web-dev-skill`, `/osint-methodology`) | Because the PDF strictly specifies an offline, local-first Android native MVP with no backend or web server, web deployment/SEO/backend RLS controls are marked `NOT APPLICABLE` with rationale, and external OSINT target reconnaissance is `NOT APPLICABLE`. All engineering rigor from those skills (Gates A–H, 10-state UI matrix, STRIDE threat model, WCAG 2.2 AA contrast/targets, secret scanning, manifest hardening, SHA-256 artifact integrity) IS applied to the Android app. | Documented in `docs/privacy-security.md` and `docs/testing-validation.md`. |

---

## 2. Open Decisions & Future Scope (Deferred Beyond MVP)

1. **Phase 2 iOS Companion:** Swift / SwiftUI / AVFoundation architecture is planned in `docs/ios-future-plan.md`, reusing the exact DSP math and domain contracts specified here, deferred until Android MVP passes physical-device validation.
2. **Independent Clinical / ECG Reference Validation:** Before making any accuracy claim (e.g., MAE <= 5 BPM), an IRB/ethics-reviewed study comparing simultaneous smartphone PPG against a medical ECG reference across diverse skin tones, ambient temperatures, and phone hardware models is required (tracked in `docs/testing-validation.md`).
3. **Optional Diagnostic CSV Export:** Opt-in raw signal export for developer validation is disabled by default (`false`) and stores nothing unless explicitly toggled on during a session and exported manually by the user (zero automatic uploads).
