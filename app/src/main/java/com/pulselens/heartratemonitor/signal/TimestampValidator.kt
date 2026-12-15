package com.pulselens.heartratemonitor.signal

import kotlin.math.abs

data class ResampledSignalSeries(
    val isValid: Boolean,
    val timestampsSec: DoubleArray,
    val red: DoubleArray,
    val green: DoubleArray,
    val blue: DoubleArray,
    val qualityWeights: DoubleArray,
    val effectiveFps: Double,
    val frameRateStabilityScore: Double,
    val durationSeconds: Double,
    val irregularGapCount: Int,
    val rejectionReason: String? = null
)

/**
 * Validates monotonic timestamps, detects severe frame drops or jitter,
 * and resamples RGB channels onto a uniform time grid via linear interpolation.
 */
class TimestampValidator(
    private val config: PpgConfig = PpgConfig()
) {
    fun validateAndResample(samples: List<PpgSample>): ResampledSignalSeries {
        val clean = samples.filter { s ->
            s.redMean.isFinite() && s.greenMean.isFinite() && s.blueMean.isFinite() &&
                s.quality.isFinite() && s.timestampNanos > 0L
        }

        if (clean.size < 30) {
            return invalidSeries("Insufficient valid optical frames collected.")
        }

        val monotonic = mutableListOf<PpgSample>()
        for (sample in clean) {
            if (monotonic.isEmpty() || sample.timestampNanos > monotonic.last().timestampNanos) {
                monotonic.add(sample)
            }
        }

        if (monotonic.size < 30) {
            return invalidSeries("Timestamps are not monotonically increasing.")
        }

        val dtMillisList = DoubleArray(monotonic.size - 1)
        var irregularGapCount = 0
        var totalStalledMs = 0.0
        var maxGapMs = 0.0
        for (i in 1 until monotonic.size) {
            val dtMs = (monotonic[i].timestampNanos - monotonic[i - 1].timestampNanos) / 1_000_000.0
            dtMillisList[i - 1] = dtMs
            if (dtMs > maxGapMs) maxGapMs = dtMs
            if (dtMs > config.maxFrameGapMs) {
                irregularGapCount++
                totalStalledMs += dtMs
            }
        }

        val sortedDt = dtMillisList.sortedArray()
        val medianDtMs = sortedDt[sortedDt.size / 2]
        if (medianDtMs <= 0.0) {
            return invalidSeries("Invalid frame interval detected.")
        }

        val effectiveFps = 1000.0 / medianDtMs
        if (effectiveFps < config.minFps || effectiveFps > config.maxFps) {
            return invalidSeries("Unsupported camera sampling rate (${effectiveFps.toInt()} FPS).")
        }

        val totalSpanSec = (monotonic.last().timestampNanos - monotonic.first().timestampNanos) / 1_000_000_000.0
        if (totalSpanSec <= 0.5) {
            return invalidSeries("Measurement duration too short.")
        }

        val gapFraction = irregularGapCount.toDouble() / dtMillisList.size.toDouble()
        val stalledTimeFraction = totalStalledMs / (totalSpanSec * 1000.0)
        val q1 = sortedDt[(sortedDt.size * 0.25).toInt()]
        val q3 = sortedDt[(sortedDt.size * 0.75).toInt().coerceAtMost(sortedDt.lastIndex)]
        val iqrRatio = (q3 - q1) / medianDtMs
        val stabilityScore = (1.0 - (gapFraction * 2.5) - (stalledTimeFraction * 1.4) - (iqrRatio * 0.45))
            .coerceIn(0.0, 1.0)

        if (gapFraction > config.maxIrregularGapFraction ||
            stalledTimeFraction > 0.25 ||
            maxGapMs > 650.0 ||
            stabilityScore < 0.30
        ) {
            return ResampledSignalSeries(
                isValid = false,
                timestampsSec = DoubleArray(0),
                red = DoubleArray(0),
                green = DoubleArray(0),
                blue = DoubleArray(0),
                qualityWeights = DoubleArray(0),
                effectiveFps = effectiveFps,
                frameRateStabilityScore = stabilityScore,
                durationSeconds = totalSpanSec,
                irregularGapCount = irregularGapCount,
                rejectionReason = "Camera frame timing was too unstable for reliable measurement."
            )
        }

        val fs = config.targetResampleHz
        val gridCount = (totalSpanSec * fs).toInt() + 1
        if (gridCount < 30) {
            return invalidSeries("Resampled signal length is insufficient.")
        }

        val t0 = monotonic.first().timestampNanos
        val srcT = DoubleArray(monotonic.size) { i ->
            (monotonic[i].timestampNanos - t0) / 1_000_000_000.0
        }

        val outT = DoubleArray(gridCount)
        val outR = DoubleArray(gridCount)
        val outG = DoubleArray(gridCount)
        val outB = DoubleArray(gridCount)
        val outQ = DoubleArray(gridCount)

        var srcIdx = 0
        for (k in 0 until gridCount) {
            val t = k / fs
            outT[k] = t
            while (srcIdx + 1 < srcT.size - 1 && srcT[srcIdx + 1] < t) {
                srcIdx++
            }
            val nextIdx = (srcIdx + 1).coerceAtMost(srcT.lastIndex)
            val span = srcT[nextIdx] - srcT[srcIdx]
            val alpha = if (span > 1e-9) ((t - srcT[srcIdx]) / span).coerceIn(0.0, 1.0) else 0.0

            val a = monotonic[srcIdx]
            val b = monotonic[nextIdx]
            outR[k] = a.redMean + alpha * (b.redMean - a.redMean)
            outG[k] = a.greenMean + alpha * (b.greenMean - a.greenMean)
            outB[k] = a.blueMean + alpha * (b.blueMean - a.blueMean)
            outQ[k] = a.quality + alpha * (b.quality - a.quality)
        }

        return ResampledSignalSeries(
            isValid = true,
            timestampsSec = outT,
            red = outR,
            green = outG,
            blue = outB,
            qualityWeights = outQ,
            effectiveFps = effectiveFps,
            frameRateStabilityScore = stabilityScore,
            durationSeconds = totalSpanSec,
            irregularGapCount = irregularGapCount
        )
    }

    private fun invalidSeries(reason: String) = ResampledSignalSeries(
        isValid = false,
        timestampsSec = DoubleArray(0),
        red = DoubleArray(0),
        green = DoubleArray(0),
        blue = DoubleArray(0),
        qualityWeights = DoubleArray(0),
        effectiveFps = 0.0,
        frameRateStabilityScore = 0.0,
        durationSeconds = 0.0,
        irregularGapCount = 0,
        rejectionReason = reason
    )
}
