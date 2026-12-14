package com.example.dsp

import com.example.model.FormantEntry
import com.example.model.FormantFrame
import com.example.model.FormantObject
import com.example.model.SoundObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Burg Linear Predictive Coding (LPC) Formant Tracker matching Praat's `To Formant (burg)...`.
 */
object FormantAnalyzer {

    fun analyze(
        sound: SoundObject,
        timeStep: Double = 0.0, // 0.0 -> 25% of windowLength
        maxNumberOfFormants: Int = 5,
        maximumFormantHz: Double = 5500.0,
        windowLength: Double = 0.025,
        preEmphasisFromHz: Double = 50.0,
        newName: String = sound.name
    ): FormantObject {
        val targetFs = (2.0 * maximumFormantHz).toInt().coerceIn(4000, sound.sampleRate)
        val resampled = if (abs(sound.sampleRate - targetFs) > 100) {
            sound.convertToMono().resample(targetFs)
        } else {
            sound.convertToMono()
        }
        val preEmph = resampled.preEmphasis(preEmphasisFromHz)
        val samples = preEmph.channels.firstOrNull() ?: FloatArray(0)
        val fs = preEmph.sampleRate.toDouble()

        val dt = if (timeStep > 0.0) timeStep else 0.25 * windowLength
        val effectiveWindow = 2.0 * windowLength // Praat Gaussian effective half-width
        val winSamples = max(32, (effectiveWindow * fs).toInt())
        val window = FftEngine.createWindow(winSamples, FftEngine.WindowType.GAUSSIAN)
        val lpcOrder = (2 * maxNumberOfFormants).coerceIn(4, 24)

        val numFrames = max(1, ((preEmph.duration - effectiveWindow) / dt).toInt() + 1)
        val t1 = preEmph.xmin + 0.5 * (preEmph.duration - (numFrames - 1) * dt)
        val frames = ArrayList<FormantFrame>(numFrames)

        for (fIdx in 0 until numFrames) {
            val tMid = t1 + fIdx * dt
            val midSample = ((tMid - preEmph.xmin) * fs).toInt()
            val start = midSample - winSamples / 2

            val x = DoubleArray(winSamples)
            var energy = 0.0
            for (i in 0 until winSamples) {
                val sIdx = start + i
                if (sIdx in samples.indices) {
                    val v = samples[sIdx].toDouble() * window[i]
                    x[i] = v
                    energy += v * v
                }
            }
            val intensity = energy / winSamples
            val formants = if (intensity > 1e-12) {
                val coeffs = burgLpc(x, lpcOrder)
                extractFormantsFromLpc(coeffs, fs, maxNumberOfFormants, maximumFormantHz)
            } else {
                emptyList()
            }
            frames.add(FormantFrame(time = tMid, intensity = intensity, formants = formants))
        }

        return FormantObject(
            id = "formant_${System.nanoTime()}",
            name = newName,
            xmin = sound.xmin,
            xmax = sound.xmax,
            dx = dt,
            x1 = t1,
            maxFormants = maxNumberOfFormants,
            maxFreqHz = maximumFormantHz,
            frames = frames
        )
    }

    /**
     * Burg's method returning prediction coefficients a[0..order] with a[0] = 1.0,
     * for A(z) = 1 + a[1] z^-1 + ... + a[p] z^-p.
     */
    fun burgLpc(x: DoubleArray, order: Int): DoubleArray {
        val n = x.size
        val a = DoubleArray(order + 1)
        a[0] = 1.0
        if (n <= order + 1) return a

        val ef = x.copyOf()
        val eb = x.copyOf()
        val aPrev = DoubleArray(order + 1)

        for (m in 1..order) {
            var num = 0.0
            var den = 0.0
            for (j in m until n) {
                num += ef[j] * eb[j - 1]
                den += ef[j] * ef[j] + eb[j - 1] * eb[j - 1]
            }
            val k = if (den > 1e-18) (-2.0 * num) / den else 0.0
            a.copyInto(aPrev)
            a[m] = k
            for (i in 1 until m) {
                a[i] = aPrev[i] + k * aPrev[m - i]
            }
            for (j in n - 1 downTo m) {
                val oldEf = ef[j]
                val oldEb = eb[j - 1]
                ef[j] = oldEf + k * oldEb
                eb[j] = oldEb + k * oldEf
            }
        }
        return a
    }

    private fun extractFormantsFromLpc(
        a: DoubleArray,
        fs: Double,
        maxNumberOfFormants: Int,
        maxFreqHz: Double
    ): List<FormantEntry> {
        val roots = findPolynomialRootsDurandKerner(a)
        val entries = ArrayList<FormantEntry>()
        for ((re, im) in roots) {
            if (im <= 1e-7) continue // Keep upper half-plane complex conjugate poles
            val r = sqrt(re * re + im * im)
            if (r <= 1e-6 || r >= 1.05) continue
            val angle = atan2(im, re)
            val freq = angle * fs / (2.0 * PI)
            val bandwidth = -(ln(min(r, 0.99999)) * fs) / PI
            if (freq in 50.0..(maxFreqHz - 50.0) && bandwidth in 1.0..1500.0) {
                entries.add(FormantEntry(frequencyHz = freq, bandwidthHz = bandwidth))
            }
        }
        entries.sortBy { it.frequencyHz }
        return entries.take(maxNumberOfFormants)
    }

    /**
     * Aberth-Ehrlich / Durand-Kerner complex root finder for A(z) = a[0] z^p + a[1] z^(p-1) + ... + a[p].
     */
    private fun findPolynomialRootsDurandKerner(a: DoubleArray): List<Pair<Double, Double>> {
        val deg = a.size - 1
        if (deg <= 0) return emptyList()
        val rRe = DoubleArray(deg)
        val rIm = DoubleArray(deg)
        for (k in 0 until deg) {
            val angle = 2.0 * PI * k / deg + 0.137
            val radius = 0.85 + 0.1 * (k % 3) * 0.3
            rRe[k] = radius * cos(angle)
            rIm[k] = radius * sin(angle)
        }

        val invA0 = if (abs(a[0]) > 1e-18) 1.0 / a[0] else 1.0
        for (iter in 0 until 60) {
            var maxDelta = 0.0
            for (i in 0 until deg) {
                // Evaluate polynomial P(z_i) via Horner
                var pRe = a[0] * invA0
                var pIm = 0.0
                val zRe = rRe[i]
                val zIm = rIm[i]
                for (j in 1..deg) {
                    val nr = pRe * zRe - pIm * zIm + a[j] * invA0
                    val ni = pRe * zIm + pIm * zRe
                    pRe = nr
                    pIm = ni
                }
                // Denominator product (z_i - z_j)
                var dRe = 1.0
                var dIm = 0.0
                for (j in 0 until deg) {
                    if (i == j) continue
                    val diffRe = zRe - rRe[j]
                    val diffIm = zIm - rIm[j]
                    val nr = dRe * diffRe - dIm * diffIm
                    val ni = dRe * diffIm + dIm * diffRe
                    dRe = nr
                    dIm = ni
                }
                val denomMag = dRe * dRe + dIm * dIm
                if (denomMag > 1e-24) {
                    val stepRe = (pRe * dRe + pIm * dIm) / denomMag
                    val stepIm = (pIm * dRe - pRe * dIm) / denomMag
                    rRe[i] -= stepRe
                    rIm[i] -= stepIm
                    val d = abs(stepRe) + abs(stepIm)
                    if (d > maxDelta) maxDelta = d
                }
            }
            if (maxDelta < 1e-9) break
        }
        return List(deg) { i -> rRe[i] to rIm[i] }
    }
}
