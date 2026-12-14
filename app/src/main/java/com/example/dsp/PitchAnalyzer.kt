package com.example.dsp

import com.example.model.PitchCandidate
import com.example.model.PitchFrame
import com.example.model.PitchObject
import com.example.model.SoundObject
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Faithful implementation of Paul Boersma (1993) Pitch Analysis:
 * "Accurate short-term analysis of the fundamental frequency and the harmonics-to-noise ratio of a sampled sound."
 */
object PitchAnalyzer {

    enum class Method {
        AUTOCORRELATION,
        CROSS_CORRELATION
    }

    fun analyze(
        sound: SoundObject,
        timeStep: Double = 0.0, // 0.0 = auto (0.75 / pitchFloor)
        pitchFloor: Double = 75.0,
        pitchCeiling: Double = 600.0,
        silenceThreshold: Double = 0.03,
        voicingThreshold: Double = 0.45,
        octaveCost: Double = 0.01,
        octaveJumpCost: Double = 0.35,
        voicedUnvoicedCost: Double = 0.14,
        maxCandidates: Int = 15,
        method: Method = Method.AUTOCORRELATION,
        newName: String = sound.name
    ): PitchObject {
        val samples = sound.monoSamples()
        val fs = sound.sampleRate.toDouble()
        val safeFloor = pitchFloor.coerceIn(20.0, 500.0)
        val safeCeiling = pitchCeiling.coerceIn(safeFloor + 20.0, fs / 2.0)

        val dt = if (timeStep > 0.0) timeStep else {
            if (method == Method.AUTOCORRELATION) 0.75 / safeFloor else 0.25 / safeFloor
        }
        val periodsPerWindow = if (method == Method.AUTOCORRELATION) 3.0 else 1.0
        val windowDuration = periodsPerWindow / safeFloor
        val windowSamples = max(16, (windowDuration * fs).toInt())
        val fftSize = FftEngine.nextPowerOfTwo(windowSamples * 2)

        val windowType = if (method == Method.AUTOCORRELATION) {
            FftEngine.WindowType.GAUSSIAN
        } else {
            FftEngine.WindowType.RECTANGULAR
        }
        val window = FftEngine.createWindow(windowSamples, windowType)
        val minLag = max(2, (fs / safeCeiling).toInt())
        val maxLag = min(windowSamples - 2, (fs / safeFloor).toInt())
        val winAc = FftEngine.windowAutocorrelation(window, fftSize, maxLag)

        val globalPeak = sound.peakAmplitude().toDouble().coerceAtLeast(1e-9)
        val numFrames = max(1, ((sound.duration - windowDuration) / dt).toInt() + 1)
        val t1 = sound.xmin + 0.5 * (sound.duration - (numFrames - 1) * dt)

        val rawCandidatesPerFrame = ArrayList<Pair<Double, List<PitchCandidate>>>(numFrames)
        val frameIntensities = DoubleArray(numFrames)

        for (frameIdx in 0 until numFrames) {
            val tMid = t1 + frameIdx * dt
            val midSample = ((tMid - sound.xmin) * fs).toInt()
            val start = midSample - windowSamples / 2

            val frame = DoubleArray(windowSamples)
            var localPeak = 0.0
            var mean = 0.0
            var count = 0
            for (i in 0 until windowSamples) {
                val sIdx = start + i
                if (sIdx in samples.indices) {
                    val v = samples[sIdx].toDouble()
                    frame[i] = v
                    mean += v
                    count++
                    val a = abs(v)
                    if (a > localPeak) localPeak = a
                }
            }
            if (count > 0) mean /= count
            for (i in 0 until windowSamples) {
                frame[i] = (frame[i] - mean) * window[i]
            }

            val relIntensity = localPeak / globalPeak
            frameIntensities[frameIdx] = relIntensity

            // Unvoiced candidate (freq = 0.0)
            val unvoicedStrength = voicingThreshold + max(0.0, 2.0 - relIntensity / (silenceThreshold / (1.0 + voicingThreshold)))
            val cands = mutableListOf(PitchCandidate(0.0, unvoicedStrength))

            if (relIntensity > silenceThreshold * 0.25 && maxLag > minLag + 2) {
                val r = if (method == Method.AUTOCORRELATION) {
                    FftEngine.normalizedAutocorrelation(frame, winAc, fftSize, maxLag)
                } else {
                    crossCorrelation(samples, start, windowSamples, minLag, maxLag)
                }

                // Local maxima in normalized correlation
                val peaks = ArrayList<PitchCandidate>()
                for (lag in (minLag + 1) until maxLag) {
                    if (r[lag] > r[lag - 1] && r[lag] >= r[lag + 1] && r[lag] > 0.1) {
                        // Parabolic interpolation
                        val denom = r[lag - 1] - 2.0 * r[lag] + r[lag + 1]
                        val delta = if (abs(denom) > 1e-12) 0.5 * (r[lag - 1] - r[lag + 1]) / denom else 0.0
                        val interpLag = lag + delta.coerceIn(-0.5, 0.5)
                        val peakR = (r[lag] - 0.25 * (r[lag - 1] - r[lag + 1]) * delta).coerceIn(0.0, 1.0)
                        val freq = fs / interpLag
                        if (freq in safeFloor..safeCeiling) {
                            val strength = peakR - octaveCost * ln(safeCeiling / freq) / ln(2.0)
                            peaks.add(PitchCandidate(freq, strength))
                        }
                    }
                }
                peaks.sortByDescending { it.strength }
                cands.addAll(peaks.take(max(1, maxCandidates - 1)))
            }

            rawCandidatesPerFrame.add(tMid to cands)
        }

        // Viterbi dynamic programming across frames
        val frames = viterbiDecode(
            rawCandidatesPerFrame = rawCandidatesPerFrame,
            intensities = frameIntensities,
            dt = dt,
            octaveJumpCost = octaveJumpCost,
            voicedUnvoicedCost = voicedUnvoicedCost
        )

        return PitchObject(
            id = "pitch_${System.nanoTime()}",
            name = newName,
            xmin = sound.xmin,
            xmax = sound.xmax,
            dx = dt,
            x1 = t1,
            pitchFloor = safeFloor,
            pitchCeiling = safeCeiling,
            frames = frames
        )
    }

    private fun crossCorrelation(
        samples: FloatArray,
        start: Int,
        windowSamples: Int,
        minLag: Int,
        maxLag: Int
    ): DoubleArray {
        val out = DoubleArray(maxLag + 1)
        val half = windowSamples / 2
        for (lag in minLag..maxLag) {
            var num = 0.0
            var e1 = 0.0
            var e2 = 0.0
            for (i in 0 until half) {
                val i1 = start + i
                val i2 = i1 + lag
                if (i1 in samples.indices && i2 in samples.indices) {
                    val v1 = samples[i1].toDouble()
                    val v2 = samples[i2].toDouble()
                    num += v1 * v2
                    e1 += v1 * v1
                    e2 += v2 * v2
                }
            }
            val den = kotlin.math.sqrt(e1 * e2)
            out[lag] = if (den > 1e-12) num / den else 0.0
        }
        return out
    }

    private fun viterbiDecode(
        rawCandidatesPerFrame: List<Pair<Double, List<PitchCandidate>>>,
        intensities: DoubleArray,
        dt: Double,
        octaveJumpCost: Double,
        voicedUnvoicedCost: Double
    ): List<PitchFrame> {
        val n = rawCandidatesPerFrame.size
        if (n == 0) return emptyList()
        val timeCorrection = 0.01 / dt.coerceAtLeast(1e-4)
        val jumpCost = octaveJumpCost * timeCorrection
        val vuCost = voicedUnvoicedCost * timeCorrection

        val dp = Array(n) { i -> DoubleArray(rawCandidatesPerFrame[i].second.size) }
        val back = Array(n) { i -> IntArray(rawCandidatesPerFrame[i].second.size) { -1 } }

        for (c in rawCandidatesPerFrame[0].second.indices) {
            dp[0][c] = rawCandidatesPerFrame[0].second[c].strength
        }

        for (i in 1 until n) {
            val prevCands = rawCandidatesPerFrame[i - 1].second
            val currCands = rawCandidatesPerFrame[i].second
            for (c in currCands.indices) {
                val curr = currCands[c]
                var bestScore = Double.NEGATIVE_INFINITY
                var bestPrev = 0
                for (p in prevCands.indices) {
                    val prev = prevCands[p]
                    val transitionCost = when {
                        prev.frequencyHz == 0.0 && curr.frequencyHz == 0.0 -> 0.0
                        prev.frequencyHz == 0.0 || curr.frequencyHz == 0.0 -> vuCost
                        else -> jumpCost * abs(ln(curr.frequencyHz / prev.frequencyHz) / ln(2.0))
                    }
                    val score = dp[i - 1][p] + curr.strength - transitionCost
                    if (score > bestScore) {
                        bestScore = score
                        bestPrev = p
                    }
                }
                dp[i][c] = bestScore
                back[i][c] = bestPrev
            }
        }

        val chosen = IntArray(n)
        var bestLast = 0
        var bestLastVal = Double.NEGATIVE_INFINITY
        for (c in dp[n - 1].indices) {
            if (dp[n - 1][c] > bestLastVal) {
                bestLastVal = dp[n - 1][c]
                bestLast = c
            }
        }
        chosen[n - 1] = bestLast
        for (i in n - 1 downTo 1) {
            chosen[i - 1] = back[i][chosen[i]].coerceAtLeast(0)
        }

        return List(n) { i ->
            val (t, cands) = rawCandidatesPerFrame[i]
            val best = cands[chosen[i]]
            PitchFrame(
                time = t,
                frequencyHz = best.frequencyHz,
                strength = best.strength,
                intensity = intensities[i],
                candidates = cands
            )
        }
    }
}
