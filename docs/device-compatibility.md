# Device Compatibility & Physical Hardware Matrix

**Last Updated:** 2026-12-15T16:28:00Z  

---

## 1. Supported Minimum Baseline

- **Android Version:** Android 8.0 (`minSdk = 26`) through Android 16 (`targetSdk = 36`).
- **Required Hardware:** Rear-facing camera (`LENS_FACING_BACK`) AND rear camera flash/torch unit (`FLASH_INFO_AVAILABLE = true`).
- **Graceful Degradation:** Devices lacking a rear flash (e.g., certain tablets or specialized devices) are allowed to install (`android:required="false"`), and `PreparationScreen` cleanly informs the user why optical PPG capture is unsupported on that device.

---

## 2. Known Smartphone Optical Variance Factors

1. **Lens-to-Flash Geometry:** Phones with widely separated lens and LED (or multiple rear telephoto/ultrawide lenses) may require slightly adjusted fingertip placement so light diffuses evenly into the primary rear sensor.
2. **Camera2 Auto-Exposure & White Balance:** Aggressive OEM auto-exposure can dampen PPG AC amplitude or clip Red near `255`; `ChannelSelector` mitigates this by dynamically switching to Green or Blue when Red saturates.
3. **Frame Rate Variance:** Some mid-range phones drop from 30 FPS to 15–24 FPS in low-light auto-exposure mode. `TimestampValidator` reads hardware `imageInfo.timestamp` and resamples onto a uniform 30 Hz grid instead of assuming constant 30 FPS.
4. **Thermal Throttling:** Continuous torch runtime warms the camera module. `ThermalAndMotionMonitor` watches `PowerManager.currentThermalStatus` (API 29+) and enforces a hard `45s` continuous torch limit across all API levels.

---

## 3. Physical Device Test Matrix (Pending Physical Hardware Execution)

| Device Model | Android API | Camera2 Level | Flash Supported | Observed FPS | Thermal Behavior | Optical PPG Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| *Pending physical device* | — | — | — | — | — | `NOT VERIFIED` |
