package com.vatt.gpc.video

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.vatt.gpc.ai.audio.AudioAnalysisReport
import com.vatt.gpc.ai.audio.AudioAnalysisRequest
import com.vatt.gpc.ai.audio.AudioBrain
import com.vatt.gpc.ai.audio.AudioSegment
import com.vatt.gpc.ai.asr.AsrModelManager
import com.vatt.gpc.ai.asr.SherpaOfflineAsrEngine
import com.vatt.gpc.ai.asr.AsrLanguage
import com.vatt.gpc.ai.core.AiResult
import com.vatt.gpc.ai.subtitle.SubtitleBrain
import com.vatt.gpc.ai.subtitle.SubtitleOptimizationRequest
import com.vatt.gpc.ai.director.DirectorBrain
import com.vatt.gpc.ai.director.DirectorRequest
import com.vatt.gpc.ai.quality.QualityBrain
import com.vatt.gpc.ai.quality.QualityCheckReport
import com.vatt.gpc.ai.quality.QualityCheckRequest
import com.vatt.gpc.ai.render.RenderBrain
import com.vatt.gpc.ai.render.RenderPlan
import com.vatt.gpc.ai.render.RenderRequest
import com.vatt.gpc.model.EditAspectRatio;import com.vatt.gpc.model.AppliedTemplate;import com.vatt.gpc.model.ClipMotion;import com.vatt.gpc.quality.ExportQualityInspector;import com.vatt.gpc.quality.ExportQualityReport
import com.vatt.gpc.model.EditPlan
import com.vatt.gpc.model.SubtitleSegment
import java.io.File;import android.graphics.BitmapFactory;import android.util.Base64;import com.vatt.gpc.ai.online.OnlineAiClient;import com.vatt.gpc.ai.online.OnlineAiEditSuggestions;import com.vatt.gpc.ai.vision.FrameSample;import com.vatt.gpc.ai.vision.VisionAnalysisReport;import com.vatt.gpc.ai.vision.VisionAnalysisRequest;import com.vatt.gpc.ai.vision.VisionBrain;import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors

data class AutoEditResult(
    val editPlan: EditPlan,
    val renderPlan: RenderPlan,
    val audioReport: AudioAnalysisReport,
    val qualityReport: QualityCheckReport, val exportQualityReport: ExportQualityReport? = null,
    val outputFile: File,
    val visionFrames: List<VideoFrameSample> = emptyList(), val visionReport: VisionAnalysisReport? = null, val onlineAiSummary: String? = null, val onlineAiSuggestions: OnlineAiEditSuggestions = OnlineAiEditSuggestions()
)

class AutoEditPipeline(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val analysisExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "vatt-auto-edit").apply { isDaemon = true }
    }
    private val autoEditExecutor = AutoEditExecutor(context)

    private companion object {
        // Đoạn audio gửi ASR tối đa 5 giây, đã tính padding 100 ms mỗi phía.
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
        enableVisionAnalysis: Boolean = false, enableOnlineAi: Boolean = false, appliedTemplate: AppliedTemplate = AppliedTemplate.DEFAULT, asrLanguage: AsrLanguage = AsrLanguage.VIETNAMESE, enableMotion: Boolean = true,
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
                    VideoFrameSampler(context).sampleFrames(sourceUri, maxFrames = visionFrameCount).getOrElse { error ->
                        postProgress(onProgress, "Vision lỗi: " + (error.message ?: error.javaClass.simpleName) + "; tiếp tục không phân tích hình ảnh", 12)
                        emptyList()
                    }.also { frames -> postProgress(onProgress, "Vision: đã lấy " + frames.size + " frame", 12) }
                } else {
                    emptyList()
                }
                val visionReport: VisionAnalysisReport? = if (visionFrames.isNotEmpty()) { try { val samples = visionFrames.mapNotNull { f -> try { val bytes = Base64.decode(f.jpegBase64, Base64.DEFAULT); val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size); if (bmp == null) null else { val hist = DoubleArray(16); var sum = 0.0; var n = 0; var yy = 0; while (yy < bmp.height) { var xx = 0; while (xx < bmp.width) { val p = bmp.getPixel(xx, yy); val lum = (0.299 * android.graphics.Color.red(p) + 0.587 * android.graphics.Color.green(p) + 0.114 * android.graphics.Color.blue(p)) / 255.0; hist[(lum * 15).toInt().coerceIn(0, 15)] += 1.0; sum += lum; n++; xx += 8 }; yy += 8 }; bmp.recycle(); if (n == 0) null else FrameSample(timeMs = f.timestampMs, luminanceHistogram = hist.map { it / n }, averageBrightness = sum / n) } } catch (_: Throwable) { null } }; if (samples.isEmpty()) null else when (val vr = VisionBrain().execute(VisionAnalysisRequest(frames = samples))) { is AiResult.Success -> vr.output; else -> null } } catch (_: Throwable) { null } } else null; val onlineAiSummary: String? = if (enableOnlineAi && visionFrames.isNotEmpty()) { try { postProgress(onProgress, "Online AI: phân tích frame", 13); runBlocking { OnlineAiClient(context).analyzeFrames("Trả về JSON duy nhất với các khóa summary, suggestedTitle, subtitleCorrections (startMs, endMs, text), cutPointsMs. Mô tả ngắn nội dung video, gợi ý tiêu đề, sửa phụ đề và điểm cắt cảnh.", visionFrames) }.getOrElse { postProgress(onProgress, "Online AI lỗi; tiếp tục xuất", 13); null } } catch (_: Throwable) { postProgress(onProgress, "Online AI lỗi; tiếp tục xuất", 13); null } } else null; val onlineAiSuggestions = OnlineAiEditSuggestions.parse(onlineAiSummary); postProgress(onProgress, "Tách và phân tích âm thanh", 15)
                val pcm = AudioPcmExtractor(context).extractMono16k(sourceUri)
                val audioResult = AudioBrain().execute(
                    AudioAnalysisRequest(
                        pcm16MonoSamples = pcm.pcm16MonoSamples,
                        sampleRateHz = pcm.sampleRateHz
                    )
                )
                val audioReport = when (audioResult) {
                    is AiResult.Success -> audioResult.output
                    is AiResult.Failure -> throw IllegalStateException(audioResult.error.message)
                }

                val effectiveSubtitles = if (subtitles.isNotEmpty()) {
                    postProgress(
                        onProgress,
                        "Giữ nguyên phụ đề người dùng đã cung cấp",
                        25
                    )
                    subtitles
                } else {
                    try {
                        transcribeWithOfflineAsr(
                            pcm16 = pcm.pcm16MonoSamples,
                            sampleRate = pcm.sampleRateHz,
                            durationMs = metadata.durationMs,
                            speechSegments = audioReport.speechSegments,
                            asrLanguage = asrLanguage, onProgress = onProgress
                        )
                    } catch (error: Throwable) {
                        postProgress(
                            onProgress,
                            "ASR offline lỗi: " + (error.message ?: error.javaClass.simpleName) +
                                "; tiếp tục Auto Edit không phụ đề",
                            30
                        )
                        emptyList()
                    }
                }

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
                val editPlan = when (directorResult) {
                    is AiResult.Success -> directorResult.output
                    is AiResult.Failure -> throw IllegalStateException(directorResult.error.message)
                }

                postProgress(onProgress, "Chọn preset xuất 1080p", 45)
                val renderResult = RenderBrain().execute(
                    RenderRequest(
                        editPlan = editPlan,
                        sourceWidth = metadata.width,
                        sourceHeight = metadata.height,
                        sourceFps = metadata.fps
                    )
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
                    throw IllegalStateException(
                        qualityReport.issues.joinToString(separator = "\n") { it.message }
                    )
                }

                mainHandler.post {
                    onProgress("Đang xuất video 1080p", 60)
                    autoEditExecutor.export(
                        editPlan = editPlan,
                        renderPlan = renderPlan,
                        outputFile = outputFile,
                        backgroundMusicUri = backgroundMusicUri,
                        backgroundMusicVolume = if (appliedTemplate.id == "default") backgroundMusicVolume else appliedTemplate.sanitized().backgroundMusicVolume,
                        titleText = if ((title.isBlank() || title == "Video Auto Edit") && onlineAiSuggestions.suggestedTitle.isNotBlank()) onlineAiSuggestions.suggestedTitle else title,
                        titleDurationMs = if (appliedTemplate.id == "default") titleDurationMs else appliedTemplate.sanitized().titleDurationMs, appliedTemplate = appliedTemplate,
                        onProgress = { percent -> onProgress("Đang xuất video 1080p", 60 + (percent * 40 / 100)) },
                        onCompleted = { file ->
                            onProgress("Auto Edit hoàn tất", 100)
                            onCompleted(
                                AutoEditResult(
                                    editPlan = editPlan,
                                    renderPlan = renderPlan,
                                    audioReport = audioReport,
                                    qualityReport = qualityReport, exportQualityReport = ExportQualityInspector.inspect(file),
                                    outputFile = file,
                                    visionFrames = visionFrames, visionReport = visionReport, onlineAiSummary = onlineAiSummary, onlineAiSuggestions = onlineAiSuggestions
                                )
                            )
                        },
                        onError = onError
                    )
                }
            } catch (error: Exception) {
                mainHandler.post { onError(error.message ?: error.javaClass.simpleName) }
            }
        }
    }

    fun cancel() {
        autoEditExecutor.cancel()
    }

    fun shutdown() {
        cancel()
        analysisExecutor.shutdownNow()
    }

    private data class VideoMetadata(
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val fps: Int
    )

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
        } finally {
            retriever.release()
        }
    }

    private fun transcribeWithOfflineAsr(
        pcm16: ShortArray,
        sampleRate: Int,
        durationMs: Long,
        speechSegments: List<AudioSegment>, asrLanguage: AsrLanguage,
        onProgress: (String, Int) -> Unit
    ): List<SubtitleSegment> {
        val descriptor = asrLanguage.descriptor
        val modelManager = AsrModelManager(context)
        val modelDirectory = modelManager.modelDirectory(descriptor)
        val missingFiles = descriptor.requiredFiles.filter { fileName ->
            val file = java.io.File(modelDirectory, fileName)
            !file.isFile || file.length() <= 0L
        }
        if (missingFiles.isNotEmpty()) {
            postProgress(
                onProgress,
                "ASR offline chưa cài model tiếng Việt; tiếp tục Auto Edit không phụ đề",
                25
            )
            return emptyList()
        }
        val speechRanges = speechSegments
            .filter { it.isSpeech && it.endMs > it.startMs }
            .flatMap { segment ->
                val ranges = mutableListOf<Pair<Long, Long>>()
                var rangeStartMs = segment.startMs
                while (rangeStartMs < segment.endMs) {
                    val rangeEndMs = minOf(rangeStartMs + (MAX_ASR_SEGMENT_MS - 2 * ASR_PADDING_MS), segment.endMs)
                    ranges += rangeStartMs to rangeEndMs
                    rangeStartMs = rangeEndMs
                }
                ranges
            }
        if (speechRanges.isEmpty()) {
            postProgress(
                onProgress,
                "ASR offline không có đoạn nói để nhận dạng; tiếp tục Auto Edit không phụ đề",
                25
            )
            return emptyList()
        }
        val rawSubtitles = mutableListOf<SubtitleSegment>()
        var engine: SherpaOfflineAsrEngine? = null
        try {
            val activeEngine = SherpaOfflineAsrEngine(descriptor)
            engine = activeEngine
            try {
                activeEngine.initialize(modelDirectory.absolutePath).getOrThrow()
            } catch (error: Throwable) {
                postProgress(
                    onProgress,
                    "ASR offline lỗi khởi tạo: ${error.message ?: error.javaClass.simpleName}; " +
                        "tiếp tục Auto Edit không phụ đề",
                    25
                )
                return emptyList()
            }
            for ((index, range) in speechRanges.withIndex()) {
                val chunkStartMs = (range.first - ASR_PADDING_MS).coerceAtLeast(0L)
                val chunkEndMs = (range.second + ASR_PADDING_MS).coerceAtMost(durationMs)
                val startSample = (chunkStartMs * sampleRate / 1000L)
                    .toInt().coerceIn(0, pcm16.size)
                val endSample = (chunkEndMs * sampleRate / 1000L)
                    .toInt().coerceIn(0, pcm16.size)
                if (endSample <= startSample) continue
                postProgress(
                    onProgress,
                    "ASR offline đang nhận dạng đoạn ${index + 1}/${speechRanges.size} (${chunkStartMs}-${chunkEndMs} ms)",
                    25 + index * 5 / speechRanges.size
                )
                val chunk = pcm16.copyOfRange(startSample, endSample)
                val transcription = try {
                    activeEngine.transcribe(chunk, sampleRate).getOrThrow()
                } catch (error: Throwable) {
                    postProgress(
                        onProgress,
                        "ASR offline lỗi đoạn ${index + 1}/${speechRanges.size}: " +
                            "${error.message ?: error.javaClass.simpleName}; " +
                            "tiếp tục Auto Edit không phụ đề",
                        30
                    )
                    return emptyList()
                }
                transcription.segments.forEach { segment ->
                    rawSubtitles += SubtitleSegment(
                        id = "asr-${rawSubtitles.size + 1}",
                        startMs = chunkStartMs + segment.startMs,
                        endMs = chunkStartMs + segment.endMs,
                        text = segment.text
                    )
                }
            }
        } catch (error: Throwable) {
            postProgress(
                onProgress,
                "ASR offline lỗi: ${error.message ?: error.javaClass.simpleName}; " +
                    "tiếp tục Auto Edit không phụ đề",
                30
            )
            return emptyList()
        } finally {
            try {
                engine?.close()
            } catch (_: Throwable) {
            }
        }
        if (rawSubtitles.isEmpty()) {
            postProgress(
                onProgress,
                "ASR offline không nhận dạng được lời nói; tiếp tục Auto Edit không phụ đề",
                30
            )
            return emptyList()
        }
        val optimizedResult = try {
            SubtitleBrain().execute(
                SubtitleOptimizationRequest(
                    segments = rawSubtitles,
                    durationMs = durationMs
                )
            )
        } catch (error: Throwable) {
            postProgress(
                onProgress,
                "ASR offline đã tạo phụ đề nhưng tối ưu lỗi: " +
                    (error.message ?: error.javaClass.simpleName),
                30
            )
            return rawSubtitles
        }
        return when (optimizedResult) {
            is AiResult.Success -> {
                val optimized = optimizedResult.output.optimizedSegments
                postProgress(
                    onProgress,
                    "ASR offline đã tạo ${optimized.size} đoạn phụ đề",
                    30
                )
                optimized
            }
            is AiResult.Failure -> {
                postProgress(
                    onProgress,
                    "ASR offline đã tạo phụ đề nhưng tối ưu thất bại: " +
                        optimizedResult.error.message,
                    30
                )
                rawSubtitles
            }
        }
    }

    private fun postProgress(onProgress: (String, Int) -> Unit, message: String, percent: Int) {
        mainHandler.post { onProgress(message, percent) }
    }
}
