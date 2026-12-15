package com.pulselens.heartratemonitor.camera

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.os.Build
import android.util.Range
import com.pulselens.heartratemonitor.core.AppLogger
import com.pulselens.heartratemonitor.domain.model.CameraCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CameraCapabilityDetector @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val logger: AppLogger
) {
    fun probeRearCameraCapabilities(): CameraCapabilities {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val cameraDisabledByPolicy = try {
            dpm?.getCameraDisabled(null) == true
        } catch (_: Exception) {
            false
        }
        if (cameraDisabledByPolicy) {
            return unsupportedCapabilities("Camera disabled by device policy")
        }

        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return unsupportedCapabilities("CameraManager unavailable")

        return try {
            val backCameraId = findBackCameraId(manager)
            if (backCameraId == null) {
                unsupportedCapabilities("No rear camera detected")
            } else {
                val chars = manager.getCameraCharacteristics(backCameraId)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val fpsRanges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                    ?.toList()
                    .orEmpty()
                val supports30 = fpsRanges.any { it.upper >= 28 }
                val fpsLabel = if (fpsRanges.isEmpty()) {
                    "Device default"
                } else {
                    fpsRanges.joinToString(", ") { "[${it.lower}-${it.upper}]" }
                }

                CameraCapabilities(
                    hasRearCamera = true,
                    hasFlashUnit = hasFlash,
                    supportedFpsRangesLabel = fpsLabel,
                    supportsThirtyFps = supports30,
                    deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                    androidApiLevel = Build.VERSION.SDK_INT
                )
            }
        } catch (ex: Exception) {
            logger.w("CameraCapDetector", "Failed probing camera capabilities", ex)
            unsupportedCapabilities("Probe error")
        }
    }

    fun findPreferredFpsRange(): Range<Int>? {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null
        return try {
            val backId = findBackCameraId(manager) ?: return null
            val ranges = manager.getCameraCharacteristics(backId)
                .get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                ?.toList()
                .orEmpty()

            ranges.firstOrNull { it.lower == 30 && it.upper == 30 }
                ?: ranges.firstOrNull { it.lower in 24..30 && it.upper == 30 }
                ?: ranges.firstOrNull { it.lower in 20..30 && it.upper in 24..30 }
        } catch (ex: Exception) {
            logger.w("CameraCapDetector", "Could not query AE target FPS ranges", ex)
            null
        }
    }

    fun supportsManualFocusOff(): Boolean {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
        return try {
            val backId = findBackCameraId(manager) ?: return false
            val afModes = manager.getCameraCharacteristics(backId)
                .get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
                ?: return false
            afModes.contains(CameraMetadata.CONTROL_AF_MODE_OFF)
        } catch (ex: Exception) {
            logger.w("CameraCapDetector", "Could not query AF modes", ex)
            false
        }
    }

    private fun findBackCameraId(manager: CameraManager): String? =
        manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }

    private fun unsupportedCapabilities(reason: String) = CameraCapabilities(
        hasRearCamera = false,
        hasFlashUnit = false,
        supportedFpsRangesLabel = reason,
        supportsThirtyFps = false,
        deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
        androidApiLevel = Build.VERSION.SDK_INT
    )
}
