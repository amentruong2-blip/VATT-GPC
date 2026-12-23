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
import com.vatt.gpc.export.ExportPreset; import com.vatt.gpc.model.AppliedTemplate
import com.vatt.gpc.model.EditAspectRatio
import com.vatt.gpc.model.EditClip
import com.vatt.gpc.model.EditPlan
import com.vatt.gpc.model.SubtitleSegment
import com.vatt.gpc.quality.ExportQualityInspector
import com.vatt.gpc.quality.ExportQualityReport
import com.vatt.gpc.ui.autoedit.AutoEditStrings
import com.vatt.gpc.ui.autoedit.AutoEditTextKey
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.runBlocking

data class AutoEditResult(val editPlan: EditPlan, val renderPlan: RenderPlan, val audioReport: AudioAnalysisReport, val qualityReport: QualityCheckReport, val exportQualityReport: ExportQualityReport? = null, val outputFile: File, val visionFrames: List<VideoFrameSample> = emptyList(), val visionReport: VisionAnalysisReport? = null, val onlineAiSummary: String? = null, val onlineAiSuggestions: OnlineAiEditSuggestions = OnlineAiEditSuggestions())

class AutoEditPipeline(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val analysisExecutor = Executors.newSingleThreadExecutor { Thread(it, "vatt-auto-edit").apply { isDaemon = true } }
    private val autoEditExecutor = AutoEditExecutor(context)
    private companion object { const val MAX_ASR_SEGMENT_MS = 5_000L; const val ASR_PADDING_MS = 100L; const val MAX_WORD_SEGMENT_MS = 1_500L }
    private fun text(key: AutoEditTextKey): String = AutoEditStrings.text(context.resources.configuration.locales.takeIf { !it.isEmpty }?.get(0)?.toLanguageTag(), key)
    private fun progressText(key: AutoEditTextKey, detail: String? = null) = if (detail.isNullOrBlank()) text(key) else "${text(key)}: ${localized(detail)}"; private fun localized(detail: String): String {         val tag = context.resources.configuration.locales.takeIf { !it.isEmpty }?.get(0)?.toLanguageTag()?.replace('_', '-')?.lowercase() ?: "vi"; val index = when { tag.startsWith("vi") -> 0; tag.startsWith("hi") -> 2; tag.startsWith("zh") -> 3; tag.startsWith("es") -> 4; tag.startsWith("ja") -> 5; tag.startsWith("ko") -> 6; tag.startsWith("ar") -> 7; else -> 1 }; val phrases = mapOf(             "continuing without image analysis" to listOf("tiếp tục không phân tích hình ảnh", "continuing without image analysis", "छवि विश्लेषण के बिना जारी", "继续但不分析图像", "continuando sin análisis de imagen", "画像分析なしで続行", "이미지 분석 없이 계속", "المتابعة دون تحليل الصور"),             "continuing without online suggestions" to listOf("tiếp tục không có gợi ý trực tuyến", "continuing without online suggestions", "ऑनलाइन सुझावों के बिना जारी", "继续但不使用在线建议", "continuando sin sugerencias en línea", "オンライン提案なしで続行", "온라인 제안 없이 계속", "المتابعة دون اقتراحات عبر الإنترنت"),             "continuing without automatic subtitles" to listOf("tiếp tục không có phụ đề tự động", "continuing without automatic subtitles", "स्वचालित उपशीर्षकों के बिना जारी", "继续但不使用自动字幕", "continuando sin subtítulos automáticos", "自動字幕なしで続行", "자동 자막 없이 계속", "المتابعة دون ترجمة تلقائية"),             "subtitle optimization" to listOf("tối ưu phụ đề", "subtitle optimization", "उपशीर्षक अनुकूलन", "字幕优化", "optimización de subtítulos", "字幕の最適化", "자막 최적화", "تحسين الترجمة"),             "automatic subtitles" to listOf("phụ đề tự động", "automatic subtitles", "स्वचालित उपशीर्षक", "自动字幕", "subtítulos automáticos", "自動字幕", "자동 자막", "الترجمة التلقائية"),             "subtitle segments" to listOf("đoạn phụ đề", "subtitle segments", "उपशीर्षक खंड", "字幕片段", "segmentos de subtítulos", "字幕セグメント", "자막 구간", "مقاطع الترجمة"),             "model not installed" to listOf("chưa cài mô hình", "model not installed", "मॉडल इंस्टॉल नहीं है", "尚未安装模型", "modelo no instalado", "モデルが未インストール", "모델이 설치되지 않음", "النموذج غير مثبت"),             "Using provided subtitles" to listOf("Dùng phụ đề đã cung cấp", "Using provided subtitles", "दिए गए उपशीर्षकों का उपयोग", "使用提供的字幕", "Usando subtítulos proporcionados", "提供された字幕を使用", "제공된 자막 사용", "استخدام الترجمة المقدمة"), "Audio analysis" to listOf("Phân tích âm thanh", "Audio analysis", "ऑडियो विश्लेषण", "音频分析", "Análisis de audio", "音声分析", "오디오 분석", "تحليل الصوت"), "continuing without generated subtitles" to listOf("tiếp tục không có phụ đề tự tạo","continuing without generated subtitles","बिना बनाए उपशीर्षकों के जारी है","继续且不生成字幕","continuando sin subtítulos generados","生成字幕なしで続行します","생성 자막 없이 계속합니다","المتابعة دون ترجمات مُنشأة"),"Vision" to listOf("Phân tích hình ảnh", "Vision", "दृष्टि विश्लेषण", "图像分析", "Análisis visual", "画像分析", "이미지 분석", "تحليل الصور"),             "Online AI" to listOf("AI trực tuyến", "Online AI", "ऑनलाइन AI", "在线 AI", "IA en línea", "オンライン AI", "온라인 AI", "الذكاء الاصطناعي عبر الإنترنت"),             "Director" to listOf("Đạo diễn AI", "Director", "निर्देशक", "导演", "Director", "ディレクター", "디렉터", "المخرج"),             "Render" to listOf("Kết xuất", "Render", "रेंडर", "渲染", "Renderizado", "レンダリング", "렌더링", "التصيير"),             "Quality" to listOf("Chất lượng", "Quality", "गुणवत्ता", "质量", "Calidad", "品質", "품질", "الجودة"),             "no speech segments detected" to listOf("không phát hiện đoạn có giọng nói", "no speech segments detected", "कोई वाणी खंड नहीं मिला", "未检测到语音片段", "no se detectaron segmentos de voz", "音声区間が検出されませんでした", "음성 구간이 감지되지 않았습니다", "لم يتم اكتشاف مقاطع صوتية"), "initialization failed" to listOf("khởi tạo thất bại", "initialization failed", "प्रारंभ विफल", "初始化失败", "la inicialización falló", "初期化に失敗しました", "초기화에 실패했습니다", "فشلت التهيئة"), "segment failed" to listOf("đoạn thất bại", "segment failed", "खंड विफल", "片段失败", "el segmento falló", "区間に失敗しました", "구간에 실패했습니다", "فشل المقطع"), localized("subtitle optimization failed") to listOf("tối ưu phụ đề thất bại", localized("subtitle optimization failed"), "उपशीर्षक अनुकूलन विफल", "字幕优化失败", "la optimización de subtítulos falló", "字幕最適化に失敗しました", "자막 최적화에 실패했습니다", "فشل تحسين الترجمة"), "frames" to listOf("khung hình", "frames", "फ़्रेम", "帧", "fotogramas", "フレーム", "프레임", "إطارات"),             "Unable to read video metadata" to listOf("Không đọc được thông tin video","Unable to read video metadata","वीडियो जानकारी पढ़ी नहीं जा सकी","无法读取视频信息","No se pudo leer la información del video","動画情報を読み取れませんでした","동영상 정보를 읽을 수 없습니다","تعذر قراءة معلومات الفيديو"),"ASR" to listOf("Nhận dạng giọng nói", "ASR", "वाक् पहचान", "语音识别", "Reconocimiento de voz", "音声認識", "음성 인식", "التعرف على الكلام")         ); var result = detail; phrases.entries.sortedByDescending { it.key.length }.forEach { (source, translations) -> result = result.replace(source, translations[index]) }; return result     }

    fun run(sourceUri: Uri, title: String, aspectRatio: EditAspectRatio, subtitles: List<SubtitleSegment> = emptyList(), outputFile: File, backgroundMusicUri: Uri? = null, backgroundMusicVolume: Float = 0.35f, titleDurationMs: Long = 3_000L, enableVisionAnalysis: Boolean = false, enableOnlineAi: Boolean = false, appliedTemplate: AppliedTemplate = AppliedTemplate.DEFAULT, asrLanguage: AsrLanguage = AsrLanguage.VIETNAMESE, enableMotion: Boolean = true, visionFrameCount: Int = VideoFrameSampler.DEFAULT_MAX_FRAMES, onProgress: (String, Int) -> Unit = { _, _ -> }, onCompleted: (AutoEditResult) -> Unit, onError: (String) -> Unit, exportPreset: ExportPreset? = null) {
        analysisExecutor.execute {
            try {
                postProgress(onProgress, progressText(AutoEditTextKey.STARTING), 5)
                val metadata = readMetadata(sourceUri)
                val visionFrames = if (enableVisionAnalysis) {
                    postProgress(onProgress, "${localized("Vision")}: ${progressText(AutoEditTextKey.RUNNING)}", 10)
                    VideoFrameSampler(context).sampleFrames(sourceUri, maxFrames = visionFrameCount).getOrElse { postProgress(onProgress, "${text(AutoEditTextKey.FAILED)}: ${localized("Vision")}; ${localized("continuing without image analysis")}", 12); emptyList() }.also { postProgress(onProgress, "${localized("Vision")}: ${it.size} ${localized("frames")}", 12) }
                } else emptyList()
                val visionReport: VisionAnalysisReport? = if (visionFrames.isNotEmpty()) try {
                    val samples = visionFrames.mapNotNull { frame -> try {
                        val bytes = Base64.decode(frame.jpegBase64, Base64.DEFAULT); val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@mapNotNull null
                        val histogram = DoubleArray(16); var sum = 0.0; var count = 0; var y = 0
                        while (y < bitmap.height) { var x = 0; while (x < bitmap.width) { val p = bitmap.getPixel(x, y); val lum = (0.299 * android.graphics.Color.red(p) + 0.587 * android.graphics.Color.green(p) + 0.114 * android.graphics.Color.blue(p)) / 255.0; histogram[(lum * 15).toInt().coerceIn(0, 15)] += 1.0; sum += lum; count++; x += 8 }; y += 8 }
                        bitmap.recycle(); if (count == 0) null else FrameSample(frame.timestampMs, histogram.map { it / count }, sum / count)
                    } catch (_: Throwable) { null } }
                    if (samples.isEmpty()) null else (VisionBrain().execute(VisionAnalysisRequest(samples)) as? AiResult.Success)?.output
                } catch (_: Throwable) { null } else null
                val onlineAiSummary: String? = if (enableOnlineAi && visionFrames.isNotEmpty()) try {
                    postProgress(onProgress, "${localized("Online AI")}: ${text(AutoEditTextKey.RUNNING)}", 13)
                    runBlocking { OnlineAiClient(context).analyzeFrames("Return only JSON with keys summary, suggestedTitle, subtitleCorrections (startMs, endMs, text), and cutPointsMs. Briefly describe the video, suggest a title, subtitle corrections, and scene cut points.", visionFrames) }.getOrElse { postProgress(onProgress, "${text(AutoEditTextKey.FAILED)}: ${localized("Online AI")}; ${localized("continuing without online suggestions")}", 13); null }
                } catch (_: Throwable) { postProgress(onProgress, "${text(AutoEditTextKey.FAILED)}: ${localized("Online AI")}; ${localized("continuing without online suggestions")}", 13); null } else null
                val onlineAiSuggestions = OnlineAiEditSuggestions.parse(onlineAiSummary)
                postProgress(onProgress, progressText(AutoEditTextKey.RUNNING, "Audio analysis"), 15)
                val pcm = AudioPcmExtractor(context).extractMono16k(sourceUri)
                val audioReport = when (val r = AudioBrain().execute(AudioAnalysisRequest(pcm.pcm16MonoSamples, pcm.sampleRateHz))) { is AiResult.Success -> r.output; is AiResult.Failure -> throw IllegalStateException(r.error.message) }
                val asrSubtitles = if (subtitles.isNotEmpty()) { postProgress(onProgress, localized("Using provided subtitles"), 25); subtitles } else try { transcribeWithOfflineAsr(pcm.pcm16MonoSamples, pcm.sampleRateHz, metadata.durationMs, audioReport.speechSegments, asrLanguage, onProgress) } catch (_: Throwable) { postProgress(onProgress, "${text(AutoEditTextKey.FAILED)}: ${localized("ASR")}; ${localized("continuing without generated subtitles")}", 30); emptyList() }
                val effectiveSubtitles = applySubtitleCorrections(asrSubtitles, onlineAiSuggestions.subtitleCorrections, metadata.durationMs)
                postProgress(onProgress, "${localized("Director")}: ${text(AutoEditTextKey.RUNNING)}", 35)
                val directorPlan = when (val r = DirectorBrain().execute(DirectorRequest(title, sourceUri.toString(), metadata.durationMs, audioReport.speechSegments, effectiveSubtitles, aspectRatio, true))) { is AiResult.Success -> r.output; is AiResult.Failure -> throw IllegalStateException(r.error.message) }
                val editPlan = applyCutPoints(directorPlan, onlineAiSuggestions.cutPointsMs)
                postProgress(onProgress, "${localized("Render")}: ${text(AutoEditTextKey.RUNNING)}", 45)
                val renderPlan = when (val r = RenderBrain().execute(RenderRequest(editPlan, metadata.width, metadata.height, metadata.fps))) { is AiResult.Success -> r.output; is AiResult.Failure -> throw IllegalStateException(r.error.message) }
                postProgress(onProgress, "${localized("Quality")}: ${text(AutoEditTextKey.RUNNING)}", 55)
                val qualityReport = when (val r = QualityBrain().execute(QualityCheckRequest(editPlan.estimatedDurationMs, renderPlan.outputWidth, renderPlan.outputHeight, true, editPlan.subtitles, renderPlan.outputWidth, renderPlan.outputHeight))) { is AiResult.Success -> r.output; is AiResult.Failure -> throw IllegalStateException(r.error.message) }
                if (qualityReport.hasErrors) throw IllegalStateException(qualityReport.issues.joinToString("\n") { it.message })
                mainHandler.post {
                    onProgress(text(AutoEditTextKey.EXPORTING), 60)
                    autoEditExecutor.export(editPlan, renderPlan, outputFile, backgroundMusicUri, if (appliedTemplate.id == "default") backgroundMusicVolume else appliedTemplate.sanitized().backgroundMusicVolume, if ((title.isBlank() || (title == "Video Auto Edit" || title == text(AutoEditTextKey.TITLE))) && onlineAiSuggestions.suggestedTitle.isNotBlank()) onlineAiSuggestions.suggestedTitle else title, if (appliedTemplate.id == "default") titleDurationMs else appliedTemplate.sanitized().titleDurationMs, appliedTemplate, { onProgress(text(AutoEditTextKey.EXPORTING), 60 + it * 40 / 100) }, { file -> onProgress(text(AutoEditTextKey.COMPLETED), 100); onCompleted(AutoEditResult(editPlan, renderPlan, audioReport, qualityReport, ExportQualityInspector.inspect(file), file, visionFrames, visionReport, onlineAiSummary, onlineAiSuggestions)) }, { onError("${text(AutoEditTextKey.FAILED)}: $it") }, speechSegments = audioReport.speechSegments, exportPreset = exportPreset)
                }
            } catch (e: Exception) { mainHandler.post { onError("${text(AutoEditTextKey.FAILED)}: ${e.message ?: e.javaClass.simpleName}") } }
        }
    }

    private fun applySubtitleCorrections(original: List<SubtitleSegment>, corrections: List<com.vatt.gpc.ai.online.SubtitleCorrection>, sourceDurationMs: Long): List<SubtitleSegment> {
        val valid = corrections.filter { it.startMs >= 0L && it.endMs > it.startMs && it.endMs <= sourceDurationMs && it.text.isNotBlank() }.sortedBy { it.startMs }; if (valid.isEmpty()) return original
        val accepted = mutableListOf<com.vatt.gpc.ai.online.SubtitleCorrection>(); valid.forEach { c -> if (accepted.none { c.startMs < it.endMs && c.endMs > it.startMs }) accepted += c }
        val retained = original.filter { s -> accepted.none { s.startMs < it.endMs && s.endMs > it.startMs } }
        return (retained + accepted.mapIndexed { i, c -> SubtitleSegment("online-ai-correction-${i + 1}", c.startMs, c.endMs, c.text.trim()) }).sortedBy { it.startMs }
    }
    private fun applyCutPoints(plan: EditPlan, cutPointsMs: List<Long>): EditPlan {
        val points = cutPointsMs.filter { it > 0L }.distinct().sorted(); if (points.isEmpty()) return plan; val split = mutableListOf<EditClip>()
        plan.clips.forEach { clip -> val b = points.filter { it > clip.startMs && it < clip.endMs }; if (b.isEmpty()) split += clip else { val pos = listOf(clip.startMs) + b + listOf(clip.endMs); for (i in 0 until pos.lastIndex) if (pos[i + 1] > pos[i]) split += clip.copy(id = "${clip.id}-ai-cut-${i + 1}", startMs = pos[i], endMs = pos[i + 1]) } }
        return if (split.size == plan.clips.size) plan else plan.copy(clips = split)
    }
    fun cancel() { autoEditExecutor.cancel() }
    fun shutdown() { cancel(); analysisExecutor.shutdownNow() }
    private data class VideoMetadata(val durationMs: Long, val width: Int, val height: Int, val fps: Int)
    private fun readMetadata(uri: Uri): VideoMetadata { val retriever = MediaMetadataRetriever(); try { retriever.setDataSource(context, uri); val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L; val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0; val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0; val fps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()?.toInt() ?: 30; require(d > 0L && w > 0 && h > 0) { localized("Unable to read video metadata") }; return VideoMetadata(d, w, h, fps.coerceIn(1, 120)) } finally { retriever.release() } }

    private fun transcribeWithOfflineAsr(pcm16: ShortArray, sampleRate: Int, durationMs: Long, speechSegments: List<AudioSegment>, asrLanguage: AsrLanguage, onProgress: (String, Int) -> Unit): List<SubtitleSegment> {
        val descriptor = asrLanguage.descriptor; val modelDirectory = AsrModelManager(context).modelDirectory(descriptor)
        if (descriptor.requiredFiles.any { File(modelDirectory, it).let { f -> !f.isFile || f.length() <= 0L } }) { postProgress(onProgress, text(AutoEditTextKey.MODEL_NOT_INSTALLED), 25); return emptyList() }
        val ranges = speechSegments.filter { it.isSpeech && it.endMs > it.startMs }.flatMap { seg -> val r = mutableListOf<Pair<Long, Long>>(); var s = seg.startMs; while (s < seg.endMs) { val e = minOf(s + MAX_ASR_SEGMENT_MS - 2 * ASR_PADDING_MS, seg.endMs); r += s to e; s = e }; r }
        if (ranges.isEmpty()) { postProgress(onProgress, "${localized("ASR")}: ${localized("no speech segments detected")}", 25); return emptyList() }
        val raw = mutableListOf<SubtitleSegment>(); var engine: SherpaOfflineAsrEngine? = null
        try {
            val active = SherpaOfflineAsrEngine(descriptor); engine = active
            try { active.initialize(modelDirectory.absolutePath).getOrThrow() } catch (_: Throwable) { postProgress(onProgress, "${text(AutoEditTextKey.FAILED)}: ASR initialization", 25); return emptyList() }
            for ((index, range) in ranges.withIndex()) {
                val chunkStart = (range.first - ASR_PADDING_MS).coerceAtLeast(0L); val chunkEnd = (range.second + ASR_PADDING_MS).coerceAtMost(durationMs)
                val startSample = (chunkStart * sampleRate / 1000L).toInt().coerceIn(0, pcm16.size); val endSample = (chunkEnd * sampleRate / 1000L).toInt().coerceIn(0, pcm16.size); if (endSample <= startSample) continue
                postProgress(onProgress, "${text(AutoEditTextKey.RUNNING)}: ASR ${index + 1}/${ranges.size}", 25 + index * 5 / ranges.size)
                val transcription = try { active.transcribe(pcm16.copyOfRange(startSample, endSample), sampleRate).getOrThrow() } catch (_: Throwable) { postProgress(onProgress, "${text(AutoEditTextKey.FAILED)}: ASR segment ${index + 1}/${ranges.size}", 30); return emptyList() }
                transcription.segments.forEach { segment -> val a = chunkStart + segment.startMs; val b = chunkStart + segment.endMs; if (segment.text.isNotBlank() && a >= 0L && b > a && b <= durationMs) raw += SubtitleSegment("asr-${raw.size + 1}", a, b, segment.text) }
            }
        } catch (_: Throwable) { postProgress(onProgress, "${text(AutoEditTextKey.FAILED)}: ASR", 30); return emptyList() } finally { try { engine?.close() } catch (_: Throwable) {} }
        val orderedRaw = raw.sortedWith(compareBy<SubtitleSegment> { it.startMs }.thenBy { it.endMs })
        if (orderedRaw.isEmpty()) { postProgress(onProgress, "${localized("ASR")}: ${text(AutoEditTextKey.NO_SPEECH)}", 30); return emptyList() }
        val hasReliableWordTiming = orderedRaw.size >= 2 && orderedRaw.all { it.endMs - it.startMs in 1..MAX_WORD_SEGMENT_MS } && orderedRaw.zipWithNext().all { (a, b) -> a.endMs <= b.startMs }
        if (hasReliableWordTiming) { postProgress(onProgress, "${localized("ASR")}: ${orderedRaw.size} ${localized("word-level segments")}", 30); return orderedRaw }
        val optimizedResult = try { SubtitleBrain().execute(SubtitleOptimizationRequest(orderedRaw, durationMs)) } catch (_: Throwable) { postProgress(onProgress, "${text(AutoEditTextKey.FAILED)}: subtitle optimization", 30); return orderedRaw }
        return when (optimizedResult) { is AiResult.Success -> { val o = optimizedResult.output.optimizedSegments; postProgress(onProgress, "${text(AutoEditTextKey.COMPLETED)}: ${o.size} subtitle segments", 30); o }; is AiResult.Failure -> { postProgress(onProgress, "${text(AutoEditTextKey.FAILED)}: subtitle optimization", 30); orderedRaw } }
    }
    private fun postProgress(onProgress: (String, Int) -> Unit, message: String, percent: Int) { mainHandler.post { onProgress(message, percent) } }
}
