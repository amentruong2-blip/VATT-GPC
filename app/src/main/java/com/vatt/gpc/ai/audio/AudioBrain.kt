package com.vatt.gpc.ai.audio

import com.vatt.gpc.ai.core.AiAvailability
import com.vatt.gpc.ai.core.AiBrain
import com.vatt.gpc.ai.core.AiBrainId
import com.vatt.gpc.ai.core.AiCapability
import com.vatt.gpc.ai.core.AiError
import com.vatt.gpc.ai.core.AiErrorType
import com.vatt.gpc.ai.core.AiExecutionMode
import com.vatt.gpc.ai.core.AiProgress
import com.vatt.gpc.ai.core.AiProvenance
import com.vatt.gpc.ai.core.AiResult
import kotlin.math.log10
import kotlin.math.sqrt

data class AudioAnalysisRequest(
    val pcm16MonoSamples: ShortArray,
    val sampleRateHz: Int = 16_000,
    val silenceThresholdDbfs: Double = -45.0,
    val minSilenceMs: Long = 400L,
    val minSpeechMs: Long = 250L
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AudioAnalysisRequest) return false
        return sampleRateHz == other.sampleRateHz &&
            silenceThresholdDbfs == other.silenceThresholdDbfs &&
            minSilenceMs == other.minSilenceMs &&
            minSpeechMs == other.minSpeechMs &&
            pcm16MonoSamples.contentEquals(other.pcm16MonoSamples)
    }
    override fun hashCode(): Int {
        var result = pcm16MonoSamples.contentHashCode()
        result = 31 * result + sampleRateHz
        result = 31 * result + silenceThresholdDbfs.hashCode()
        result = 31 * result + minSilenceMs.hashCode()
        result = 31 * result + minSpeechMs.hashCode()
        return result
    }
}

data class AudioSegment(val startMs: Long, val endMs: Long, val isSpeech: Boolean) {
    val durationMs: Long get() = endMs - startMs
}

data class AudioAnalysisReport(
    val durationMs: Long,
    val rmsDbfs: Double,
    val peakDbfs: Double,
    val speechSegments: List<AudioSegment>,
    val silenceSegments: List<AudioSegment>,
    val suggestedGainDb: Double
)

class AudioBrain : AiBrain<AudioAnalysisRequest, AudioAnalysisReport> {
    override val id: AiBrainId = AiBrainId.AUDIO
    override val capabilities: Set<AiCapability> = setOf(AiCapability.ANALYZE_AUDIO)

    override fun availability(): AiAvailability = AiAvailability.Available(
        mode = AiExecutionMode.RULE_BASED,
        provider = "VATT Audio Signal Analysis",
        modelVersion = "1"
    )

    override fun execute(
        request: AudioAnalysisRequest,
        onProgress: (AiProgress) -> Unit
    ): AiResult<AudioAnalysisReport> {
        val startedAt = System.currentTimeMillis()
        if (request.sampleRateHz <= 0 || request.pcm16MonoSamples.isEmpty()) {
            return AiResult.Failure(AiError(AiErrorType.INVALID_INPUT, "Dữ liệu âm thanh PCM không hợp lệ."))
        }
        onProgress(AiProgress(0.1f, "Phân tích tín hiệu âm thanh"))
        val samples = request.pcm16MonoSamples
        var sumSquares = 0.0
        var peak = 0.0
        samples.forEach { sample ->
            val normalized = sample.toDouble() / 32768.0
            sumSquares += normalized * normalized
            val absolute = kotlin.math.abs(normalized)
            if (absolute > peak) peak = absolute
        }
        val rms = sqrt(sumSquares / samples.size)
        val rmsDbfs = if (rms > 0.0) 20.0 * log10(rms) else -120.0
        val peakDbfs = if (peak > 0.0) 20.0 * log10(peak) else -120.0

        onProgress(AiProgress(0.4f, "Phát hiện đoạn nói và khoảng lặng"))
        val frameMs = 20L
        val frameSize = ((request.sampleRateHz * frameMs) / 1000L).toInt().coerceAtLeast(1)
        val frameSpeech = mutableListOf<Boolean>()
        var offset = 0
        while (offset < samples.size) {
            val end = minOf(offset + frameSize, samples.size)
            var frameSum = 0.0
            for (index in offset until end) {
                val normalized = samples[index].toDouble() / 32768.0
                frameSum += normalized * normalized
            }
            val frameRms = sqrt(frameSum / (end - offset))
            val frameDbfs = if (frameRms > 0.0) 20.0 * log10(frameRms) else -120.0
            frameSpeech += frameDbfs >= request.silenceThresholdDbfs
            offset = end
        }

        val rawSegments = mutableListOf<AudioSegment>()
        if (frameSpeech.isNotEmpty()) {
            var segmentStartFrame = 0
            var currentSpeech = frameSpeech.first()
            for (frameIndex in 1 until frameSpeech.size) {
                if (frameSpeech[frameIndex] != currentSpeech) {
                    rawSegments += AudioSegment(segmentStartFrame * frameMs, frameIndex * frameMs, currentSpeech)
                    segmentStartFrame = frameIndex
                    currentSpeech = frameSpeech[frameIndex]
                }
            }
            val durationMs = (samples.size * 1000L) / request.sampleRateHz
            rawSegments += AudioSegment(segmentStartFrame * frameMs, durationMs, currentSpeech)
        }

        val filtered = rawSegments.filter { segment ->
            if (segment.isSpeech) segment.durationMs >= request.minSpeechMs
            else segment.durationMs >= request.minSilenceMs
        }
        val durationMs = (samples.size * 1000L) / request.sampleRateHz
        val suggestedGainDb = (-16.0 - rmsDbfs).coerceIn(-12.0, 12.0)
        onProgress(AiProgress(1f, "Phân tích âm thanh hoàn tất"))
        return AiResult.Success(
            output = AudioAnalysisReport(
                durationMs = durationMs,
                rmsDbfs = rmsDbfs,
                peakDbfs = peakDbfs,
                speechSegments = filtered.filter { it.isSpeech },
                silenceSegments = filtered.filter { !it.isSpeech },
                suggestedGainDb = suggestedGainDb
            ),
            provenance = AiProvenance(
                brainId = id,
                mode = AiExecutionMode.RULE_BASED,
                provider = "VATT Audio Signal Analysis",
                modelVersion = "1",
                startedAtEpochMs = startedAt,
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
            )
        )
    }
}
