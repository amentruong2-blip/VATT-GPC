package com.vatt.gpc.ai.director

import com.vatt.gpc.ai.audio.AudioSegment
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
import com.vatt.gpc.model.EditAspectRatio
import com.vatt.gpc.model.EditClip
import com.vatt.gpc.model.EditPlan
import com.vatt.gpc.model.SubtitleSegment

data class DirectorRequest(
    val title: String,
    val sourceUri: String,
    val sourceDurationMs: Long,
    val speechSegments: List<AudioSegment> = emptyList(),
    val subtitles: List<SubtitleSegment> = emptyList(),
    val aspectRatio: EditAspectRatio = EditAspectRatio.PORTRAIT_9_16,
    val removeLongSilence: Boolean = true,
    val paddingMs: Long = 150L,
    val templateId: String? = null
)

class DirectorBrain : AiBrain<DirectorRequest, EditPlan> {
    override val id: AiBrainId = AiBrainId.DIRECTOR
    override val capabilities: Set<AiCapability> = setOf(AiCapability.PLAN_EDIT)

    override fun availability(): AiAvailability = AiAvailability.Available(
        mode = AiExecutionMode.RULE_BASED,
        provider = "VATT Director Rules",
        modelVersion = "1"
    )

    override fun execute(
        request: DirectorRequest,
        onProgress: (AiProgress) -> Unit
    ): AiResult<EditPlan> {
        val startedAt = System.currentTimeMillis()
        if (request.title.isBlank() || request.sourceUri.isBlank() || request.sourceDurationMs <= 0L || request.paddingMs < 0L) {
            return AiResult.Failure(AiError(AiErrorType.INVALID_INPUT, "Thông tin video đầu vào không hợp lệ."))
        }
        onProgress(AiProgress(0.2f, "Lập kế hoạch dựng tự động"))
        val ranges = if (request.removeLongSilence && request.speechSegments.isNotEmpty()) {
            mergeRanges(
                request.speechSegments
                    .filter { it.isSpeech }
                    .map { segment ->
                        (segment.startMs - request.paddingMs).coerceAtLeast(0L) to
                            (segment.endMs + request.paddingMs).coerceAtMost(request.sourceDurationMs)
                    }
                    .filter { it.second > it.first }
            )
        } else {
            listOf(0L to request.sourceDurationMs)
        }
        val finalRanges = ranges.ifEmpty { listOf(0L to request.sourceDurationMs) }
        val clips = finalRanges.map { (startMs, endMs) ->
            EditClip(sourceUri = request.sourceUri, startMs = startMs, endMs = endMs)
        }
        val (outputWidth, outputHeight) = when (request.aspectRatio) {
            EditAspectRatio.LANDSCAPE_16_9 -> 1920 to 1080
            EditAspectRatio.PORTRAIT_9_16 -> 1080 to 1920
            EditAspectRatio.SQUARE_1_1 -> 1080 to 1080
        }
        val remappedSubtitles = remapSubtitles(request.subtitles, finalRanges)
        val plan = EditPlan(
            title = request.title,
            clips = clips,
            subtitles = remappedSubtitles,
            aspectRatio = request.aspectRatio,
            outputWidth = outputWidth,
            outputHeight = outputHeight,
            templateId = request.templateId
        )
        val issues = plan.validate(mapOf(request.sourceUri to request.sourceDurationMs))
        onProgress(AiProgress(1f, "Kế hoạch dựng hoàn tất"))
        return AiResult.Success(
            output = plan,
            provenance = AiProvenance(
                brainId = id,
                mode = AiExecutionMode.RULE_BASED,
                provider = "VATT Director Rules",
                modelVersion = "1",
                startedAtEpochMs = startedAt,
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                warnings = issues
            )
        )
    }

    private fun mergeRanges(ranges: List<Pair<Long, Long>>): List<Pair<Long, Long>> {
        if (ranges.isEmpty()) return emptyList()
        val sorted = ranges.sortedBy { it.first }
        val merged = mutableListOf<Pair<Long, Long>>()
        var currentStart = sorted.first().first
        var currentEnd = sorted.first().second
        sorted.drop(1).forEach { (startMs, endMs) ->
            if (startMs <= currentEnd) {
                currentEnd = maxOf(currentEnd, endMs)
            } else {
                merged += currentStart to currentEnd
                currentStart = startMs
                currentEnd = endMs
            }
        }
        merged += currentStart to currentEnd
        return merged
    }

    private fun remapSubtitles(
        subtitles: List<SubtitleSegment>,
        ranges: List<Pair<Long, Long>>
    ): List<SubtitleSegment> {
        val remapped = mutableListOf<SubtitleSegment>()
        var outputOffsetMs = 0L
        ranges.forEach { (rangeStartMs, rangeEndMs) ->
            subtitles.forEach { segment ->
                val overlapStart = maxOf(segment.startMs, rangeStartMs)
                val overlapEnd = minOf(segment.endMs, rangeEndMs)
                if (overlapEnd > overlapStart) {
                    remapped += segment.copy(
                        startMs = outputOffsetMs + (overlapStart - rangeStartMs),
                        endMs = outputOffsetMs + (overlapEnd - rangeStartMs)
                    )
                }
            }
            outputOffsetMs += rangeEndMs - rangeStartMs
        }
        return remapped.sortedBy { it.startMs }
    }
}
