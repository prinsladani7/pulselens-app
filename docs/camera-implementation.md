# Camera & Flashlight Implementation Guide

**Package:** `com.pulselens.heartratemonitor.camera`  
**Last Updated:** 2026-12-15T16:25:00Z  

---

## 1. CameraX Pipeline Design

`CameraXPpgController` implements the domain-level `CameraSessionController` interface, keeping CameraX and Camera2 details strictly separated from UI and pure-Kotlin signal processing.

- **Provider & Lifecycle:** Uses `ProcessCameraProvider.getInstance(context)` bound to the active `LifecycleOwner` (`CameraSelector.DEFAULT_BACK_CAMERA`).
- **Use Cases:**
  - `Preview`: Bound to a compact circular Compose `PreviewView` thumbnail so users can visually confirm fingertip illumination.
  - `ImageAnalysis`:
    - `ResolutionSelector` targeting `Size(640, 480)` with `FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER` to avoid full-resolution CPU waste.
    - `STRATEGY_KEEP_ONLY_LATEST` backpressure so frame stalls never queue stale frames.
    - `OUTPUT_IMAGE_FORMAT_YUV_420_888` delivering raw Y, U, V planes.
    - Single dedicated background `ExecutorService` (`Executors.newSingleThreadExecutor()`), ensuring zero main-thread blocking.
    - Every `ImageProxy` is closed inside a `try { ... } finally { imageProxy.close() }` block.

---

## 2. Device Capability Probing (`CameraCapabilityDetector`)

Before opening the camera, `CameraCapabilityDetector` inspects `CameraManager`:
1. Locates the rear-facing lens (`CameraCharacteristics.LENS_FACING == LENS_FACING_BACK`).
2. Checks `FLASH_INFO_AVAILABLE == true`.
3. Reads `CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES` and picks `[30, 30]`, `[24, 30]`, or `[20..30, 24..30]` when available, injecting it via `Camera2Interop.Extender` rather than assuming every OEM device supports fixed 30 FPS.
4. Regardless of requested AE FPS, the signal engine always computes time strictly from hardware `imageProxy.imageInfo.timestamp` (nanoseconds).

---

## 3. Flashlight Control & Safety Guards

- Torch activation uses `camera.cameraControl.enableTorch(true)` only after verifying `camera.cameraInfo.hasFlashUnit()`.
- Torch deactivation (`enableTorch(false)`) and `cameraProvider.unbindAll()` execute deterministically when:
  - Measurement completes (`finalizeCapture`)
  - User taps Cancel or navigates away (`DisposableEffect` / `onCleared`)
  - Activity pauses (`DefaultLifecycleObserver.onPause`)
  - Thermal monitor (`PowerManager.currentThermalStatus >= THERMAL_STATUS_SEVERE` on API 29+) trips
  - Continuous torch watchdog exceeds `45 seconds` (`MAX_CONTINUOUS_TORCH_SECONDS`)

---

## 4. Handled Hardware & Lifecycle Failure Cases

| Failure Scenario | Detection Mechanism | User Experience |
| :--- | :--- | :--- |
| Camera permission denied | `ContextCompat.checkSelfPermission` + launcher | Rationale UI or `Open App Settings` CTA if permanently denied |
| No rear camera | `CameraCapabilityDetector` | Hardware-unsupported notice; measurement blocked cleanly |
| Flashlight unavailable | `FLASH_INFO_AVAILABLE` & `hasFlashUnit()` | Honest missing-torch explanation; measurement blocked cleanly |
| Camera already in use / bind failure | `bindToLifecycle` exception catch | Informative error message + Retry button |
| Torch activation failure | `enableTorch` `ListenableFuture` catch | Safe cleanup + failure recovery screen |
| Device overheating / long torch run | `PowerManager` thermal status + 45s timer | Automatic torch shutoff + cooldown guidance |
| App backgrounded / interruption | `DefaultLifecycleObserver.onPause` | Immediate torch shutoff, buffer clear, safe cancel |
