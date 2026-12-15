package com.pulselens.heartratemonitor.signal

/**
 * Single optical frame observation extracted from the camera ROI.
 * Timestamps MUST come from actual monotonic frame timestamps (nanoseconds).
 */
data class PpgSample(
    val timestampNanos: Long,
    val redMean: Double,
    val greenMean: Double,
    val blueMean: Double,
    val quality: Double,
    val redStdDev: Double = 0.0,
    val greenStdDev: Double = 0.0,
    val blueStdDev: Double = 0.0,
    val saturationRatio: Double = 0.0,
    val clippedDarkRatio: Double = 0.0
)

/**
 * Optional inertial motion observation used strictly as an auxiliary artifact signal.
 * Accelerometer stability alone never proves optical signal validity.
 */
data class MotionSample(
    val timestampNanos: Long,
    val accelerationDelta: Double
)

enum class PpgChannel(val label: String) {
    RED("Red"),
    GREEN("Green"),
    BLUE("Blue")
}

data class RoiConfig(
    val widthFraction: Double = 0.50,
    val heightFraction: Double = 0.50,
    val sampleStride: Int = 2
) {
    init {
        require(widthFraction in 0.1..1.0) { "ROI widthFraction must be in [0.1, 1.0]" }
        require(heightFraction in 0.1..1.0) { "ROI heightFraction must be in [0.1, 1.0]" }
        require(sampleStride >= 1) { "ROI sampleStride must be >= 1" }
    }
}

data class PpgConfig(
    val minBpmSearch: Double = 40.0,
    val maxBpmSearch: Double = 180.0,
    val targetResampleHz: Double = 30.0,
    val warmupSeconds: Double = 4.0,
    val minValidDurationSeconds: Double = 12.0,
    val minFps: Double = 14.0,
    val maxFps: Double = 65.0,
    val maxFrameGapMs: Double = 180.0,
    val maxIrregularGapFraction: Double = 0.20,
    val maxArtifactFraction: Double = 0.30,
    val maxSaturatedFrameFraction: Double = 0.25,
    val estimatorAgreementToleranceBpm: Double = 8.0,
    val estimatorAgreementToleranceRatio: Double = 0.10,
    val algorithmVersion: String = "ppg-dual-v1.0.0"
) {
    val minFreqHz: Double get() = minBpmSearch / 60.0
    val maxFreqHz: Double get() = maxBpmSearch / 60.0
}
