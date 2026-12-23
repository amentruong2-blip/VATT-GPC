package com.vatt.gpc.video

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import com.vatt.gpc.ai.asr.AsrLanguage
import com.vatt.gpc.ai.asr.AsrModelManager
import com.vatt.gpc.ai.asr.SherpaOfflineAsrEngine
import com.vatt.gpc.ai.audio.AudioAnalysisReport
import com.vatt.gpc.ai.audio.AudioAnalysisRequest
import com.vatt.gpc.ai.audio.AudioBrain
import com.vatt.gpc.ai.audio.AudioSegment
import com.vatt.gpc.ai.core.AiResult
import com.vatt.gpc.ai.director.DirectorBrain
import com.vatt.gpc.ai.director.DirectorRequest
import com.vatt.gpc.ai.online.OnlineAiClient
import com.vatt.gpc.ai.online.OnlineAiEditSuggestions
import com.vatt.gpc.ai.quality.QualityBrain
import com.vatt.gpc.ai.quality.QualityCheckReport
import com.vatt.gpc.ai.quality.QualityCheckRequest
import com.vatt.gpc.ai.render.RenderBrain
import com.vatt.gpc.ai.render.RenderPlan
import com.vatt.gpc.ai.render.RenderRequest
import com.vatt.gpc.ai.subtitle.SubtitleBrain
import com.vatt.gpc.ai.subtitle.SubtitleOptimizationRequest
import com.vatt.gpc.ai.vision.FrameSample
import com.vatt.gpc.ai.vision.VisionAnalysisReport
import com.vatt.gpc.ai.vision.VisionAnalysisRequest
import com.vatt.gpc.ai.vision.VisionBrain
import com.vatt.gpc.model.AppliedTemplate
import com.vatt.gpc.model.EditAspectRatio
import com.vatt.gpc.model.EditClip
import com.vatt.gpc.model.EditPlan
import com.vatt.gpc.model.SubtitleSegment
import com.vatt.gpc.quality.ExportQualityInspector
import com.vatt.gpc.quality.ExportQualityReport
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.runBlocking

data class AutoEditResult(
    val editPlan: EditPlan,
    val renderPlan: RenderPlan,
    val audioReport: AudioAnalysisReport,
    val qualityReport: QualityCheckReport,
    val exportQualityReport: ExportQualityReport? = null,
    val outputFile: File,
    val visionFrames: List<VideoFrameSample> = emptyList(),
    val visionReport: VisionAnalysisReport? = null,
    val onlineAiSummary: String? = null,
    val onlineAiSuggestions: OnlineAiEditSuggestions = OnlineAiEditSuggestions()
)

class AutoEditPipeline(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val analysisExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "vatt-auto-edit").apply { isDaemon = true }
    }
    private val autoEditExecutor = AutoEditExecutor(context)

    private companion object {
        const val MAX_ASR_SEGMENT_MS = 5_000L
        const val ASR_PADDING_MS = 100L
    }

    fun run(
        sourceUri: Uri,
        title: String,
        aspectRatio: EditAspectRatio,
        subtitles: List<SubtitleSegment> = emptyList(),
        outputFile: File,
        backgroundMusicUri: Uri? = null,
        backgroundMusicVolume: Float = 0.35f,
        titleDurationMs: Long = 3_000L,
        enableVisionAnalysis: Boolean = false,
        enableOnlineAi: Boolean = false,
        appliedTemplate: AppliedTemplate = AppliedTemplate.DEFAULT,
        asrLanguage: AsrLanguage = AsrLanguage.VIETNAMESE,
        enableMotion: Boolean = true,
        visionFrameCount: Int = VideoFrameSampler.DEFAULT_MAX_FRAMES,
        onProgress: (String, Int) -> Unit = { _, _ -> },
        onCompleted: (AutoEditResult) -> Unit,
        onError: (String) -> Unit
    ) {
        analysisExecutor.execute {
            try {
                postProgress(onProgress, "Đọc thông tin video", 5)
                val metadata = readMetadata(sourceUri)
                val visionFrames = if (enableVisionAnalysis) {
                    postProgress(onProgress, "Vision: lấy frame phân tích hình ảnh", 10)
                    VideoFrameSampler(context)
                        .sampleFrames(sourceUri, maxFrames = visionFrameCount)
                        .getOrElse { error ->
                            postProgress(onProgress, "Vision lỗi: ${error.message ?: error.javaClass.simpleName}; tiếp tục không phân tích hình ảnh", 12)
                            emptyList()
                        }.also { frames ->
                            postProgress(onProgress, "Vision: đã lấy ${frames.size} frame", 12)
                        }
                } else emptyList()

                val visionReport: VisionAnalysisReport? = if (visionFrames.isNotEmpty()) {
                    try {
                        val samples = visionFrames.mapNotNull { frame ->
                            try {
                                val bytes = Base64.decode(frame.jpegBase64, Base64.DEFAULT)
                                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                if (bitmap == null) null else {
                                    val histogram = DoubleArray(16)
                                    var sum = 0.0
                                    var count = 0
                                    var y = 0
                                    while (y < bitmap.height) {
                                        var x = 0
                                        while (x < bitmap.width) {
                                            val pixel = bitmap.getPixel(x, y)
                                            val luminance = (0.299 * android.graphics.Color.red(pixel) +
                                                0.587 * android.graphics.Color.green(pixel) +
                                                0.114 * android.graphics.Color.blue(pixel)) / 255.0
                                            histogram[(luminance * 15).toInt().coerceIn(0, 15)] += 1.0
                                            sum += luminance
                                            count++
                                            x += 8
                                        }
                                        y += 8
                                    }
                                    bitmap.recycle()
                                    if (count == 0) null else FrameSample(
                                        timeMs = frame.timestampMs,
                                        luminanceHistogram = histogram.map { it / count },
                                        averageBrightness = sum / count
                                    )
                                }
                            } catch (_: Throwable) { null }
                        }
                        if (samples.isEmpty()) null else when (
                            val result = VisionBrain().execute(VisionAnalysisRequest(frames = samples))
                        ) {
                            is AiResult.Success -> result.output
                            else -> null
                        }
                    } catch (_: Throwable) { null }
                } else null

                val onlineAiSummary: String? = if (enableOnlineAi && visionFrames.isNotEmpty()) {
                    try {
                        postProgress(onProgress, "Online AI: phân tích frame", 13)
                        runBlocking {
                            OnlineAiClient(context).analyzeFrames(
                                "Trả về JSON duy nhất với các khóa summary, suggestedTitle, subtitleCorrections (startMs, endMs, text), cutPointsMs. Mô tả ngắn nội dung video, gợi ý tiêu đề, sửa phụ đề và điểm cắt cảnh.",
                                visionFrames
                            )
                        }.getOrElse {
                            postProgress(onProgress, "Online AI lỗi; tiếp tục xuất", 13)
                            null
                        }
                    } catch (_: Throwable) {
                        postProgress(onProgress, "Online AI lỗi; tiếp tục xuất", 13)
                        null
                    }
                } else null

                val onlineAiSuggestions = OnlineAiEditSuggestions.parse(onlineAiSummary)

                postProgress(onProgress, "Tách và phân tích âm thanh", 15)
                val pcm = AudioPcmExtractor(context).extractMono16k(sourceUri)
                val audioResult = AudioBrain().execute(
                    AudioAnalysisRequest(pcm.pcm16MonoSamples, pcm.sampleRateHz)
                )
                val audioReport = when (audioResult) {
                    is AiResult.Success -> audioResult.output
                    is AiResult.Failure -> throw IllegalStateException(audioResult.error.message)
                }

                val asrSubtitles = if (subtitles.isNotEmpty()) {
                    postProgress(onProgress, "Giữ nguyên phụ đề người dùng đã cung cấp", 25)
                    subtitles
                } else try {
                    transcribeWithOfflineAsr(
                        pcm16 = pcm.pcm16MonoSamples,
                        sampleRate = pcm.sampleRateHz,
                        durationMs = metadata.durationMs,
                        speechSegments = audioReport.speechSegments,
                        asrLanguage = asrLanguage,
                        onProgress = onProgress
                    )
                } catch (error: Throwable) {
                    postProgress(onProgress, "ASR offline lỗi: ${error.message ?: error.javaClass.simpleName}; tiếp tục Auto Edit không phụ đề", 30)
                    emptyList()
                }

                val effectiveSubtitles = applySubtitleCorrections(
                    original = asrSubtitles,
                    corrections = onlineAiSuggestions.subtitleCorrections,
                    sourceDurationMs = metadata.durationMs
                )

                postProgress(onProgress, "Director lập kế hoạch dựng", 35)
                val directorResult = DirectorBrain().execute(
                    DirectorRequest(
                        title = title,
                        sourceUri = sourceUri.toString(),
                        sourceDurationMs = metadata.durationMs,
                        speechSegments = audioReport.speechSegments,
                        subtitles = effectiveSubtitles,
                        aspectRatio = aspectRatio,
                        removeLongSilence = true
                    )
                )
                val directorPlan = when (directorResult) {
                    is AiResult.Success -> directorResult.output
                    is AiResult.Failure -> throw IllegalStateException(directorResult.error.message)
                }
                val editPlan = applyCutPoints(directorPlan, onlineAiSuggestions.cutPointsMs)

                postProgress(onProgress, "Chọn preset xuất 1080p", 45)
                val renderResult = RenderBrain().execute(
                    RenderRequest(editPlan, metadata.width, metadata.height, metadata.fps)
                )
                val renderPlan = when (renderResult) {
                    is AiResult.Success -> renderResult.output
                    is AiResult.Failure -> throw IllegalStateException(renderResult.error.message)
                }

                postProgress(onProgress, "Kiểm tra chất lượng kế hoạch", 55)
                val qualityResult = QualityBrain().execute(
                    QualityCheckRequest(
                        videoDurationMs = editPlan.estimatedDurationMs,
                        videoWidth = renderPlan.outputWidth,
                        videoHeight = renderPlan.outputHeight,
                        hasAudio = true,
                        subtitles = editPlan.subtitles,
                        expectedWidth = renderPlan.outputWidth,
                        expectedHeight = renderPlan.outputHeight
                    )
                )
                val qualityReport = when (qualityResult) {
                    is AiResult.Success -> qualityResult.output
                    is AiResult.Failure -> throw IllegalStateException(qualityResult.error.message)
                }
                if (qualityReport.hasErrors) {
                    throw IllegalStateException(qualityReport.issues.joinToString("\n") { it.message })
                }

                mainHandler.post {
                    onProgress("Đang xuất video 1080p", 60)
                    autoEditExecutor.export(
                        editPlan = editPlan,
                        renderPlan = renderPlan,
                        outputFile = outputFile,
                        backgroundMusicUri = backgroundMusicUri,
                        backgroundMusicVolume = if (appliedTemplate.id == "default") backgroundMusicVolume
                            else appliedTemplate.sanitized().backgroundMusicVolume,
                        titleText = if ((title.isBlank() || title == "Video Auto Edit") &&
                            onlineAiSuggestions.suggestedTitle.isNotBlank())
                            onlineAiSuggestions.suggestedTitle else title,
                        titleDurationMs = if (appliedTemplate.id == "default") titleDurationMs
                            else appliedTemplate.sanitized().titleDurationMs,
                        appliedTemplate = appliedTemplate,
                        onProgress = { percent ->
                            onProgress("Đang xuất video 1080p", 60 + percent * 40 / 100)
                        },
                        onCompleted = { file ->
                            onProgress("Auto Edit hoàn tất", 100)
                            onCompleted(AutoEditResult(
                                editPlan = editPlan,
                                renderPlan = renderPlan,
                                audioReport = audioReport,
                                qualityReport = qualityReport,
                                exportQualityReport = ExportQualityInspector.inspect(file),
                                outputFile = file,
                                visionFrames = visionFrames,
                                visionReport = visionReport,
                                onlineAiSummary = onlineAiSummary,
                                onlineAiSuggestions = onlineAiSuggestions
                            ))
                        },
                        onError = onError
                    )
                }
            } catch (error: Exception) {
                mainHandler.post { onError(error.message ?: error.javaClass.simpleName) }
            }
        }
    }

    private fun applySubtitleCorrections(
        original: List<SubtitleSegment>,
        corrections: List<com.vatt.gpc.ai.online.SubtitleCorrection>,
        sourceDurationMs: Long
    ): List<SubtitleSegment> {
        if (corrections.isEmpty()) return original
        val valid = corrections.filter {
            it.startMs >= 0L && it.endMs > it.startMs &&
                it.endMs <= sourceDurationMs && it.text.isNotBlank()
        }.sortedBy { it.startMs }
        if (valid.isEmpty()) return original
        val accepted = mutableListOf<com.vatt.gpc.ai.online.SubtitleCorrection>()
        valid.forEach { correction ->
            if (accepted.none { correction.startMs < it.endMs && correction.endMs > it.startMs }) {
                accepted += correction
            }
        }
        val retained = original.filter { segment ->
            accepted.none { segment.startMs < it.endMs && segment.endMs > it.startMs }
        }
        val corrected = accepted.mapIndexed { index, correction ->
            SubtitleSegment(
                id = "online-ai-correction-${index + 1}",
                startMs = correction.startMs,
                endMs = correction.endMs,
                text = correction.text.trim()
            )
        }
        return (retained + corrected).sortedBy { it.startMs }
    }

    private fun applyCutPoints(plan: EditPlan, cutPointsMs: List<Long>): EditPlan {
        val points = cutPointsMs.filter { it > 0L }.distinct().sorted()
        if (points.isEmpty()) return plan
        val splitClips = mutableListOf<EditClip>()
        plan.clips.forEach { clip ->
            val boundaries = points.filter { it > clip.startMs && it < clip.endMs }
            if (boundaries.isEmpty()) splitClips += clip else {
                val positions = listOf(clip.startMs) + boundaries + listOf(clip.endMs)
                for (index in 0 until positions.lastIndex) {
                    val start = positions[index]
                    val end = positions[index + 1]
                    if (end > start) splitClips += clip.copy(
                        id = "${clip.id}-ai-cut-${index + 1}",
                        startMs = start,
                        endMs = end
                    )
                }
            }
        }
        return if (splitClips.size == plan.clips.size) plan else plan.copy(clips = splitClips)
    }

    fun cancel() { autoEditExecutor.cancel() }

    fun shutdown() {
        cancel()
        analysisExecutor.shutdownNow()
    }

    private data class VideoMetadata(val durationMs: Long, val width: Int, val height: Int, val fps: Int)

    private fun readMetadata(uri: Uri): VideoMetadata {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val fps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()?.toInt() ?: 30
            require(durationMs > 0L && width > 0 && height > 0) { "Không đọc được thông tin video." }
            return VideoMetadata(durationMs, width, height, fps.coerceIn(1, 120))
        } finally { retriever.release() }
    }

    private fun transcribeWithOfflineAsr(
        pcm16: ShortArray,
        sampleRate: Int,
        durationMs: Long,
        speechSegments: List<AudioSegment>,
        asrLanguage: AsrLanguage,
        onProgress: (String, Int) -> Unit
    ): List<SubtitleSegment> {
        val descriptor = asrLanguage.descriptor
        val modelDirectory = AsrModelManager(context).modelDirectory(descriptor)
        val missing = descriptor.requiredFiles.filter { name ->
            val file = File(modelDirectory, name)
            !file.isFile || file.length() <= 0L
        }
        if (missing.isNotEmpty()) {
            postProgress(onProgress, "ASR offline chưa cài model; tiếp tục Auto Edit không phụ đề", 25)
            return emptyList()
        }
        val speechRanges = speechSegments.filter { it.isSpeech && it.endMs > it.startMs }
            .flatMap { segment ->
                val ranges = mutableListOf<Pair<Long, Long>>()
                var start = segment.startMs
                while (start < segment.endMs) {
                    val end = minOf(start + MAX_ASR_SEGMENT_MS - 2 * ASR_PADDING_MS, segment.endMs)
                    ranges += start to end
                    start = end
                }
                ranges
            }
        if (speechRanges.isEmpty()) {
            postProgress(onProgress, "ASR offline không có đoạn nói để nhận dạng; tiếp tục Auto Edit không phụ đề", 25)
            return emptyList()
        }
        val raw = mutableListOf<SubtitleSegment>()
        var engine: SherpaOfflineAsrEngine? = null
        try {
            val active = SherpaOfflineAsrEngine(descriptor)
            engine = active
            try { active.initialize(modelDirectory.absolutePath).getOrThrow() } catch (error: Throwable) {
                postProgress(onProgress, "ASR offline lỗi khởi tạo: ${error.message ?: error.javaClass.simpleName}; tiếp tục Auto Edit không phụ đề", 25)
                return emptyList()
            }
            for ((index, range) in speechRanges.withIndex()) {
                val chunkStart = (range.first - ASR_PADDING_MS).coerceAtLeast(0L)
                val chunkEnd = (range.second + ASR_PADDING_MS).coerceAtMost(durationMs)
                val startSample = (chunkStart * sampleRate / 1000L).toInt().coerceIn(0, pcm16.size)
                val endSample = (chunkEnd * sampleRate / 1000L).toInt().coerceIn(0, pcm16.size)
                if (endSample <= startSample) continue
                postProgress(onProgress, "ASR offline đang nhận dạng đoạn ${index + 1}/${speechRanges.size} ($chunkStart-$chunkEnd ms)", 25 + index * 5 / speechRanges.size)
                val transcription = try {
                    active.transcribe(pcm16.copyOfRange(startSample, endSample), sampleRate).getOrThrow()
                } catch (error: Throwable) {
                    postProgress(onProgress, "ASR offline lỗi đoạn ${index + 1}/${speechRanges.size}: ${error.message ?: error.javaClass.simpleName}; tiếp tục Auto Edit không phụ đề", 30)
                    return emptyList()
                }
                transcription.segments.forEach { segment ->
                    raw += SubtitleSegment("asr-${raw.size + 1}", chunkStart + segment.startMs, chunkStart + segment.endMs, segment.text)
                }
            }
        } catch (error: Throwable) {
            postProgress(onProgress, "ASR offline lỗi: ${error.message ?: error.javaClass.simpleName}; tiếp tục Auto Edit không phụ đề", 30)
            return emptyList()
        } finally {
            try { engine?.close() } catch (_: Throwable) {}
        }
        if (raw.isEmpty()) {
            postProgress(onProgress, "ASR offline không nhận dạng được lời nói; tiếp tục Auto Edit không phụ đề", 30)
            return emptyList()
        }
        val optimizedResult = try {
            SubtitleBrain().execute(SubtitleOptimizationRequest(raw, durationMs))
        } catch (error: Throwable) {
            postProgress(onProgress, "ASR offline đã tạo phụ đề nhưng tối ưu lỗi: ${error.message ?: error.javaClass.simpleName}", 30)
            return raw
        }
        return when (optimizedResult) {
            is AiResult.Success -> {
                val optimized = optimizedResult.output.optimizedSegments
                postProgress(onProgress, "ASR offline đã tạo ${optimized.size} đoạn phụ đề", 30)
                optimized
            }
            is AiResult.Failure -> {
                postProgress(onProgress, "ASR offline đã tạo phụ đề nhưng tối ưu thất bại: ${optimizedResult.error.message}", 30)
                raw
            }
        }
    }

    private fun postProgress(onProgress: (String, Int) -> Unit, message: String, percent: Int) {
        mainHandler.post { onProgress(message, percent) }
    }
}
