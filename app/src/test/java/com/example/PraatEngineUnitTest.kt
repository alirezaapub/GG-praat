package com.example

import com.example.dsp.FormantAnalyzer
import com.example.dsp.PitchAnalyzer
import com.example.dsp.SpectralAnalyzer
import com.example.dsp.SynthesisAndManipulation
import com.example.io.TextGridCodec
import com.example.io.WavCodec
import com.example.model.IntervalTier
import com.example.model.PointTier
import com.example.model.TextGridObject
import com.example.model.TextInterval
import com.example.model.TextPoint
import com.example.script.PraatScriptEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PraatEngineUnitTest {

    @Test
    fun pitchAnalyzerTracksKnownFrequency() {
        val tone = SynthesisAndManipulation.createToneComplex(
            name = "test180",
            startTime = 0.0,
            endTime = 0.5,
            sampleRate = 16000,
            firstFrequencyHz = 180.0,
            frequencyStepHz = 180.0,
            maximumFrequencyHz = 3600.0
        )
        val pitch = PitchAnalyzer.analyze(tone, pitchFloor = 75.0, pitchCeiling = 500.0)
        val meanF0 = pitch.mean()
        assertTrue("Expected mean F0 near 180 Hz, got $meanF0", meanF0 in 170.0..190.0)
    }

    @Test
    fun formantAnalyzerTracksSyntheticVowel() {
        val vowel = SynthesisAndManipulation.createVowel(
            name = "vowel_a",
            f0StartHz = 125.0,
            f0EndHz = 125.0,
            f1Hz = 710.0,
            f2Hz = 1100.0,
            f3Hz = 2540.0,
            durationSec = 0.4,
            sampleRate = 16000
        )
        val formants = FormantAnalyzer.analyze(vowel, maxNumberOfFormants = 5, maximumFormantHz = 5500.0)
        val f1 = formants.mean(1, 0.1, 0.3)
        val f2 = formants.mean(2, 0.1, 0.3)
        assertTrue("Expected F1 near 710 Hz, got $f1", f1 in 580.0..840.0)
        assertTrue("Expected F2 near 1100 Hz, got $f2", f2 in 950.0..1260.0)
    }

    @Test
    fun wavCodecRoundTripPreservesAudio() {
        val src = SynthesisAndManipulation.createFromFormula(
            name = "sine",
            numChannels = 1,
            startTime = 0.0,
            endTime = 0.25,
            sampleRate = 16000,
            formula = "0.5 * sin(2 * pi * 440 * x)"
        )
        val bytes = WavCodec.toWavByteArray(src)
        val decoded = WavCodec.readWav(bytes.inputStream(), "sine.wav")
        assertEquals(src.sampleRate, decoded.sampleRate)
        assertEquals(src.numSamples, decoded.numSamples)
        assertEquals(src.rms(), decoded.rms(), 0.005)
    }

    @Test
    fun textGridCodecRoundTripPreservesTiers() {
        val original = TextGridObject(
            id = "tg1",
            name = "utterance",
            xmin = 0.0,
            xmax = 1.5,
            tiers = listOf(
                IntervalTier(
                    name = "words",
                    xmin = 0.0,
                    xmax = 1.5,
                    intervals = listOf(
                        TextInterval(0.0, 0.5, "hello"),
                        TextInterval(0.5, 1.5, "world \"quoted\"")
                    )
                ),
                PointTier(
                    name = "events",
                    xmin = 0.0,
                    xmax = 1.5,
                    points = listOf(TextPoint(0.75, "H*"))
                )
            )
        )
        val serialized = TextGridCodec.serializeLong(original)
        val parsed = TextGridCodec.parse(serialized, "utterance.TextGrid")
        assertEquals(2, parsed.tiers.size)
        val t0 = parsed.tiers[0] as IntervalTier
        val t1 = parsed.tiers[1] as PointTier
        assertEquals("hello", t0.intervals[0].text)
        assertEquals("world \"quoted\"", t0.intervals[1].text)
        assertEquals(0.75, t1.points[0].time, 1e-6)
        assertEquals("H*", t1.points[0].mark)
    }

    @Test
    fun scriptEngineExecutesLoopsAndAnalyses() {
        val result = PraatScriptEngine.run(
            script = PraatScriptEngine.TEMPLATES[2].code,
            initialObjects = emptyList(),
            initialSelectedIds = emptySet()
        )
        assertEquals(null, result.errorMessage)
        assertEquals(6, result.createdObjects.size) // 3 Sounds + 3 Intensities
        assertTrue(result.infoLog.contains("Harmonic 3"))
    }

    @Test
    fun voiceReportAndManipulationResynthesisWork() {
        val vowel = SynthesisAndManipulation.createVowel("a", 130.0, 120.0, 710.0, 1100.0, 2540.0, 3500.0, 0.4, 16000)
        val pitch = PitchAnalyzer.analyze(vowel)
        val report = SpectralAnalyzer.computeVoiceReport(vowel, pitch)
        assertTrue(report.contains("Median pitch:"))
        assertTrue(report.contains("Jitter (local):"))
        assertTrue(report.contains("Shimmer (local):"))

        val manip = SpectralAnalyzer.toManipulation(vowel)
        val resynth = SynthesisAndManipulation.resynthesizeOverlapAdd(manip)
        assertTrue(resynth.numSamples > 1000)
    }
}
