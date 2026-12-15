# ADR-002: Local-First Architecture with Zero Network Permissions

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
Heart-rate wellness data and raw camera frames are sensitive. The MVP specifies local-only operation with no backend, login, or cloud upload.

## Decision
Omit `android.permission.INTERNET` from `AndroidManifest.xml`, set `android:allowBackup="false"`, store only user-saved derived summaries in Room SQLite, and clear raw optical sample buffers from memory immediately after session analysis.

## Consequences
- Positive: Zero remote exfiltration surface, zero third-party telemetry, zero account friction.
- Negative: History stays on-device unless an opt-in user-initiated export is explicitly designed later.
