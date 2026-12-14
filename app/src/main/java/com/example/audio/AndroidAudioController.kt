package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import com.example.model.SoundObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class RecorderTelemetry(
    val isRecording: Boolean = false,
    val sampleRate: Int = 44100,
    val isStereo: Boolean = false,
    val recordedDurationSec: Double = 0.0,
    val peakLevel: Float = 0f,
    val rmsDb: Float = -60f,
    val isClipping: Boolean = false,
    val liveScopeSamples: FloatArray = FloatArray(128),
    val errorMessage: String? = null
)

class AndroidAudioController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _recorderTelemetry = MutableStateFlow(RecorderTelemetry())
    val recorderTelemetry: StateFlow<RecorderTelemetry> = _recorderTelemetry.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _playbackTimeSec = MutableStateFlow<Double?>(null)
    val playbackTimeSec: StateFlow<Double?> = _playbackTimeSec.asStateFlow()

    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private val capturedChunks = mutableListOf<ShortArray>()
    private var captureSampleRate = 44100
    private var captureStereo = false

    private var playbackJob: Job? = null
    private var audioTrack: AudioTrack? = null

    @SuppressLint("MissingPermission")
    fun startRecording(sampleRate: Int = 44100, stereo: Boolean = false) {
        stopRecordingInternal(discard = true)
        captureSampleRate = sampleRate
        captureStereo = stereo

        val channelConfig = if (stereo) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) {
            _recorderTelemetry.value = RecorderTelemetry(errorMessage = "AudioRecord not supported at $sampleRate Hz")
            return
        }
        val bufSize = max(minBuf * 2, 4096)

        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                AudioFormat.ENCODING_PCM_16BIT,
                bufSize
            )
        } catch (e: SecurityException) {
            _recorderTelemetry.value = RecorderTelemetry(errorMessage = "Microphone permission is required")
            return
        } catch (e: Exception) {
            _recorderTelemetry.value = RecorderTelemetry(errorMessage = e.message ?: "Failed to initialize microphone")
            return
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            _recorderTelemetry.value = RecorderTelemetry(errorMessage = "Unable to initialize AudioRecord")
            return
        }

        audioRecord = record
        synchronized(capturedChunks) { capturedChunks.clear() }

        try {
            record.startRecording()
        } catch (e: Exception) {
            record.release()
            audioRecord = null
            _recorderTelemetry.value = RecorderTelemetry(errorMessage = e.message ?: "Recording start failed")
            return
        }

        _recorderTelemetry.value = RecorderTelemetry(
            isRecording = true,
            sampleRate = sampleRate,
            isStereo = stereo
        )

        recordJob = scope.launch(Dispatchers.IO) {
            val readBuf = ShortArray(1024)
            var totalSamplesPerChannel = 0L
            val channelCount = if (stereo) 2 else 1
            val scopePreview = FloatArray(128)
            var scopeCursor = 0

            while (isActive && audioRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                val read = record.read(readBuf, 0, readBuf.size)
                if (read > 0) {
                    val copy = readBuf.copyOf(read)
                    synchronized(capturedChunks) { capturedChunks.add(copy) }
                    totalSamplesPerChannel += read / channelCount

                    var peak = 0f
                    var sumSq = 0.0
                    val step = max(1, read / 32)
                    for (i in 0 until read) {
                        val norm = copy[i] / 32768f
                        val a = abs(norm)
                        if (a > peak) peak = a
                        sumSq += norm * norm
                        if (i % step == 0) {
                            scopePreview[scopeCursor] = norm
                            scopeCursor = (scopeCursor + 1) % scopePreview.size
                        }
                    }
                    val rms = sqrt(sumSq / read).toFloat()
                    val db = if (rms > 1e-6f) (20f * log10(rms)).coerceIn(-60f, 0f) else -60f

                    // Linearize ring buffer for oscilloscope
                    val orderedScope = FloatArray(scopePreview.size) { idx ->
                        scopePreview[(scopeCursor + idx) % scopePreview.size]
                    }

                    _recorderTelemetry.value = RecorderTelemetry(
                        isRecording = true,
                        sampleRate = sampleRate,
                        isStereo = stereo,
                        recordedDurationSec = totalSamplesPerChannel.toDouble() / sampleRate,
                        peakLevel = peak,
                        rmsDb = db,
                        isClipping = peak >= 0.98f,
                        liveScopeSamples = orderedScope
                    )
                }
            }
        }
    }

    fun stopRecordingAndBuildSound(name: String): SoundObject? {
        val telemetry = _recorderTelemetry.value
        stopRecordingInternal(discard = false)

        val chunks: List<ShortArray>
        synchronized(capturedChunks) {
            chunks = capturedChunks.toList()
            capturedChunks.clear()
        }
        val totalShorts = chunks.sumOf { it.size }
        if (totalShorts == 0) return null

        val channels: List<FloatArray> = if (!captureStereo) {
            val mono = FloatArray(totalShorts)
            var offset = 0
            for (c in chunks) {
                for (i in c.indices) {
                    mono[offset++] = c[i] / 32768f
                }
            }
            listOf(mono)
        } else {
            val frames = totalShorts / 2
            val left = FloatArray(frames)
            val right = FloatArray(frames)
            var frameIdx = 0
            var isLeft = true
            for (c in chunks) {
                for (i in c.indices) {
                    val v = c[i] / 32768f
                    if (isLeft) {
                        if (frameIdx < frames) left[frameIdx] = v
                    } else {
                        if (frameIdx < frames) right[frameIdx] = v
                        frameIdx++
                    }
                    isLeft = !isLeft
                }
            }
            listOf(left, right)
        }

        val dur = (channels.firstOrNull()?.size ?: 0).toDouble() / telemetry.sampleRate
        return SoundObject(
            id = "rec_${System.nanoTime()}",
            name = name.ifBlank { "recorded_sound" },
            sampleRate = telemetry.sampleRate,
            channels = channels,
            xmin = 0.0,
            xmax = dur
        )
    }

    fun cancelRecording() {
        stopRecordingInternal(discard = true)
    }

    private fun stopRecordingInternal(discard: Boolean) {
        recordJob?.cancel()
        recordJob = null
        try {
            audioRecord?.let {
                if (it.recordingState == AudioRecord.RECORDSTATE_RECORDING) it.stop()
                it.release()
            }
        } catch (_: Exception) {
        }
        audioRecord = null
        if (discard) {
            synchronized(capturedChunks) { capturedChunks.clear() }
        }
        _recorderTelemetry.value = RecorderTelemetry(isRecording = false, sampleRate = captureSampleRate, isStereo = captureStereo)
    }

    fun playSound(sound: SoundObject, startTime: Double = sound.xmin, endTime: Double = sound.xmax) {
        stopPlayback()
        if (sound.numSamples == 0 || sound.sampleRate <= 0) return

        val s0 = sound.timeToSampleIndex(min(startTime, endTime))
        val s1 = sound.timeToSampleIndex(max(startTime, endTime))
        val frameCount = max(1, s1 - s0 + 1)
        val actualStartTime = sound.sampleIndexToTime(s0)
        val totalPlaySec = frameCount.toDouble() / sound.sampleRate

        val mono = sound.monoSamples()
        val pcm = ShortArray(frameCount) { i ->
            val v = mono[(s0 + i).coerceIn(0, mono.lastIndex)]
            (v.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
        }

        val minBuf = AudioTrack.getMinBufferSize(
            sound.sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sound.sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(max(minBuf, 4096))
                .build()
        } catch (_: Exception) {
            null
        } ?: return

        audioTrack = track
        _isPlaying.value = true
        _playbackTimeSec.value = actualStartTime

        playbackJob = scope.launch(Dispatchers.IO) {
            val wallStart = System.nanoTime()
            val tickerJob = launch(Dispatchers.Main) {
                while (isActive && _isPlaying.value) {
                    val elapsed = (System.nanoTime() - wallStart) / 1_000_000_000.0
                    if (elapsed >= totalPlaySec) break
                    _playbackTimeSec.value = actualStartTime + elapsed
                    delay(16L)
                }
            }
            try {
                track.play()
                var offset = 0
                val chunkSize = 2048
                while (isActive && offset < pcm.size) {
                    val toWrite = min(chunkSize, pcm.size - offset)
                    val written = track.write(pcm, offset, toWrite)
                    if (written <= 0) break
                    offset += written
                }
                val remainingMs = ((totalPlaySec * 1000.0) - ((System.nanoTime() - wallStart) / 1_000_000.0)).toLong()
                if (remainingMs > 0) delay(remainingMs)
            } catch (_: Exception) {
            } finally {
                tickerJob.cancel()
                stopPlayback()
            }
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        try {
            audioTrack?.let {
                if (it.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    it.pause()
                    it.flush()
                }
                it.release()
            }
        } catch (_: Exception) {
        }
        audioTrack = null
        _isPlaying.value = false
        _playbackTimeSec.value = null
    }

    fun release() {
        stopRecordingInternal(discard = true)
        stopPlayback()
    }
}
