# Privacy, Security & Threat Model

**Last Updated:** 2026-12-15T16:25:00Z  
**Frameworks Applied:** Master Prompt Sections 13–14, `pro-web-app-builder` STRIDE & Privacy Discovery, `osint-methodology` §14 Mobile Attack Surface Hardening  

---

## 1. Local-First Privacy Architecture

- **Zero Account & Zero Backend:** No sign-up, login, cloud database, telemetry, crash reporter, or third-party analytics SDKs.
- **Zero Network Permissions:** `AndroidManifest.xml` intentionally omits `android.permission.INTERNET` and `ACCESS_NETWORK_STATE`. The application cannot open outbound network sockets.
- **Explicit Data Inventory (What Is Stored and Why):**
  - *Room SQLite (`pulselens_measurements.db`):* Stores user-saved measurement summaries (`id`, `bpm`, `measuredAt`, `durationSeconds`, `quality`, `status`, `algorithmVersion`, `selectedChannel`, `effectiveFps`) solely to display Dashboard summaries and History charts locally.
  - *DataStore (`pulselens_preferences`):* Stores user preferences (`measurementDurationSeconds`, `themeMode`, `disclaimerAccepted`, `diagnosticOverlayEnabled`) locally.
  - *Not Stored:* No name, email, phone number, device advertising ID, location, raw camera images, video frames, or raw optical traces.
- **User Deletion Controls:** Users can delete any individual measurement record or clear all history permanently via confirmed dialogs in `HistoryScreen`, or uninstall the app / clear app storage.
- **Cloud Auto-Backup Disabled:** `android:allowBackup="false"` prevents automatic cloud upload of local wellness records via Android Auto Backup.

---

## 2. Android Attack Surface Hardening (per `osint-methodology` §14)

| Control | Implementation Status | Evidence |
| :--- | :--- | :--- |
| `android:debuggable` in release | `false` (`isDebuggable = false`) | `app/build.gradle.kts` release buildType |
| `android:allowBackup` | `false` | `app/src/main/AndroidManifest.xml` |
| `android:usesCleartextTraffic` | `false` | `app/src/main/AndroidManifest.xml` |
| Network permission absent | Zero `INTERNET` permission | `app/src/main/AndroidManifest.xml` |
| Exported components minimized | Only launcher `MainActivity` exported; zero exported services/receivers/providers | `app/src/main/AndroidManifest.xml` |
| WebView / JS bridges | None used | Zero WebView code in repository |
| Hardcoded secrets / API keys | None | Verified via static secret scan (`check-secrets.py`) |

---

## 3. STRIDE Threat Model (On-Device Boundary)

```mermaid
flowchart LR
    User[User / Fingertip] -->|Camera Permission & Touch| UI[Compose UI]
    Cam[Camera2 / Flashlight Hardware] -->|YUV_420_888 Frames| Ctrl[CameraXPpgController]
    Ctrl -->|In-Memory PpgSample| DSP[PpgEngine]
    DSP -->|Validated Result| Cache[MeasurementSessionCache]
    Cache -->|Explicit Save Action| Room[(Room SQLite Private App Storage)]
```

| STRIDE Threat | Boundary / Asset | Impact | Mitigation & Verification |
| :--- | :--- | :--- | :--- |
| **Spoofing** | Synthetic/fake readings presented as real PPG | User misled by fabricated heart rate | No random/timer BPM paths; `RoomMeasurementRepository` rejects null/invalid saves; dual-estimator + SQI gates verified in unit & VM tests. |
| **Tampering** | Corrupted DataStore / out-of-range duration | Negative or 1000s torch runtime | Preferences clamped `[20, 30]`s; hard `45s` torch watchdog independent of preferences. |
| **Repudiation / Misinterpretation** | Results treated as medical diagnosis | Delayed emergency care | Onboarding + Dashboard + Results + Settings disclaimers; no normal/abnormal clinical labels. |
| **Information Disclosure** | Local wellness history backed up or logged | Sensitive metric exposure | `allowBackup="false"`, zero `INTERNET` permission, zero Logcat printing of optical frames/PII, raw buffers cleared immediately. |
| **Denial of Service** | Unclosed `ImageProxy` or leaked flashlight / overheating | Camera pipeline stall or finger discomfort | `finally { imageProxy.close() }`, `STRATEGY_KEEP_ONLY_LATEST`, `onPause` release, thermal cutoff + 45s torch ceiling. |
| **Elevation of Privilege** | Exported components or excess permissions | Unauthorized camera access via intent | Only `MainActivity` (`MAIN`/`LAUNCHER`) exported; no external deep-link / file provider intents. |

---

## 4. Non-Applicable Controls (Explicit Rationale)

- **Web/Cloud Backend Controls (Server AuthZ, RLS, CORS, CSRF, SQLi over HTTP, SSRF, SEO, CWV):** `NOT APPLICABLE` — MVP is an offline local-first Android native application with no backend API, no web frontend, and no `INTERNET` permission.
- **External OSINT Target Reconnaissance:** `NOT APPLICABLE` — No external target domain, web infrastructure, or third-party service exists in this greenfield local Android project.
