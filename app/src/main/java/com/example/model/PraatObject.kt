package com.example.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

sealed interface PraatObject {
    val id: String
    val name: String
    val typeLabel: String
    val xmin: Double
    val xmax: Double
    val duration: Double get() = xmax - xmin
}

data class SoundObject(
    override val id: String,
    override val name: String,
    val sampleRate: Int,
    val channels: List<FloatArray>,
    override val xmin: Double = 0.0,
    override val xmax: Double = if (channels.isNotEmpty() && sampleRate > 0) {
        channels[0].size.toDouble() / sampleRate
    } else 0.0
) : PraatObject {
    override val typeLabel: String get() = "Sound"
    val numChannels: Int get() = channels.size
    val numSamples: Int get() = channels.firstOrNull()?.size ?: 0
    val dt: Double get() = if (sampleRate > 0) 1.0 / sampleRate else 0.0

    fun monoSamples(): FloatArray {
        if (channels.isEmpty()) return FloatArray(0)
        if (channels.size == 1) return channels[0]
        val n = channels[0].size
        val out = FloatArray(n)
        val inv = 1f / channels.size
        for (i in 0 until n) {
            var sum = 0f
            for (c in channels.indices) sum += channels[c][i]
            out[i] = sum * inv
        }
        return out
    }

    fun timeToSampleIndex(time: Double): Int {
        val idx = ((time - xmin) * sampleRate).toInt()
        return idx.coerceIn(0, max(0, numSamples - 1))
    }

    fun sampleIndexToTime(index: Int): Double = xmin + (index + 0.5) * dt

    fun peakAmplitude(tStart: Double = xmin, tEnd: Double = xmax): Float {
        if (numSamples == 0) return 0f
        val i0 = timeToSampleIndex(tStart)
        val i1 = timeToSampleIndex(tEnd)
        var peak = 0f
        for (ch in channels) {
            for (i in i0..i1) {
                val a = abs(ch[i])
                if (a > peak) peak = a
            }
        }
        return peak
    }

    fun rms(tStart: Double = xmin, tEnd: Double = xmax): Double {
        if (numSamples == 0) return 0.0
        val i0 = timeToSampleIndex(tStart)
        val i1 = timeToSampleIndex(tEnd)
        val count = max(1, i1 - i0 + 1)
        var sumSq = 0.0
        for (ch in channels) {
            for (i in i0..i1) {
                val v = ch[i].toDouble()
                sumSq += v * v
            }
        }
        return sqrt(sumSq / (count * channels.size))
    }

    fun intensityDb(tStart: Double = xmin, tEnd: Double = xmax): Double {
        val r = rms(tStart, tEnd)
        if (r <= 1e-12) return -300.0
        // Praat reference pressure p0 = 2e-5 Pa
        return 20.0 * kotlin.math.log10(r / 2.0e-5)
    }

    fun nearestZeroCrossing(time: Double): Double {
        val s = monoSamples()
        if (s.size < 2) return time
        val target = timeToSampleIndex(time)
        var bestIdx = target
        var bestDist = Int.MAX_VALUE
        val searchRadius = min(s.size - 1, (0.05 * sampleRate).toInt().coerceAtLeast(64))
        val lo = max(1, target - searchRadius)
        val hi = min(s.size - 1, target + searchRadius)
        for (i in lo..hi) {
            if ((s[i - 1] <= 0f && s[i] > 0f) || (s[i - 1] >= 0f && s[i] < 0f)) {
                val d = abs(i - target)
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = i
                }
            }
        }
        if (bestDist == Int.MAX_VALUE) return time
        val prev = s[bestIdx - 1].toDouble()
        val curr = s[bestIdx].toDouble()
        val frac = if (abs(curr - prev) > 1e-12) -prev / (curr - prev) else 0.0
        return xmin + (bestIdx - 1 + frac.coerceIn(0.0, 1.0)) * dt
    }

    fun extractPart(tStart: Double, tEnd: Double, newName: String = "${name}_part", preserveTimes: Boolean = false): SoundObject {
        val s0 = timeToSampleIndex(min(tStart, tEnd))
        val s1 = timeToSampleIndex(max(tStart, tEnd))
        val slice = channels.map { ch ->
            if (s1 >= s0 && ch.isNotEmpty()) ch.copyOfRange(s0, (s1 + 1).coerceAtMost(ch.size)) else FloatArray(0)
        }
        val newXmin = if (preserveTimes) xmin + s0 * dt else 0.0
        val newXmax = newXmin + (slice.firstOrNull()?.size ?: 0) * dt
        return SoundObject(
            id = "${id}_part_${System.nanoTime()}",
            name = newName,
            sampleRate = sampleRate,
            channels = slice,
            xmin = newXmin,
            xmax = newXmax
        )
    }

    fun scalePeak(targetPeak: Float = 0.99f): SoundObject {
        val p = peakAmplitude()
        if (p <= 1e-9f) return this
        val gain = targetPeak / p
        return copy(channels = channels.map { ch -> FloatArray(ch.size) { ch[it] * gain } })
    }

    fun scaleIntensity(targetDb: Double = 70.0): SoundObject {
        val currentDb = intensityDb()
        if (currentDb < -200.0) return this
        val gain = Math.pow(10.0, (targetDb - currentDb) / 20.0).toFloat()
        return copy(channels = channels.map { ch -> FloatArray(ch.size) { (ch[it] * gain).coerceIn(-1f, 1f) } })
    }

    fun reverse(): SoundObject =
        copy(channels = channels.map { ch -> FloatArray(ch.size) { i -> ch[ch.size - 1 - i] } })

    fun preEmphasis(fromFrequencyHz: Double = 50.0): SoundObject {
        val alpha = exp(-2.0 * PI * fromFrequencyHz * dt).toFloat()
        return copy(
            name = "${name}_preemph",
            channels = channels.map { ch ->
                FloatArray(ch.size) { i ->
                    if (i == 0) ch[0] else ch[i] - alpha * ch[i - 1]
                }
            }
        )
    }

    fun deEmphasis(fromFrequencyHz: Double = 50.0): SoundObject {
        val alpha = exp(-2.0 * PI * fromFrequencyHz * dt).toFloat()
        return copy(
            name = "${name}_deemph",
            channels = channels.map { ch ->
                val out = FloatArray(ch.size)
                var prev = 0f
                for (i in ch.indices) {
                    val v = ch[i] + alpha * prev
                    out[i] = v
                    prev = v
                }
                out
            }
        )
    }

    fun setPartToZero(tStart: Double, tEnd: Double): SoundObject {
        val s0 = timeToSampleIndex(min(tStart, tEnd))
        val s1 = timeToSampleIndex(max(tStart, tEnd))
        return copy(
            channels = channels.map { ch ->
                ch.copyOf().also { copyCh ->
                    for (i in s0..min(s1, copyCh.size - 1)) copyCh[i] = 0f
                }
            }
        )
    }

    fun cutPart(tStart: Double, tEnd: Double): Pair<SoundObject, SoundObject> {
        val a = min(tStart, tEnd)
        val b = max(tStart, tEnd)
        val s0 = timeToSampleIndex(a)
        val s1 = timeToSampleIndex(b)
        val clipboard = extractPart(a, b, "${name}_cut")
        val remaining = channels.map { ch ->
            if (ch.isEmpty() || s1 < s0) ch.copyOf()
            else {
                val head = ch.copyOfRange(0, s0)
                val tail = if (s1 + 1 < ch.size) ch.copyOfRange(s1 + 1, ch.size) else FloatArray(0)
                head + tail
            }
        }
        val newLen = remaining.firstOrNull()?.size ?: 0
        val updated = copy(
            channels = remaining,
            xmax = xmin + newLen * dt
        )
        return updated to clipboard
    }

    fun insertPartAt(time: Double, insertSound: SoundObject): SoundObject {
        val insertResampled = if (insertSound.sampleRate != sampleRate) {
            insertSound.resample(sampleRate)
        } else insertSound
        val idx = timeToSampleIndex(time)
        val srcMono = insertResampled.monoSamples()
        val updatedChannels = channels.mapIndexed { cIdx, ch ->
            val ins = if (cIdx < insertResampled.channels.size) insertResampled.channels[cIdx] else srcMono
            val out = FloatArray(ch.size + ins.size)
            ch.copyInto(out, 0, 0, idx)
            ins.copyInto(out, idx)
            ch.copyInto(out, idx + ins.size, idx, ch.size)
            out
        }
        val newLen = updatedChannels.firstOrNull()?.size ?: 0
        return copy(channels = updatedChannels, xmax = xmin + newLen * dt)
    }

    fun convertToMono(newName: String = "${name}_mono"): SoundObject =
        SoundObject(
            id = "${id}_mono_${System.nanoTime()}",
            name = newName,
            sampleRate = sampleRate,
            channels = listOf(monoSamples()),
            xmin = xmin,
            xmax = xmax
        )

    fun resample(newSampleRate: Int): SoundObject {
        if (newSampleRate == sampleRate || newSampleRate <= 0) return this
        val newLen = max(1, (numSamples.toDouble() * newSampleRate / sampleRate).toInt())
        val ratio = sampleRate.toDouble() / newSampleRate
        val resampled = channels.map { ch ->
            FloatArray(newLen) { i ->
                val pos = i * ratio
                val i0 = pos.toInt().coerceIn(0, max(0, ch.size - 1))
                val i1 = min(i0 + 1, max(0, ch.size - 1))
                val frac = (pos - i0).toFloat()
                if (ch.isEmpty()) 0f else ch[i0] * (1f - frac) + ch[i1] * frac
            }
        }
        return copy(
            id = "${id}_rs_${System.nanoTime()}",
            name = "${name}_$newSampleRate",
            sampleRate = newSampleRate,
            channels = resampled,
            xmax = xmin + newLen.toDouble() / newSampleRate
        )
    }

    fun overrideName(newName: String): SoundObject = copy(name = newName)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SoundObject) return false
        return id == other.id && name == other.name && sampleRate == other.sampleRate &&
            xmin == other.xmin && xmax == other.xmax && channels.size == other.channels.size
    }

    override fun hashCode(): Int = id.hashCode() * 31 + name.hashCode()
}

data class PitchCandidate(
    val frequencyHz: Double,
    val strength: Double
)

data class PitchFrame(
    val time: Double,
    val frequencyHz: Double, // 0.0 means unvoiced
    val strength: Double,
    val intensity: Double = 1.0,
    val candidates: List<PitchCandidate> = emptyList()
) {
    val isVoiced: Boolean get() = frequencyHz > 0.0
}

data class PitchObject(
    override val id: String,
    override val name: String,
    override val xmin: Double,
    override val xmax: Double,
    val dx: Double,
    val x1: Double,
    val pitchFloor: Double,
    val pitchCeiling: Double,
    val frames: List<PitchFrame>
) : PraatObject {
    override val typeLabel: String get() = "Pitch"

    fun voicedFrequencies(tStart: Double = xmin, tEnd: Double = xmax): List<Double> =
        frames.filter { it.time in tStart..tEnd && it.isVoiced }.map { it.frequencyHz }

    fun valueAtTime(time: Double): Double? {
        if (frames.isEmpty() || time < xmin || time > xmax) return null
        val idx = ((time - x1) / dx).toInt().coerceIn(0, frames.lastIndex)
        val f = frames[idx]
        return if (f.isVoiced) f.frequencyHz else null
    }

    fun mean(tStart: Double = xmin, tEnd: Double = xmax): Double {
        val vals = voicedFrequencies(tStart, tEnd)
        return if (vals.isEmpty()) Double.NaN else vals.average()
    }

    fun minFreq(tStart: Double = xmin, tEnd: Double = xmax): Double =
        voicedFrequencies(tStart, tEnd).minOrNull() ?: Double.NaN

    fun maxFreq(tStart: Double = xmin, tEnd: Double = xmax): Double =
        voicedFrequencies(tStart, tEnd).maxOrNull() ?: Double.NaN

    fun stdDev(tStart: Double = xmin, tEnd: Double = xmax): Double {
        val vals = voicedFrequencies(tStart, tEnd)
        if (vals.size < 2) return Double.NaN
        val m = vals.average()
        val v = vals.sumOf { (it - m) * (it - m) } / (vals.size - 1)
        return sqrt(v)
    }

    fun quantile(q: Double, tStart: Double = xmin, tEnd: Double = xmax): Double {
        val vals = voicedFrequencies(tStart, tEnd).sorted()
        if (vals.isEmpty()) return Double.NaN
        val pos = q.coerceIn(0.0, 1.0) * (vals.size - 1)
        val lo = pos.toInt()
        val hi = min(lo + 1, vals.lastIndex)
        val frac = pos - lo
        return vals[lo] * (1.0 - frac) + vals[hi] * frac
    }

    fun countVoicedFrames(): Int = frames.count { it.isVoiced }
}

data class FormantEntry(
    val frequencyHz: Double,
    val bandwidthHz: Double
)

data class FormantFrame(
    val time: Double,
    val intensity: Double,
    val formants: List<FormantEntry>
)

data class FormantObject(
    override val id: String,
    override val name: String,
    override val xmin: Double,
    override val xmax: Double,
    val dx: Double,
    val x1: Double,
    val maxFormants: Int,
    val maxFreqHz: Double,
    val frames: List<FormantFrame>
) : PraatObject {
    override val typeLabel: String get() = "Formant"

    fun valuesForFormant(formantNumber: Int, tStart: Double = xmin, tEnd: Double = xmax): List<Double> =
        frames.filter { it.time in tStart..tEnd }
            .mapNotNull { it.formants.getOrNull(formantNumber - 1)?.frequencyHz }

    fun valueAtTime(formantNumber: Int, time: Double): Double? {
        if (frames.isEmpty() || time < xmin || time > xmax) return null
        val idx = ((time - x1) / dx).toInt().coerceIn(0, frames.lastIndex)
        return frames[idx].formants.getOrNull(formantNumber - 1)?.frequencyHz
    }

    fun mean(formantNumber: Int, tStart: Double = xmin, tEnd: Double = xmax): Double {
        val vals = valuesForFormant(formantNumber, tStart, tEnd)
        return if (vals.isEmpty()) Double.NaN else vals.average()
    }

    fun stdDev(formantNumber: Int, tStart: Double = xmin, tEnd: Double = xmax): Double {
        val vals = valuesForFormant(formantNumber, tStart, tEnd)
        if (vals.size < 2) return Double.NaN
        val m = vals.average()
        return sqrt(vals.sumOf { (it - m) * (it - m) } / (vals.size - 1))
    }
}

data class IntensityObject(
    override val id: String,
    override val name: String,
    override val xmin: Double,
    override val xmax: Double,
    val dx: Double,
    val x1: Double,
    val minPitch: Double,
    val valuesDb: DoubleArray
) : PraatObject {
    override val typeLabel: String get() = "Intensity"

    fun valueAtTime(time: Double): Double? {
        if (valuesDb.isEmpty() || time < xmin || time > xmax) return null
        val idx = ((time - x1) / dx).toInt().coerceIn(0, valuesDb.lastIndex)
        return valuesDb[idx]
    }

    fun rangeValues(tStart: Double = xmin, tEnd: Double = xmax): List<Double> {
        val out = ArrayList<Double>()
        for (i in valuesDb.indices) {
            val t = x1 + i * dx
            if (t in tStart..tEnd && valuesDb[i].isFinite()) out.add(valuesDb[i])
        }
        return out
    }

    fun mean(tStart: Double = xmin, tEnd: Double = xmax): Double {
        val v = rangeValues(tStart, tEnd)
        return if (v.isEmpty()) Double.NaN else v.average()
    }

    fun minDb(tStart: Double = xmin, tEnd: Double = xmax): Double =
        rangeValues(tStart, tEnd).minOrNull() ?: Double.NaN

    fun maxDb(tStart: Double = xmin, tEnd: Double = xmax): Double =
        rangeValues(tStart, tEnd).maxOrNull() ?: Double.NaN

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is IntensityObject) return false
        return id == other.id && name == other.name && valuesDb.contentEquals(other.valuesDb)
    }

    override fun hashCode(): Int = id.hashCode()
}

data class SpectrogramObject(
    override val id: String,
    override val name: String,
    override val xmin: Double,
    override val xmax: Double,
    val dt: Double,
    val t1: Double,
    val df: Double,
    val f1: Double,
    val maxFreqHz: Double,
    val windowLength: Double,
    val dynamicRangeDb: Double,
    // [timeFrameIndex][freqBinIndex] in dB
    val powerDb: Array<FloatArray>,
    val maxPowerDb: Float
) : PraatObject {
    override val typeLabel: String get() = "Spectrogram"
    val numTimeFrames: Int get() = powerDb.size
    val numFreqBins: Int get() = powerDb.firstOrNull()?.size ?: 0

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SpectrogramObject) return false
        return id == other.id && name == other.name && maxFreqHz == other.maxFreqHz
    }

    override fun hashCode(): Int = id.hashCode()
}

data class SpectrumObject(
    override val id: String,
    override val name: String,
    override val xmin: Double,
    override val xmax: Double,
    val df: Double,
    val real: DoubleArray,
    val imag: DoubleArray
) : PraatObject {
    override val typeLabel: String get() = "Spectrum"
    val numBins: Int get() = real.size

    fun binEnergy(i: Int): Double = real[i] * real[i] + imag[i] * imag[i]

    fun binDb(i: Int): Double {
        val e = binEnergy(i)
        return if (e <= 1e-24) -240.0 else 10.0 * kotlin.math.log10(e)
    }

    fun centerOfGravity(power: Double = 2.0): Double {
        var num = 0.0
        var den = 0.0
        for (i in real.indices) {
            val f = xmin + i * df
            val mag = sqrt(binEnergy(i))
            val w = if (power == 2.0) mag * mag else Math.pow(mag, power)
            num += f * w
            den += w
        }
        return if (den > 1e-18) num / den else 0.0
    }

    fun stdDev(power: Double = 2.0): Double {
        val cog = centerOfGravity(power)
        var num = 0.0
        var den = 0.0
        for (i in real.indices) {
            val f = xmin + i * df
            val mag = sqrt(binEnergy(i))
            val w = if (power == 2.0) mag * mag else Math.pow(mag, power)
            val d = f - cog
            num += d * d * w
            den += w
        }
        return if (den > 1e-18) sqrt(num / den) else 0.0
    }

    fun skewness(power: Double = 2.0): Double {
        val cog = centerOfGravity(power)
        val sd = stdDev(power)
        if (sd <= 1e-12) return 0.0
        var num = 0.0
        var den = 0.0
        for (i in real.indices) {
            val f = xmin + i * df
            val mag = sqrt(binEnergy(i))
            val w = if (power == 2.0) mag * mag else Math.pow(mag, power)
            val d = f - cog
            num += d * d * d * w
            den += w
        }
        return if (den > 1e-18) (num / den) / (sd * sd * sd) else 0.0
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SpectrumObject) return false
        return id == other.id && name == other.name
    }

    override fun hashCode(): Int = id.hashCode()
}

data class LtasObject(
    override val id: String,
    override val name: String,
    override val xmin: Double,
    override val xmax: Double,
    val df: Double,
    val energiesDb: DoubleArray
) : PraatObject {
    override val typeLabel: String get() = "Ltas"

    fun mean(): Double = if (energiesDb.isEmpty()) Double.NaN else energiesDb.average()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LtasObject) return false
        return id == other.id && energiesDb.contentEquals(other.energiesDb)
    }

    override fun hashCode(): Int = id.hashCode()
}

data class HarmonicityObject(
    override val id: String,
    override val name: String,
    override val xmin: Double,
    override val xmax: Double,
    val dx: Double,
    val x1: Double,
    val hnrDb: DoubleArray
) : PraatObject {
    override val typeLabel: String get() = "Harmonicity"

    fun mean(tStart: Double = xmin, tEnd: Double = xmax): Double {
        val vals = ArrayList<Double>()
        for (i in hnrDb.indices) {
            val t = x1 + i * dx
            if (t in tStart..tEnd && hnrDb[i] > -190.0 && hnrDb[i].isFinite()) vals.add(hnrDb[i])
        }
        return if (vals.isEmpty()) Double.NaN else vals.average()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HarmonicityObject) return false
        return id == other.id && hnrDb.contentEquals(other.hnrDb)
    }

    override fun hashCode(): Int = id.hashCode()
}

data class PointProcessObject(
    override val id: String,
    override val name: String,
    override val xmin: Double,
    override val xmax: Double,
    val points: DoubleArray
) : PraatObject {
    override val typeLabel: String get() = "PointProcess"

    fun periods(tStart: Double = xmin, tEnd: Double = xmax, minPeriod: Double = 0.0001, maxPeriod: Double = 0.02, maxPeriodFactor: Double = 1.3): List<Double> {
        val filtered = points.filter { it in tStart..tEnd }
        val p = ArrayList<Double>()
        for (i in 1 until filtered.size) {
            val d = filtered[i] - filtered[i - 1]
            if (d in minPeriod..maxPeriod) {
                p.add(d)
            }
        }
        if (p.size < 2) return p
        val valid = ArrayList<Double>()
        for (i in p.indices) {
            val prevOk = i == 0 || (max(p[i], p[i - 1]) / min(p[i], p[i - 1]) <= maxPeriodFactor)
            val nextOk = i == p.lastIndex || (max(p[i], p[i + 1]) / min(p[i], p[i + 1]) <= maxPeriodFactor)
            if (prevOk || nextOk) valid.add(p[i])
        }
        return valid
    }

    fun jitterLocal(tStart: Double = xmin, tEnd: Double = xmax, minPeriod: Double = 0.0001, maxPeriod: Double = 0.02, maxPeriodFactor: Double = 1.3): Double {
        val p = periods(tStart, tEnd, minPeriod, maxPeriod, maxPeriodFactor)
        if (p.size < 2) return Double.NaN
        var diffSum = 0.0
        for (i in 1 until p.size) diffSum += abs(p[i] - p[i - 1])
        val meanDiff = diffSum / (p.size - 1)
        val meanP = p.average()
        return if (meanP > 0) meanDiff / meanP else Double.NaN
    }

    fun jitterLocalAbsolute(tStart: Double = xmin, tEnd: Double = xmax): Double {
        val p = periods(tStart, tEnd)
        if (p.size < 2) return Double.NaN
        var diffSum = 0.0
        for (i in 1 until p.size) diffSum += abs(p[i] - p[i - 1])
        return diffSum / (p.size - 1)
    }

    fun jitterRap(tStart: Double = xmin, tEnd: Double = xmax): Double {
        val p = periods(tStart, tEnd)
        if (p.size < 3) return Double.NaN
        var sum = 0.0
        for (i in 1 until p.size - 1) {
            val localMean = (p[i - 1] + p[i] + p[i + 1]) / 3.0
            sum += abs(p[i] - localMean)
        }
        return (sum / (p.size - 2)) / p.average()
    }

    fun jitterPpq5(tStart: Double = xmin, tEnd: Double = xmax): Double {
        val p = periods(tStart, tEnd)
        if (p.size < 5) return Double.NaN
        var sum = 0.0
        for (i in 2 until p.size - 2) {
            val localMean = (p[i - 2] + p[i - 1] + p[i] + p[i + 1] + p[i + 2]) / 5.0
            sum += abs(p[i] - localMean)
        }
        return (sum / (p.size - 4)) / p.average()
    }

    fun shimmerLocal(sound: SoundObject, tStart: Double = xmin, tEnd: Double = xmax): Double {
        val amps = periodPeakAmplitudes(sound, tStart, tEnd)
        if (amps.size < 2) return Double.NaN
        var diffSum = 0.0
        for (i in 1 until amps.size) diffSum += abs(amps[i] - amps[i - 1])
        val meanAmp = amps.average()
        return if (meanAmp > 1e-12) (diffSum / (amps.size - 1)) / meanAmp else Double.NaN
    }

    fun shimmerLocalDb(sound: SoundObject, tStart: Double = xmin, tEnd: Double = xmax): Double {
        val amps = periodPeakAmplitudes(sound, tStart, tEnd)
        if (amps.size < 2) return Double.NaN
        var dbSum = 0.0
        for (i in 1 until amps.size) {
            val ratio = max(amps[i], 1e-9) / max(amps[i - 1], 1e-9)
            dbSum += abs(20.0 * kotlin.math.log10(ratio))
        }
        return dbSum / (amps.size - 1)
    }

    fun shimmerApq3(sound: SoundObject, tStart: Double = xmin, tEnd: Double = xmax): Double {
        val a = periodPeakAmplitudes(sound, tStart, tEnd)
        if (a.size < 3) return Double.NaN
        var sum = 0.0
        for (i in 1 until a.size - 1) sum += abs(a[i] - (a[i - 1] + a[i] + a[i + 1]) / 3.0)
        return (sum / (a.size - 2)) / a.average()
    }

    private fun periodPeakAmplitudes(sound: SoundObject, tStart: Double, tEnd: Double): List<Double> {
        val filtered = points.filter { it in tStart..tEnd }
        val amps = ArrayList<Double>()
        for (i in 1 until filtered.size) {
            val d = filtered[i] - filtered[i - 1]
            if (d in 0.0001..0.02) {
                amps.add(sound.peakAmplitude(filtered[i - 1], filtered[i]).toDouble())
            }
        }
        return amps
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PointProcessObject) return false
        return id == other.id && points.contentEquals(other.points)
    }

    override fun hashCode(): Int = id.hashCode()
}

data class TextInterval(
    val xmin: Double,
    val xmax: Double,
    val text: String
)

data class TextPoint(
    val time: Double,
    val mark: String
)

sealed interface TextGridTier {
    val name: String
    val xmin: Double
    val xmax: Double
}

data class IntervalTier(
    override val name: String,
    override val xmin: Double,
    override val xmax: Double,
    val intervals: List<TextInterval>
) : TextGridTier

data class PointTier(
    override val name: String,
    override val xmin: Double,
    override val xmax: Double,
    val points: List<TextPoint>
) : TextGridTier

data class TextGridObject(
    override val id: String,
    override val name: String,
    override val xmin: Double,
    override val xmax: Double,
    val tiers: List<TextGridTier>
) : PraatObject {
    override val typeLabel: String get() = "TextGrid"

    fun intervalAt(tierIndex: Int, time: Double): Pair<Int, TextInterval>? {
        val tier = tiers.getOrNull(tierIndex) as? IntervalTier ?: return null
        val idx = tier.intervals.indexOfFirst { time >= it.xmin && time <= it.xmax }
        return if (idx >= 0) idx to tier.intervals[idx] else null
    }

    fun insertBoundary(tierIndex: Int, time: Double): TextGridObject {
        val t = time.coerceIn(xmin + 1e-6, xmax - 1e-6)
        val tier = tiers.getOrNull(tierIndex) ?: return this
        val newTiers = tiers.toMutableList()
        when (tier) {
            is IntervalTier -> {
                val idx = tier.intervals.indexOfFirst { t > it.xmin + 1e-6 && t < it.xmax - 1e-6 }
                if (idx < 0) return this
                val target = tier.intervals[idx]
                val updated = tier.intervals.toMutableList()
                updated[idx] = TextInterval(target.xmin, t, target.text)
                updated.add(idx + 1, TextInterval(t, target.xmax, ""))
                newTiers[tierIndex] = tier.copy(intervals = updated)
            }
            is PointTier -> {
                if (tier.points.any { abs(it.time - t) < 1e-5 }) return this
                val updated = (tier.points + TextPoint(t, "")).sortedBy { it.time }
                newTiers[tierIndex] = tier.copy(points = updated)
            }
        }
        return copy(tiers = newTiers)
    }

    fun removeBoundaryNear(tierIndex: Int, time: Double, toleranceSec: Double): TextGridObject {
        val tier = tiers.getOrNull(tierIndex) ?: return this
        val newTiers = tiers.toMutableList()
        when (tier) {
            is IntervalTier -> {
                if (tier.intervals.size < 2) return this
                var bestIdx = -1
                var bestDist = Double.MAX_VALUE
                for (i in 0 until tier.intervals.lastIndex) {
                    val boundary = tier.intervals[i].xmax
                    val d = abs(boundary - time)
                    if (d < bestDist && d <= toleranceSec) {
                        bestDist = d
                        bestIdx = i
                    }
                }
                if (bestIdx < 0) return this
                val left = tier.intervals[bestIdx]
                val right = tier.intervals[bestIdx + 1]
                val mergedText = when {
                    left.text.isBlank() -> right.text
                    right.text.isBlank() -> left.text
                    else -> "${left.text}${right.text}"
                }
                val updated = tier.intervals.toMutableList()
                updated[bestIdx] = TextInterval(left.xmin, right.xmax, mergedText)
                updated.removeAt(bestIdx + 1)
                newTiers[tierIndex] = tier.copy(intervals = updated)
            }
            is PointTier -> {
                val idx = tier.points.indexOfFirst { abs(it.time - time) <= toleranceSec }
                if (idx < 0) return this
                val updated = tier.points.toMutableList().apply { removeAt(idx) }
                newTiers[tierIndex] = tier.copy(points = updated)
            }
        }
        return copy(tiers = newTiers)
    }

    fun setIntervalText(tierIndex: Int, intervalIndex: Int, newText: String): TextGridObject {
        val tier = tiers.getOrNull(tierIndex) as? IntervalTier ?: return this
        if (intervalIndex !in tier.intervals.indices) return this
        val updated = tier.intervals.toMutableList()
        updated[intervalIndex] = updated[intervalIndex].copy(text = newText)
        val newTiers = tiers.toMutableList()
        newTiers[tierIndex] = tier.copy(intervals = updated)
        return copy(tiers = newTiers)
    }

    fun setPointMark(tierIndex: Int, pointIndex: Int, newMark: String): TextGridObject {
        val tier = tiers.getOrNull(tierIndex) as? PointTier ?: return this
        if (pointIndex !in tier.points.indices) return this
        val updated = tier.points.toMutableList()
        updated[pointIndex] = updated[pointIndex].copy(mark = newMark)
        val newTiers = tiers.toMutableList()
        newTiers[tierIndex] = tier.copy(points = updated)
        return copy(tiers = newTiers)
    }

    fun addTier(name: String, isPointTier: Boolean, position: Int = tiers.size): TextGridObject {
        val newTier: TextGridTier = if (isPointTier) {
            PointTier(name, xmin, xmax, emptyList())
        } else {
            IntervalTier(name, xmin, xmax, listOf(TextInterval(xmin, xmax, "")))
        }
        val list = tiers.toMutableList()
        list.add(position.coerceIn(0, list.size), newTier)
        return copy(tiers = list)
    }

    fun removeTier(tierIndex: Int): TextGridObject {
        if (tiers.size <= 1 || tierIndex !in tiers.indices) return this
        val list = tiers.toMutableList().apply { removeAt(tierIndex) }
        return copy(tiers = list)
    }

    companion object {
        fun createFromSpecs(
            id: String,
            name: String,
            xmin: Double,
            xmax: Double,
            tierNames: List<String>,
            pointTierNames: Set<String>
        ): TextGridObject {
            val safeNames = tierNames.ifEmpty { listOf("segments") }
            val created = safeNames.map { tName ->
                if (pointTierNames.contains(tName)) {
                    PointTier(tName, xmin, xmax, emptyList())
                } else {
                    IntervalTier(tName, xmin, xmax, listOf(TextInterval(xmin, xmax, "")))
                }
            }
            return TextGridObject(id = id, name = name, xmin = xmin, xmax = xmax, tiers = created)
        }
    }
}

data class TimeValuePoint(
    val time: Double,
    val value: Double
)

data class ManipulationObject(
    override val id: String,
    override val name: String,
    val sound: SoundObject,
    val pulses: PointProcessObject,
    val pitchPoints: List<TimeValuePoint>,
    val durationPoints: List<TimeValuePoint>,
    val pitchFloor: Double,
    val pitchCeiling: Double
) : PraatObject {
    override val typeLabel: String get() = "Manipulation"
    override val xmin: Double get() = sound.xmin
    override val xmax: Double get() = sound.xmax
}

data class TableObject(
    override val id: String,
    override val name: String,
    val columns: List<String>,
    val rows: List<List<String>>
) : PraatObject {
    override val typeLabel: String get() = "Table"
    override val xmin: Double get() = 0.0
    override val xmax: Double get() = rows.size.toDouble()

    fun toTsvString(): String = buildString {
        appendLine(columns.joinToString("\t"))
        for (r in rows) appendLine(r.joinToString("\t"))
    }
}
