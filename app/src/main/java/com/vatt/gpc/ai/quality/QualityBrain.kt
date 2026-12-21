package com.vatt.gpc.ai.quality

import com.vatt.gpc.ai.core.AiAvailability
import com.vatt.gpc.ai.core.AiBrain
import com.vatt.gpc.ai.core.AiBrainId
import com.vatt.gpc.ai.core.AiCapability
import com.vatt.gpc.ai.core.AiExecutionMode
import com.vatt.gpc.ai.core.AiProgress
import com.vatt.gpc.ai.core.AiProvenance
import com.vatt.gpc.ai.core.AiResult
import com.vatt.gpc.model.SubtitleSegment
import com.vatt.gpc.model.SubtitleValidator

enum class QualitySeverity { INFO, WARNING, ERROR }

data class QualityIssue(
    val severity: QualitySeverity,
    val message: String,
    val timestampMs: Long? = null
)

data class QualityCheckRequest(
    val videoDurationMs: Long,
    val videoWidth: Int,
    val videoHeight: Int,
    val hasAudio: Boolean,
    val subtitles: List<SubtitleSegment> = emptyList(),
    val expectedWidth: Int? = null,
    val expectedHeight: Int? = null
)

data class QualityCheckReport(
    val issues: List<QualityIssue>,
    val subtitleCount: Int
) {
    val hasErrors: Boolean get() = issues.any { it.severity == QualitySeverity.ERROR }
    val isPublishable: Boolean get() = !hasErrors
}

class QualityBrain : AiBrain<QualityCheckRequest, QualityCheckReport> {
    override val id: AiBrainId = AiBrainId.QUALITY
    override val capabilities: Set<AiCapability> = setOf(AiCapability.CHECK_QUALITY)

    override fun availability(): AiAvailability = AiAvailability.Available(
        mode = AiExecutionMode.RULE_BASED,
        provider = "VATT Quality Rules",
        modelVersion = "1"
    )

    override fun execute(
        request: QualityCheckRequest,
        onProgress: (AiProgress) -> Unit
    ): AiResult<QualityCheckReport> {
        val startedAt = System.currentTimeMillis()
        onProgress(AiProgress(0.1f, "Kiểm tra thông tin video"))
        val issues = mutableListOf<QualityIssue>()

        if (request.videoDurationMs <= 0L) {
            issues += QualityIssue(QualitySeverity.ERROR, "Thời lượng video không hợp lệ.")
        }
        if (request.videoWidth <= 0 || request.videoHeight <= 0) {
            issues += QualityIssue(QualitySeverity.ERROR, "Độ phân giải video không hợp lệ.")
        }
        if (request.expectedWidth != null && request.videoWidth != request.expectedWidth) {
            issues += QualityIssue(QualitySeverity.ERROR, "Chiều rộng video ${request.videoWidth} khác mục tiêu ${request.expectedWidth}.")
        }
        if (request.expectedHeight != null && request.videoHeight != request.expectedHeight) {
            issues += QualityIssue(QualitySeverity.ERROR, "Chiều cao video ${request.videoHeight} khác mục tiêu ${request.expectedHeight}.")
        }
        if (!request.hasAudio) {
            issues += QualityIssue(QualitySeverity.WARNING, "Video không có âm thanh.")
        }

        onProgress(AiProgress(0.5f, "Kiểm tra phụ đề"))
        SubtitleValidator.validate(request.subtitles).forEach { issue ->
            issues += QualityIssue(QualitySeverity.ERROR, issue.message)
        }
        request.subtitles.forEach { segment ->
            if (segment.endMs > request.videoDurationMs && request.videoDurationMs > 0L) {
                issues += QualityIssue(
                    severity = QualitySeverity.ERROR,
                    message = "Phụ đề kết thúc sau thời lượng video.",
                    timestampMs = segment.startMs
                )
            }
            if (segment.text.length > 84) {
                issues += QualityIssue(
                    severity = QualitySeverity.WARNING,
                    message = "Phụ đề dài, có thể khó đọc trên màn hình.",
                    timestampMs = segment.startMs
                )
            }
        }
        if (request.subtitles.isEmpty()) {
            issues += QualityIssue(QualitySeverity.WARNING, "Chưa có phụ đề.")
        }

        onProgress(AiProgress(1f, "Kiểm tra chất lượng hoàn tất"))
        val report = QualityCheckReport(issues = issues, subtitleCount = request.subtitles.size)
        return AiResult.Success(
            output = report,
            provenance = AiProvenance(
                brainId = id,
                mode = AiExecutionMode.RULE_BASED,
                provider = "VATT Quality Rules",
                modelVersion = "1",
                startedAtEpochMs = startedAt,
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                warnings = issues.filter { it.severity == QualitySeverity.WARNING }.map { it.message }
            )
        )
    }
}
