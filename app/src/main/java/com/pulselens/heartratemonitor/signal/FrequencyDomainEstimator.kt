package com.pulselens.heartratemonitor.signal

import kotlin.math.log10
import kotlin.math.max

data class FrequencyEstimate(
    val isValid: Boolean,
    val bpm: Double?,
    val peakFrequencyHz: Double?,
    val prominenceRatio: Double,
    val snrDb: Double,
    val rejectionReason: String? = null
)

/**
 * Method 1: Frequency-domain heart-rate estimation via Hann-windowed zero-padded FFT PSD
 * with parabolic sub-bin interpolation and peak prominence scoring.
 */
class FrequencyDomainEstimator(
    private val config: PpgConfig = PpgConfig()
) {
    fun estimate(filteredSignal: DoubleArray, sampleRateHz: Double = config.targetResampleHz): FrequencyEstimate {
        if (filteredSignal.size < (sampleRateHz * 4.0).toInt()) {
            return FrequencyEstimate(false, null, null, 0.0, -30.0, "Window too short for spectral analysis.")
        }

        val windowed = FftProcessor.applyHannWindow(filteredSignal)
        val fftSize = max(2048, FftProcessor.nextPowerOfTwo(windowed.size * 4))
        val psd = FftProcessor.computePowerSpectrum(windowed, fftSize)

        val binHz = sampleRateHz / fftSize.toDouble()
        val minBin = (config.minFreqHz / binHz).toInt().coerceAtLeast(1)
        val maxBin = (config.maxFreqHz / binHz).toInt().coerceAtMost(psd.lastIndex - 1)

        if (maxBin <= minBin) {
            return FrequencyEstimate(false, null, null, 0.0, -30.0, "Invalid search bin range.")
        }

        val bandPowers = DoubleArray(maxBin - minBin + 1) { idx -> psd[minBin + idx] }
        val totalBandPower = bandPowers.sum()
        if (totalBandPower <= 1e-12) {
            return FrequencyEstimate(false, null, null, 0.0, -30.0, "Signal spectral energy is near zero.")
        }

        var peakBin = minBin
        var peakPower = psd[minBin]
        for (k in minBin..maxBin) {
            if (psd[k] > peakPower) {
                peakPower = psd[k]
                peakBin = k
            }
        }

        // Check if dominant peak sits near 2x of a strong fundamental peak in the search band
        val subBin = peakBin / 2
        if (subBin >= minBin) {
            var localBestBin = subBin
            var localBestPower = psd[subBin]
            val radius = ((0.12 / binHz).toInt()).coerceAtLeast(1)
            for (k in (subBin - radius).coerceAtLeast(minBin)..(subBin + radius).coerceAtMost(maxBin)) {
                if (psd[k] > localBestPower) {
                    localBestPower = psd[k]
                    localBestBin = k
                }
            }
            if (localBestPower >= peakPower * 0.68) {
                peakBin = localBestBin
                peakPower = localBestPower
            }
        }

        // Parabolic interpolation around peak bin for sub-bin accuracy
        val pLeft = psd[peakBin - 1]
        val pCenter = psd[peakBin]
        val pRight = psd[peakBin + 1]
        val denom = pLeft - 2.0 * pCenter + pRight
        val delta = if (kotlin.math.abs(denom) > 1e-12) {
            (0.5 * (pLeft - pRight) / denom).coerceIn(-0.5, 0.5)
        } else {
            0.0
        }

        val refinedFreqHz = (peakBin + delta) * binHz
        val bpm = refinedFreqHz * 60.0

        val sortedBand = bandPowers.sortedArray()
        val medianFloor = sortedBand[sortedBand.size / 2].coerceAtLeast(1e-12)
        val prominenceRatio = peakPower / medianFloor

        // Compute in-band SNR: signal energy within +/- 0.15 Hz around peak vs rest of band
        val sigRadius = (0.15 / binHz).toInt().coerceAtLeast(2)
        var sigPower = 0.0
        var noisePower = 0.0
        var noiseBins = 0
        for (k in minBin..maxBin) {
            if (kotlin.math.abs(k - peakBin) <= sigRadius) {
                sigPower += psd[k]
            } else {
                noisePower += psd[k]
                noiseBins++
            }
        }
        val avgNoisePerBin = if (noiseBins > 0) noisePower / noiseBins else 1e-12
        val avgSigPerBin = sigPower / (2 * sigRadius + 1)
        val snrDb = 10.0 * log10((avgSigPerBin / avgNoisePerBin.coerceAtLeast(1e-12)).coerceAtLeast(1e-6))

        val isValid = prominenceRatio >= 3.2 && snrDb >= 1.5 && bpm in config.minBpmSearch..config.maxBpmSearch
        return FrequencyEstimate(
            isValid = isValid,
            bpm = if (isValid) bpm else null,
            peakFrequencyHz = refinedFreqHz,
            prominenceRatio = prominenceRatio,
            snrDb = snrDb,
            rejectionReason = if (isValid) null else "No dominant periodic pulse peak in spectrum."
        )
    }
}
