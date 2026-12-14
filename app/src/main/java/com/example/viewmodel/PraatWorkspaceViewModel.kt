package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AndroidAudioController
import com.example.audio.RecorderTelemetry
import com.example.dsp.FormantAnalyzer
import com.example.dsp.PitchAnalyzer
import com.example.dsp.SpectralAnalyzer
import com.example.dsp.SynthesisAndManipulation
import com.example.io.PraatPreferences
import com.example.io.SettingsDataStore
import com.example.io.TextGridCodec
import com.example.io.WavCodec
import com.example.model.FormantObject
import com.example.model.HarmonicityObject
import com.example.model.IntensityObject
import com.example.model.IntervalTier
import com.example.model.LtasObject
import com.example.model.ManipulationObject
import com.example.model.PictureCommand
import com.example.model.PictureRenderer
import com.example.model.PitchObject
import com.example.model.PointProcessObject
import com.example.model.PointTier
import com.example.model.PraatObject
import com.example.model.SoundObject
import com.example.model.SpectrogramObject
import com.example.model.SpectrumObject
import com.example.model.TableObject
import com.example.model.TextGridObject
import com.example.model.TextInterval
import com.example.model.TimeValuePoint
import com.example.script.PraatScriptEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

enum class ActiveScreen {
    OBJECTS,
    EDITOR,
    MANIPULATION_EDITOR,
    PICTURE,
    SCRIPT,
    INFO,
    SETTINGS
}

sealed interface PraatDialogSpec {
    data object CreateFormulaSound : PraatDialogSpec
    data object CreateToneComplex : PraatDialogSpec
    data object CreateVowel : PraatDialogSpec
    data class CreateTextGrid(val targetSoundId: String?, val xmin: Double, val xmax: Double, val defaultName: String) : PraatDialogSpec
    data class ToPitch(val sound: SoundObject, val isCrossCorrelation: Boolean) : PraatDialogSpec
    data class ToFormant(val sound: SoundObject) : PraatDialogSpec
    data class ToIntensity(val sound: SoundObject) : PraatDialogSpec
    data class ToSpectrogram(val sound: SoundObject) : PraatDialogSpec
    data class ScalePeak(val sound: SoundObject) : PraatDialogSpec
    data class ApplyFormula(val sound: SoundObject) : PraatDialogSpec
    data class Resample(val sound: SoundObject) : PraatDialogSpec
    data class RenameObject(val obj: PraatObject) : PraatDialogSpec
}

data class EditorUiState(
    val sound: SoundObject? = null,
    val textGrid: TextGridObject? = null,
    val viewStart: Double = 0.0,
    val viewEnd: Double = 1.0,
    val selectionStart: Double = 0.0,
    val selectionEnd: Double = 0.0,
    val cursorTime: Double = 0.0,
    val showSpectrogram: Boolean = true,
    val showPitch: Boolean = true,
    val showFormants: Boolean = true,
    val showIntensity: Boolean = false,
    val showPulses: Boolean = false,
    val activeTierIndex: Int = 0,
    val spectrogram: SpectrogramObject? = null,
    val pitch: PitchObject? = null,
    val formant: FormantObject? = null,
    val intensity: IntensityObject? = null,
    val pulses: PointProcessObject? = null,
    val isComputingOverlays: Boolean = false,
    val undoStack: List<Pair<SoundObject?, TextGridObject?>> = emptyList(),
    val redoStack: List<Pair<SoundObject?, TextGridObject?>> = emptyList(),
    val clipboardSound: SoundObject? = null,
    val editingInterval: Pair<Int, Int>? = null, // tierIdx, intervalIdx
    val editingPoint: Pair<Int, Int>? = null // tierIdx, pointIdx
)

data class WorkspaceUiState(
    val objects: List<PraatObject> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val activeScreen: ActiveScreen = ActiveScreen.OBJECTS,
    val showRecorderSheet: Boolean = false,
    val activeDialog: PraatDialogSpec? = null,
    val infoText: String = "Praat Studio ready.\nSelect a Sound or record via microphone to begin acoustic analysis.",
    val scriptCode: String = PraatScriptEngine.TEMPLATES.first().code,
    val pictureCommands: List<PictureCommand> = emptyList(),
    val activeManipulationId: String? = null,
    val inspectTable: TableObject? = null,
    val inspectSpectrum: SpectrumObject? = null,
    val isBusy: Boolean = false,
    val busyMessage: String = "",
    val snackbarMessage: String? = null
)

class PraatWorkspaceViewModel(application: Application) : AndroidViewModel(application) {

    private val audioController = AndroidAudioController()
    private val settingsStore = SettingsDataStore(application)

    val preferences: StateFlow<PraatPreferences> = settingsStore.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = PraatPreferences()
    )

    val recorderTelemetry: StateFlow<RecorderTelemetry> = audioController.recorderTelemetry
    val isPlaying: StateFlow<Boolean> = audioController.isPlaying
    val playbackTimeSec: StateFlow<Double?> = audioController.playbackTimeSec

    private val _workspace = MutableStateFlow(WorkspaceUiState())
    val workspace: StateFlow<WorkspaceUiState> = _workspace.asStateFlow()

    private val _editor = MutableStateFlow(EditorUiState())
    val editor: StateFlow<EditorUiState> = _editor.asStateFlow()

    private val zoomHistory = mutableListOf<Pair<Double, Double>>()

    fun clearSnackbar() {
        _workspace.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(msg: String) {
        _workspace.update { it.copy(snackbarMessage = msg) }
    }

    fun navigateTo(screen: ActiveScreen) {
        audioController.stopPlayback()
        _workspace.update { it.copy(activeScreen = screen) }
    }

    fun openRecorderSheet() {
        _workspace.update { it.copy(showRecorderSheet = true) }
    }

    fun closeRecorderSheet(cancelIfRecording: Boolean = true) {
        if (cancelIfRecording && recorderTelemetry.value.isRecording) {
            audioController.cancelRecording()
        }
        _workspace.update { it.copy(showRecorderSheet = false) }
    }

    fun startMicRecording(sampleRate: Int, stereo: Boolean) {
        audioController.startRecording(sampleRate = sampleRate, stereo = stereo)
    }

    fun saveRecordingToList(name: String, closeSheet: Boolean) {
        val sound = audioController.stopRecordingAndBuildSound(name)
        if (sound != null) {
            addAndSelectObject(sound)
            _workspace.update {
                it.copy(
                    showRecorderSheet = !closeSheet,
                    snackbarMessage = "Saved '${sound.name}' (${String.format(Locale.US, "%.2f", sound.duration)} s)"
                )
            }
        } else {
            _workspace.update {
                it.copy(
                    showRecorderSheet = !closeSheet,
                    snackbarMessage = "No audio captured"
                )
            }
        }
    }

    fun selectObject(id: String, toggleMulti: Boolean) {
        _workspace.update { state ->
            val next = if (toggleMulti) {
                if (id in state.selectedIds) state.selectedIds - id else state.selectedIds + id
            } else {
                setOf(id)
            }
            state.copy(selectedIds = next)
        }
    }

    fun selectAllObjects() {
        _workspace.update { it.copy(selectedIds = it.objects.map { o -> o.id }.toSet()) }
    }

    fun removeSelectedObjects() {
        audioController.stopPlayback()
        _workspace.update { state ->
            val remaining = state.objects.filterNot { it.id in state.selectedIds }
            state.copy(
                objects = remaining,
                selectedIds = emptySet(),
                snackbarMessage = "Removed selected object(s)"
            )
        }
    }

    fun copySelectedObject() {
        val obj = selectedObjects().firstOrNull() ?: return
        val copyObj: PraatObject = when (obj) {
            is SoundObject -> obj.copy(id = "snd_${System.nanoTime()}", name = "${obj.name}_copy", channels = obj.channels.map { it.copyOf() })
            is TextGridObject -> obj.copy(id = "tg_${System.nanoTime()}", name = "${obj.name}_copy")
            is PitchObject -> obj.copy(id = "pitch_${System.nanoTime()}", name = "${obj.name}_copy")
            is FormantObject -> obj.copy(id = "fmt_${System.nanoTime()}", name = "${obj.name}_copy")
            is IntensityObject -> obj.copy(id = "int_${System.nanoTime()}", name = "${obj.name}_copy", valuesDb = obj.valuesDb.copyOf())
            is SpectrogramObject -> obj.copy(id = "spec_${System.nanoTime()}", name = "${obj.name}_copy")
            is SpectrumObject -> obj.copy(id = "sp_${System.nanoTime()}", name = "${obj.name}_copy")
            is LtasObject -> obj.copy(id = "lt_${System.nanoTime()}", name = "${obj.name}_copy")
            is HarmonicityObject -> obj.copy(id = "hnr_${System.nanoTime()}", name = "${obj.name}_copy")
            is PointProcessObject -> obj.copy(id = "pp_${System.nanoTime()}", name = "${obj.name}_copy", points = obj.points.copyOf())
            is ManipulationObject -> obj.copy(id = "man_${System.nanoTime()}", name = "${obj.name}_copy")
            is TableObject -> obj.copy(id = "tbl_${System.nanoTime()}", name = "${obj.name}_copy")
        }
        addAndSelectObject(copyObj)
    }

    fun renameObject(obj: PraatObject, newName: String) {
        val clean = newName.trim().ifBlank { obj.name }
        _workspace.update { state ->
            val updated = state.objects.map { item ->
                if (item.id != obj.id) item
                else when (item) {
                    is SoundObject -> item.copy(name = clean)
                    is TextGridObject -> item.copy(name = clean)
                    is PitchObject -> item.copy(name = clean)
                    is FormantObject -> item.copy(name = clean)
                    is IntensityObject -> item.copy(name = clean)
                    is SpectrogramObject -> item.copy(name = clean)
                    is SpectrumObject -> item.copy(name = clean)
                    is LtasObject -> item.copy(name = clean)
                    is HarmonicityObject -> item.copy(name = clean)
                    is PointProcessObject -> item.copy(name = clean)
                    is ManipulationObject -> item.copy(name = clean)
                    is TableObject -> item.copy(name = clean)
                }
            }
            state.copy(objects = updated, activeDialog = null)
        }
    }

    fun selectedObjects(): List<PraatObject> {
        val ids = _workspace.value.selectedIds
        return _workspace.value.objects.filter { it.id in ids }
    }

    fun openDialog(spec: PraatDialogSpec) {
        _workspace.update { it.copy(activeDialog = spec) }
    }

    fun dismissDialog() {
        _workspace.update { it.copy(activeDialog = null) }
    }

    private fun addAndSelectObject(obj: PraatObject) {
        _workspace.update { state ->
            state.copy(
                objects = state.objects + obj,
                selectedIds = setOf(obj.id),
                activeDialog = null
            )
        }
    }

    private fun replaceSoundObject(updated: SoundObject) {
        _workspace.update { state ->
            state.copy(
                objects = state.objects.map { if (it.id == updated.id) updated else it },
                activeDialog = null
            )
        }
    }

    // ---- Creation & Sample ----

    fun loadSampleUtterance() {
        runBusy("Synthesizing phonetic sample...") {
            val v1 = SynthesisAndManipulation.createVowel("a", 132.0, 124.0, 710.0, 1100.0, 2540.0, 3500.0, 0.35, 16000)
            val v2 = SynthesisAndManipulation.createVowel("i", 124.0, 138.0, 280.0, 2250.0, 2890.0, 3600.0, 0.35, 16000)
            val v3 = SynthesisAndManipulation.createVowel("u", 138.0, 108.0, 310.0, 870.0, 2250.0, 3400.0, 0.40, 16000)
            val silence = FloatArray(1600) // 0.1s pause
            val combined = silence + v1.monoSamples() + silence + v2.monoSamples() + silence + v3.monoSamples() + silence
            val snd = SoundObject(
                id = "snd_sample_${System.nanoTime()}",
                name = "vowel_sequence_aiu",
                sampleRate = 16000,
                channels = listOf(combined),
                xmin = 0.0,
                xmax = combined.size / 16000.0
            )
            val tg = TextGridObject(
                id = "tg_sample_${System.nanoTime()}",
                name = "vowel_sequence_aiu",
                xmin = 0.0,
                xmax = snd.xmax,
                tiers = listOf(
                    IntervalTier(
                        name = "phones",
                        xmin = 0.0,
                        xmax = snd.xmax,
                        intervals = listOf(
                            TextInterval(0.0, 0.10, ""),
                            TextInterval(0.10, 0.45, "ɑ"),
                            TextInterval(0.45, 0.55, ""),
                            TextInterval(0.55, 0.90, "i"),
                            TextInterval(0.90, 1.00, ""),
                            TextInterval(1.00, 1.40, "u"),
                            TextInterval(1.40, snd.xmax, "")
                        )
                    ),
                    IntervalTier(
                        name = "words",
                        xmin = 0.0,
                        xmax = snd.xmax,
                        intervals = listOf(
                            TextInterval(0.0, 0.10, ""),
                            TextInterval(0.10, 1.40, "ɑ-i-u"),
                            TextInterval(1.40, snd.xmax, "")
                        )
                    )
                )
            )
            withContext(Dispatchers.Main) {
                _workspace.update { state ->
                    state.copy(
                        objects = state.objects + snd + tg,
                        selectedIds = setOf(snd.id, tg.id),
                        snackbarMessage = "Loaded sample /ɑ i u/ Sound + TextGrid"
                    )
                }
            }
        }
    }

    fun createSoundFromFormula(name: String, channels: Int, start: Double, end: Double, sampleRate: Int, formula: String) {
        runBusy("Generating Sound from formula...") {
            val snd = SynthesisAndManipulation.createFromFormula(name, channels, start, end, sampleRate, formula)
            withContext(Dispatchers.Main) { addAndSelectObject(snd) }
        }
    }

    fun createToneComplex(name: String, start: Double, end: Double, sampleRate: Int, firstHz: Double, stepHz: Double, maxHz: Double) {
        runBusy("Synthesizing Tone Complex...") {
            val snd = SynthesisAndManipulation.createToneComplex(name, start, end, sampleRate, firstHz, stepHz, maxHz)
            withContext(Dispatchers.Main) { addAndSelectObject(snd) }
        }
    }

    fun createVowel(name: String, f0Start: Double, f0End: Double, f1: Double, f2: Double, f3: Double, duration: Double) {
        runBusy("Synthesizing vowel /$name/...") {
            val snd = SynthesisAndManipulation.createVowel(name, f0Start, f0End, f1, f2, f3, 3500.0, duration)
            withContext(Dispatchers.Main) { addAndSelectObject(snd) }
        }
    }

    fun createTextGrid(name: String, xmin: Double, xmax: Double, tierNames: List<String>, pointTierNames: Set<String>) {
        val tg = TextGridObject.createFromSpecs(
            id = "tg_${System.nanoTime()}",
            name = name,
            xmin = xmin,
            xmax = xmax,
            tierNames = tierNames,
            pointTierNames = pointTierNames
        )
        addAndSelectObject(tg)
    }

    // ---- Playback ----

    fun playSelectedSound(tStart: Double? = null, tEnd: Double? = null) {
        val snd = selectedObjects().filterIsInstance<SoundObject>().firstOrNull()
            ?: _editor.value.sound ?: return
        if (isPlaying.value) {
            audioController.stopPlayback()
        } else {
            audioController.playSound(snd, tStart ?: snd.xmin, tEnd ?: snd.xmax)
        }
    }

    fun playSoundObject(snd: SoundObject, tStart: Double = snd.xmin, tEnd: Double = snd.xmax) {
        audioController.playSound(snd, tStart, tEnd)
    }

    fun stopPlayback() {
        audioController.stopPlayback()
    }

    // ---- Analysis Commands ----

    fun runToPitch(sound: SoundObject, timeStep: Double, floor: Double, ceiling: Double, cc: Boolean) {
        runBusy("Computing Pitch (${if (cc) "cc" else "ac"})...") {
            val method = if (cc) PitchAnalyzer.Method.CROSS_CORRELATION else PitchAnalyzer.Method.AUTOCORRELATION
            val pitch = PitchAnalyzer.analyze(sound, timeStep, floor, ceiling, method = method)
            withContext(Dispatchers.Main) { addAndSelectObject(pitch) }
        }
    }

    fun runToFormant(sound: SoundObject, timeStep: Double, maxFormants: Int, maxFreq: Double, winLen: Double, preEmph: Double) {
        runBusy("Computing Formant (Burg LPC)...") {
            val fmt = FormantAnalyzer.analyze(sound, timeStep, maxFormants, maxFreq, winLen, preEmph)
            withContext(Dispatchers.Main) { addAndSelectObject(fmt) }
        }
    }

    fun runToIntensity(sound: SoundObject, minPitch: Double, timeStep: Double) {
        runBusy("Computing Intensity...") {
            val obj = SpectralAnalyzer.toIntensity(sound, minPitch, timeStep)
            withContext(Dispatchers.Main) { addAndSelectObject(obj) }
        }
    }

    fun runToSpectrogram(sound: SoundObject, winLen: Double, maxFreq: Double, timeStep: Double, dynRange: Double) {
        runBusy("Computing Spectrogram...") {
            val obj = SpectralAnalyzer.toSpectrogram(sound, winLen, maxFreq, timeStep, dynamicRangeDb = dynRange)
            withContext(Dispatchers.Main) { addAndSelectObject(obj) }
        }
    }

    fun runToSpectrum(sound: SoundObject) {
        runBusy("Computing FFT Spectrum...") {
            val obj = SpectralAnalyzer.toSpectrum(sound)
            withContext(Dispatchers.Main) {
                addAndSelectObject(obj)
                _workspace.update { it.copy(inspectSpectrum = obj) }
            }
        }
    }

    fun runToLtas(sound: SoundObject) {
        runBusy("Computing LTAS...") {
            val obj = SpectralAnalyzer.toLtas(sound)
            withContext(Dispatchers.Main) { addAndSelectObject(obj) }
        }
    }

    fun runToHarmonicity(sound: SoundObject) {
        runBusy("Computing Harmonicity (HNR)...") {
            val obj = SpectralAnalyzer.toHarmonicity(sound, minimumPitchHz = preferences.value.pitchFloorHz)
            withContext(Dispatchers.Main) { addAndSelectObject(obj) }
        }
    }

    fun runToPointProcess(sound: SoundObject) {
        runBusy("Extracting Glottal Pulses...") {
            val p = PitchAnalyzer.analyze(sound, pitchFloor = preferences.value.pitchFloorHz, pitchCeiling = preferences.value.pitchCeilingHz)
            val pp = SpectralAnalyzer.toPointProcess(sound, p)
            withContext(Dispatchers.Main) { addAndSelectObject(pp) }
        }
    }

    fun runToMfccTable(sound: SoundObject) {
        runBusy("Extracting MFCC Table...") {
            val tbl = SpectralAnalyzer.toMfccTable(sound)
            withContext(Dispatchers.Main) {
                addAndSelectObject(tbl)
                _workspace.update { it.copy(inspectTable = tbl) }
            }
        }
    }

    fun runToManipulation(sound: SoundObject) {
        runBusy("Creating Manipulation object...") {
            val manip = SpectralAnalyzer.toManipulation(
                sound,
                pitchFloor = preferences.value.pitchFloorHz,
                pitchCeiling = preferences.value.pitchCeilingHz
            )
            withContext(Dispatchers.Main) { addAndSelectObject(manip) }
        }
    }

    // ---- Sound Modifications & Combinations ----

    fun applyScalePeak(sound: SoundObject, peak: Float) {
        replaceSoundObject(sound.scalePeak(peak))
        showMessage("Scaled peak to $peak")
    }

    fun applyFormulaToSound(sound: SoundObject, formula: String) {
        runBusy("Applying formula...") {
            val updated = SynthesisAndManipulation.applyFormula(sound, formula)
            withContext(Dispatchers.Main) { replaceSoundObject(updated) }
        }
    }

    fun applyResample(sound: SoundObject, newRate: Int) {
        runBusy("Resampling to $newRate Hz...") {
            val updated = sound.resample(newRate)
            withContext(Dispatchers.Main) { addAndSelectObject(updated) }
        }
    }

    fun modifyReverse(sound: SoundObject) {
        replaceSoundObject(sound.reverse())
        showMessage("Reversed '${sound.name}'")
    }

    fun modifyPreEmphasis(sound: SoundObject) {
        addAndSelectObject(sound.preEmphasis())
    }

    fun modifyDeEmphasis(sound: SoundObject) {
        addAndSelectObject(sound.deEmphasis())
    }

    fun modifyConvertToMono(sound: SoundObject) {
        addAndSelectObject(sound.convertToMono())
    }

    fun concatenateSelectedSounds() {
        val sounds = selectedObjects().filterIsInstance<SoundObject>()
        if (sounds.size < 2) return
        runBusy("Concatenating ${sounds.size} Sounds...") {
            val sr = sounds.first().sampleRate
            val aligned = sounds.map { if (it.sampleRate != sr) it.resample(sr) else it }
            val totalLen = aligned.sumOf { it.numSamples }
            val out = FloatArray(totalLen)
            var offset = 0
            for (s in aligned) {
                val m = s.monoSamples()
                m.copyInto(out, offset)
                offset += m.size
            }
            val chain = SoundObject(
                id = "snd_${System.nanoTime()}",
                name = "chain",
                sampleRate = sr,
                channels = listOf(out),
                xmin = 0.0,
                xmax = totalLen.toDouble() / sr
            )
            withContext(Dispatchers.Main) { addAndSelectObject(chain) }
        }
    }

    fun combineToStereo() {
        val sounds = selectedObjects().filterIsInstance<SoundObject>()
        if (sounds.size != 2) return
        val s0 = sounds[0]
        val s1 = if (sounds[1].sampleRate != s0.sampleRate) sounds[1].resample(s0.sampleRate) else sounds[1]
        val len = max(s0.numSamples, s1.numSamples)
        val m0 = s0.monoSamples()
        val m1 = s1.monoSamples()
        val ch0 = FloatArray(len) { if (it < m0.size) m0[it] else 0f }
        val ch1 = FloatArray(len) { if (it < m1.size) m1[it] else 0f }
        addAndSelectObject(
            SoundObject(
                id = "snd_${System.nanoTime()}",
                name = "${s0.name}_${s1.name}_stereo",
                sampleRate = s0.sampleRate,
                channels = listOf(ch0, ch1),
                xmin = 0.0,
                xmax = len.toDouble() / s0.sampleRate
            )
        )
    }

    // ---- Queries & Praat Info ----

    fun queryObjectSummary(obj: PraatObject) {
        val report = when (obj) {
            is SoundObject -> buildString {
                appendLine("=== Sound: ${obj.name} ===")
                appendLine("Channels: ${obj.numChannels} (${if (obj.numChannels == 1) "mono" else "stereo"})")
                appendLine("Sample rate: ${obj.sampleRate} Hz")
                appendLine("Samples: ${obj.numSamples}")
                appendLine("Time domain: ${fmt(obj.xmin)} to ${fmt(obj.xmax)} s (duration = ${fmt(obj.duration)} s)")
                appendLine("Peak amplitude: ${fmt(obj.peakAmplitude().toDouble(), 5)} Pa")
                appendLine("RMS amplitude: ${fmt(obj.rms(), 5)} Pa")
                appendLine("Mean intensity: ${fmt(obj.intensityDb(), 2)} dB SPL")
            }
            is PitchObject -> buildString {
                appendLine("=== Pitch: ${obj.name} ===")
                appendLine("Frames: ${obj.frames.size} (voiced: ${obj.countVoicedFrames()})")
                appendLine("Pitch floor / ceiling: ${obj.pitchFloor} / ${obj.pitchCeiling} Hz")
                appendLine("Mean F0: ${fmt(obj.mean(), 2)} Hz")
                appendLine("Median F0 (50% quantile): ${fmt(obj.quantile(0.5), 2)} Hz")
                appendLine("Min / Max F0: ${fmt(obj.minFreq(), 2)} / ${fmt(obj.maxFreq(), 2)} Hz")
                appendLine("Standard deviation: ${fmt(obj.stdDev(), 2)} Hz")
            }
            is FormantObject -> buildString {
                appendLine("=== Formant: ${obj.name} ===")
                appendLine("Frames: ${obj.frames.size} | Max formants: ${obj.maxFormants} | Ceiling: ${obj.maxFreqHz} Hz")
                for (f in 1..min(4, obj.maxFormants)) {
                    appendLine("F$f mean = ${fmt(obj.mean(f), 1)} Hz (SD = ${fmt(obj.stdDev(f), 1)} Hz)")
                }
            }
            is IntensityObject -> buildString {
                appendLine("=== Intensity: ${obj.name} ===")
                appendLine("Frames: ${obj.valuesDb.size}")
                appendLine("Mean: ${fmt(obj.mean(), 2)} dB SPL")
                appendLine("Min / Max: ${fmt(obj.minDb(), 2)} / ${fmt(obj.maxDb(), 2)} dB SPL")
            }
            is SpectrogramObject -> buildString {
                appendLine("=== Spectrogram: ${obj.name} ===")
                appendLine("Time frames: ${obj.numTimeFrames} (dt=${fmt(obj.dt, 4)} s)")
                appendLine("Frequency bins: ${obj.numFreqBins} (0 to ${fmt(obj.maxFreqHz, 1)} Hz, df=${fmt(obj.df, 1)} Hz)")
                appendLine("Window length: ${fmt(obj.windowLength, 4)} s | Dynamic range: ${fmt(obj.dynamicRangeDb, 1)} dB")
            }
            is SpectrumObject -> buildString {
                appendLine("=== Spectrum: ${obj.name} ===")
                appendLine("Frequency range: 0 to ${fmt(obj.xmax, 1)} Hz (${obj.numBins} bins, df=${fmt(obj.df, 2)} Hz)")
                appendLine("Center of gravity (power=2): ${fmt(obj.centerOfGravity(), 2)} Hz")
                appendLine("Standard deviation: ${fmt(obj.stdDev(), 2)} Hz")
                appendLine("Skewness: ${fmt(obj.skewness(), 3)}")
            }
            is LtasObject -> buildString {
                appendLine("=== Ltas: ${obj.name} ===")
                appendLine("Bands: ${obj.energiesDb.size} (bandwidth = ${obj.df} Hz)")
                appendLine("Mean spectral level: ${fmt(obj.mean(), 2)} dB")
            }
            is HarmonicityObject -> buildString {
                appendLine("=== Harmonicity (HNR): ${obj.name} ===")
                appendLine("Mean HNR (voiced): ${fmt(obj.mean(), 2)} dB")
            }
            is PointProcessObject -> buildString {
                appendLine("=== PointProcess: ${obj.name} ===")
                appendLine("Pulses: ${obj.points.size}")
                appendLine("Jitter (local): ${fmt(obj.jitterLocal() * 100, 3)}%")
                appendLine("Jitter (rap): ${fmt(obj.jitterRap() * 100, 3)}%")
                appendLine("Jitter (ppq5): ${fmt(obj.jitterPpq5() * 100, 3)}%")
            }
            is TextGridObject -> buildString {
                appendLine("=== TextGrid: ${obj.name} ===")
                appendLine("Duration: ${fmt(obj.duration)} s | Tiers: ${obj.tiers.size}")
                obj.tiers.forEachIndexed { idx, t ->
                    when (t) {
                        is IntervalTier -> {
                            val nonEmpty = t.intervals.count { it.text.isNotBlank() }
                            appendLine("  Tier ${idx + 1} [IntervalTier] '${t.name}': ${t.intervals.size} intervals ($nonEmpty labeled)")
                        }
                        is PointTier -> {
                            appendLine("  Tier ${idx + 1} [PointTier] '${t.name}': ${t.points.size} points")
                        }
                    }
                }
            }
            is ManipulationObject -> buildString {
                appendLine("=== Manipulation: ${obj.name} ===")
                appendLine("Source Sound: ${obj.sound.name} (${fmt(obj.sound.duration)} s)")
                appendLine("Pulses: ${obj.pulses.points.size} | Pitch points: ${obj.pitchPoints.size} | Duration points: ${obj.durationPoints.size}")
            }
            is TableObject -> buildString {
                appendLine("=== Table: ${obj.name} ===")
                appendLine("Columns (${obj.columns.size}): ${obj.columns.joinToString(", ")}")
                appendLine("Rows: ${obj.rows.size}")
            }
        }
        appendInfo(report)
    }

    fun generateVoiceReport(sound: SoundObject, tStart: Double = sound.xmin, tEnd: Double = sound.xmax) {
        runBusy("Computing Praat Voice Report...") {
            val prefs = preferences.value
            val pitch = PitchAnalyzer.analyze(sound, pitchFloor = prefs.pitchFloorHz, pitchCeiling = prefs.pitchCeilingHz)
            val report = SpectralAnalyzer.computeVoiceReport(sound, pitch, tStart, tEnd)
            withContext(Dispatchers.Main) {
                appendInfo(report)
                _workspace.update { it.copy(activeScreen = ActiveScreen.INFO) }
            }
        }
    }

    private fun appendInfo(text: String) {
        _workspace.update { state ->
            val combined = if (state.infoText.startsWith("Praat Studio ready")) text else "${state.infoText}\n$text"
            state.copy(infoText = combined)
        }
    }

    fun clearInfo() {
        _workspace.update { it.copy(infoText = "") }
    }

    // ---- Editor Opening & Editing ----

    fun viewAndEditSelected() {
        val sel = selectedObjects()
        val manip = sel.filterIsInstance<ManipulationObject>().firstOrNull()
        if (manip != null) {
            _workspace.update { it.copy(activeManipulationId = manip.id, activeScreen = ActiveScreen.MANIPULATION_EDITOR) }
            return
        }
        val tbl = sel.filterIsInstance<TableObject>().firstOrNull()
        if (tbl != null && sel.size == 1) {
            _workspace.update { it.copy(inspectTable = tbl, activeScreen = ActiveScreen.INFO) }
            return
        }
        val spec = sel.filterIsInstance<SpectrumObject>().firstOrNull()
        if (spec != null && sel.size == 1) {
            _workspace.update { it.copy(inspectSpectrum = spec, activeScreen = ActiveScreen.INFO) }
            return
        }

        val sound = sel.filterIsInstance<SoundObject>().firstOrNull()
            ?: _workspace.value.objects.filterIsInstance<SoundObject>().lastOrNull()
        val tg = sel.filterIsInstance<TextGridObject>().firstOrNull()

        if (sound == null && tg == null) {
            showMessage("Select a Sound, TextGrid, or Manipulation object first")
            return
        }

        val xmin = sound?.xmin ?: tg!!.xmin
        val xmax = sound?.xmax ?: tg!!.xmax
        zoomHistory.clear()
        _editor.value = EditorUiState(
            sound = sound,
            textGrid = tg,
            viewStart = xmin,
            viewEnd = xmax,
            selectionStart = xmin,
            selectionEnd = xmin,
            cursorTime = xmin,
            isComputingOverlays = sound != null
        )
        _workspace.update { it.copy(activeScreen = ActiveScreen.EDITOR) }
        if (sound != null) recomputeEditorOverlays(sound)
    }

    private fun recomputeEditorOverlays(sound: SoundObject) {
        viewModelScope.launch(Dispatchers.Default) {
            val prefs = preferences.value
            val spec = SpectralAnalyzer.toSpectrogram(
                sound = sound,
                windowLength = prefs.spectrogramWindowLengthSec,
                maximumFrequencyHz = prefs.spectrogramMaxFreqHz,
                dynamicRangeDb = prefs.spectrogramDynamicRangeDb
            )
            val pitch = PitchAnalyzer.analyze(
                sound = sound,
                pitchFloor = prefs.pitchFloorHz,
                pitchCeiling = prefs.pitchCeilingHz
            )
            val formant = FormantAnalyzer.analyze(
                sound = sound,
                maxNumberOfFormants = prefs.maxFormants,
                maximumFormantHz = prefs.maxFormantHz
            )
            val intensity = SpectralAnalyzer.toIntensity(sound, minimumPitchHz = prefs.pitchFloorHz)
            val pulses = SpectralAnalyzer.toPointProcess(sound, pitch)

            withContext(Dispatchers.Main) {
                _editor.update { st ->
                    if (st.sound?.id == sound.id) {
                        st.copy(
                            spectrogram = spec,
                            pitch = pitch,
                            formant = formant,
                            intensity = intensity,
                            pulses = pulses,
                            isComputingOverlays = false
                        )
                    } else st
                }
            }
        }
    }

    fun toggleOverlay(spectrogram: Boolean? = null, pitch: Boolean? = null, formants: Boolean? = null, intensity: Boolean? = null, pulses: Boolean? = null) {
        _editor.update { st ->
            st.copy(
                showSpectrogram = spectrogram ?: st.showSpectrogram,
                showPitch = pitch ?: st.showPitch,
                showFormants = formants ?: st.showFormants,
                showIntensity = intensity ?: st.showIntensity,
                showPulses = pulses ?: st.showPulses
            )
        }
    }

    fun setEditorCursorOrSelection(start: Double, end: Double) {
        val st = _editor.value
        val xmin = st.sound?.xmin ?: st.textGrid?.xmin ?: 0.0
        val xmax = st.sound?.xmax ?: st.textGrid?.xmax ?: 1.0
        val a = min(start, end).coerceIn(xmin, xmax)
        val b = max(start, end).coerceIn(xmin, xmax)
        _editor.update {
            it.copy(
                selectionStart = a,
                selectionEnd = b,
                cursorTime = a
            )
        }
    }

    fun zoomEditor(mode: String) {
        val st = _editor.value
        val fullMin = st.sound?.xmin ?: st.textGrid?.xmin ?: 0.0
        val fullMax = st.sound?.xmax ?: st.textGrid?.xmax ?: 1.0
        val span = (st.viewEnd - st.viewStart).coerceAtLeast(1e-4)
        val mid = 0.5 * (st.viewStart + st.viewEnd)

        if (mode != "bak") {
            zoomHistory.add(st.viewStart to st.viewEnd)
            if (zoomHistory.size > 20) zoomHistory.removeAt(0)
        }

        val (nextStart, nextEnd) = when (mode) {
            "all" -> fullMin to fullMax
            "in" -> {
                val half = max(0.005, span * 0.25)
                val center = if (st.cursorTime in st.viewStart..st.viewEnd) st.cursorTime else mid
                (center - half).coerceAtLeast(fullMin) to (center + half).coerceAtMost(fullMax)
            }
            "out" -> {
                val half = span
                val s = (mid - half).coerceAtLeast(fullMin)
                val e = (mid + half).coerceAtMost(fullMax)
                s to e
            }
            "sel" -> {
                if (st.selectionEnd - st.selectionStart > 1e-4) {
                    st.selectionStart to st.selectionEnd
                } else {
                    st.viewStart to st.viewEnd
                }
            }
            "bak" -> {
                if (zoomHistory.isNotEmpty()) zoomHistory.removeAt(zoomHistory.lastIndex)
                else st.viewStart to st.viewEnd
            }
            else -> st.viewStart to st.viewEnd
        }

        if (nextEnd - nextStart > 1e-4) {
            _editor.update { it.copy(viewStart = nextStart, viewEnd = nextEnd) }
        }
    }

    fun panAndZoomEditor(newStart: Double, newEnd: Double) {
        val st = _editor.value
        val fullMin = st.sound?.xmin ?: st.textGrid?.xmin ?: 0.0
        val fullMax = st.sound?.xmax ?: st.textGrid?.xmax ?: 1.0
        val clampedStart = newStart.coerceIn(fullMin, fullMax - 0.002)
        val clampedEnd = newEnd.coerceIn(clampedStart + 0.002, fullMax)
        _editor.update { it.copy(viewStart = clampedStart, viewEnd = clampedEnd) }
    }

    fun moveCursorToNearestZeroCrossing() {
        val st = _editor.value
        val snd = st.sound ?: return
        val zc = snd.nearestZeroCrossing(st.cursorTime)
        _editor.update { it.copy(cursorTime = zc, selectionStart = zc, selectionEnd = zc) }
    }

    private fun pushEditorUndo() {
        _editor.update { st ->
            val nextUndo = (st.undoStack + (st.sound to st.textGrid)).takeLast(25)
            st.copy(undoStack = nextUndo, redoStack = emptyList())
        }
    }

    fun editorUndo() {
        val st = _editor.value
        if (st.undoStack.isEmpty()) return
        val prev = st.undoStack.last()
        _editor.update {
            it.copy(
                sound = prev.first,
                textGrid = prev.second,
                undoStack = it.undoStack.dropLast(1),
                redoStack = it.redoStack + (it.sound to it.textGrid)
            )
        }
        syncEditorObjectsToWorkspace()
    }

    fun editorRedo() {
        val st = _editor.value
        if (st.redoStack.isEmpty()) return
        val next = st.redoStack.last()
        _editor.update {
            it.copy(
                sound = next.first,
                textGrid = next.second,
                redoStack = it.redoStack.dropLast(1),
                undoStack = it.undoStack + (it.sound to it.textGrid)
            )
        }
        syncEditorObjectsToWorkspace()
    }

    private fun syncEditorObjectsToWorkspace() {
        val st = _editor.value
        _workspace.update { ws ->
            ws.copy(
                objects = ws.objects.map { obj ->
                    when {
                        st.sound != null && obj.id == st.sound.id -> st.sound
                        st.textGrid != null && obj.id == st.textGrid.id -> st.textGrid
                        else -> obj
                    }
                }
            )
        }
    }

    // Editor Sound operations
    fun editorExtractSelection() {
        val st = _editor.value
        val snd = st.sound ?: return
        if (st.selectionEnd - st.selectionStart < 1e-4) return
        val extracted = snd.extractPart(st.selectionStart, st.selectionEnd, "${snd.name}_sel")
        _workspace.update { it.copy(objects = it.objects + extracted, snackbarMessage = "Extracted '${extracted.name}' to Objects") }
    }

    fun editorCopySelection() {
        val st = _editor.value
        val snd = st.sound ?: return
        if (st.selectionEnd - st.selectionStart < 1e-4) return
        val clip = snd.extractPart(st.selectionStart, st.selectionEnd, "clipboard")
        _editor.update { it.copy(clipboardSound = clip) }
        showMessage("Copied selection")
    }

    fun editorCutSelection() {
        val st = _editor.value
        val snd = st.sound ?: return
        if (st.selectionEnd - st.selectionStart < 1e-4) return
        pushEditorUndo()
        val (updated, clip) = snd.cutPart(st.selectionStart, st.selectionEnd)
        _editor.update {
            it.copy(
                sound = updated,
                clipboardSound = clip,
                cursorTime = st.selectionStart.coerceIn(updated.xmin, updated.xmax),
                selectionStart = st.selectionStart.coerceIn(updated.xmin, updated.xmax),
                selectionEnd = st.selectionStart.coerceIn(updated.xmin, updated.xmax),
                viewStart = it.viewStart.coerceIn(updated.xmin, updated.xmax),
                viewEnd = it.viewEnd.coerceIn(updated.xmin + 0.01, updated.xmax)
            )
        }
        syncEditorObjectsToWorkspace()
        recomputeEditorOverlays(updated)
    }

    fun editorPasteAtCursor() {
        val st = _editor.value
        val snd = st.sound ?: return
        val clip = st.clipboardSound ?: return
        pushEditorUndo()
        val updated = snd.insertPartAt(st.cursorTime, clip)
        _editor.update {
            it.copy(
                sound = updated,
                viewEnd = updated.xmax.coerceAtMost(max(it.viewEnd, updated.xmax))
            )
        }
        syncEditorObjectsToWorkspace()
        recomputeEditorOverlays(updated)
    }

    fun editorSetSelectionToZero() {
        val st = _editor.value
        val snd = st.sound ?: return
        if (st.selectionEnd - st.selectionStart < 1e-4) return
        pushEditorUndo()
        val updated = snd.setPartToZero(st.selectionStart, st.selectionEnd)
        _editor.update { it.copy(sound = updated) }
        syncEditorObjectsToWorkspace()
        recomputeEditorOverlays(updated)
    }

    // Editor TextGrid operations
    fun selectEditorTier(index: Int) {
        _editor.update { it.copy(activeTierIndex = index) }
    }

    fun insertBoundaryAtCursor() {
        val st = _editor.value
        val tg = st.textGrid ?: return
        pushEditorUndo()
        val updated = tg.insertBoundary(st.activeTierIndex, st.cursorTime)
        _editor.update { it.copy(textGrid = updated) }
        syncEditorObjectsToWorkspace()
    }

    fun removeBoundaryNearCursor() {
        val st = _editor.value
        val tg = st.textGrid ?: return
        val tol = (st.viewEnd - st.viewStart) * 0.08
        pushEditorUndo()
        val updated = tg.removeBoundaryNear(st.activeTierIndex, st.cursorTime, tol)
        _editor.update { it.copy(textGrid = updated) }
        syncEditorObjectsToWorkspace()
    }

    fun startEditingInterval(tierIndex: Int, time: Double) {
        val tg = _editor.value.textGrid ?: return
        val tier = tg.tiers.getOrNull(tierIndex)
        when (tier) {
            is IntervalTier -> {
                val found = tg.intervalAt(tierIndex, time) ?: return
                _editor.update {
                    it.copy(
                        activeTierIndex = tierIndex,
                        editingInterval = tierIndex to found.first,
                        editingPoint = null,
                        selectionStart = found.second.xmin,
                        selectionEnd = found.second.xmax,
                        cursorTime = found.second.xmin
                    )
                }
            }
            is PointTier -> {
                val tol = (_editor.value.viewEnd - _editor.value.viewStart) * 0.05
                val idx = tier.points.indexOfFirst { kotlin.math.abs(it.time - time) <= tol }
                if (idx >= 0) {
                    _editor.update {
                        it.copy(
                            activeTierIndex = tierIndex,
                            editingPoint = tierIndex to idx,
                            editingInterval = null,
                            cursorTime = tier.points[idx].time
                        )
                    }
                }
            }
            null -> {}
        }
    }

    fun dismissInlineLabelEditor() {
        _editor.update { it.copy(editingInterval = null, editingPoint = null) }
    }

    fun updateIntervalOrPointLabel(newText: String) {
        val st = _editor.value
        val tg = st.textGrid ?: return
        pushEditorUndo()
        val updated = when {
            st.editingInterval != null -> tg.setIntervalText(st.editingInterval.first, st.editingInterval.second, newText)
            st.editingPoint != null -> tg.setPointMark(st.editingPoint.first, st.editingPoint.second, newText)
            else -> tg
        }
        _editor.update { it.copy(textGrid = updated, editingInterval = null, editingPoint = null) }
        syncEditorObjectsToWorkspace()
    }

    fun addTierToEditorTextGrid(name: String, isPointTier: Boolean) {
        val st = _editor.value
        val tg = st.textGrid ?: return
        pushEditorUndo()
        val updated = tg.addTier(name.ifBlank { "tier_${tg.tiers.size + 1}" }, isPointTier)
        _editor.update { it.copy(textGrid = updated, activeTierIndex = updated.tiers.lastIndex) }
        syncEditorObjectsToWorkspace()
    }

    fun removeCurrentTierFromEditorTextGrid() {
        val st = _editor.value
        val tg = st.textGrid ?: return
        if (tg.tiers.size <= 1) {
            showMessage("TextGrid must contain at least one tier")
            return
        }
        pushEditorUndo()
        val updated = tg.removeTier(st.activeTierIndex)
        _editor.update {
            it.copy(
                textGrid = updated,
                activeTierIndex = st.activeTierIndex.coerceIn(0, updated.tiers.lastIndex)
            )
        }
        syncEditorObjectsToWorkspace()
    }

    // ---- Manipulation Editor ----

    fun activeManipulation(): ManipulationObject? {
        val id = _workspace.value.activeManipulationId ?: return null
        return _workspace.value.objects.filterIsInstance<ManipulationObject>().firstOrNull { it.id == id }
    }

    fun updateManipulation(updated: ManipulationObject) {
        _workspace.update { ws ->
            ws.copy(objects = ws.objects.map { if (it.id == updated.id) updated else it })
        }
    }

    fun publishManipulationResynthesis(manip: ManipulationObject) {
        runBusy("Resynthesizing via TD-PSOLA...") {
            val resynth = SynthesisAndManipulation.resynthesizeOverlapAdd(manip)
            withContext(Dispatchers.Main) {
                addAndSelectObject(resynth)
                _workspace.update {
                    it.copy(
                        activeScreen = ActiveScreen.OBJECTS,
                        snackbarMessage = "Published '${resynth.name}'"
                    )
                }
            }
        }
    }

    // ---- Picture ----

    fun drawObjectToPicture(obj: PraatObject, speckle: Boolean = false) {
        val cmds = _workspace.value.pictureCommands.toMutableList()
        if (cmds.none { it is PictureCommand.DrawInnerBox }) {
            cmds.add(PictureCommand.DrawInnerBox)
        }
        when (obj) {
            is SoundObject -> cmds.add(PictureCommand.DrawSound(obj))
            is PitchObject -> cmds.add(PictureCommand.DrawPitch(obj, obj.pitchFloor, obj.pitchCeiling, speckle))
            is FormantObject -> cmds.add(PictureCommand.DrawFormants(obj, obj.maxFreqHz))
            is IntensityObject -> cmds.add(PictureCommand.DrawIntensity(obj))
            is SpectrumObject -> cmds.add(PictureCommand.DrawSpectrum(obj, obj.xmax))
            is TextGridObject -> cmds.add(PictureCommand.DrawTextGrid(obj))
            else -> {
                showMessage("${obj.typeLabel} is not directly drawable to Picture")
                return
            }
        }
        if (cmds.none { it is PictureCommand.TextTop }) {
            cmds.add(PictureCommand.TextTop(obj.name))
        }
        cmds.add(PictureCommand.MarksBottom(0.1, "Time (s)"))
        _workspace.update {
            it.copy(
                pictureCommands = cmds,
                activeScreen = ActiveScreen.PICTURE
            )
        }
    }

    fun erasePicture() {
        _workspace.update { it.copy(pictureCommands = emptyList()) }
    }

    fun addPictureTitle(title: String) {
        val filtered = _workspace.value.pictureCommands.filterNot { it is PictureCommand.TextTop }
        _workspace.update {
            it.copy(pictureCommands = filtered + PictureCommand.TextTop(title))
        }
    }

    // ---- Scripting ----

    fun updateScriptCode(code: String) {
        _workspace.update { it.copy(scriptCode = code) }
    }

    fun runCurrentScript() {
        val code = _workspace.value.scriptCode
        runBusy("Running Praat script...") {
            val result = PraatScriptEngine.run(
                script = code,
                initialObjects = _workspace.value.objects,
                initialSelectedIds = _workspace.value.selectedIds
            )
            withContext(Dispatchers.Main) {
                _workspace.update { st ->
                    val updatedObjs = st.objects + result.createdObjects
                    val updatedPic = if (result.pictureCommands.isNotEmpty()) result.pictureCommands else st.pictureCommands
                    st.copy(
                        objects = updatedObjs,
                        selectedIds = result.createdObjects.lastOrNull()?.let { setOf(it.id) } ?: st.selectedIds,
                        pictureCommands = updatedPic,
                        infoText = result.infoLog,
                        snackbarMessage = result.errorMessage ?: "Script completed (${result.createdObjects.size} created)"
                    )
                }
            }
        }
    }

    // ---- Preferences ----

    fun updatePreferences(transform: (PraatPreferences) -> PraatPreferences) {
        viewModelScope.launch {
            settingsStore.update(transform)
        }
    }

    // ---- File Import / Export via SAF ----

    fun importFileFromUri(context: Context, uri: Uri) {
        runBusy("Reading file...") {
            try {
                val fileName = resolveFileName(context, uri)
                val lower = fileName.lowercase(Locale.US)
                when {
                    lower.endsWith(".wav") -> {
                        val sound = context.contentResolver.openInputStream(uri)?.use {
                            WavCodec.readWav(it, fileName)
                        } ?: throw IllegalStateException("Cannot open input stream")
                        withContext(Dispatchers.Main) {
                            addAndSelectObject(sound)
                            showMessage("Opened Sound '${sound.name}'")
                        }
                    }
                    lower.endsWith(".textgrid") -> {
                        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: throw IllegalStateException("Cannot open TextGrid stream")
                        val tg = TextGridCodec.parse(text, fileName)
                        withContext(Dispatchers.Main) {
                            addAndSelectObject(tg)
                            showMessage("Opened TextGrid '${tg.name}'")
                        }
                    }
                    lower.endsWith(".praat") || lower.endsWith(".txt") -> {
                        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: throw IllegalStateException("Cannot open script stream")
                        withContext(Dispatchers.Main) {
                            _workspace.update {
                                it.copy(
                                    scriptCode = text,
                                    activeScreen = ActiveScreen.SCRIPT,
                                    snackbarMessage = "Loaded script '$fileName'"
                                )
                            }
                        }
                    }
                    else -> {
                        // Try WAV first, fallback to TextGrid
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: throw IllegalStateException("Cannot read file")
                        val imported: PraatObject = if (bytes.size >= 12 && String(bytes, 0, 4) == "RIFF") {
                            WavCodec.readWav(bytes.inputStream(), fileName)
                        } else {
                            TextGridCodec.parse(String(bytes, Charsets.UTF_8), fileName)
                        }
                        withContext(Dispatchers.Main) {
                            addAndSelectObject(imported)
                            showMessage("Imported '${imported.name}'")
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showMessage("Import failed: ${e.message}")
                }
            }
        }
    }

    fun exportSelectedWav(context: Context, uri: Uri) {
        val snd = selectedObjects().filterIsInstance<SoundObject>().firstOrNull() ?: _editor.value.sound ?: return
        runBusy("Writing WAV...") {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    WavCodec.writeWav16(snd, out)
                }
                withContext(Dispatchers.Main) { showMessage("Saved ${snd.name}.wav") }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { showMessage("Save failed: ${e.message}") }
            }
        }
    }

    fun exportSelectedTextGrid(context: Context, uri: Uri) {
        val tg = selectedObjects().filterIsInstance<TextGridObject>().firstOrNull() ?: _editor.value.textGrid ?: return
        runBusy("Writing TextGrid...") {
            try {
                val serialized = TextGridCodec.serializeLong(tg)
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(serialized) }
                withContext(Dispatchers.Main) { showMessage("Saved ${tg.name}.TextGrid") }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { showMessage("Save failed: ${e.message}") }
            }
        }
    }

    fun exportPicturePng(context: Context, uri: Uri) {
        val cmds = _workspace.value.pictureCommands
        if (cmds.isEmpty()) return
        runBusy("Rendering PNG...") {
            try {
                val bmp = PictureRenderer.renderToBitmap(cmds)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                bmp.recycle()
                withContext(Dispatchers.Main) { showMessage("Exported Picture PNG") }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { showMessage("Export failed: ${e.message}") }
            }
        }
    }

    fun exportPicturePdf(context: Context, uri: Uri) {
        val cmds = _workspace.value.pictureCommands
        if (cmds.isEmpty()) return
        runBusy("Rendering PDF...") {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    PictureRenderer.writePdf(cmds, out)
                }
                withContext(Dispatchers.Main) { showMessage("Exported Picture PDF") }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { showMessage("Export failed: ${e.message}") }
            }
        }
    }

    fun exportInfoText(context: Context, uri: Uri) {
        val text = _workspace.value.inspectTable?.toTsvString() ?: _workspace.value.infoText
        viewModelScope.launch(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(text) }
                withContext(Dispatchers.Main) { showMessage("Exported text report") }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { showMessage("Export failed: ${e.message}") }
            }
        }
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) return cursor.getString(idx) ?: "file"
        }
        return uri.lastPathSegment ?: "file"
    }

    private fun runBusy(label: String, block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.Default) {
            withContext(Dispatchers.Main) {
                _workspace.update { it.copy(isBusy = true, busyMessage = label) }
            }
            try {
                block()
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showMessage(e.message ?: "Operation failed")
                }
            } finally {
                withContext(Dispatchers.Main) {
                    _workspace.update { it.copy(isBusy = false, busyMessage = "") }
                }
            }
        }
    }

    private fun fmt(v: Double, dec: Int = 3): String =
        if (!v.isFinite()) "--undefined--" else String.format(Locale.US, "%.${dec}f", v)

    override fun onCleared() {
        super.onCleared()
        audioController.release()
    }
}
