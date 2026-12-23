package com.vatt.gpc.video

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

@UnstableApi
class AudioDuckingProcessor(speechWindowsMs: List<Pair<Long, Long>>, baseGain: Float = 0.30f, duckGain: Float = 0.18f, attackMs: Long = 120L, releaseMs: Long = 350L) : AudioProcessor {
    private val windows = speechWindowsMs.filter { it.first >= 0L && it.second > it.first }.sortedBy { it.first }
    private val musicGain = baseGain.coerceIn(0f, 1f)
    private val speechGain = duckGain.coerceIn(0f, 1f)
    private val attackDurationMs = attackMs.coerceAtLeast(1L)
    private val releaseDurationMs = releaseMs.coerceAtLeast(1L)
    private var format = AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT)
    private var outputBuffer: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var inputEnded = false
    private var currentGain = musicGain
    private var processedFrames = 0L
    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        format = inputAudioFormat; return inputAudioFormat
    }
    override fun isActive(): Boolean = windows.isNotEmpty() && abs(musicGain - speechGain) > 0.001f
    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val channels = format.channelCount; val bytesPerFrame = channels * 2
        if (channels <= 0) return
        val usableBytes = inputBuffer.remaining() - inputBuffer.remaining() % bytesPerFrame
        if (usableBytes <= 0) return
        val result = ByteBuffer.allocateDirect(usableBytes).order(ByteOrder.nativeOrder())
        val frameCount = usableBytes / bytesPerFrame; val sampleRate = format.sampleRate.toLong()
        val input = inputBuffer.duplicate().order(ByteOrder.nativeOrder())
        repeat(frameCount) {
            val timeMs = if (sampleRate > 0L) processedFrames * 1000L / sampleRate else 0L
            val target = if (windows.any { timeMs >= it.first && timeMs < it.second }) speechGain else musicGain
            val durationMs = if (target < currentGain) attackDurationMs else releaseDurationMs
            val frameMs = if (sampleRate > 0L) 1000f / sampleRate else 0f
            val maxStep = abs(musicGain - speechGain) * frameMs / durationMs.toFloat()
            currentGain = when { currentGain < target -> minOf(target, currentGain + maxStep); currentGain > target -> maxOf(target, currentGain - maxStep); else -> currentGain }
            repeat(channels) { val scaled = (input.short.toInt() * currentGain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()); result.putShort(scaled.toShort()) }
            processedFrames++
        }
        inputBuffer.position(inputBuffer.position() + usableBytes); result.flip(); outputBuffer = result
    }
    override fun queueEndOfStream() { inputEnded = true }
    override fun getOutput(): ByteBuffer { val result = outputBuffer; outputBuffer = AudioProcessor.EMPTY_BUFFER; return result }
    override fun isEnded(): Boolean = inputEnded && outputBuffer === AudioProcessor.EMPTY_BUFFER
    override fun flush() { outputBuffer = AudioProcessor.EMPTY_BUFFER; inputEnded = false; currentGain = musicGain; processedFrames = 0L }
    override fun reset() { flush() }
}
