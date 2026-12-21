package com.vatt.gpc.ai.template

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

enum class TemplateSubtitleStyle { BOLD_BOTTOM, MINIMAL_BOTTOM, KARAOKE_HIGHLIGHT, CINEMATIC_SERIF }

enum class TemplateTransitionStyle { HARD_CUT, CROSSFADE, ZOOM_PUNCH, SLIDE, FILM_DISSOLVE }

enum class TemplateMusicMood { UPBEAT, CALM, CINEMATIC, FOCUS, NONE }

data class TemplateRecommendationRequest(
    val videoWidth: Int,
    val videoHeight: Int,
    val durationMs: Long,
    val speechRatio: Double,
    val sceneCount: Int,
    val hasSubtitles: Boolean
)

data class TemplateRecommendationReport(
    val templateId: String,
    val name: String,
    val aspectRatio: EditAspectRatio,
    val outputWidth: Int,
    val outputHeight: Int,
    val subtitleStyle: TemplateSubtitleStyle,
    val transitionStyle: TemplateTransitionStyle,
    val musicMood: TemplateMusicMood,
    val reasons: List<String>,
    val warnings: List<String> = emptyList()
)

class TemplateBrain : AiBrain<TemplateRecommendationRequest, TemplateRecommendationReport> {
    override val id: AiBrainId = AiBrainId.TEMPLATE
    override val capabilities: Set<AiCapability> = setOf(AiCapability.APPLY_TEMPLATE)

    override fun availability(): AiAvailability = AiAvailability.Available(
        mode = AiExecutionMode.RULE_BASED,
        provider = "VATT Template Rules",
        modelVersion = "1"
    )

    override fun execute(
        request: TemplateRecommendationRequest,
        onProgress: (AiProgress) -> Unit
    ): AiResult<TemplateRecommendationReport> {
        val startedAt = System.currentTimeMillis()
        val invalidReason = validate(request)
        if (invalidReason != null) {
            return AiResult.Failure(AiError(AiErrorType.INVALID_INPUT, invalidReason))
        }

        onProgress(AiProgress(0.2f, "Phân tích tỉ lệ khung hình và nhịp cảnh"))
        val reasons = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val sourceRatio = request.videoWidth.toDouble() / request.videoHeight
        val durationMinutes = request.durationMs / 60_000.0
        val scenesPerMinute = if (durationMinutes > 0.0) request.sceneCount / durationMinutes else 0.0
        val isShortForm = request.durationMs <= 90_000L

        val aspectRatio = when {
            sourceRatio in 0.9..1.1 -> EditAspectRatio.SQUARE_1_1
            sourceRatio < 0.9 -> EditAspectRatio.PORTRAIT_9_16
            isShortForm && request.speechRatio >= 0.6 -> EditAspectRatio.PORTRAIT_9_16
            else -> EditAspectRatio.LANDSCAPE_16_9
        }
        reasons += when (aspectRatio) {
            EditAspectRatio.PORTRAIT_9_16 ->
                if (sourceRatio < 0.9) "Video nguồn dọc (${request.videoWidth}x${request.videoHeight}), chọn khung 9:16."
                else "Video ngắn và nhiều lời thoại, chọn khung dọc 9:16 cho nền tảng short-form."
            EditAspectRatio.LANDSCAPE_16_9 ->
                "Video nguồn ngang (${request.videoWidth}x${request.videoHeight}), chọn khung 16:9."
            EditAspectRatio.SQUARE_1_1 ->
                "Video nguồn gần vuông (${request.videoWidth}x${request.videoHeight}), chọn khung 1:1."
        }
        if (aspectRatio == EditAspectRatio.PORTRAIT_9_16 && sourceRatio > 1.1) {
            warnings += "Chuyển video ngang sang dọc sẽ cần cắt hai bên khung hình."
        }

        onProgress(AiProgress(0.5f, "Chấm điểm mẫu dựng"))
        val kind = chooseTemplateKind(request, scenesPerMinute, aspectRatio, reasons)
        val (outputWidth, outputHeight) = when (aspectRatio) {
            EditAspectRatio.PORTRAIT_9_16 -> 1080 to 1920
            EditAspectRatio.LANDSCAPE_16_9 -> 1920 to 1080
            EditAspectRatio.SQUARE_1_1 -> 1080 to 1080
        }
        if (request.videoWidth < outputWidth || request.videoHeight < outputHeight) {
            warnings += "Video nguồn nhỏ hơn kích thước xuất 1080p, xuất sẽ phóng lớn."
        }
        if (!request.hasSubtitles && request.speechRatio >= 0.4) {
            warnings += "Video nhiều lời thoại nhưng chưa có phụ đề, nên thêm phụ đề trước khi đăng."
        }
        if (request.sceneCount == 0) {
            warnings += "Chưa có dữ liệu chuyển cảnh, mẫu được chọn chủ yếu theo tỉ lệ khung và lời thoại."
        }
        if (request.durationMs < 5_000L) {
            warnings += "Video rất ngắn, kiểm tra lại điểm bắt đầu và kết thúc."
        }

        val subtitleStyle = when (kind) {
            TemplateKind.TALKING_HEAD -> TemplateSubtitleStyle.BOLD_BOTTOM
            TemplateKind.TUTORIAL ->
                if (request.speechRatio >= 0.7) TemplateSubtitleStyle.KARAOKE_HIGHLIGHT
                else TemplateSubtitleStyle.MINIMAL_BOTTOM
            TemplateKind.CINEMATIC -> TemplateSubtitleStyle.CINEMATIC_SERIF
            TemplateKind.VLOG -> TemplateSubtitleStyle.BOLD_BOTTOM
        }
        val transitionStyle = when {
            kind == TemplateKind.CINEMATIC -> TemplateTransitionStyle.FILM_DISSOLVE
            kind == TemplateKind.TUTORIAL -> TemplateTransitionStyle.SLIDE
            scenesPerMinute >= 12.0 -> TemplateTransitionStyle.ZOOM_PUNCH
            scenesPerMinute >= 6.0 -> TemplateTransitionStyle.HARD_CUT
            kind == TemplateKind.VLOG -> TemplateTransitionStyle.CROSSFADE
            else -> TemplateTransitionStyle.HARD_CUT
        }
        val musicMood = when (kind) {
            TemplateKind.CINEMATIC -> TemplateMusicMood.CINEMATIC
            TemplateKind.VLOG -> TemplateMusicMood.UPBEAT
            TemplateKind.TUTORIAL -> TemplateMusicMood.FOCUS
            TemplateKind.TALKING_HEAD ->
                if (request.speechRatio >= 0.8) TemplateMusicMood.NONE else TemplateMusicMood.CALM
        }
        reasons += "Tỉ lệ lời thoại ${(request.speechRatio * 100).toInt()}%, " +
            "${request.sceneCount} cảnh (${"%.1f".format(scenesPerMinute)} cảnh/phút)."

        val orientationSuffix = when (aspectRatio) {
            EditAspectRatio.PORTRAIT_9_16 -> "vertical"
            EditAspectRatio.LANDSCAPE_16_9 -> "landscape"
            EditAspectRatio.SQUARE_1_1 -> "square"
        }
        onProgress(AiProgress(1f, "Đề xuất mẫu dựng hoàn tất"))
        return AiResult.Success(
            output = TemplateRecommendationReport(
                templateId = "${kind.id}-$orientationSuffix",
                name = "${kind.displayName} ${orientationLabel(aspectRatio)}",
                aspectRatio = aspectRatio,
                outputWidth = outputWidth,
                outputHeight = outputHeight,
                subtitleStyle = subtitleStyle,
                transitionStyle = transitionStyle,
                musicMood = musicMood,
                reasons = reasons,
                warnings = warnings
            ),
            provenance = AiProvenance(
                brainId = id,
                mode = AiExecutionMode.RULE_BASED,
                provider = "VATT Template Rules",
                modelVersion = "1",
                startedAtEpochMs = startedAt,
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                warnings = warnings
            )
        )
    }

    private enum class TemplateKind(val id: String, val displayName: String) {
        TALKING_HEAD("talking-head", "Talking Head"),
        VLOG("vlog", "Vlog"),
        CINEMATIC("cinematic", "Cinematic"),
        TUTORIAL("tutorial", "Tutorial")
    }

    private fun chooseTemplateKind(
        request: TemplateRecommendationRequest,
        scenesPerMinute: Double,
        aspectRatio: EditAspectRatio,
        reasons: MutableList<String>
    ): TemplateKind {
        val scores = mutableMapOf(
            TemplateKind.TALKING_HEAD to 0,
            TemplateKind.VLOG to 0,
            TemplateKind.CINEMATIC to 0,
            TemplateKind.TUTORIAL to 0
        )
        fun add(kind: TemplateKind, points: Int) {
            scores[kind] = (scores[kind] ?: 0) + points
        }
        when {
            request.speechRatio >= 0.65 -> {
                add(TemplateKind.TALKING_HEAD, 3)
                add(TemplateKind.TUTORIAL, 2)
            }
            request.speechRatio >= 0.4 -> {
                add(TemplateKind.TUTORIAL, 2)
                add(TemplateKind.VLOG, 2)
                add(TemplateKind.TALKING_HEAD, 1)
            }
            request.speechRatio < 0.25 -> {
                add(TemplateKind.CINEMATIC, 3)
                add(TemplateKind.VLOG, 1)
            }
            else -> add(TemplateKind.VLOG, 2)
        }
        when {
            scenesPerMinute >= 12.0 -> add(TemplateKind.VLOG, 3)
            scenesPerMinute >= 6.0 -> {
                add(TemplateKind.VLOG, 2)
                add(TemplateKind.CINEMATIC, 1)
            }
            scenesPerMinute in 0.1..3.0 -> {
                add(TemplateKind.TALKING_HEAD, 2)
                add(TemplateKind.TUTORIAL, 1)
            }
        }
        when {
            request.durationMs >= 180_000L -> {
                add(TemplateKind.TUTORIAL, 2)
                add(TemplateKind.CINEMATIC, 1)
            }
            request.durationMs <= 60_000L -> {
                add(TemplateKind.TALKING_HEAD, 1)
                add(TemplateKind.VLOG, 1)
            }
        }
        if (request.hasSubtitles) {
            add(TemplateKind.TUTORIAL, 1)
            add(TemplateKind.TALKING_HEAD, 1)
        }
        if (aspectRatio == EditAspectRatio.LANDSCAPE_16_9) {
            add(TemplateKind.CINEMATIC, 1)
            add(TemplateKind.TUTORIAL, 1)
        }
        if (aspectRatio == EditAspectRatio.PORTRAIT_9_16 && request.durationMs <= 90_000L) {
            add(TemplateKind.TALKING_HEAD, 1)
        }
        val winner = scores.entries.maxByOrNull { it.value }?.key ?: TemplateKind.VLOG
        reasons += "Mẫu ${winner.displayName} đạt điểm cao nhất (${scores[winner]} điểm) theo lời thoại, nhịp cảnh và thời lượng."
        return winner
    }

    private fun orientationLabel(aspectRatio: EditAspectRatio): String = when (aspectRatio) {
        EditAspectRatio.PORTRAIT_9_16 -> "Dọc 9:16"
        EditAspectRatio.LANDSCAPE_16_9 -> "Ngang 16:9"
        EditAspectRatio.SQUARE_1_1 -> "Vuông 1:1"
    }

    private fun validate(request: TemplateRecommendationRequest): String? {
        if (request.videoWidth <= 0 || request.videoHeight <= 0) {
            return "Kích thước video không hợp lệ."
        }
        if (request.durationMs <= 0L) return "Thời lượng video phải lớn hơn 0."
        if (!request.speechRatio.isFinite() || request.speechRatio !in 0.0..1.0) {
            return "Tỉ lệ lời thoại phải nằm trong khoảng 0 đến 1."
        }
        if (request.sceneCount < 0) return "Số cảnh không được âm."
        return null
    }
}
