package com.pulselens.heartratemonitor.signal

import kotlin.math.max
import kotlin.math.sqrt

data class PreprocessedSignal(
    val zeroPhaseFiltered: DoubleArray,
    val causalFiltered: DoubleArray,
    val normalizedForDisplay: DoubleArray,
    val dcMean: Double,
    val acStdDev: Double,
    val modulationIndex: Double
)

/**
 * Performs linear detrending, moving-average baseline drift removal,
 * AC/DC normalization, and digital bandpass filtering.
 */
class SignalPreprocessor(
    private val config: PpgConfig = PpgConfig()
) {
    fun preprocess(rawChannel: DoubleArray, sampleRateHz: Double = config.targetResampleHz): PreprocessedSignal {
        if (rawChannel.isEmpty()) {
            return PreprocessedSignal(
                zeroPhaseFiltered = DoubleArray(0),
                causalFiltered = DoubleArray(0),
                normalizedForDisplay = DoubleArray(0),
                dcMean = 0.0,
                acStdDev = 0.0,
                modulationIndex = 0.0
            )
        }

        val dcMean = rawChannel.average()
        val linearDetrended = removeLinearTrend(rawChannel)
        val driftRemoved = removeBaselineMovingAverage(
            linearDetrended,
            windowRadiusSamples = (sampleRateHz * 0.75).toInt().coerceAtLeast(4)
        )

        val bandpass = ButterworthBandpassFilter(
            sampleRateHz = sampleRateHz,
            highPassHz = (config.minFreqHz * 0.92).coerceAtLeast(0.45),
            lowPassHz = (config.maxFreqHz * 1.08).coerceAtMost(sampleRateHz * 0.45)
        )

        val zeroPhase = bandpass.filterZeroPhase(driftRemoved)
        val causal = bandpass.filterCausal(driftRemoved)

        // Invert sign so arterial systolic blood-volume peaks (darkness/absorption) appear as positive peaks
        // or keep normalized periodic structure; both work identically for frequency/peaks,
        // and PPG AC amplitude is evaluated symmetrically.
        val acStd = standardDeviation(zeroPhase)
        val modulationIndex = if (dcMean > 1.0) acStd / dcMean else 0.0

        val normalizedDisplay = if (acStd > 1e-6) {
            DoubleArray(causal.size) { i -> (causal[i] / (acStd * 2.5)).coerceIn(-1.0, 1.0) }
        } else {
            DoubleArray(causal.size)
        }

        return PreprocessedSignal(
            zeroPhaseFiltered = zeroPhase,
            causalFiltered = causal,
            normalizedForDisplay = normalizedDisplay,
            dcMean = dcMean,
            acStdDev = acStd,
            modulationIndex = modulationIndex
        )
    }

    fun removeLinearTrend(input: DoubleArray): DoubleArray {
        val n = input.size
        if (n < 3) return input.copyOf()

        val meanX = (n - 1) / 2.0
        val meanY = input.average()
        var num = 0.0
        var den = 0.0
        for (i in 0 until n) {
            val dx = i - meanX
            num += dx * (input[i] - meanY)
            den += dx * dx
        }
        val slope = if (den > 1e-12) num / den else 0.0
        val intercept = meanY - slope * meanX

        return DoubleArray(n) { i -> input[i] - (intercept + slope * i) }
    }

    fun removeBaselineMovingAverage(input: DoubleArray, windowRadiusSamples: Int): DoubleArray {
        val n = input.size
        if (n < 5) return input.copyOf()

        val prefix = DoubleArray(n + 1)
        for (i in 0 until n) {
            prefix[i + 1] = prefix[i] + input[i]
        }

        return DoubleArray(n) { i ->
            val start = (i - windowRadiusSamples).coerceAtLeast(0)
            val end = (i + windowRadiusSamples).coerceAtMost(n - 1)
            val mean = (prefix[end + 1] - prefix[start]) / (end - start + 1)
            input[i] - mean
        }
    }

    companion object {
        fun standardDeviation(values: DoubleArray): Double {
            if (values.size < 2) return 0.0
            val mean = values.average()
            var sumSq = 0.0
            for (v in values) {
                val d = v - mean
                sumSq += d * d
            }
            return sqrt(sumSq / max(1, values.size - 1))
        }
    }
}
