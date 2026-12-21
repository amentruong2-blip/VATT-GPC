package com.vatt.gpc.ai.vision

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
import kotlin.math.abs

data class FrameSample(
    val timeMs: Long,
    val luminanceHistogram: List<Double>,
    val averageBrightness: Double
)

data class VisionAnalysisRequest(
    val frames: List<FrameSample>,
    val sceneCutThreshold: Double = 0.35,
    val minSceneDurationMs: Long = 500L
)

data class VisionAnalysisReport(
    val sceneCutsMs: List<Long>,
    val keyframeTimesMs: List<Long>,
    val averageBrightness: Double,
    val warnings: List<String> = emptyList()
) {
    val sceneCount: Int get() = keyframeTimesMs.size
}

class VisionBrain : AiBrain<VisionAnalysisRequest, VisionAnalysisReport> {
    override val id: AiBrainId = AiBrainId.VISION
    override val capabilities: Set<AiCapability> = setOf(AiCapability.ANALYZE_VIDEO)

    override fun availability(): AiAvailability = AiAvailability.Available(
        mode = AiExecutionMode.RULE_BASED,
        provider = "VATT Vision Scene Detection",
        modelVersion = "1"
    )

    override fun execute(
        request: VisionAnalysisRequest,
        onProgress: (AiProgress) -> Unit
    ): AiResult<VisionAnalysisReport> {
        val startedAt = System.currentTimeMillis()
        val invalidReason = validate(request)
        if (invalidReason != null) {
            return AiResult.Failure(AiError(AiErrorType.INVALID_INPUT, invalidReason))
        }

        onProgress(AiProgress(0.1f, "Phân tích khung hình và histogram độ sáng"))
        val warnings = mutableListOf<String>()
        val sortedFrames = request.frames.sortedBy { it.timeMs }
        if (sortedFrames != request.frames) {
            warnings += "Khung hình đầu vào chưa sắp xếp theo thời gian, đã tự sắp xếp lại."
        }
        if (sortedFrames.map { it.timeMs }.toSet().size != sortedFrames.size) {
            warnings += "Có khung hình trùng mốc thời gian."
        }

        val normalizedHistograms = sortedFrames.map { normalize(it.luminanceHistogram) }
        val sceneCutsMs = mutableListOf<Long>()
        val keyframeTimesMs = mutableListOf(sortedFrames.first().timeMs)
        var lastSceneStartMs = sortedFrames.first().timeMs
        var suppressedCuts = 0

        for (index in 1 until sortedFrames.size) {
            val distance = histogramDistance(
                normalizedHistograms[index - 1],
                normalizedHistograms[index]
            )
            if (distance > request.sceneCutThreshold) {
                val cutTimeMs = sortedFrames[index].timeMs
                if (cutTimeMs - lastSceneStartMs >= request.minSceneDurationMs) {
                    sceneCutsMs += cutTimeMs
                    keyframeTimesMs += cutTimeMs
                    lastSceneStartMs = cutTimeMs
                } else {
                    suppressedCuts++
                }
            }
            onProgress(
                AiProgress(
                    fraction = 0.1f + 0.8f * index / sortedFrames.size,
                    message = "Phát hiện chuyển cảnh"
                )
            )
        }

        val averageBrightness = sortedFrames.sumOf { it.averageBrightness } / sortedFrames.size
        if (averageBrightness < 0.15) {
            warnings += "Video khá tối, nên tăng sáng khi dựng."
        }
        if (averageBrightness > 0.9) {
            warnings += "Video quá sáng, có thể bị cháy sáng."
        }
        if (sortedFrames.size < 3) {
            warnings += "Số khung hình mẫu ít, kết quả chuyển cảnh có thể chưa đầy đủ."
        }
        if (suppressedCuts > 0) {
            warnings += "Đã bỏ qua $suppressedCuts điểm chuyển cảnh quá gần cảnh trước."
        }
        val durationMs = sortedFrames.last().timeMs - sortedFrames.first().timeMs
        if (sceneCutsMs.isEmpty() && durationMs >= 30_000L) {
            warnings += "Không phát hiện chuyển cảnh trong đoạn dài, nên kiểm tra lại ngưỡng cắt cảnh."
        }

        onProgress(AiProgress(1f, "Phân tích cảnh hoàn tất"))
        return AiResult.Success(
            output = VisionAnalysisReport(
                sceneCutsMs = sceneCutsMs,
                keyframeTimesMs = keyframeTimesMs,
                averageBrightness = averageBrightness,
                warnings = warnings
            ),
            provenance = AiProvenance(
                brainId = id,
                mode = AiExecutionMode.RULE_BASED,
                provider = "VATT Vision Scene Detection",
                modelVersion = "1",
                startedAtEpochMs = startedAt,
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                warnings = warnings
            )
        )
    }

    private fun validate(request: VisionAnalysisRequest): String? {
        if (request.frames.isEmpty()) return "Chưa có khung hình mẫu để phân tích."
        if (request.sceneCutThreshold !in 0.0..1.0) {
            return "Ngưỡng cắt cảnh phải nằm trong khoảng 0 đến 1."
        }
        if (request.minSceneDurationMs < 0L) {
            return "Thời lượng cảnh tối thiểu không được âm."
        }
        val histogramSize = request.frames.first().luminanceHistogram.size
        if (histogramSize == 0) return "Histogram độ sáng không được rỗng."
        for (frame in request.frames) {
            if (frame.timeMs < 0L) return "Mốc thời gian khung hình không được âm."
            if (frame.luminanceHistogram.size != histogramSize) {
                return "Các histogram độ sáng phải có cùng số bin."
            }
            if (frame.luminanceHistogram.any { !it.isFinite() || it < 0.0 }) {
                return "Histogram độ sáng chứa giá trị không hợp lệ."
            }
            if (frame.luminanceHistogram.sum() <= 0.0) {
                return "Histogram độ sáng phải có tổng lớn hơn 0."
            }
            if (!frame.averageBrightness.isFinite() || frame.averageBrightness !in 0.0..1.0) {
                return "Độ sáng trung bình phải nằm trong khoảng 0 đến 1."
            }
        }
        return null
    }

    private fun normalize(histogram: List<Double>): List<Double> {
        val total = histogram.sum()
        return histogram.map { it / total }
    }

    /** Khoảng cách histogram chuẩn hóa trong khoảng 0..1 (nửa tổng chênh lệch tuyệt đối). */
    private fun histogramDistance(first: List<Double>, second: List<Double>): Double =
        0.5 * first.zip(second).sumOf { (a, b) -> abs(a - b) }
}
