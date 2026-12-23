package com.vatt.gpc.ai.render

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
import com.vatt.gpc.model.EditPlan

data class RenderRequest(
    val editPlan: EditPlan,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val sourceFps: Int = 30,
    val availableRamMb: Long = 4096L
)

data class RenderPlan(
    val outputWidth: Int,
    val outputHeight: Int,
    val frameRate: Int,
    val videoBitrateBps: Int,
    val audioBitrateBps: Int,
    val estimatedOutputBytes: Long,
    val warnings: List<String> = emptyList()
)

class RenderBrain : AiBrain<RenderRequest, RenderPlan> {
    override val id: AiBrainId = AiBrainId.RENDER
    override val capabilities: Set<AiCapability> = setOf(AiCapability.PLAN_RENDER)

    override fun availability(): AiAvailability = AiAvailability.Available(
        mode = AiExecutionMode.RULE_BASED,
        provider = "VATT Render Rules",
        modelVersion = "1"
    )

    override fun execute(
        request: RenderRequest,
        onProgress: (AiProgress) -> Unit
    ): AiResult<RenderPlan> {
        val startedAt = System.currentTimeMillis()
        if (request.sourceWidth <= 0 || request.sourceHeight <= 0 || request.sourceFps <= 0) {
            return AiResult.Failure(AiError(AiErrorType.INVALID_INPUT, "Thông tin video nguồn không hợp lệ."))
        }
        onProgress(AiProgress(0.3f, "Chọn preset xuất 1080p"))
        val warnings = mutableListOf<String>()
        val outputWidth = request.editPlan.outputWidth
        val outputHeight = request.editPlan.outputHeight
        if (request.sourceWidth < outputWidth || request.sourceHeight < outputHeight) {
            warnings += "Video nguồn nhỏ hơn 1080p, xuất sẽ phóng lớn và có thể giảm độ nét."
        }
        if (request.availableRamMb < 2048L) {
            warnings += "RAM khả dụng thấp, nên đóng ứng dụng khác trước khi xuất."
        }
        val frameRate = request.sourceFps.coerceIn(24, 30); if (frameRate != request.sourceFps) { warnings += "FPS nguồn ${request.sourceFps} sẽ được chuyển thành ${frameRate} FPS khi xuất." }
        val pixels = outputWidth.toLong() * outputHeight.toLong()
        val videoBitrate = when {
            pixels >= 1920L * 1080L -> 12_000_000
            pixels >= 1080L * 1080L -> 8_000_000
            else -> 6_000_000
        }
        val audioBitrate = 192_000
        val durationSeconds = request.editPlan.estimatedDurationMs / 1000.0
        val estimatedBytes = ((videoBitrate + audioBitrate) * durationSeconds / 8.0).toLong()
        onProgress(AiProgress(1f, "Preset xuất hoàn tất"))
        return AiResult.Success(
            output = RenderPlan(
                outputWidth = outputWidth,
                outputHeight = outputHeight,
                frameRate = frameRate,
                videoBitrateBps = videoBitrate,
                audioBitrateBps = audioBitrate,
                estimatedOutputBytes = estimatedBytes,
                warnings = warnings
            ),
            provenance = AiProvenance(
                brainId = id,
                mode = AiExecutionMode.RULE_BASED,
                provider = "VATT Render Rules",
                modelVersion = "1",
                startedAtEpochMs = startedAt,
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                warnings = warnings
            )
        )
    }
}
