package com.pulselens.heartratemonitor.signal

import kotlin.math.abs

data class ArtifactAnalysis(
    val artifactFraction: Double,
    val hasExcessiveArtifacts: Boolean,
    val hasSuddenStepJump: Boolean,
    val hasMotionSpike: Boolean,
    val cleanlinessScore: Double,
    val rejectionReason: String? = null
)

/**
 * Detects sudden brightness/exposure jumps, optical motion spikes,
 * and optional inertial accelerometer movement bursts.
 */
class ArtifactDetector(
    private val config: PpgConfig = PpgConfig()
) {
    fun analyze(
        rawChannel: DoubleArray,
        filteredChannel: DoubleArray,
        motionSamples: List<MotionSample> = emptyList()
    ): ArtifactAnalysis {
        if (rawChannel.size < 10 || filteredChannel.size != rawChannel.size) {
            return ArtifactAnalysis(1.0, true, false, false, 0.0, "Insufficient samples for artifact evaluation.")
        }

        // 1. Sudden DC exposure/brightness jumps on raw channel
        val diffs = DoubleArray(rawChannel.size - 1) { i -> abs(rawChannel[i + 1] - rawChannel[i]) }
        val sortedDiffs = diffs.sortedArray()
        val medianDiff = sortedDiffs[sortedDiffs.size / 2]
        val madDiff = TimeDomainEstimator.madScale(diffs).coerceAtLeast(0.25)
        val stepThreshold = maxOf(6.0, medianDiff + 7.5 * madDiff)

        val filteredScale = TimeDomainEstimator.madScale(filteredChannel).coerceAtLeast(1e-4)
        val spikeThreshold = 5.5 * filteredScale

        var artifactCount = 0
        var stepJumpCount = 0
        var maxDiff = 0.0
        for (i in rawChannel.indices) {
            val d = if (i > 0) diffs[i - 1] else 0.0
            if (d > maxDiff) maxDiff = d
            val isStep = i > 0 && d > stepThreshold
            val isFilteredSpike = abs(filteredChannel[i]) > spikeThreshold
            if (isStep) stepJumpCount++
            if (isStep || isFilteredSpike) artifactCount++
        }

        val opticalArtifactFraction = artifactCount.toDouble() / rawChannel.size.toDouble()
        val hasStepJump = stepJumpCount >= 2 || (maxDiff >= 15.0 && maxDiff > medianDiff + 12.0 * madDiff)

        // 2. Optional accelerometer movement bursts (auxiliary input only)
        val motionSpikeCount = motionSamples.count { it.accelerationDelta > 1.35 }
        val hasMotionBurst = motionSamples.size >= 10 &&
            (motionSpikeCount.toDouble() / motionSamples.size.toDouble()) > 0.20

        val totalArtifactFraction = if (hasMotionBurst) {
            maxOf(opticalArtifactFraction, (motionSpikeCount.toDouble() / motionSamples.size.toDouble()))
        } else {
            opticalArtifactFraction
        }

        val excessive = totalArtifactFraction > config.maxArtifactFraction || hasStepJump || hasMotionBurst
        val cleanliness = (1.0 - totalArtifactFraction * 2.0).coerceIn(0.0, 1.0)

        val reason = when {
            hasMotionBurst -> "Hand or device movement detected. Keep your phone and finger still."
            hasStepJump -> "Sudden brightness or finger pressure change disrupted the signal."
            excessive -> "Too many motion or optical artifacts during capture."
            else -> null
        }

        return ArtifactAnalysis(
            artifactFraction = totalArtifactFraction,
            hasExcessiveArtifacts = excessive,
            hasSuddenStepJump = hasStepJump,
            hasMotionSpike = hasMotionBurst,
            cleanlinessScore = cleanliness,
            rejectionReason = reason
        )
    }
}
