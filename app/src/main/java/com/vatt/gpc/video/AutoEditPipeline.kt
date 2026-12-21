package com.vatt.gpc.video

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.vatt.gpc.ai.audio.AudioAnalysisReport
import com.vatt.gpc.ai.audio.AudioAnalysisRequest
import com.vatt.gpc.ai.audio.AudioBrain
import com.vatt.gpc.ai.core.AiResult
import com.vatt.gpc.ai.director.DirectorBrain
import com.vatt.gpc.ai.director.DirectorRequest
import com.vatt.gpc.ai.quality.QualityBrain
import com.vatt.gpc.ai.quality.QualityCheckReport
import com.vatt.gpc.ai.quality.QualityCheckRequest
import com.vatt.gpc.ai.render.RenderBrain
import com.vatt.gpc.ai.render.RenderPlan
import com.vatt.gpc.ai.render.RenderRequest
import com.vatt.gpc.model.EditAspectRatio
import com.vatt.gpc.model.EditPlan
import com.vatt.gpc.model.SubtitleSegment
import java.io.File
import java.util.concurrent.Executors

data class AutoEditResult(
    val editPlan: EditPlan,
    val renderPlan: RenderPlan,
    val audioReport: AudioAnalysisReport,
    val qualityReport: QualityCheckReport,
    val outputFile: File
)

class AutoEditPipeline(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val analysisExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "vatt-auto-edit").apply { isDaemon = true }
    }
    private val autoEditExecutor = AutoEditExecutor(context)

    fun run(
        sourceUri: Uri,
        title: String,
        aspectRatio: EditAspectRatio,
        subtitles: List<SubtitleSegment> = emptyList(),
        outputFile: File,
        onProgress: (String, Int) -> Unit = { _, _ -> },
        onCompleted: (AutoEditResult) -> Unit,
        onError: (String) -> Unit
    ) {
        analysisExecutor.execute {
            try {
                postProgress(onProgress, "Đọc thông tin video", 5)
                val metadata = readMetadata(sourceUri)
                postProgress(onProgress, "Tách và phân tích âm thanh", 15)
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

                postProgress(onProgress, "Director lập kế hoạch dựng", 35)
                val directorResult = DirectorBrain().execute(
                    DirectorRequest(
                        title = title,
                        sourceUri = sourceUri.toString(),
                        sourceDurationMs = metadata.durationMs,
                        speechSegments = audioReport.speechSegments,
                        subtitles = subtitles,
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
                        onProgress = { percent -> onProgress("Đang xuất video 1080p", 60 + (percent * 40 / 100)) },
                        onCompleted = { file ->
                            onProgress("Auto Edit hoàn tất", 100)
                            onCompleted(
                                AutoEditResult(
                                    editPlan = editPlan,
                                    renderPlan = renderPlan,
                                    audioReport = audioReport,
                                    qualityReport = qualityReport,
                                    outputFile = file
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

    private fun postProgress(onProgress: (String, Int) -> Unit, message: String, percent: Int) {
        mainHandler.post { onProgress(message, percent) }
    }
}
