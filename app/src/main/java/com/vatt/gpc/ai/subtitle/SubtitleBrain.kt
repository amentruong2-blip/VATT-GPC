package com.vatt.gpc.ai.subtitle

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
import com.vatt.gpc.model.SubtitleSegment
import com.vatt.gpc.model.SubtitleValidator
import kotlin.math.ceil

data class SubtitleOptimizationRequest(
    val segments: List<SubtitleSegment>,
    val durationMs: Long = 0L,
    val maxCharsPerLine: Int = 42,
    val maxDurationMs: Long = 7_000L,
    val minDurationMs: Long = 800L
)

data class SubtitleOptimizationReport(
    val optimizedSegments: List<SubtitleSegment>,
    val issuesFixed: List<String>,
    val warnings: List<String> = emptyList()
)

class SubtitleBrain : AiBrain<SubtitleOptimizationRequest, SubtitleOptimizationReport> {
    override val id: AiBrainId = AiBrainId.SUBTITLE
    override val capabilities: Set<AiCapability> = setOf(AiCapability.TRANSCRIBE)

    override fun availability(): AiAvailability = AiAvailability.Available(
        mode = AiExecutionMode.RULE_BASED,
        provider = "VATT Subtitle Rules",
        modelVersion = "1"
    )

    override fun execute(
        request: SubtitleOptimizationRequest,
        onProgress: (AiProgress) -> Unit
    ): AiResult<SubtitleOptimizationReport> {
        val startedAt = System.currentTimeMillis()
        if (request.durationMs < 0L || request.maxCharsPerLine < 10 ||
            request.maxDurationMs <= 0L || request.minDurationMs < 0L
        ) {
            return AiResult.Failure(
                AiError(AiErrorType.INVALID_INPUT, "Thông số tối ưu phụ đề không hợp lệ.")
            )
        }

        val warnings = mutableListOf(
            "Chưa có model ASR: brain chỉ tối ưu phụ đề có sẵn, không tự tạo transcript từ âm thanh."
        )
        val fixed = FixCounter()
        onProgress(AiProgress(0.1f, "Làm sạch và sắp xếp phụ đề"))

        var segments = request.segments.mapNotNull { segment ->
            val text = clean(segment.text)
            if (text.isBlank()) {
                fixed.blankRemoved++
                null
            } else {
                segment.copy(text = text)
            }
        }
        if (segments.isEmpty()) {
            warnings += "Chưa có đoạn phụ đề nào để tối ưu."
            return success(startedAt, emptyList(), fixed.toMessages(), warnings, onProgress)
        }

        segments = segments.map { segment ->
            var startMs = segment.startMs
            var endMs = segment.endMs
            if (startMs < 0L) {
                startMs = 0L
                fixed.negativeStartClamped++
            }
            if (endMs <= startMs) {
                endMs = startMs + request.minDurationMs.coerceAtLeast(500L)
                fixed.invalidTimingFixed++
            }
            segment.copy(startMs = startMs, endMs = endMs)
        }

        if (request.durationMs > 0L) {
            segments = segments.mapNotNull { segment ->
                when {
                    segment.startMs >= request.durationMs -> {
                        fixed.outsideDurationRemoved++
                        null
                    }
                    segment.endMs > request.durationMs -> {
                        fixed.clampedToDuration++
                        segment.copy(endMs = request.durationMs)
                    }
                    else -> segment
                }
            }.filter { it.endMs > it.startMs }
        }

        val sorted = segments.sortedWith(compareBy<SubtitleSegment> { it.startMs }.thenBy { it.endMs })
        if (sorted != segments) fixed.resorted++
        segments = fixOverlaps(sorted, fixed)
        segments = dedupeIds(segments, fixed)

        onProgress(AiProgress(0.45f, "Tách đoạn dài và gộp đoạn quá ngắn"))
        segments = segments.flatMap { splitLongSegment(it, request, fixed) }
        segments = mergeShortSegments(segments, request, fixed)
        segments = fixOverlaps(segments.sortedBy { it.startMs }, fixed)
        segments = dedupeIds(segments, fixed)

        val remainingIssues = SubtitleValidator.validate(segments)
        if (remainingIssues.isNotEmpty()) {
            warnings += remainingIssues.map { "Còn lại: ${it.message}" }
        }
        return success(startedAt, segments, fixed.toMessages(), warnings, onProgress)
    }

    private fun splitLongSegment(
        segment: SubtitleSegment,
        request: SubtitleOptimizationRequest,
        fixed: FixCounter
    ): List<SubtitleSegment> {
        val durationMs = segment.endMs - segment.startMs
        val chunksByText = ceil(segment.text.length.toDouble() / request.maxCharsPerLine).toInt()
        val chunksByTime = ceil(durationMs.toDouble() / request.maxDurationMs).toInt()
        val chunkCount = maxOf(chunksByText, chunksByTime)
        if (chunkCount <= 1) return listOf(segment)

        val words = segment.text.split(" ").filter { it.isNotBlank() }
        if (words.size <= 1) {
            fixed.unsplittableLong++
            return listOf(segment)
        }
        val textChunks = chunkWords(words, chunkCount, request.maxCharsPerLine)
        if (textChunks.size <= 1) return listOf(segment)
        fixed.splitSegments += textChunks.size - 1

        val totalChars = textChunks.sumOf { it.length }.coerceAtLeast(1)
        var cursorMs = segment.startMs
        return textChunks.mapIndexed { index, text ->
            val isLast = index == textChunks.lastIndex
            val endMs = if (isLast) {
                segment.endMs
            } else {
                val proportional = segment.startMs +
                    (durationMs * textChunks.take(index + 1).sumOf { it.length } / totalChars)
                proportional.coerceIn(cursorMs + 200L, segment.endMs - 200L * (textChunks.size - index - 1))
                    .coerceAtLeast(cursorMs + 1L)
            }
            val part = segment.copy(
                id = "${segment.id}-${index + 1}",
                startMs = cursorMs,
                endMs = endMs.coerceAtLeast(cursorMs + 1L),
                text = text
            )
            cursorMs = part.endMs
            part
        }
    }

    private fun chunkWords(words: List<String>, chunkCount: Int, maxChars: Int): List<String> {
        val targetLength = ceil(words.joinToString(" ").length.toDouble() / chunkCount).toInt()
        val chunks = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidateLength = if (current.isEmpty()) word.length else current.length + 1 + word.length
            val shouldBreak = current.isNotEmpty() &&
                (candidateLength > maxChars || (candidateLength > targetLength && chunks.size < chunkCount - 1))
            if (shouldBreak) {
                chunks += current.toString()
                current = StringBuilder(word)
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(word)
            }
        }
        if (current.isNotEmpty()) chunks += current.toString()
        return chunks
    }

    private fun mergeShortSegments(
        segments: List<SubtitleSegment>,
        request: SubtitleOptimizationRequest,
        fixed: FixCounter
    ): List<SubtitleSegment> {
        if (segments.size < 2) return segments
        val merged = mutableListOf<SubtitleSegment>()
        for (segment in segments) {
            val previous = merged.lastOrNull()
            val canMerge = previous != null &&
                (previous.endMs - previous.startMs < request.minDurationMs ||
                    segment.endMs - segment.startMs < request.minDurationMs) &&
                segment.startMs - previous.endMs in 0..300L &&
                previous.text.length + 1 + segment.text.length <= request.maxCharsPerLine &&
                segment.endMs - previous.startMs <= request.maxDurationMs
            if (canMerge && previous != null) {
                merged[merged.lastIndex] = previous.copy(
                    endMs = segment.endMs,
                    text = "${previous.text} ${segment.text}"
                )
                fixed.mergedShort++
            } else {
                merged += segment
            }
        }
        return merged
    }

    private fun fixOverlaps(
        segments: List<SubtitleSegment>,
        fixed: FixCounter
    ): List<SubtitleSegment> {
        if (segments.size < 2) return segments
        val result = segments.toMutableList()
        for (index in 1 until result.size) {
            val previous = result[index - 1]
            val current = result[index]
            if (current.startMs < previous.endMs) {
                fixed.overlapsFixed++
                if (current.startMs > previous.startMs) {
                    result[index - 1] = previous.copy(endMs = current.startMs)
                } else {
                    val shiftedEnd = maxOf(current.endMs, previous.endMs + 1L)
                    result[index] = current.copy(startMs = previous.endMs, endMs = shiftedEnd)
                }
            }
        }
        return result.filter { it.endMs > it.startMs }
    }

    private fun dedupeIds(
        segments: List<SubtitleSegment>,
        fixed: FixCounter
    ): List<SubtitleSegment> {
        val seen = mutableSetOf<String>()
        return segments.map { segment ->
            if (seen.add(segment.id)) {
                segment
            } else {
                fixed.duplicateIdsFixed++
                var suffix = 2
                var candidate = "${segment.id}-$suffix"
                while (!seen.add(candidate)) {
                    suffix++
                    candidate = "${segment.id}-$suffix"
                }
                segment.copy(id = candidate)
            }
        }
    }

    private fun success(
        startedAt: Long,
        segments: List<SubtitleSegment>,
        issuesFixed: List<String>,
        warnings: List<String>,
        onProgress: (AiProgress) -> Unit
    ): AiResult<SubtitleOptimizationReport> {
        onProgress(AiProgress(1f, "Tối ưu phụ đề hoàn tất"))
        return AiResult.Success(
            output = SubtitleOptimizationReport(
                optimizedSegments = segments,
                issuesFixed = issuesFixed,
                warnings = warnings
            ),
            provenance = AiProvenance(
                brainId = id,
                mode = AiExecutionMode.RULE_BASED,
                provider = "VATT Subtitle Rules",
                modelVersion = "1",
                startedAtEpochMs = startedAt,
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                warnings = warnings
            )
        )
    }

    private fun clean(text: String): String = text.replace(Regex("\\s+"), " ").trim()

    private class FixCounter {
        var blankRemoved = 0
        var negativeStartClamped = 0
        var invalidTimingFixed = 0
        var outsideDurationRemoved = 0
        var clampedToDuration = 0
        var resorted = 0
        var overlapsFixed = 0
        var duplicateIdsFixed = 0
        var splitSegments = 0
        var mergedShort = 0
        var unsplittableLong = 0

        fun toMessages(): List<String> = buildList {
            if (blankRemoved > 0) add("Đã bỏ $blankRemoved đoạn phụ đề rỗng.")
            if (negativeStartClamped > 0) add("Đã đưa $negativeStartClamped mốc bắt đầu âm về 0.")
            if (invalidTimingFixed > 0) add("Đã sửa $invalidTimingFixed đoạn có thời gian kết thúc không hợp lệ.")
            if (outsideDurationRemoved > 0) add("Đã bỏ $outsideDurationRemoved đoạn nằm ngoài thời lượng video.")
            if (clampedToDuration > 0) add("Đã giới hạn $clampedToDuration đoạn trong thời lượng video.")
            if (resorted > 0) add("Đã sắp xếp lại phụ đề theo thời gian.")
            if (overlapsFixed > 0) add("Đã sửa $overlapsFixed chỗ phụ đề chồng nhau.")
            if (duplicateIdsFixed > 0) add("Đã đổi $duplicateIdsFixed mã phụ đề trùng.")
            if (splitSegments > 0) add("Đã tách thêm $splitSegments đoạn từ câu dài.")
            if (mergedShort > 0) add("Đã gộp $mergedShort đoạn quá ngắn kề nhau.")
            if (unsplittableLong > 0) add("Có $unsplittableLong đoạn dài không tách được vì chỉ có một từ.")
        }
    }
}
