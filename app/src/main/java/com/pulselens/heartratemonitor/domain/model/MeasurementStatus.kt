package com.pulselens.heartratemonitor.domain.model

enum class MeasurementStatus(val displayLabel: String, val isSuccess: Boolean) {
    VALID("Valid estimate", true),
    REJECTED_NO_FINGER("No fingertip detected", false),
    REJECTED_OVEREXPOSED("Camera overexposed", false),
    REJECTED_TOO_DARK("Signal too dark or weak", false),
    REJECTED_MOTION_ARTIFACT("Excessive finger or hand motion", false),
    REJECTED_IRREGULAR_SAMPLING("Unstable camera frame rate", false),
    REJECTED_ESTIMATOR_MISMATCH("Inconsistent pulse rhythm detected", false),
    REJECTED_LOW_QUALITY("Optical signal quality too low", false),
    REJECTED_INSUFFICIENT_DURATION("Insufficient valid signal duration", false),
    FAILED_PERMISSION_DENIED("Camera permission denied", false),
    FAILED_CAMERA_UNAVAILABLE("Rear camera unavailable", false),
    FAILED_TORCH_UNAVAILABLE("Flashlight unavailable", false),
    FAILED_THERMAL_LIMIT("Paused for device heat safety", false),
    CANCELLED("Cancelled by user", false);

    companion object {
        fun fromStored(value: String): MeasurementStatus =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: REJECTED_LOW_QUALITY
    }
}
