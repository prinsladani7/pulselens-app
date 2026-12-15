package com.pulselens.heartratemonitor.signal

import kotlin.math.abs

data class TimeDomainEstimate(
    val isValid: Boolean,
    val bpm: Double?,
    val peakIndices: IntArray,
    val validIbiCount: Int,
    val medianIbiSeconds: Double?,
    val peakConsistencyScore: Double,
    val rejectionReason: String? = null
)

/**
 * Method 2: Time-domain heart-rate estimation via prominence-filtered local peak detection,
 * refractory period enforcement, inter-beat interval (IBI) outlier rejection, and median interval.
 * Evaluates positive and inverted polarity consistently to handle both reflection-positive and
 * absorption-negative optical fingertip waveforms.
 */
class TimeDomainEstimator(
    private val config: PpgConfig = PpgConfig()
) {
    fun estimate(filteredSignal: DoubleArray, sampleRateHz: Double = config.targetResampleHz): TimeDomainEstimate {
        if (filteredSignal.size < (sampleRateHz * 4.0).toInt()) {
            return TimeDomainEstimate(false, null, IntArray(0), 0, null, 0.0, "Window too short for peak detection.")
        }

        val scale = madScale(filteredSignal)
        if (scale < 1e-5) {
            return TimeDomainEstimate(false, null, IntArray(0), 0, null, 0.0, "Optical signal amplitude is flat.")
        }

        val positive = estimateForPolarity(filteredSignal, scale, sampleRateHz)
        val inverted = estimateForPolarity(DoubleArray(filteredSignal.size) { -filteredSignal[it] }, scale, sampleRateHz)

        return when {
            positive.isValid && !inverted.isValid -> positive
            inverted.isValid && !positive.isValid -> inverted
            positive.isValid && inverted.isValid -> {
                if (inverted.peakConsistencyScore > positive.peakConsistencyScore + 0.03) inverted else positive
            }
            else -> if (positive.validIbiCount >= inverted.validIbiCount) positive else inverted
        }
    }

    private fun estimateForPolarity(
        signal: DoubleArray,
        scale: Double,
        sampleRateHz: Double
    ): TimeDomainEstimate {
        val minIbiSec = 60.0 / config.maxBpmSearch
        val maxIbiSec = 60.0 / config.minBpmSearch
        val minDistanceSamples = (minIbiSec * 0.90 * sampleRateHz).toInt().coerceAtLeast(3)
        val searchRadiusSamples = (0.28 * sampleRateHz).toInt().coerceAtLeast(2)
        val minProminence = 0.40 * scale

        val candidatePeaks = mutableListOf<Int>()
        for (i in 1 until signal.lastIndex) {
            val v = signal[i]
            if (v > signal[i - 1] && v >= signal[i + 1] && v > 0.15 * scale) {
                val leftStart = (i - searchRadiusSamples).coerceAtLeast(0)
                val rightEnd = (i + searchRadiusSamples).coerceAtMost(signal.lastIndex)
                var leftMin = v
                for (j in leftStart until i) {
                    if (signal[j] < leftMin) leftMin = signal[j]
                }
                var rightMin = v
                for (j in (i + 1)..rightEnd) {
                    if (signal[j] < rightMin) rightMin = signal[j]
                }
                val prominence = v - maxOf(leftMin, rightMin)
                if (prominence >= minProminence) {
                    if (candidatePeaks.isEmpty()) {
                        candidatePeaks.add(i)
                    } else {
                        val prevIdx = candidatePeaks.last()
                        if (i - prevIdx >= minDistanceSamples) {
                            candidatePeaks.add(i)
                        } else if (v > signal[prevIdx]) {
                            candidatePeaks[candidatePeaks.lastIndex] = i
                        }
                    }
                }
            }
        }

        if (candidatePeaks.size < 4) {
            return TimeDomainEstimate(
                isValid = false,
                bpm = null,
                peakIndices = candidatePeaks.toIntArray(),
                validIbiCount = 0,
                medianIbiSeconds = null,
                peakConsistencyScore = 0.0,
                rejectionReason = "Too few consistent pulse peaks detected."
            )
        }

        val rawIbis = mutableListOf<Double>()
        for (k in 1 until candidatePeaks.size) {
            val dtSec = (candidatePeaks[k] - candidatePeaks[k - 1]) / sampleRateHz
            if (dtSec in minIbiSec..maxIbiSec) {
                rawIbis.add(dtSec)
            }
        }

        if (rawIbis.size < 3) {
            return TimeDomainEstimate(
                isValid = false,
                bpm = null,
                peakIndices = candidatePeaks.toIntArray(),
                validIbiCount = rawIbis.size,
                medianIbiSeconds = null,
                peakConsistencyScore = 0.0,
                rejectionReason = "Detected beat intervals fell outside plausible range."
            )
        }

        val sortedRaw = rawIbis.sorted()
        val initialMedian = sortedRaw[sortedRaw.size / 2]

        val cleanIbis = rawIbis.filter { abs(it - initialMedian) <= 0.28 * initialMedian }
        if (cleanIbis.size < 3 || cleanIbis.size < (rawIbis.size * 0.5)) {
            return TimeDomainEstimate(
                isValid = false,
                bpm = null,
                peakIndices = candidatePeaks.toIntArray(),
                validIbiCount = cleanIbis.size,
                medianIbiSeconds = null,
                peakConsistencyScore = 0.15,
                rejectionReason = "Pulse intervals were too irregular."
            )
        }

        val sortedClean = cleanIbis.sorted()
        val medianIbi = if (sortedClean.size % 2 == 1) {
            sortedClean[sortedClean.size / 2]
        } else {
            0.5 * (sortedClean[sortedClean.size / 2 - 1] + sortedClean[sortedClean.size / 2])
        }

        val q1 = sortedClean[(sortedClean.size * 0.25).toInt()]
        val q3 = sortedClean[(sortedClean.size * 0.75).toInt().coerceAtMost(sortedClean.lastIndex)]
        val iqrRatio = if (medianIbi > 1e-6) (q3 - q1) / medianIbi else 1.0
        val consistencyScore = (1.0 - iqrRatio * 2.2).coerceIn(0.0, 1.0)
        val bpm = 60.0 / medianIbi

        val isValid = consistencyScore >= 0.35 && bpm in config.minBpmSearch..config.maxBpmSearch
        return TimeDomainEstimate(
            isValid = isValid,
            bpm = if (isValid) bpm else null,
            peakIndices = candidatePeaks.toIntArray(),
            validIbiCount = cleanIbis.size,
            medianIbiSeconds = medianIbi,
            peakConsistencyScore = consistencyScore,
            rejectionReason = if (isValid) null else "Beat-to-beat peak consistency too low."
        )
    }

    companion object {
        fun madScale(values: DoubleArray): Double {
            if (values.isEmpty()) return 0.0
            val sorted = values.sortedArray()
            val median = sorted[sorted.size / 2]
            val absDev = DoubleArray(values.size) { i -> abs(values[i] - median) }.sortedArray()
            return 1.4826 * absDev[absDev.size / 2]
        }
    }
}
