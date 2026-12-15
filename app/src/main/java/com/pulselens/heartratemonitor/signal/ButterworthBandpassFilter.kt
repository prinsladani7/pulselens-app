package com.pulselens.heartratemonitor.signal

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Second-order Butterworth IIR biquad section using the bilinear transform.
 * Cascading a 2nd-order high-pass (0.65 Hz) and 2nd-order low-pass (3.20 Hz)
 * yields a 4th-order bandpass filter for 40–180 BPM PPG analysis.
 */
data class BiquadCoefficients(
    val b0: Double,
    val b1: Double,
    val b2: Double,
    val a1: Double,
    val a2: Double
)

class BiquadFilter(private val coeffs: BiquadCoefficients) {
    private var z1 = 0.0
    private var z2 = 0.0

    fun reset(initialValue: Double = 0.0) {
        // Initialize state for steady-state DC offset to reduce startup transient.
        val steadyOut = initialValue * (coeffs.b0 + coeffs.b1 + coeffs.b2) / (1.0 + coeffs.a1 + coeffs.a2)
        z1 = initialValue * coeffs.b1 + initialValue * coeffs.b2 - steadyOut * coeffs.a1 - steadyOut * coeffs.a2
        z2 = initialValue * coeffs.b2 - steadyOut * coeffs.a2
    }

    fun step(x: Double): Double {
        val y = coeffs.b0 * x + z1
        z1 = coeffs.b1 * x - coeffs.a1 * y + z2
        z2 = coeffs.b2 * x - coeffs.a2 * y
        return y
    }

    fun processArray(input: DoubleArray): DoubleArray {
        val out = DoubleArray(input.size)
        for (i in input.indices) {
            out[i] = step(input[i])
        }
        return out
    }
}

class ButterworthBandpassFilter(
    private val sampleRateHz: Double,
    private val highPassHz: Double = 0.65,
    private val lowPassHz: Double = 3.20
) {
    init {
        require(sampleRateHz > lowPassHz * 2.1) {
            "Sampling rate ($sampleRateHz Hz) must exceed Nyquist margin for low-pass ($lowPassHz Hz)."
        }
        require(highPassHz >= 0.1 && highPassHz < lowPassHz) {
            "Invalid bandpass bounds: [$highPassHz, $lowPassHz]"
        }
    }

    private val hpCoeffs = designHighPass(sampleRateHz, highPassHz)
    private val lpCoeffs = designLowPass(sampleRateHz, lowPassHz)

    /**
     * Approximate group delay of the causal cascade at 1.2 Hz (~72 BPM), in seconds.
     */
    val nominalCausalLatencySeconds: Double = 0.22

    /**
     * Causal forward filter for real-time live waveform display.
     */
    fun filterCausal(input: DoubleArray): DoubleArray {
        if (input.isEmpty()) return DoubleArray(0)
        val hp = BiquadFilter(hpCoeffs).apply { reset(input[0]) }
        val lp = BiquadFilter(lpCoeffs).apply { reset(0.0) }
        val stage1 = hp.processArray(input)
        return lp.processArray(stage1)
    }

    /**
     * Zero-phase forward-backward filter (filtfilt) with odd-symmetric reflection padding
     * for offline measurement-window estimation without phase distortion.
     */
    fun filterZeroPhase(input: DoubleArray): DoubleArray {
        if (input.size < 12) return filterCausal(input)

        val padLen = (sampleRateHz * 1.5).toInt().coerceIn(8, input.size - 1)
        val padded = DoubleArray(input.size + 2 * padLen)

        val first = input[0]
        val last = input[input.lastIndex]
        for (i in 0 until padLen) {
            padded[padLen - 1 - i] = 2.0 * first - input[i + 1]
        }
        System.arraycopy(input, 0, padded, padLen, input.size)
        for (i in 0 until padLen) {
            padded[padLen + input.size + i] = 2.0 * last - input[input.lastIndex - 1 - i]
        }

        val forward = filterCausal(padded)
        val reversed = DoubleArray(forward.size) { idx -> forward[forward.lastIndex - idx] }
        val backward = filterCausal(reversed)

        return DoubleArray(input.size) { i ->
            backward[backward.lastIndex - (padLen + i)]
        }
    }

    companion object {
        fun designLowPass(fs: Double, fc: Double): BiquadCoefficients {
            val k = tan(PI * fc / fs)
            val k2 = k * k
            val root2 = sqrt(2.0)
            val norm = 1.0 / (1.0 + root2 * k + k2)
            return BiquadCoefficients(
                b0 = k2 * norm,
                b1 = 2.0 * k2 * norm,
                b2 = k2 * norm,
                a1 = 2.0 * (k2 - 1.0) * norm,
                a2 = (1.0 - root2 * k + k2) * norm
            )
        }

        fun designHighPass(fs: Double, fc: Double): BiquadCoefficients {
            val k = tan(PI * fc / fs)
            val k2 = k * k
            val root2 = sqrt(2.0)
            val norm = 1.0 / (1.0 + root2 * k + k2)
            return BiquadCoefficients(
                b0 = norm,
                b1 = -2.0 * norm,
                b2 = norm,
                a1 = 2.0 * (k2 - 1.0) * norm,
                a2 = (1.0 - root2 * k + k2) * norm
            )
        }
    }
}
