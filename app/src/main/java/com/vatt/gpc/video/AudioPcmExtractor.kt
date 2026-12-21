package com.vatt.gpc.video

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class ExtractedAudioPcm(
    val pcm16MonoSamples: ShortArray,
    val sampleRateHz: Int,
    val durationMs: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExtractedAudioPcm) return false
        return sampleRateHz == other.sampleRateHz && durationMs == other.durationMs &&
            pcm16MonoSamples.contentEquals(other.pcm16MonoSamples)
    }
    override fun hashCode(): Int {
        var result = pcm16MonoSamples.contentHashCode()
        result = 31 * result + sampleRateHz
        result = 31 * result + durationMs.hashCode()
        return result
    }
}

class AudioPcmExtractor(private val context: Context) {
    fun extractMono16k(uri: Uri, maxDurationMs: Long = 10 * 60 * 1000L): ExtractedAudioPcm {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrack = -1
            var inputFormat: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = index
                    inputFormat = format
                    break
                }
            }
            require(audioTrack >= 0 && inputFormat != null) { "Video không có track âm thanh." }
            extractor.selectTrack(audioTrack)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            val sourceSampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val sourceChannels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val pcmBytes = ByteArrayOutputStream()
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(10_000L)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                        if (inputBuffer == null) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            inputBuffer.clear()
                            val sampleSize = extractor.readSampleData(inputBuffer, 0)
                            val sampleTimeUs = extractor.sampleTime
                            if (sampleSize < 0 || sampleTimeUs > maxDurationMs * 1000L) {
                                codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inputIndex, 0, sampleSize, sampleTimeUs, 0)
                                extractor.advance()
                            }
                        }
                    }
                }
                val outputIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                if (outputIndex >= 0) {
                    if (bufferInfo.size > 0) {
                        codec.getOutputBuffer(outputIndex)?.let { outputBuffer ->
                            outputBuffer.position(bufferInfo.offset)
                            outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                            val chunk = ByteArray(bufferInfo.size)
                            outputBuffer.get(chunk)
                            pcmBytes.write(chunk)
                        }
                    }
                    codec.releaseOutputBuffer(outputIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            val sourceSamples = bytesToShorts(pcmBytes.toByteArray())
            val monoSamples = downmixToMono(sourceSamples, sourceChannels)
            val resampled = resample(monoSamples, sourceSampleRate, 16_000)
            val durationMs = if (resampled.isEmpty()) 0L else (resampled.size * 1000L) / 16_000L
            return ExtractedAudioPcm(resampled, 16_000, durationMs)
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            codec?.release()
            extractor.release()
        }
    }

    private fun bytesToShorts(bytes: ByteArray): ShortArray {
        val usableBytes = bytes.size - (bytes.size % 2)
        val shorts = ShortArray(usableBytes / 2)
        ByteBuffer.wrap(bytes, 0, usableBytes)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
            .get(shorts)
        return shorts
    }

    private fun downmixToMono(samples: ShortArray, channels: Int): ShortArray {
        if (channels <= 1) return samples
        val frames = samples.size / channels
        val mono = ShortArray(frames)
        for (frame in 0 until frames) {
            var sum = 0L
            for (channel in 0 until channels) {
                sum += samples[frame * channels + channel].toLong()
            }
            mono[frame] = (sum / channels).toShort()
        }
        return mono
    }

    private fun resample(samples: ShortArray, sourceRate: Int, targetRate: Int): ShortArray {
        if (samples.isEmpty() || sourceRate == targetRate) return samples
        val outputSize = ((samples.size.toLong() * targetRate) / sourceRate).toInt().coerceAtLeast(1)
        val output = ShortArray(outputSize)
        for (index in output.indices) {
            val sourcePosition = index.toDouble() * sourceRate / targetRate
            val left = sourcePosition.toInt().coerceIn(0, samples.lastIndex)
            val right = minOf(left + 1, samples.lastIndex)
            val fraction = sourcePosition - left
            val value = samples[left] * (1.0 - fraction) + samples[right] * fraction
            output[index] = value.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return output
    }
}
