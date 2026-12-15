# Requirements Specification

**Project:** PulseLens — Smartphone Camera-Based Heart Rate Monitor (Android MVP)  
**Version:** 1.0  
**Last Updated:** 2026-12-15T16:15:00Z  

---

## 1. Project Classification (per `pro-web-app-builder` & Master Prompt)

- **Task Type:** `new-mobile-app` (Android-first native application built with Kotlin, Jetpack Compose, Material 3, CameraX, Room, DataStore, Hilt).
- **Product Category:** Educational & general wellness sensor utility (health/wellness-adjacent local application — explicitly **not** a medical device).
- **Data Sensitivity:** `local-wellness-metrics` (estimated BPM, timestamp, duration, Signal Quality category stored solely on-device in Room SQLite; raw camera frames never persisted by default; zero account PII, zero financial data, zero cloud sync).
- **Target Jurisdictions:** Global / general consumer wellness; must adhere to strict non-medical claims and local-only privacy hygiene (GDPR / India DPDP data minimization principles: collect zero personal identity data and transmit zero telemetry).
- **Risk Tier:** **Medium (with Regulated-Adjacent Safety & Framing Controls)** — requires strict medical disclaimer framing, torch thermal protection, honest rejection of poor optical signals, zero fabricated readings, and hardened Android manifest/storage posture.

---

## 2. Source Traceability: PDF Specification vs. Provided Screenshot vs. Engineering Recommendations

> **Inspection Note (Section 3):** The project repository started empty. No separate UI screenshot image file was supplied outside the 17-page *Smartphone PPG / Master Build Prompt* PDF. No UI requirements were fabricated from an unseen screenshot; all baseline requirements below come directly from the PDF specification or are explicitly tagged as **Engineering Recommendations**.

### 2.1 PDF-Mandated Requirements (Verbatim Traceability)
- **Measurement Method:** Rear camera + flashlight/torch fingertip photoplethysmography (PPG).
- **Non-Diagnostic Framing:** Educational & general wellness only; never claim ECG, arrhythmia diagnosis, blood pressure, SpO₂, clinical accuracy, or "medically normal/abnormal" ranges.
- **No Fake Values:** Never fabricate a BPM reading, never show a dummy latest BPM on empty dashboard, never use random BPM generators or timers disguised as PPG measurements.
- **Core Features:**
  - `REQ-F01` Home Dashboard (app branding, Start Measurement CTA, latest measurement or honest empty state, previous measurement summary, history entry point, brief instructions, privacy notice summary, settings access).
  - `REQ-F02` Measurement Preparation & Permission Flow (clear pre-measurement instructions, visual finger placement guide, pre-permission rationale, camera/torch/device capability checks).
  - `REQ-F03` Camera & Flashlight Controller (CameraX rear camera, torch activation/deactivation, continuous `ImageAnalysis`, actual monotonic frame timestamps, non-blocking execution, frame closing, lifecycle/background/interruption/thermal handling).
  - `REQ-F04` PPG Signal Processing Engine (ROI extraction over multi-pixel region, independent R/G/B channel quality evaluation & selection, invalid sample & timestamp validation, baseline drift removal/detrending, band-pass filtering ~0.67–3.0 Hz configurable search band, causal live filter + zero-phase offline window filter, artifact/motion/saturation/irregular-sampling rejection, dual independent BPM estimators [Frequency-domain FFT/Welch PSD + Time-domain inter-peak intervals] with cross-check tolerance, Signal Quality Index [`Poor`, `Fair`, `Good`], rolling-window BPM stabilization).
  - `REQ-F05` Measurement Experience (20–30s configurable window, live progress, camera/signal/finger-placement guidance, quality feedback, live waveform preview, cancel at any time, honest rejection messages + Retry).
  - `REQ-F06` Results Screen (estimated BPM or explicit failure state, date/time, duration, quality category, measurement status, optional save to history, retry, return to dashboard).
  - `REQ-F07` Measurement History & Settings (Room local persistence with `MeasurementEntity`, history list + trend chart, detail view, individual delete, clear all with confirmation, empty state, DB error handling, settings via DataStore for measurement duration, theme mode, diagnostic trace toggle [off by default], privacy & safety/about screens).
- **Local-First Privacy:** Zero backend, zero accounts, zero `INTERNET` permission in MVP, raw camera frames processed in memory and discarded.
- **Safety & Thermal:** Onboarding & About non-medical disclaimer, emergency symptom notice, torch thermal/duration guard that auto-disables flashlight when needed.

### 2.2 Engineering Recommendations (Added for Production Robustness)
- `ENG-R01` Optional **accelerometer motion-assistance input** (read only while measuring, never treated as proof that optical signal is valid, graceful fallback when sensor absent).
- `ENG-R02` **Two-tier thermal & session-duration guard** using Android `PowerManager.getCurrentThermalStatus()` (API 29+) plus configurable continuous torch time limit (default max 45s active torch per attempt with cooldown prompt).
- `ENG-R03` **Camera2Interop AE target FPS & exposure stabilization** via CameraX `Camera2Interop` where supported, with explicit fallback when OEM devices omit controls.
- `ENG-R04` **Explicit 10-State UI Matrix** across every screen (initial, loading, success, empty, no-results, validation/quality-rejection, permission-denied, hardware-unavailable, error, destructive-action confirmation).
- `ENG-R05` **Harden Android Manifest** (`android:allowBackup="false"`, zero `INTERNET` permission, zero exported auxiliary components, release `isDebuggable=false`, R8/ProGuard verification).

---

## 3. Functional Requirements & Priority Matrix

| ID | Priority | Feature | Description |
| :--- | :--- | :--- | :--- |
| `REQ-F01` | `P0` | Home Dashboard | Branding, Start CTA, latest BPM or empty state, previous summary, history/settings/privacy navigation. |
| `REQ-F02` | `P0` | Onboarding & Safety Disclaimer | First-launch wellness disclaimer + accessible from Settings/About; explicit emergency medical notice. |
| `REQ-F03` | `P0` | Camera Permission & Device Capability Probe | Pre-permission rationale, camera/rear-lens/flash checks, graceful settings redirect on permanent denial. |
| `REQ-F04` | `P0` | CameraX + Torch Acquisition | Rear camera `ImageAnalysis` (`STRATEGY_KEEP_ONLY_LATEST`), monotonic `imageInfo.timestamp`, torch control, strict frame close & cleanup. |
| `REQ-F05` | `P0` | Pure-Kotlin PPG Engine | ROI RGB stats, dynamic channel selector, timestamp/FPS check, detrending, causal + zero-phase bandpass, dual estimators (FFT + IBI), SQI, stabilizer, failure classifier. |
| `REQ-F06` | `P0` | Live Measurement Workflow | Configurable 20–30s window (default 25s), preparation guide, progress, live waveform, signal quality chip, cancellation, failure state & retry. |
| `REQ-F07` | `P0` | Results Screen | Honest "Estimated heart rate", timestamp, duration, quality (`Poor`/`Fair`/`Good`), status, Save / Retry / Dashboard actions. |
| `REQ-F08` | `P0` | Room Measurement History | Local DB persistence, list view, trend chart, detail modal/screen, single delete & clear all with confirmation, empty/error states. |
| `REQ-F09` | `P1` | Settings & Preferences | DataStore preferences: measurement duration (20/25/30s), theme (System/Light/Dark), sound/haptic tick, privacy/safety/about details. |
| `REQ-F10` | `P1` | Thermal & Interruption Safety | Monitor thermal status (`PowerManager`) + max torch runtime guard; stop & release camera/torch immediately on `ON_PAUSE` / `ON_STOP` / incoming disruption. |

---

## 4. Non-Functional Requirements (NFRs)

- **Performance:** Frame extraction (`YUV_420_888` ROI sampling) must complete in `< 5 ms` per frame on a single background executor thread; zero UI thread blocking; target 20–30 FPS where supported, adapting dynamically to actual timestamps.
- **Reliability:** Zero crashes on permission revocation, backgrounding, rotation, or missing flash hardware; guaranteed torch-off in `finally` / `LifecycleEventObserver`.
- **Accessibility:** WCAG 2.2 AA contrast (`>= 4.5:1` text, `>= 3:1` UI/icons), minimum `48dp` interactive touch targets, TalkBack `contentDescription` & live state announcements, font scaling up to `200%`, reduced-motion safe animations.
- **Privacy & Security:** Zero `INTERNET` permission in `AndroidManifest.xml`, `android:allowBackup="false"`, zero raw frame persistence, zero hardcoded secrets, zero third-party analytics SDKs.
- **Testability:** PPG engine lives in pure Kotlin with zero `android.*` framework dependencies so all DSP, synthetic signal, and rejection tests run directly on JVM via Gradle JUnit.

---

## 5. `Given / When / Then` Acceptance Criteria

### `AC-01` — Measurement Happy Path & Validation Gate
- **Story:** As a user, I want to measure my fingertip pulse using the rear camera and torch so that I receive an honest, stabilized heart-rate estimate.
- `[authorized-happy-path]` **Given** camera permission is granted, rear camera and flash exist, and a valid periodic fingertip PPG signal (e.g., 72 BPM equivalent) is captured for the full window, **when** the measurement completes with `Fair` or `Good` SQI and FFT/IBI estimator agreement within tolerance, **then** the Results screen displays `"Estimated heart rate: 72 BPM"`, timestamp, duration, quality badge, and a working `Save measurement` button.
- `[invalid-signal-rejection]` **Given** an un-covered lens, flat signal, excessive saturation, extreme motion, irregular timestamps, or disagreement between FFT and IBI estimators beyond tolerance, **when** processing finishes or aborts, **then** no synthetic BPM is displayed; an informative failure message (e.g., `"Place your fingertip gently over the camera lens and flash"`, `"Camera is overexposed"`, `"Keep your hand still"`) and a `Retry` CTA are shown.
- `[cancellation-cleanup]` **Given** an active measurement with torch enabled, **when** the user taps `Cancel` or backgrounds the app, **then** torch disables immediately, CameraX unbinds, buffers clear from memory, and no partial invalid result is saved.

### `AC-02` — Permission & Hardware Guard
- `[permission-denied]` **Given** camera permission is denied (once or permanently), **when** the user starts a measurement, **then** rationale or a direct `Open App Settings` recovery button is shown without crashing or showing fake live waves.
- `[missing-flashlight]` **Given** a device lacking a rear camera or flash unit, **when** capabilities are probed, **then** the UI disables start with an honest hardware-unsupported explanation.

### `AC-03` — Local History CRUD & Confirmation
- `[save-and-view]` **Given** a valid completed measurement, **when** the user saves it, **then** Room stores one `MeasurementEntity` record and updates Dashboard + History list + Trend chart reactively.
- `[destructive-delete]` **Given** existing history records, **when** the user taps `Delete` on a record or `Clear all history`, **then** an explicit confirmation dialog appears before deleting from Room; cancelling preserves all records.

### `AC-04` — Accessibility & Theme Support
- `[accessibility-responsive]` **Given** TalkBack enabled, 200% font scaling, or Light/Dark theme switching, **when** navigating Dashboard, Preparation, Measurement, Results, History, and Settings, **then** all controls stay reachable (`>= 48dp`), non-clipped, contrast-compliant, and clearly labeled.
