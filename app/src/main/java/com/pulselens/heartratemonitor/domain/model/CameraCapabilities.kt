package com.pulselens.heartratemonitor.domain.model

data class CameraCapabilities(
    val hasRearCamera: Boolean,
    val hasFlashUnit: Boolean,
    val supportedFpsRangesLabel: String,
    val supportsThirtyFps: Boolean,
    val deviceModel: String,
    val androidApiLevel: Int
) {
    val isSupportedForPpg: Boolean
        get() = hasRearCamera && hasFlashUnit
}
