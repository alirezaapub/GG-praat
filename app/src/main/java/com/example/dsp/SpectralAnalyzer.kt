package com.example.dsp

import com.example.model.HarmonicityObject
import com.example.model.IntensityObject
import com.example.model.LtasObject
import com.example.model.ManipulationObject
import com.example.model.PitchObject
import com.example.model.PointProcessObject
import com.example.model.SoundObject
import com.example.model.SpectrogramObject
import com.example.model.SpectrumObject
import com.example.model.TableObject
import com.example.model.TimeValuePoint
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object SpectralAnalyzer {

    fun toSpectrogram(
        sound: SoundObject,
        windowLength: Double = 0.005,
        maximumFrequencyHz: Double = 5000.0,
        timeStep: Double = 0.002,
        frequencyStep: Double = 20.0,
        preEmphasisFromHz: Double = 50.0,
        dynamicRangeDb: Double = 70.0,
        newName: String = sound.name
    ): SpectrogramObject {
        val pre = sound.convertToMono().preEmphasis(preEmphasisFromHz)
        val samples = pre.channels.firstOrNull() ?: FloatArray(0)
        val fs = pre.sampleRate.toDouble()
        val maxF = maximumFrequencyHz.coerceIn(200.0, fs / 2.0)

        // Praat Gaussian effective window is ~2 * windowLength
        val winDuration = (2.0 * windowLength).coerceAtLeast(0.002)
        val winSamples = max(16, (winDuration * fs).toInt())
        val minFftByDf = (fs / frequencyStep.coerceAtLeast(1.0)).toInt()
        val fftSize = FftEngine.nextPowerOfTwo(max(winSamples * 2, minFftByDf)).coerceIn(256, 8192)
        val window = FftEngine.createWindow(winSamples, FftEngine.WindowType.GAUSSIAN)

        val dt = timeStep.coerceAtLeast(0.0005)
        val numFrames = max(1, ((pre.duration - winDuration * 0.25) / dt).toInt() + 1).coerceAtMost(2400)
        val actualDt = if (numFrames > 1) pre.duration / numFrames else dt
        val t1 = pre.xmin + 0.5 * actualDt

        val df = fs / fftSize
        val numBins = max(8, (maxF / df).toInt() + 1).coerceAtMost(fftSize / 2)
        val powerDb = Array(numFrames) { FloatArray(numBins) }
        var maxDb = -200f

        val real = DoubleArray(fftSize)
        val imag = DoubleArray(fftSize)

        for (frameIdx in 0 until numFrames) {
            val tMid = t1 + frameIdx * actualDt
            val midSample = ((tMid - pre.xmin) * fs).toInt()
            val start = midSample - winSamples / 2

            real.fill(0.0)
            imag.fill(0.0)
            for (i in 0 until winSamples) {
                val sIdx = start + i
                if (sIdx in samples.indices) {
                    real[i] = samples[sIdx].toDouble() * window[i]
                }
            }
            FftEngine.fft(real, imag, inverse = false)
            val row = powerDb[frameIdx]
            for (b in 0 until numBins) {
                val p = real[b] * real[b] + imag[b] * imag[b]
                val db = if (p <= 1e-24) -240f else (10.0 * log10(p)).toFloat()
                row[b] = db
                if (db > maxDb) maxDb = db
            }
        }

        return SpectrogramObject(
            id = "spec_${System.nanoTime()}",
            name = newName,
            xmin = sound.xmin,
            xmax = sound.xmax,
            dt = actualDt,
            t1 = t1,
            df = df,
            f1 = 0.0,
            maxFreqHz = maxF,
            windowLength = windowLength,
            dynamicRangeDb = dynamicRangeDb,
            powerDb = powerDb,
            maxPowerDb = maxDb
        )
    }

    fun toSpectrum(
        sound: SoundObject,
        fast: Boolean = true,
        newName: String = sound.name
    ): SpectrumObject {
        val samples = sound.monoSamples()
        val n = samples.size
        val fftSize = if (fast) {
            FftEngine.nextPowerOfTwo(n).coerceIn(256, 65536)
        } else {
            FftEngine.nextPowerOfTwo(max(n, 4096)).coerceIn(256, 65536)
        }
        val real = DoubleArray(fftSize)
        val imag = DoubleArray(fftSize)
        val copyLen = min(n, fftSize)
        for (i in 0 until copyLen) real[i] = samples[i].toDouble()
        FftEngine.fft(real, imag, inverse = false)

        val half = fftSize / 2 + 1
        val df = sound.sampleRate.toDouble() / fftSize
        val scale = 1.0 / sound.sampleRate.toDouble()
        val outReal = DoubleArray(half) { real[it] * scale }
        val outImag = DoubleArray(half) { imag[it] * scale }
        return SpectrumObject(
            id = "spectrum_${System.nanoTime()}",
            name = newName,
            xmin = 0.0,
            xmax = sound.sampleRate / 2.0,
            df = df,
            real = outReal,
            imag = outImag
        )
    }

    fun toLtas(
        sound: SoundObject,
        bandwidthHz: Double = 100.0,
        newName: String = sound.name
    ): LtasObject {
        val spec = toSpectrum(sound, fast = true)
        val nyquist = sound.sampleRate / 2.0
        val bw = bandwidthHz.coerceIn(10.0, nyquist / 2.0)
        val numBands = max(4, (nyquist / bw).toInt())
        val energiesDb = DoubleArray(numBands)
        val p0Sq = 4.0e-10 // (2e-5)^2

        for (band in 0 until numBands) {
            val fLo = band * bw
            val fHi = (band + 1) * bw
            var sumE = 0.0
            var count = 0
            for (i in 0 until spec.numBins) {
                val f = i * spec.df
                if (f >= fLo && f < fHi) {
                    sumE += spec.binEnergy(i)
                    count++
                }
            }
            val meanE = if (count > 0) sumE / count else 1e-24
            energiesDb[band] = 10.0 * log10(max(meanE / p0Sq, 1e-24))
        }
        return LtasObject(
            id = "ltas_${System.nanoTime()}",
            name = newName,
            xmin = 0.0,
            xmax = numBands * bw,
            df = bw,
            energiesDb = energiesDb
        )
    }

    fun toIntensity(
        sound: SoundObject,
        minimumPitchHz: Double = 100.0,
        timeStep: Double = 0.0,
        subtractMean: Boolean = true,
        newName: String = sound.name
    ): IntensityObject {
        val samples = sound.monoSamples()
        val fs = sound.sampleRate.toDouble()
        val minP = minimumPitchHz.coerceIn(20.0, 500.0)
        val winDuration = 3.2 / minP
        val dt = if (timeStep > 0.0) timeStep else 0.8 / minP
        val winSamples = max(16, (winDuration * fs).toInt())
        val window = FftEngine.createWindow(winSamples, FftEngine.WindowType.GAUSSIAN)
        val winSqSum = window.sumOf { it * it }.coerceAtLeast(1e-9)

        val numFrames = max(1, ((sound.duration - winDuration * 0.5) / dt).toInt() + 1)
        val t1 = sound.xmin + 0.5 * (sound.duration - (numFrames - 1) * dt)
        val valuesDb = DoubleArray(numFrames)
        val p0Sq = 4.0e-10 // (2e-5 Pa)^2

        for (fIdx in 0 until numFrames) {
            val tMid = t1 + fIdx * dt
            val midSample = ((tMid - sound.xmin) * fs).toInt()
            val start = midSample - winSamples / 2

            var mean = 0.0
            if (subtractMean) {
                var c = 0
                for (i in 0 until winSamples) {
                    val sIdx = start + i
                    if (sIdx in samples.indices) {
                        mean += samples[sIdx]
                        c++
                    }
                }
                if (c > 0) mean /= c
            }

            var weightedEnergy = 0.0
            for (i in 0 until winSamples) {
                val sIdx = start + i
                if (sIdx in samples.indices) {
                    val v = samples[sIdx].toDouble() - mean
                    val w = window[i]
                    weightedEnergy += v * v * w * w
                }
            }
            val meanSq = weightedEnergy / winSqSum
            valuesDb[fIdx] = if (meanSq <= 1e-24) -200.0 else 10.0 * log10(meanSq / p0Sq)
        }

        return IntensityObject(
            id = "intensity_${System.nanoTime()}",
            name = newName,
            xmin = sound.xmin,
            xmax = sound.xmax,
            dx = dt,
            x1 = t1,
            minPitch = minP,
            valuesDb = valuesDb
        )
    }

    fun toHarmonicity(
        sound: SoundObject,
        timeStep: Double = 0.01,
        minimumPitchHz: Double = 75.0,
        silenceThreshold: Double = 0.1,
        periodsPerWindow: Double = 4.5,
        newName: String = sound.name
    ): HarmonicityObject {
        val pitch = PitchAnalyzer.analyze(
            sound = sound,
            timeStep = timeStep,
            pitchFloor = minimumPitchHz,
            pitchCeiling = 600.0,
            silenceThreshold = silenceThreshold,
            voicingThreshold = 0.45
        )
        val hnrDb = DoubleArray(pitch.frames.size) { i ->
            val f = pitch.frames[i]
            if (!f.isVoiced) {
                -200.0
            } else {
                val r = f.strength.coerceIn(0.01, 0.9999)
                10.0 * log10(r / (1.0 - r))
            }
        }
        return HarmonicityObject(
            id = "hnr_${System.nanoTime()}",
            name = newName,
            xmin = pitch.xmin,
            xmax = pitch.xmax,
            dx = pitch.dx,
            x1 = pitch.x1,
            hnrDb = hnrDb
        )
    }

    fun toPointProcess(
        sound: SoundObject,
        pitch: PitchObject,
        newName: String = "${sound.name}_pulses"
    ): PointProcessObject {
        val samples = sound.monoSamples()
        val fs = sound.sampleRate.toDouble()
        val points = ArrayList<Double>()

        var t = sound.xmin
        while (t < sound.xmax) {
            val f0 = pitch.valueAtTime(t)
            if (f0 != null && f0 > 0.0) {
                val period = 1.0 / f0
                val halfSearch = 0.45 * period
                val i0 = sound.timeToSampleIndex(t - halfSearch)
                val i1 = sound.timeToSampleIndex(t + halfSearch)
                var bestIdx = i0
                var bestVal = Float.NEGATIVE_INFINITY
                for (i in i0..i1) {
                    if (samples[i] > bestVal) {
                        bestVal = samples[i]
                        bestIdx = i
                    }
                }
                val pulseT = sound.sampleIndexToTime(bestIdx)
                if (points.isEmpty() || (pulseT - points.last()) >= 0.5 * period) {
                    points.add(pulseT)
                    t = pulseT + period
                    continue
                }
            }
            t += pitch.dx.coerceAtLeast(0.005)
        }

        return PointProcessObject(
            id = "pp_${System.nanoTime()}",
            name = newName,
            xmin = sound.xmin,
            xmax = sound.xmax,
            points = points.toDoubleArray()
        )
    }

    fun toManipulation(
        sound: SoundObject,
        timeStep: Double = 0.01,
        pitchFloor: Double = 75.0,
        pitchCeiling: Double = 600.0,
        newName: String = sound.name
    ): ManipulationObject {
        val pitch = PitchAnalyzer.analyze(
            sound = sound,
            timeStep = timeStep,
            pitchFloor = pitchFloor,
            pitchCeiling = pitchCeiling
        )
        val pulses = toPointProcess(sound, pitch, "${newName}_pulses")
        val pitchPoints = pitch.frames.filter { it.isVoiced }.map {
            TimeValuePoint(it.time, it.frequencyHz)
        }
        val durationPoints = listOf(
            TimeValuePoint(sound.xmin, 1.0),
            TimeValuePoint(sound.xmax, 1.0)
        )
        return ManipulationObject(
            id = "manip_${System.nanoTime()}",
            name = newName,
            sound = sound,
            pulses = pulses,
            pitchPoints = pitchPoints,
            durationPoints = durationPoints,
            pitchFloor = pitchFloor,
            pitchCeiling = pitchCeiling
        )
    }

    fun computeVoiceReport(
        sound: SoundObject,
        pitch: PitchObject,
        tStart: Double = sound.xmin,
        tEnd: Double = sound.xmax
    ): String {
        val pulses = toPointProcess(sound, pitch)
        val hnr = toHarmonicity(sound, minimumPitchHz = pitch.pitchFloor)
        val framesInRange = pitch.frames.filter { it.time in tStart..tEnd }
        val voiced = framesInRange.filter { it.isVoiced }
        val unvoicedFrac = if (framesInRange.isNotEmpty()) {
            1.0 - voiced.size.toDouble() / framesInRange.size
        } else 1.0

        val periods = pulses.periods(tStart, tEnd)
        val meanPeriod = if (periods.isNotEmpty()) periods.average() else Double.NaN
        val sdPeriod = if (periods.size >= 2) {
            sqrt(periods.sumOf { (it - meanPeriod) * (it - meanPeriod) } / (periods.size - 1))
        } else Double.NaN

        // Count voice breaks (unvoiced gaps > 1.25 / pitchFloor between voiced frames)
        var breaks = 0
        var breakDuration = 0.0
        var lastVoicedTime: Double? = null
        for (fr in framesInRange) {
            if (fr.isVoiced) {
                val prev = lastVoicedTime
                if (prev != null && (fr.time - prev) > (1.5 * pitch.dx)) {
                    breaks++
                    breakDuration += (fr.time - prev)
                }
                lastVoicedTime = fr.time
            }
        }
        val selDur = (tEnd - tStart).coerceAtLeast(1e-6)
        val meanAutocorr = if (voiced.isNotEmpty()) voiced.map { it.strength }.average() else Double.NaN
        val meanHnr = hnr.mean(tStart, tEnd)
        val meanNhr = if (meanHnr.isFinite()) Math.pow(10.0, -meanHnr / 10.0) else Double.NaN

        fun fmt(v: Double, dec: Int = 3, unit: String = ""): String =
            if (!v.isFinite()) "--undefined--" else String.format(Locale.US, "%.${dec}f%s", v, unit)

        val jitterLocal = pulses.jitterLocal(tStart, tEnd)
        val jitterAbs = pulses.jitterLocalAbsolute(tStart, tEnd)
        val jitterRap = pulses.jitterRap(tStart, tEnd)
        val jitterPpq5 = pulses.jitterPpq5(tStart, tEnd)
        val shimmerLocal = pulses.shimmerLocal(sound, tStart, tEnd)
        val shimmerDb = pulses.shimmerLocalDb(sound, tStart, tEnd)
        val shimmerApq3 = pulses.shimmerApq3(sound, tStart, tEnd)

        return buildString {
            appendLine("-- Voice report for ${sound.name} --")
            appendLine("Time range of selection: ${fmt(tStart, 4)} to ${fmt(tEnd, 4)} seconds (duration: ${fmt(selDur, 4)} s)")
            appendLine()
            appendLine("Pitch:")
            appendLine("   Median pitch: ${fmt(pitch.quantile(0.5, tStart, tEnd), 3, " Hz")}")
            appendLine("   Mean pitch: ${fmt(pitch.mean(tStart, tEnd), 3, " Hz")}")
            appendLine("   Standard deviation: ${fmt(pitch.stdDev(tStart, tEnd), 3, " Hz")}")
            appendLine("   Minimum pitch: ${fmt(pitch.minFreq(tStart, tEnd), 3, " Hz")}")
            appendLine("   Maximum pitch: ${fmt(pitch.maxFreq(tStart, tEnd), 3, " Hz")}")
            appendLine()
            appendLine("Pulses:")
            appendLine("   Number of pulses: ${pulses.points.count { it in tStart..tEnd }}")
            appendLine("   Number of periods: ${periods.size}")
            appendLine("   Mean period: ${fmt(meanPeriod * 1000.0, 4, " ms")}")
            appendLine("   Standard deviation of period: ${fmt(sdPeriod * 1000.0, 4, " ms")}")
            appendLine()
            appendLine("Voicing:")
            appendLine("   Fraction of locally unvoiced frames: ${fmt(unvoicedFrac * 100.0, 2, "%")} (${framesInRange.size - voiced.size} / ${framesInRange.size})")
            appendLine("   Number of voice breaks: $breaks")
            appendLine("   Degree of voice breaks: ${fmt((breakDuration / selDur) * 100.0, 2, "%")}")
            appendLine()
            appendLine("Jitter:")
            appendLine("   Jitter (local): ${fmt(jitterLocal * 100.0, 3, "%")}")
            appendLine("   Jitter (local, absolute): ${fmt(jitterAbs * 1e6, 2, " microseconds")}")
            appendLine("   Jitter (rap): ${fmt(jitterRap * 100.0, 3, "%")}")
            appendLine("   Jitter (ppq5): ${fmt(jitterPpq5 * 100.0, 3, "%")}")
            appendLine("   Jitter (ddp): ${fmt(jitterRap * 300.0, 3, "%")}")
            appendLine()
            appendLine("Shimmer:")
            appendLine("   Shimmer (local): ${fmt(shimmerLocal * 100.0, 3, "%")}")
            appendLine("   Shimmer (local, dB): ${fmt(shimmerDb, 3, " dB")}")
            appendLine("   Shimmer (apq3): ${fmt(shimmerApq3 * 100.0, 3, "%")}")
            appendLine("   Shimmer (dda): ${fmt(shimmerApq3 * 300.0, 3, "%")}")
            appendLine()
            appendLine("Harmonicity of the voiced parts only:")
            appendLine("   Mean autocorrelation: ${fmt(meanAutocorr, 6)}")
            appendLine("   Mean noise-to-harmonics ratio: ${fmt(meanNhr, 6)}")
            appendLine("   Mean harmonics-to-noise ratio: ${fmt(meanHnr, 3, " dB")}")
        }
    }

    fun toMfccTable(
        sound: SoundObject,
        numCoefficients: Int = 12,
        windowLength: Double = 0.015,
        timeStep: Double = 0.005,
        maxFrequencyHz: Double = 5000.0
    ): TableObject {
        val spec = toSpectrogram(sound, windowLength = windowLength, maximumFrequencyHz = maxFrequencyHz, timeStep = timeStep)
        val numMelFilters = 24
        fun hzToMel(f: Double) = 2595.0 * log10(1.0 + f / 700.0)
        fun melToHz(m: Double) = 700.0 * (Math.pow(10.0, m / 2595.0) - 1.0)
        val melMin = hzToMel(50.0)
        val melMax = hzToMel(spec.maxFreqHz)
        val melCenters = DoubleArray(numMelFilters + 2) { i ->
            melToHz(melMin + i * (melMax - melMin) / (numMelFilters + 1))
        }

        val cols = listOf("time_s") + (1..numCoefficients).map { "c$it" }
        val rows = ArrayList<List<String>>(spec.numTimeFrames)
        for (tIdx in 0 until spec.numTimeFrames) {
            val t = spec.t1 + tIdx * spec.dt
            val melEnergies = DoubleArray(numMelFilters)
            for (m in 0 until numMelFilters) {
                val fLeft = melCenters[m]
                val fCenter = melCenters[m + 1]
                val fRight = melCenters[m + 2]
                var sum = 0.0
                for (b in 0 until spec.numFreqBins) {
                    val f = spec.f1 + b * spec.df
                    val w = when {
                        f in fLeft..fCenter && fCenter > fLeft -> (f - fLeft) / (fCenter - fLeft)
                        f in fCenter..fRight && fRight > fCenter -> (fRight - f) / (fRight - fCenter)
                        else -> 0.0
                    }
                    if (w > 0.0) {
                        sum += w * Math.pow(10.0, spec.powerDb[tIdx][b] / 10.0)
                    }
                }
                melEnergies[m] = ln(max(sum, 1e-18))
            }
            val cep = List(numCoefficients) { k ->
                var acc = 0.0
                val n = k + 1
                for (m in 0 until numMelFilters) {
                    acc += melEnergies[m] * cos(PI * n * (m + 0.5) / numMelFilters)
                }
                String.format(Locale.US, "%.4f", acc * sqrt(2.0 / numMelFilters))
            }
            rows.add(listOf(String.format(Locale.US, "%.4f", t)) + cep)
        }
        return TableObject(
            id = "mfcc_${System.nanoTime()}",
            name = "${sound.name}_MFCC",
            columns = cols,
            rows = rows
        )
    }
}
