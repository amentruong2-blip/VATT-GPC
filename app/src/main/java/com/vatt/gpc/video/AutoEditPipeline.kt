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

data class AutoEditResult(val editPlan: EditPlan, val renderPlan: RenderPlan, val audioReport: AudioAnalysisReport, val qualityReport: QualityCheckReport, val exportQualityReport: ExportQualityReport? = null, val outputFile: File, val visionFrames: List<VideoFrameSample> = emptyList(), val visionReport: VisionAnalysisReport? = null, val onlineAiSummary: String? = null, val onlineAiSuggestions: OnlineAiEditSuggestions = OnlineAiEditSuggestions())

class AutoEditPipeline(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val analysisExecutor = Executors.newSingleThreadExecutor { Thread(it, "vatt-auto-edit").apply { isDaemon = true } }
    private val autoEditExecutor = AutoEditExecutor(context)
    private companion object { const val MAX_ASR_SEGMENT_MS = 5_000L; const val ASR_PADDING_MS = 100L; const val MAX_WORD_SEGMENT_MS = 1_500L }

    fun run(sourceUri: Uri, title: String, aspectRatio: EditAspectRatio, subtitles: List<SubtitleSegment> = emptyList(), outputFile: File, backgroundMusicUri: Uri? = null, backgroundMusicVolume: Float = 0.35f, titleDurationMs: Long = 3_000L, enableVisionAnalysis: Boolean = false, enableOnlineAi: Boolean = false, appliedTemplate: AppliedTemplate = AppliedTemplate.DEFAULT, asrLanguage: AsrLanguage = AsrLanguage.VIETNAMESE, enableMotion: Boolean = true, visionFrameCount: Int = VideoFrameSampler.DEFAULT_MAX_FRAMES, onProgress: (String, Int) -> Unit = { _, _ -> }, onCompleted: (AutoEditResult) -> Unit, onError: (String) -> Unit) {
        analysisExecutor.execute {
            try {
                postProgress(onProgress, "Đọc thông tin video", 5)
                val metadata = readMetadata(sourceUri)
                val visionFrames = if (enableVisionAnalysis) {
                    postProgress(onProgress, "Vision: lấy frame phân tích hình ảnh", 10)
                    VideoFrameSampler(context).sampleFrames(sourceUri, maxFrames = visionFrameCount).getOrElse { postProgress(onProgress, "Vision lỗi: ${it.message ?: it.javaClass.simpleName}; tiếp tục không phân tích hình ảnh", 12); emptyList() }.also { postProgress(onProgress, "Vision: đã lấy ${it.size} frame", 12) }
                } else emptyList()
                val visionReport: VisionAnalysisReport? = if (visionFrames.isNotEmpty()) try {
                    val samples = visionFrames.mapNotNull { frame -> try {
                        val bytes = Base64.decode(frame.jpegBase64, Base64.DEFAULT)
                        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@mapNotNull null
                        val histogram = DoubleArray(16); var sum = 0.0; var count = 0; var y = 0
                        while (y < bitmap.height) { var x = 0; while (x < bitmap.width) { val p = bitmap.getPixel(x, y); val lum = (0.299 * android.graphics.Color.red(p) + 0.587 * android.graphics.Color.green(p) + 0.114 * android.graphics.Color.blue(p)) / 255.0; histogram[(lum * 15).toInt().coerceIn(0, 15)] += 1.0; sum += lum; count++; x += 8 }; y += 8 }
                        bitmap.recycle(); if (count == 0) null else FrameSample(frame.timestampMs, histogram.map { it / count }, sum / count)
                    } catch (_: Throwable) { null } }
                    if (samples.isEmpty()) null else (VisionBrain().execute(VisionAnalysisRequest(samples)) as? AiResult.Success)?.output
                } catch (_: Throwable) { null } else null
                val onlineAiSummary: String? = if (enableOnlineAi && visionFrames.isNotEmpty()) try {
                    postProgress(onProgress, "Online AI: phân tích frame", 13)
                    runBlocking { OnlineAiClient(context).analyzeFrames("Trả về JSON duy nhất với các khóa summary, suggestedTitle, subtitleCorrections (startMs, endMs, text), cutPointsMs. Mô tả ngắn nội dung video, gợi ý tiêu đề, sửa phụ đề và điểm cắt cảnh.", visionFrames) }.getOrElse { postProgress(onProgress, "Online AI lỗi; tiếp tục xuất", 13); null }
                } catch (_: Throwable) { postProgress(onProgress, "Online AI lỗi; tiếp tục xuất", 13); null } else null
                val onlineAiSuggestions = OnlineAiEditSuggestions.parse(onlineAiSummary)
                postProgress(onProgress, "Tách và phân tích âm thanh", 15)
                val pcm = AudioPcmExtractor(context).extractMono16k(sourceUri)
                val audioReport = when (val r = AudioBrain().execute(AudioAnalysisRequest(pcm.pcm16MonoSamples, pcm.sampleRateHz))) { is AiResult.Success -> r.output; is AiResult.Failure -> throw IllegalStateException(r.error.message) }
                val asrSubtitles = if (subtitles.isNotEmpty()) { postProgress(onProgress, "Giữ nguyên phụ đề người dùng đã cung cấp", 25); subtitles } else try { transcribeWithOfflineAsr(pcm.pcm16MonoSamples, pcm.sampleRateHz, metadata.durationMs, audioReport.speechSegments, asrLanguage, onProgress) } catch (e: Throwable) { postProgress(onProgress, "ASR offline lỗi: ${e.message ?: e.javaClass.simpleName}; tiếp tục Auto Edit không phụ đề", 30); emptyList() }
                val effectiveSubtitles = applySubtitleCorrections(asrSubtitles, onlineAiSuggestions.subtitleCorrections, metadata.durationMs)
                postProgress(onProgress, "Director lập kế hoạch dựng", 35)
                val directorPlan = when (val r = DirectorBrain().execute(DirectorRequest(title, sourceUri.toString(), metadata.durationMs, audioReport.speechSegments, effectiveSubtitles, aspectRatio, true))) { is AiResult.Success -> r.output; is AiResult.Failure -> throw IllegalStateException(r.error.message) }
                val editPlan = applyCutPoints(directorPlan, onlineAiSuggestions.cutPointsMs)
                postProgress(onProgress, "Chọn preset xuất 1080p", 45)
                val renderPlan = when (val r = RenderBrain().execute(RenderRequest(editPlan, metadata.width, metadata.height, metadata.fps))) { is AiResult.Success -> r.output; is AiResult.Failure -> throw IllegalStateException(r.error.message) }
                postProgress(onProgress, "Kiểm tra chất lượng kế hoạch", 55)
                val qualityReport = when (val r = QualityBrain().execute(QualityCheckRequest(editPlan.estimatedDurationMs, renderPlan.outputWidth, renderPlan.outputHeight, true, editPlan.subtitles, renderPlan.outputWidth, renderPlan.outputHeight))) { is AiResult.Success -> r.output; is AiResult.Failure -> throw IllegalStateException(r.error.message) }
                if (qualityReport.hasErrors) throw IllegalStateException(qualityReport.issues.joinToString("\n") { it.message })
                mainHandler.post {
                    onProgress("Đang xuất video 1080p", 60)
                    autoEditExecutor.export(editPlan, renderPlan, outputFile, backgroundMusicUri, if (appliedTemplate.id == "default") backgroundMusicVolume else appliedTemplate.sanitized().backgroundMusicVolume, if ((title.isBlank() || title == "Video Auto Edit") && onlineAiSuggestions.suggestedTitle.isNotBlank()) onlineAiSuggestions.suggestedTitle else title, if (appliedTemplate.id == "default") titleDurationMs else appliedTemplate.sanitized().titleDurationMs, appliedTemplate, { onProgress("Đang xuất video 1080p", 60 + it * 40 / 100) }, { file -> onProgress("Auto Edit hoàn tất", 100); onCompleted(AutoEditResult(editPlan, renderPlan, audioReport, qualityReport, ExportQualityInspector.inspect(file), file, visionFrames, visionReport, onlineAiSummary, onlineAiSuggestions)) }, onError)
                }
            } catch (e: Exception) { mainHandler.post { onError(e.message ?: e.javaClass.simpleName) } }
        }
    }

    private fun applySubtitleCorrections(original: List<SubtitleSegment>, corrections: List<com.vatt.gpc.ai.online.SubtitleCorrection>, sourceDurationMs: Long): List<SubtitleSegment> {
        val valid = corrections.filter { it.startMs >= 0L && it.endMs > it.startMs && it.endMs <= sourceDurationMs && it.text.isNotBlank() }.sortedBy { it.startMs }
        if (valid.isEmpty()) return original
        val accepted = mutableListOf<com.vatt.gpc.ai.online.SubtitleCorrection>()
        valid.forEach { c -> if (accepted.none { c.startMs < it.endMs && c.endMs > it.startMs }) accepted += c }
        val retained = original.filter { s -> accepted.none { s.startMs < it.endMs && s.endMs > it.startMs } }
        return (retained + accepted.mapIndexed { i, c -> SubtitleSegment("online-ai-correction-${i + 1}", c.startMs, c.endMs, c.text.trim()) }).sortedBy { it.startMs }
    }

    private fun applyCutPoints(plan: EditPlan, cutPointsMs: List<Long>): EditPlan {
        val points = cutPointsMs.filter { it > 0L }.distinct().sorted(); if (points.isEmpty()) return plan
        val split = mutableListOf<EditClip>()
        plan.clips.forEach { clip -> val b = points.filter { it > clip.startMs && it < clip.endMs }; if (b.isEmpty()) split += clip else { val pos = listOf(clip.startMs) + b + listOf(clip.endMs); for (i in 0 until pos.lastIndex) if (pos[i + 1] > pos[i]) split += clip.copy(id = "${clip.id}-ai-cut-${i + 1}", startMs = pos[i], endMs = pos[i + 1]) } }
        return if (split.size == plan.clips.size) plan else plan.copy(clips = split)
    }

    fun cancel() { autoEditExecutor.cancel() }
    fun shutdown() { cancel(); analysisExecutor.shutdownNow() }
    private data class VideoMetadata(val durationMs: Long, val width: Int, val height: Int, val fps: Int)
    private fun readMetadata(uri: Uri): VideoMetadata {
        val retriever = MediaMetadataRetriever()
        try { retriever.setDataSource(context, uri); val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L; val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0; val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0; val fps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()?.toInt() ?: 30; require(d > 0L && w > 0 && h > 0) { "Không đọc được thông tin video." }; return VideoMetadata(d, w, h, fps.coerceIn(1, 120)) } finally { retriever.release() }
    }

    private fun transcribeWithOfflineAsr(pcm16: ShortArray, sampleRate: Int, durationMs: Long, speechSegments: List<AudioSegment>, asrLanguage: AsrLanguage, onProgress: (String, Int) -> Unit): List<SubtitleSegment> {
        val descriptor = asrLanguage.descriptor; val modelDirectory = AsrModelManager(context).modelDirectory(descriptor)
        if (descriptor.requiredFiles.any { File(modelDirectory, it).let { f -> !f.isFile || f.length() <= 0L } }) { postProgress(onProgress, "ASR offline chưa cài model; tiếp tục Auto Edit không phụ đề", 25); return emptyList() }
        val ranges = speechSegments.filter { it.isSpeech && it.endMs > it.startMs }.flatMap { seg -> val r = mutableListOf<Pair<Long, Long>>(); var s = seg.startMs; while (s < seg.endMs) { val e = minOf(s + MAX_ASR_SEGMENT_MS - 2 * ASR_PADDING_MS, seg.endMs); r += s to e; s = e }; r }
        if (ranges.isEmpty()) { postProgress(onProgress, "ASR offline không có đoạn nói để nhận dạng; tiếp tục Auto Edit không phụ đề", 25); return emptyList() }
        val raw = mutableListOf<SubtitleSegment>(); var engine: SherpaOfflineAsrEngine? = null
        try {
            val active = SherpaOfflineAsrEngine(descriptor); engine = active
            try { active.initialize(modelDirectory.absolutePath).getOrThrow() } catch (e: Throwable) { postProgress(onProgress, "ASR offline lỗi khởi tạo: ${e.message ?: e.javaClass.simpleName}; tiếp tục Auto Edit không phụ đề", 25); return emptyList() }
            for ((index, range) in ranges.withIndex()) {
                val chunkStart = (range.first - ASR_PADDING_MS).coerceAtLeast(0L); val chunkEnd = (range.second + ASR_PADDING_MS).coerceAtMost(durationMs)
                val startSample = (chunkStart * sampleRate / 1000L).toInt().coerceIn(0, pcm16.size); val endSample = (chunkEnd * sampleRate / 1000L).toInt().coerceIn(0, pcm16.size); if (endSample <= startSample) continue
                postProgress(onProgress, "ASR offline đang nhận dạng đoạn ${index + 1}/${ranges.size} ($chunkStart-$chunkEnd ms)", 25 + index * 5 / ranges.size)
                val transcription = try { active.transcribe(pcm16.copyOfRange(startSample, endSample), sampleRate).getOrThrow() } catch (e: Throwable) { postProgress(onProgress, "ASR offline lỗi đoạn ${index + 1}/${ranges.size}: ${e.message ?: e.javaClass.simpleName}; tiếp tục Auto Edit không phụ đề", 30); return emptyList() }
                transcription.segments.forEach { segment ->
                    val absoluteStartMs = chunkStart + segment.startMs; val absoluteEndMs = chunkStart + segment.endMs
                    if (segment.text.isNotBlank() && absoluteStartMs >= 0L && absoluteEndMs > absoluteStartMs && absoluteEndMs <= durationMs) raw += SubtitleSegment("asr-${raw.size + 1}", absoluteStartMs, absoluteEndMs, segment.text)
                }
            }
        } catch (e: Throwable) { postProgress(onProgress, "ASR offline lỗi: ${e.message ?: e.javaClass.simpleName}; tiếp tục Auto Edit không phụ đề", 30); return emptyList() } finally { try { engine?.close() } catch (_: Throwable) {} }
        val orderedRaw = raw.sortedWith(compareBy<SubtitleSegment> { it.startMs }.thenBy { it.endMs })
        if (orderedRaw.isEmpty()) { postProgress(onProgress, "ASR offline không nhận dạng được lời nói; tiếp tục Auto Edit không phụ đề", 30); return emptyList() }
        val hasReliableWordTiming = orderedRaw.size >= 2 && orderedRaw.all { it.endMs - it.startMs in 1..MAX_WORD_SEGMENT_MS } && orderedRaw.zipWithNext().all { (a, b) -> a.endMs <= b.startMs }
        if (hasReliableWordTiming) { postProgress(onProgress, "ASR offline đã tạo ${orderedRaw.size} mốc từ", 30); return orderedRaw }
        val optimizedResult = try { SubtitleBrain().execute(SubtitleOptimizationRequest(orderedRaw, durationMs)) } catch (e: Throwable) { postProgress(onProgress, "ASR offline đã tạo phụ đề nhưng tối ưu lỗi: ${e.message ?: e.javaClass.simpleName}", 30); return orderedRaw }
        return when (optimizedResult) { is AiResult.Success -> { val o = optimizedResult.output.optimizedSegments; postProgress(onProgress, "ASR offline đã tạo ${o.size} đoạn phụ đề", 30); o }; is AiResult.Failure -> { postProgress(onProgress, "ASR offline đã tạo phụ đề nhưng tối ưu thất bại: ${optimizedResult.error.message}", 30); orderedRaw } }
    }

    private fun postProgress(onProgress: (String, Int) -> Unit, message: String, percent: Int) { mainHandler.post { onProgress(message, percent) } }
}
