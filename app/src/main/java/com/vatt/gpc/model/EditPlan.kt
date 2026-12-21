package com.vatt.gpc.model

import java.util.UUID

enum class EditAspectRatio { LANDSCAPE_16_9, PORTRAIT_9_16, SQUARE_1_1 }

data class EditClip(
    val id: String = UUID.randomUUID().toString(),
    val sourceUri: String,
    val startMs: Long,
    val endMs: Long,
    val speed: Float = 1f,
    val volumeDb: Float = 0f
) {
    init {
        require(sourceUri.isNotBlank()) { "sourceUri must not be blank" }
        require(startMs >= 0L) { "startMs must not be negative" }
        require(endMs > startMs) { "endMs must be greater than startMs" }
        require(speed > 0f) { "speed must be positive" }
    }
    val sourceDurationMs: Long get() = endMs - startMs
    val outputDurationMs: Long get() = (sourceDurationMs / speed).toLong()
}

data class EditPlan(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val clips: List<EditClip>,
    val subtitles: List<SubtitleSegment> = emptyList(), val motionByClipId: Map<String, ClipMotion> = emptyMap(),
    val aspectRatio: EditAspectRatio = EditAspectRatio.PORTRAIT_9_16,
    val outputWidth: Int = 1080,
    val outputHeight: Int = 1920,
    val templateId: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = createdAtEpochMs
) {
    init {
        require(title.isNotBlank()) { "title must not be blank" }
        require(clips.isNotEmpty()) { "clips must not be empty" }
        require(outputWidth > 0 && outputHeight > 0) { "output size must be positive" }
    }
    val estimatedDurationMs: Long get() = clips.sumOf { it.outputDurationMs }
    fun validate(sourceDurationsMs: Map<String, Long> = emptyMap()): List<String> {
        val issues = mutableListOf<String>()
        clips.forEach { clip ->
            val sourceDuration = sourceDurationsMs[clip.sourceUri]
            if (sourceDuration != null && clip.endMs > sourceDuration) {
                issues += "Clip ${clip.id} kết thúc sau thời lượng video gốc."
            }
        }
        SubtitleValidator.validate(subtitles).forEach { issues += it.message }
        subtitles.forEach { segment ->
            if (segment.endMs > estimatedDurationMs) {
                issues += "Phụ đề kết thúc sau thời lượng kế hoạch dựng."
            }
        }
        return issues
    }
}
