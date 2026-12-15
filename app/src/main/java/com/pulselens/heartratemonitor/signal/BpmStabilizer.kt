package com.pulselens.heartratemonitor.signal

import kotlin.math.abs
import kotlin.math.roundToInt

data class StabilizationResult(
    val isStabilized: Boolean,
    val stabilizedBpm: Int?,
    val rollingSampleCount: Int,
    val spreadBpm: Double,
    val rejectionReason: String? = null
)

/**
 * Stabilizes rolling sub-window BPM estimates using median filtering, outlier rejection,
 * temporal consistency validation, and bounded exponential smoothing.
 */
class BpmStabilizer(
    private val maxAllowedSpreadBpm: Double = 8.0,
    private val emaAlpha: Double = 0.35
) {
    private val validEstimates = mutableListOf<Double>()
    private var smoothedBpm: Double? = null

    fun reset() {
        validEstimates.clear()
        smoothedBpm = null
    }

    fun pushEstimate(rawBpm: Double): Double {
        validEstimates.add(rawBpm)
        val currentSmoothed = smoothedBpm
        val updated = if (currentSmoothed == null) {
            rawBpm
        } else {
            // Limit single-step jump unless median confirms shift
            val clampedDelta = (rawBpm - currentSmoothed).coerceIn(-12.0, 12.0)
            currentSmoothed + emaAlpha * clampedDelta
        }
        smoothedBpm = updated
        return updated
    }

    fun finalizeResult(fullWindowBpm: Double): StabilizationResult {
        if (validEstimates.isEmpty()) {
            return StabilizationResult(
                isStabilized = true,
                stabilizedBpm = fullWindowBpm.roundToInt(),
                rollingSampleCount = 0,
                spreadBpm = 0.0
            )
        }

        val sorted = validEstimates.sorted()
        val median = if (sorted.size % 2 == 1) {
            sorted[sorted.size / 2]
        } else {
            0.5 * (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2])
        }

        // Outlier rejection relative to rolling median
        val inliers = validEstimates.filter { abs(it - median) <= maxAllowedSpreadBpm * 1.5 }
        if (inliers.isEmpty()) {
            return StabilizationResult(
                isStabilized = false,
                stabilizedBpm = null,
                rollingSampleCount = validEstimates.size,
                spreadBpm = sorted.last() - sorted.first(),
                rejectionReason = "Heart-rate estimate fluctuated excessively during capture."
            )
        }

        val sortedInliers = inliers.sorted()
        val inlierMedian = if (sortedInliers.size % 2 == 1) {
            sortedInliers[sortedInliers.size / 2]
        } else {
            0.5 * (sortedInliers[sortedInliers.size / 2 - 1] + sortedInliers[sortedInliers.size / 2])
        }

        val absDevs = inliers.map { abs(it - inlierMedian) }.sorted()
        val madBpm = 1.4826 * absDevs[absDevs.size / 2]

        // Combine full-window consensus and rolling inlier median when temporally consistent
        val diffFromFull = abs(inlierMedian - fullWindowBpm)
        if (madBpm > maxAllowedSpreadBpm || diffFromFull > maxAllowedSpreadBpm * 1.5) {
            return StabilizationResult(
                isStabilized = false,
                stabilizedBpm = null,
                rollingSampleCount = validEstimates.size,
                spreadBpm = madBpm,
                rejectionReason = "Rolling estimates did not stabilize consistently."
            )
        }

        val finalValue = (0.65 * fullWindowBpm + 0.35 * inlierMedian).roundToInt()
        return StabilizationResult(
            isStabilized = true,
            stabilizedBpm = finalValue,
            rollingSampleCount = validEstimates.size,
            spreadBpm = madBpm
        )
    }
}
