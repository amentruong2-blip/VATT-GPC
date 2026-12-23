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
import com.vatt.gpc.model.EditPlan;import java.util.Locale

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

private fun renderLanguageIndex(): Int { val language = Locale.getDefault().language.lowercase(Locale.ROOT); return when (language) { "vi" -> 0; "en" -> 1; "hi" -> 2; "zh" -> 3; "es" -> 4; "ja" -> 5; "ko" -> 6; "ar" -> 7; else -> 1 } }; private fun renderText(key: String): String { val t = mapOf("invalid" to listOf("Thông tin video nguồn không hợp lệ.","Invalid source video information.","स्रोत वीडियो की जानकारी अमान्य है।","源视频信息无效。","La información del video de origen no es válida.","元の動画情報が無効です。","원본 동영상 정보가 유효하지 않습니다.","معلومات فيديو المصدر غير صالحة."), "preset" to listOf("Chọn preset xuất 1080p","Selecting 1080p export preset","1080p निर्यात प्रीसेट चुना जा रहा है","正在选择 1080p 导出预设","Seleccionando el ajuste de exportación 1080p","1080p書き出しプリセットを選択中","1080p 내보내기 프리셋 선택 중","جارٍ اختيار إعداد التصدير 1080p"), "upscale" to listOf("Video nguồn nhỏ hơn 1080p, xuất sẽ phóng lớn và có thể giảm độ nét.","Source video is below 1080p; upscaling may reduce sharpness.","स्रोत वीडियो 1080p से छोटा है; अपस्केल से स्पष्टता घट सकती है।","源视频低于 1080p，放大可能降低清晰度。","El video de origen es inferior a 1080p; ampliarlo puede reducir la nitidez.","元の動画は1080p未満です。拡大すると鮮明さが低下する場合があります。","원본 동영상이 1080p 미만입니다. 확대하면 선명도가 떨어질 수 있습니다.","فيديو المصدر أقل من 1080p؛ قد يقلل التكبير من الحدة."), "ram" to listOf("RAM khả dụng thấp, nên đóng ứng dụng khác trước khi xuất.","Available RAM is low. Close other apps before exporting.","उपलब्ध RAM कम है। निर्यात से पहले अन्य ऐप बंद करें।","可用内存较低，导出前请关闭其他应用。","La RAM disponible es baja. Cierra otras aplicaciones antes de exportar.","使用可能なRAMが不足しています。書き出し前に他のアプリを閉じてください。","사용 가능한 RAM이 부족합니다. 내보내기 전에 다른 앱을 닫으세요.","ذاكرة RAM المتاحة منخفضة. أغلق التطبيقات الأخرى قبل التصدير."), "done" to listOf("Preset xuất hoàn tất","Export preset ready","निर्यात प्रीसेट तैयार है","导出预设已完成","Ajuste de exportación listo","書き出しプリセット完了","내보내기 프리셋 완료","إعداد التصدير جاهز")); val i = renderLanguageIndex(); return t[key]?.getOrNull(i) ?: key }; private fun fpsWarning(source: Int, target: Int): String { val m = mapOf("vi" to "FPS nguồn ${source} sẽ được chuyển thành ${target} FPS khi xuất.", "en" to "Source FPS ${source} will be converted to ${target} FPS on export.", "hi" to "निर्यात के समय स्रोत FPS ${source} को ${target} FPS में बदला जाएगा।", "zh" to "导出时，源 FPS ${source} 将转换为 ${target} FPS。", "es" to "Los FPS de origen ${source} se convertirán a ${target} FPS al exportar.", "ja" to "書き出し時に元のFPS ${source}を${target} FPSに変換します。", "ko" to "내보내기 시 원본 FPS ${source}가 ${target} FPS로 변환됩니다.", "ar" to "عند التصدير سيتم تحويل معدل الإطارات المصدر ${source} إلى ${target}."); val language = Locale.getDefault().language.lowercase(Locale.ROOT); return m[language] ?: m.getValue("en") }; class RenderBrain : AiBrain<RenderRequest, RenderPlan> {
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
            return AiResult.Failure(AiError(AiErrorType.INVALID_INPUT, renderText("invalid")))
        }
        onProgress(AiProgress(0.3f, renderText("preset")))
        val warnings = mutableListOf<String>()
        val outputWidth = request.editPlan.outputWidth
        val outputHeight = request.editPlan.outputHeight
        if (request.sourceWidth < outputWidth || request.sourceHeight < outputHeight) {
            warnings += renderText("upscale")
        }
        if (request.availableRamMb < 2048L) {
            warnings += renderText("ram")
        }
        val frameRate = request.sourceFps.coerceIn(24, 30); if (frameRate != request.sourceFps) { warnings += fpsWarning(request.sourceFps, frameRate) }
        val pixels = outputWidth.toLong() * outputHeight.toLong()
        val videoBitrate = when {
            pixels >= 1920L * 1080L -> 12_000_000
            pixels >= 1080L * 1080L -> 8_000_000
            else -> 6_000_000
        }
        val audioBitrate = 192_000
        val durationSeconds = request.editPlan.estimatedDurationMs / 1000.0
        val estimatedBytes = ((videoBitrate + audioBitrate) * durationSeconds / 8.0).toLong()
        onProgress(AiProgress(1f, renderText("done")))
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
