package com.example.io

import com.example.model.SoundObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

object WavCodec {

    fun readWav(input: InputStream, name: String = "sound"): SoundObject {
        val bytes = input.readBytes()
        require(bytes.size >= 44) { "File too small to be a valid RIFF WAV file" }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        require(riff == "RIFF" && wave == "WAVE") { "Not a valid RIFF/WAVE header" }

        var audioFormat = 1
        var numChannels = 1
        var sampleRate = 44100
        var bitsPerSample = 16
        var dataOffset = -1
        var dataSize = 0

        var pos = 12
        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = buf.getInt(pos + 4)
            val payloadStart = pos + 8
            if (chunkId == "fmt " && payloadStart + 16 <= bytes.size) {
                audioFormat = buf.getShort(payloadStart).toInt() and 0xFFFF
                numChannels = buf.getShort(payloadStart + 2).toInt() and 0xFFFF
                sampleRate = buf.getInt(payloadStart + 4)
                bitsPerSample = buf.getShort(payloadStart + 14).toInt() and 0xFFFF
                if (audioFormat == 0xFFFE && chunkSize >= 40 && payloadStart + 26 <= bytes.size) {
                    audioFormat = buf.getShort(payloadStart + 24).toInt() and 0xFFFF
                }
            } else if (chunkId == "data") {
                dataOffset = payloadStart
                dataSize = min(chunkSize.coerceAtLeast(0), bytes.size - payloadStart)
                break
            }
            val padded = if (chunkSize % 2 == 1) chunkSize + 1 else chunkSize
            pos = payloadStart + maxOf(0, padded)
        }

        require(dataOffset >= 0 && dataSize > 0) { "WAV file contains no audio data chunk" }
        require(numChannels in 1..8) { "Unsupported channel count: $numChannels" }

        val bytesPerSample = (bitsPerSample / 8).coerceAtLeast(1)
        val frameStride = bytesPerSample * numChannels
        val numFrames = dataSize / frameStride
        val channels = List(numChannels) { FloatArray(numFrames) }

        var cursor = dataOffset
        for (f in 0 until numFrames) {
            for (c in 0 until numChannels) {
                val sample = when {
                    audioFormat == 3 && bitsPerSample == 32 -> {
                        buf.getFloat(cursor).coerceIn(-1f, 1f)
                    }
                    bitsPerSample == 8 -> {
                        ((bytes[cursor].toInt() and 0xFF) - 128) / 128f
                    }
                    bitsPerSample == 16 -> {
                        buf.getShort(cursor).toFloat() / 32768f
                    }
                    bitsPerSample == 24 -> {
                        val b0 = bytes[cursor].toInt() and 0xFF
                        val b1 = bytes[cursor + 1].toInt() and 0xFF
                        val b2 = bytes[cursor + 2].toInt() // signed MSB
                        val v = (b2 shl 16) or (b1 shl 8) or b0
                        v.toFloat() / 8388608f
                    }
                    bitsPerSample == 32 -> {
                        buf.getInt(cursor).toFloat() / 2147483648f
                    }
                    else -> throw IllegalArgumentException("Unsupported WAV bit depth: $bitsPerSample")
                }
                channels[c][f] = sample
                cursor += bytesPerSample
            }
        }

        return SoundObject(
            id = "snd_${System.nanoTime()}",
            name = name.removeSuffix(".wav").removeSuffix(".WAV").ifBlank { "sound" },
            sampleRate = sampleRate,
            channels = channels,
            xmin = 0.0,
            xmax = numFrames.toDouble() / sampleRate
        )
    }

    fun writeWav16(sound: SoundObject, output: OutputStream) {
        val numChannels = sound.numChannels.coerceAtLeast(1)
        val numFrames = sound.numSamples
        val bytesPerSample = 2
        val dataSize = numFrames * numChannels * bytesPerSample
        val byteRate = sound.sampleRate * numChannels * bytesPerSample
        val blockAlign = numChannels * bytesPerSample

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM fmt chunk size
            putShort(1.toShort()) // PCM
            putShort(numChannels.toShort())
            putInt(sound.sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(16.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }
        output.write(header.array())

        val frameBuf = ByteBuffer.allocate(min(4096, numFrames) * blockAlign).order(ByteOrder.LITTLE_ENDIAN)
        for (f in 0 until numFrames) {
            if (frameBuf.remaining() < blockAlign) {
                output.write(frameBuf.array(), 0, frameBuf.position())
                frameBuf.clear()
            }
            for (c in 0 until numChannels) {
                val sample = sound.channels[c][f].coerceIn(-1f, 1f)
                val pcm = (sample * 32767f).toInt().toShort()
                frameBuf.putShort(pcm)
            }
        }
        if (frameBuf.position() > 0) {
            output.write(frameBuf.array(), 0, frameBuf.position())
        }
        output.flush()
    }

    fun toWavByteArray(sound: SoundObject): ByteArray =
        ByteArrayOutputStream().also { writeWav16(sound, it) }.toByteArray()
}
