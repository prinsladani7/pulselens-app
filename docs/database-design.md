# Local Database & Preferences Design

**Database:** Room SQLite (`pulselens_measurements.db`, version `1`, `exportSchema = true`)  
**Preferences:** AndroidX Preferences DataStore (`pulselens_preferences`)  
**Last Updated:** 2026-12-15T16:25:00Z  

---

## 1. Room Schema (`measurements` Table)

```mermaid
erDiagram
    MEASUREMENTS {
        TEXT id PK "UUID string"
        INTEGER bpm "Nullable Int (null only if rejected; valid saves require non-null)"
        INTEGER measuredAt "UTC epoch milliseconds"
        INTEGER durationSeconds "20, 25, or 30 seconds"
        TEXT quality "POOR | FAIR | GOOD"
        TEXT status "MeasurementStatus enum name"
        TEXT algorithmVersion "e.g. ppg-dual-v1.0.0"
        TEXT selectedChannel "Nullable: Red | Green | Blue"
        REAL effectiveFps "Nullable measured camera FPS"
    }
```

### Design Invariants
- `RoomMeasurementRepository.saveMeasurement(...)` explicitly enforces `require(measurement.status.isSuccess && measurement.bpm != null)` so invalid, rejected, or null-BPM sessions are never stored as fake measurements.
- `MeasurementDao` wraps reactive queries (`observeAll`, `observeLatest`) with `Flow` ordered descending by `measuredAt`, with `.catch` handlers in `RoomMeasurementRepository` returning `Result.failure(...)` so DB I/O exceptions surface cleanly in UI error banners instead of crashing.
- Schema JSON artifacts are exported to `app/schemas/` for migration verification.

---

## 2. Raw Frame Non-Persistence Policy

- Raw camera frames (`ImageProxy`) are processed in memory and closed immediately inside `finally`.
- Time-series `PpgSample` and `MotionSample` lists reside solely inside `MeasurementViewModel` memory during the active capture window and are `.clear()`ed immediately upon completion, failure, cancellation, or `onCleared()`.
- Neither `MeasurementEntity` nor DataStore stores images, pixel buffers, or raw optical sample traces.

---

## 3. DataStore Preferences (`UserPreferences`)

| Key | Type | Default | Constraints |
| :--- | :--- | :--- | :--- |
| `measurement_duration_seconds` | `Int` | `25` | Clamped to `[20, 30]` (`20s`, `25s`, `30s`) |
| `theme_mode` | `String` | `SYSTEM` | `SYSTEM`, `LIGHT`, `DARK` |
| `disclaimer_accepted` | `Boolean` | `false` | Gates initial onboarding safety notice |
| `haptic_pulse_feedback` | `Boolean` | `false` | Optional non-capture preference |
| `diagnostic_overlay_enabled` | `Boolean` | `false` | In-memory live overlay only |
