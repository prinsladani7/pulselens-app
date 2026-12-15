package com.pulselens.heartratemonitor.signal

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure-Kotlin iterative Cooley-Tukey Radix-2 FFT processor.
 */
object FftProcessor {

    fun nextPowerOfTwo(n: Int): Int {
        var p = 1
        while (p < n) p = p shl 1
        return p
    }

    fun applyHannWindow(input: DoubleArray): DoubleArray {
        val n = input.size
        if (n <= 1) return input.copyOf()
        val mean = input.average()
        return DoubleArray(n) { i ->
            val w = 0.5 * (1.0 - cos(2.0 * PI * i / (n - 1)))
            (input[i] - mean) * w
        }
    }

    fun computePowerSpectrum(windowed: DoubleArray, fftSize: Int): DoubleArray {
        require(fftSize > 0 && (fftSize and (fftSize - 1)) == 0) {
            "fftSize must be a positive power of two"
        }
        val real = DoubleArray(fftSize)
        val imag = DoubleArray(fftSize)
        val copyLen = windowed.size.coerceAtMost(fftSize)
        System.arraycopy(windowed, 0, real, 0, copyLen)

        fft(real, imag)

        val half = fftSize / 2
        val power = DoubleArray(half + 1)
        for (k in 0..half) {
            power[k] = real[k] * real[k] + imag[k] * imag[k]
        }
        return power
    }

    fun fft(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        require(n == imag.size && (n and (n - 1)) == 0)

        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]
                real[i] = real[j]
                real[j] = tr
                val ti = imag[i]
                imag[i] = imag[j]
                imag[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val halfLen = len shr 1
            val angle = -2.0 * PI / len
            val wLenR = cos(angle)
            val wLenI = sin(angle)

            var i = 0
            while (i < n) {
                var wR = 1.0
                var wI = 0.0
                for (k in 0 until halfLen) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + halfLen] * wR - imag[i + k + halfLen] * wI
                    val vI = real[i + k + halfLen] * wI + imag[i + k + halfLen] * wR

                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + halfLen] = uR - vR
                    imag[i + k + halfLen] = uI - vI

                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                i += len
            }
            len = len shl 1
        }
    }
}
