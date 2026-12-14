package com.example.dsp

import com.example.model.ManipulationObject
import com.example.model.SoundObject
import com.example.model.TimeValuePoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

object SynthesisAndManipulation {

    data class VowelPreset(
        val ipa: String,
        val label: String,
        val f1: Double,
        val f2: Double,
        val f3: Double
    )

    val STANDARD_VOWELS = listOf(
        VowelPreset("i", "i (heed)", 280.0, 2250.0, 2890.0),
        VowelPreset("ɪ", "ɪ (hid)", 400.0, 1920.0, 2560.0),
        VowelPreset("e", "e (hayed)", 420.0, 2100.0, 2650.0),
        VowelPreset("ɛ", "ɛ (head)", 550.0, 1770.0, 2490.0),
        VowelPreset("æ", "æ (had)", 690.0, 1660.0, 2490.0),
        VowelPreset("ɑ", "ɑ (hod)", 710.0, 1100.0, 2540.0),
        VowelPreset("ɔ", "ɔ (hawed)", 590.0, 880.0, 2540.0),
        VowelPreset("o", "o (hoed)", 450.0, 800.0, 2450.0),
        VowelPreset("ʊ", "ʊ (hood)", 450.0, 1030.0, 2380.0),
        VowelPreset("u", "u (who'd)", 310.0, 870.0, 2250.0),
        VowelPreset("ə", "ə (schwa)", 500.0, 1500.0, 2500.0)
    )

    fun createFromFormula(
        name: String,
        numChannels: Int = 1,
        startTime: Double = 0.0,
        endTime: Double = 1.0,
        sampleRate: Int = 44100,
        formula: String = "0.5 * sin(2 * pi * 440 * x)"
    ): SoundObject {
        val dur = (endTime - startTime).coerceIn(0.01, 60.0)
        val n = max(1, (dur * sampleRate).toInt())
        val dt = 1.0 / sampleRate
        val rng = Random(System.currentTimeMillis())
        val channels = List(numChannels.coerceIn(1, 2)) { chIdx ->
            FloatArray(n) { i ->
                val x = startTime + (i + 0.5) * dt
                val vars = mapOf(
                    "x" to x,
                    "t" to x,
                    "col" to (i + 1).toDouble(),
                    "row" to (chIdx + 1).toDouble(),
                    "xmin" to startTime,
                    "xmax" to endTime,
                    "dx" to dt,
                    "nx" to n.toDouble(),
                    "self" to 0.0
                )
                FormulaEvaluator.evaluate(formula, vars, rng).toFloat().coerceIn(-1f, 1f)
            }
        }
        return SoundObject(
            id = "snd_${System.nanoTime()}",
            name = name.ifBlank { "formula" },
            sampleRate = sampleRate,
            channels = channels,
            xmin = startTime,
            xmax = startTime + n * dt
        )
    }

    fun applyFormula(sound: SoundObject, formula: String): SoundObject {
        val rng = Random(System.currentTimeMillis())
        val updated = sound.channels.mapIndexed { chIdx, ch ->
            FloatArray(ch.size) { i ->
                val x = sound.sampleIndexToTime(i)
                val vars = mapOf(
                    "x" to x,
                    "t" to x,
                    "col" to (i + 1).toDouble(),
                    "row" to (chIdx + 1).toDouble(),
                    "xmin" to sound.xmin,
                    "xmax" to sound.xmax,
                    "dx" to sound.dt,
                    "nx" to sound.numSamples.toDouble(),
                    "self" to ch[i].toDouble()
                )
                FormulaEvaluator.evaluate(formula, vars, rng).toFloat().coerceIn(-1f, 1f)
            }
        }
        return sound.copy(channels = updated)
    }

    fun createToneComplex(
        name: String = "toneComplex",
        startTime: Double = 0.0,
        endTime: Double = 1.0,
        sampleRate: Int = 44100,
        firstFrequencyHz: Double = 100.0,
        frequencyStepHz: Double = 100.0,
        maximumFrequencyHz: Double = 4000.0,
        amplitude: Double = 0.7
    ): SoundObject {
        val dur = (endTime - startTime).coerceIn(0.01, 30.0)
        val n = max(1, (dur * sampleRate).toInt())
        val dt = 1.0 / sampleRate
        val freqs = mutableListOf<Double>()
        var f = firstFrequencyHz.coerceAtLeast(20.0)
        val step = frequencyStepHz.coerceAtLeast(10.0)
        val maxF = min(maximumFrequencyHz, sampleRate / 2.0 - 50.0)
        while (f <= maxF && freqs.size < 100) {
            freqs.add(f)
            f += step
        }
        val samples = FloatArray(n)
        val norm = if (freqs.isNotEmpty()) amplitude / sqrt(freqs.size.toDouble()) else 0.0
        for (i in 0 until n) {
            val t = startTime + i * dt
            var sum = 0.0
            for (freq in freqs) sum += sin(2.0 * PI * freq * t)
            samples[i] = (sum * norm).toFloat().coerceIn(-1f, 1f)
        }
        return SoundObject(
            id = "snd_${System.nanoTime()}",
            name = name,
            sampleRate = sampleRate,
            channels = listOf(samples),
            xmin = startTime,
            xmax = startTime + n * dt
        )
    }

    /**
     * Synthesizes a realistic vowel using a Rosenberg-style glottal pulse train cascaded through
     * 4 second-order formant resonators (F1..F4).
     */
    fun createVowel(
        name: String,
        f0StartHz: Double = 130.0,
        f0EndHz: Double = 110.0,
        f1Hz: Double = 500.0,
        f2Hz: Double = 1500.0,
        f3Hz: Double = 2500.0,
        f4Hz: Double = 3500.0,
        durationSec: Double = 0.6,
        sampleRate: Int = 16000
    ): SoundObject {
        val n = max(1, (durationSec.coerceIn(0.05, 10.0) * sampleRate).toInt())
        val dt = 1.0 / sampleRate
        val source = DoubleArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val frac = i.toDouble() / n
            val f0 = f0StartHz + (f0EndHz - f0StartHz) * frac
            phase += f0 * dt
            if (phase >= 1.0) phase -= 1.0
            // Soft Rosenberg glottal pulse + slight breathiness
            val glottal = when {
                phase < 0.40 -> 0.5 * (1.0 - cos(PI * phase / 0.40))
                phase < 0.56 -> cos(PI * (phase - 0.40) / (2.0 * 0.16))
                else -> 0.0
            }
            val env = when {
                i < (0.02 * sampleRate) -> i / (0.02 * sampleRate)
                i > n - (0.03 * sampleRate) -> (n - i) / (0.03 * sampleRate)
                else -> 1.0
            }
            source[i] = glottal * env.coerceIn(0.0, 1.0)
        }

        // First difference for radiation characteristic (+6 dB/oct)
        val radiated = DoubleArray(n) { i -> if (i == 0) source[0] else source[i] - 0.96 * source[i - 1] }

        // Cascade through 4 all-pole formant resonators
        var signal = applyFormantResonator(radiated, sampleRate, f1Hz, 60.0)
        signal = applyFormantResonator(signal, sampleRate, f2Hz, 90.0)
        signal = applyFormantResonator(signal, sampleRate, f3Hz, 130.0)
        signal = applyFormantResonator(signal, sampleRate, f4Hz, 200.0)

        var maxAbs = 1e-9
        for (v in signal) if (abs(v) > maxAbs) maxAbs = abs(v)
        val out = FloatArray(n) { i -> (signal[i] / maxAbs * 0.85).toFloat() }
        return SoundObject(
            id = "snd_${System.nanoTime()}",
            name = name,
            sampleRate = sampleRate,
            channels = listOf(out),
            xmin = 0.0,
            xmax = n * dt
        )
    }

    private fun applyFormantResonator(
        input: DoubleArray,
        sampleRate: Int,
        freqHz: Double,
        bandwidthHz: Double
    ): DoubleArray {
        val dt = 1.0 / sampleRate
        val r = exp(-PI * bandwidthHz * dt)
        val c1 = -2.0 * r * cos(2.0 * PI * freqHz * dt)
        val c2 = r * r
        val gain = 1.0 + c1 + c2
        val out = DoubleArray(input.size)
        for (i in input.indices) {
            val y1 = if (i >= 1) out[i - 1] else 0.0
            val y2 = if (i >= 2) out[i - 2] else 0.0
            out[i] = gain * input[i] - c1 * y1 - c2 * y2
        }
        return out
    }

    /**
     * TD-PSOLA Overlap-Add resynthesis from a ManipulationObject with modified PitchTier and DurationTier.
     */
    fun resynthesizeOverlapAdd(
        manipulation: ManipulationObject,
        newName: String = "${manipulation.name}_resynth"
    ): SoundObject {
        val src = manipulation.sound.convertToMono()
        val samples = src.channels.firstOrNull() ?: FloatArray(0)
        val fs = src.sampleRate.toDouble()
        val pulses = manipulation.pulses.points

        if (pulses.size < 3) {
            return src.copy(id = "snd_${System.nanoTime()}", name = newName)
        }

        // Compute output duration from piecewise linear DurationTier
        fun durationFactorAt(t: Double): Double {
            val pts = manipulation.durationPoints.sortedBy { it.time }
            if (pts.isEmpty()) return 1.0
            if (t <= pts.first().time) return pts.first().value.coerceIn(0.2, 5.0)
            if (t >= pts.last().time) return pts.last().value.coerceIn(0.2, 5.0)
            for (i in 0 until pts.lastIndex) {
                if (t in pts[i].time..pts[i + 1].time) {
                    val span = (pts[i + 1].time - pts[i].time).coerceAtLeast(1e-6)
                    val frac = (t - pts[i].time) / span
                    return (pts[i].value + frac * (pts[i + 1].value - pts[i].value)).coerceIn(0.2, 5.0)
                }
            }
            return 1.0
        }

        fun targetPitchAt(t: Double): Double? {
            val pts = manipulation.pitchPoints.sortedBy { it.time }
            if (pts.isEmpty()) return null
            if (t < pts.first().time - 0.05 || t > pts.last().time + 0.05) return null
            if (t <= pts.first().time) return pts.first().value
            if (t >= pts.last().time) return pts.last().value
            for (i in 0 until pts.lastIndex) {
                if (t in pts[i].time..pts[i + 1].time) {
                    if (pts[i + 1].time - pts[i].time > 0.08) return null // unvoiced gap
                    val frac = (t - pts[i].time) / (pts[i + 1].time - pts[i].time)
                    return pts[i].value + frac * (pts[i + 1].value - pts[i].value)
                }
            }
            return null
        }

        // Build target output timeline
        val avgDurFactor = if (manipulation.durationPoints.isNotEmpty()) {
            manipulation.durationPoints.map { it.value.coerceIn(0.25, 4.0) }.average()
        } else 1.0
        val outDuration = (src.duration * avgDurFactor).coerceIn(0.05, 120.0)
        val outSamplesCount = max(1, (outDuration * fs).toInt())
        val out = FloatArray(outSamplesCount)
        val weightSum = FloatArray(outSamplesCount)

        var tOut = 0.0
        while (tOut < outDuration) {
            val tSrc = (tOut / avgDurFactor).coerceIn(src.xmin, src.xmax)
            // Find nearest analysis pulse
            val nearestIdx = findNearestPulseIndex(pulses, tSrc)
            val pulseT = pulses[nearestIdx]
            val leftPeriod = if (nearestIdx > 0) (pulseT - pulses[nearestIdx - 1]).coerceIn(0.002, 0.025) else 0.01
            val rightPeriod = if (nearestIdx < pulses.lastIndex) (pulses[nearestIdx + 1] - pulseT).coerceIn(0.002, 0.025) else leftPeriod
            val localSrcPeriod = 0.5 * (leftPeriod + rightPeriod)

            val targetF0 = targetPitchAt(tSrc)
            val targetPeriod = if (targetF0 != null && targetF0 > 20.0) {
                (1.0 / targetF0).coerceIn(0.0015, 0.03)
            } else {
                localSrcPeriod
            }

            // Extract Hanning grain centered on pulseT of radius max(leftPeriod, rightPeriod)
            val halfWin = max(16, (max(leftPeriod, rightPeriod) * fs).toInt())
            val srcCenter = ((pulseT - src.xmin) * fs).toInt()
            val outCenter = (tOut * fs).toInt()

            for (offset in -halfWin..halfWin) {
                val sIdx = srcCenter + offset
                val oIdx = outCenter + offset
                if (sIdx in samples.indices && oIdx in out.indices) {
                    val w = (0.5 * (1.0 + cos(PI * offset / halfWin))).toFloat()
                    out[oIdx] += samples[sIdx] * w
                    weightSum[oIdx] += w
                }
            }

            val durScale = durationFactorAt(tSrc)
            tOut += targetPeriod * durScale
        }

        for (i in out.indices) {
            if (weightSum[i] > 1e-4f) {
                out[i] = (out[i] / weightSum[i]).coerceIn(-1f, 1f)
            }
        }

        return SoundObject(
            id = "snd_${System.nanoTime()}",
            name = newName,
            sampleRate = src.sampleRate,
            channels = listOf(out),
            xmin = 0.0,
            xmax = out.size.toDouble() / src.sampleRate
        )
    }

    private fun findNearestPulseIndex(pulses: DoubleArray, target: Double): Int {
        var lo = 0
        var hi = pulses.lastIndex
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (pulses[mid] < target) lo = mid + 1 else hi = mid
        }
        if (lo > 0 && abs(pulses[lo - 1] - target) < abs(pulses[lo] - target)) return lo - 1
        return lo
    }

    fun lengthenOverlapAdd(sound: SoundObject, factor: Double): SoundObject {
        val manip = SpectralAnalyzer.toManipulation(sound)
        val scaledDur = listOf(
            TimeValuePoint(sound.xmin, factor.coerceIn(0.25, 4.0)),
            TimeValuePoint(sound.xmax, factor.coerceIn(0.25, 4.0))
        )
        return resynthesizeOverlapAdd(
            manip.copy(durationPoints = scaledDur),
            "${sound.name}_lengthened"
        )
    }

    fun shiftPitch(sound: SoundObject, pitchRatio: Double): SoundObject {
        val manip = SpectralAnalyzer.toManipulation(sound)
        val shiftedPitch = manip.pitchPoints.map {
            TimeValuePoint(it.time, (it.value * pitchRatio).coerceIn(40.0, 1000.0))
        }
        return resynthesizeOverlapAdd(
            manip.copy(pitchPoints = shiftedPitch),
            "${sound.name}_shifted"
        )
    }
}
