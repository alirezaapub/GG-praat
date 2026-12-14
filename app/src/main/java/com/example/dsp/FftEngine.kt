package com.example.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

object FftEngine {

    enum class WindowType {
        RECTANGULAR,
        HANNING,
        HAMMING,
        GAUSSIAN
    }

    fun nextPowerOfTwo(n: Int): Int {
        var p = 1
        while (p < n) p = p shl 1
        return p
    }

    fun createWindow(length: Int, type: WindowType): DoubleArray {
        if (length <= 1) return DoubleArray(length) { 1.0 }
        val w = DoubleArray(length)
        val nMinus1 = (length - 1).toDouble()
        when (type) {
            WindowType.RECTANGULAR -> {
                w.fill(1.0)
            }
            WindowType.HANNING -> {
                for (i in 0 until length) {
                    w[i] = 0.5 - 0.5 * cos(2.0 * PI * i / nMinus1)
                }
            }
            WindowType.HAMMING -> {
                for (i in 0 until length) {
                    w[i] = 0.54 - 0.46 * cos(2.0 * PI * i / nMinus1)
                }
            }
            WindowType.GAUSSIAN -> {
                // Praat Gaussian window: (exp(-48.0 * ((i - mid)/N)^2) - exp(-12.0)) / (1 - exp(-12.0))
                val edge = exp(-12.0)
                val denom = 1.0 - edge
                val mid = nMinus1 / 2.0
                for (i in 0 until length) {
                    val x = (i - mid) / length
                    w[i] = (exp(-48.0 * x * x) - edge) / denom
                }
            }
        }
        return w
    }

    /**
     * In-place radix-2 Cooley-Tukey FFT.
     * [real] and [imag] must have power-of-two length.
     */
    fun fft(real: DoubleArray, imag: DoubleArray, inverse: Boolean = false) {
        val n = real.size
        require(n == imag.size && (n and (n - 1)) == 0) { "FFT size must be a power of 2" }
        if (n <= 1) return

        // Bit-reversal permutation
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        val dir = if (inverse) 1.0 else -1.0
        var len = 2
        while (len <= n) {
            val half = len shr 1
            val angleStep = dir * 2.0 * PI / len
            val wStepR = cos(angleStep)
            val wStepI = sin(angleStep)
            var start = 0
            while (start < n) {
                var wR = 1.0
                var wI = 0.0
                for (k in 0 until half) {
                    val i1 = start + k
                    val i2 = i1 + half
                    val tR = wR * real[i2] - wI * imag[i2]
                    val tI = wR * imag[i2] + wI * real[i2]
                    real[i2] = real[i1] - tR
                    imag[i2] = imag[i1] - tI
                    real[i1] += tR
                    imag[i1] += tI
                    val nextWR = wR * wStepR - wI * wStepI
                    wI = wR * wStepI + wI * wStepR
                    wR = nextWR
                }
                start += len
            }
            len = len shl 1
        }

        if (inverse) {
            val invN = 1.0 / n
            for (i in 0 until n) {
                real[i] *= invN
                imag[i] *= invN
            }
        }
    }

    /**
     * Normalized autocorrelation of [windowedFrame] divided by [windowAutoCorr] (Boersma 1993).
     */
    fun normalizedAutocorrelation(
        windowedFrame: DoubleArray,
        windowAutoCorr: DoubleArray,
        fftSize: Int,
        maxLag: Int
    ): DoubleArray {
        val real = DoubleArray(fftSize)
        val imag = DoubleArray(fftSize)
        windowedFrame.copyInto(real, 0)
        fft(real, imag, inverse = false)
        for (i in 0 until fftSize) {
            val p = real[i] * real[i] + imag[i] * imag[i]
            real[i] = p
            imag[i] = 0.0
        }
        fft(real, imag, inverse = true)
        val r0 = real[0]
        val out = DoubleArray(maxLag + 1)
        if (r0 <= 1e-18) return out
        out[0] = 1.0
        for (lag in 1..maxLag) {
            val wAc = windowAutoCorr[lag]
            out[lag] = if (wAc > 1e-6) (real[lag] / r0) / wAc else 0.0
        }
        return out
    }

    fun windowAutocorrelation(window: DoubleArray, fftSize: Int, maxLag: Int): DoubleArray {
        val real = DoubleArray(fftSize)
        val imag = DoubleArray(fftSize)
        window.copyInto(real, 0)
        fft(real, imag, inverse = false)
        for (i in 0 until fftSize) {
            real[i] = real[i] * real[i] + imag[i] * imag[i]
            imag[i] = 0.0
        }
        fft(real, imag, inverse = true)
        val r0 = real[0]
        val out = DoubleArray(maxLag + 1)
        if (r0 <= 1e-18) return out
        for (lag in 0..maxLag) out[lag] = real[lag] / r0
        return out
    }
}
