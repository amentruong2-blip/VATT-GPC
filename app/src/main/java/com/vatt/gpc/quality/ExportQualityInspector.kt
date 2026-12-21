package com.vatt.gpc.quality

import android.media.MediaMetadataRetriever
import java.io.File

data class ExportQualityReport(
    val fileExists: Boolean,
    val fileSizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val hasVideo: Boolean,
    val hasAudio: Boolean,
    val passed: Boolean,
    val issues: List<String>
)

object ExportQualityInspector {
    fun evaluate(fileExists: Boolean, fileSizeBytes: Long, width: Int, height: Int, durationMs: Long, hasVideo: Boolean, hasAudio: Boolean): ExportQualityReport {
        val issues = mutableListOf<String>()
        if (!fileExists) issues += "missing_file"
        if (fileSizeBytes <= 0L) issues += "empty_file"
        if (!hasVideo || width <= 0 || height <= 0) issues += "missing_video"
        if (durationMs <= 0L) issues += "missing_duration"
        if (!hasAudio) issues += "missing_audio"
        return ExportQualityReport(fileExists, fileSizeBytes, width, height, durationMs, hasVideo, hasAudio, issues.isEmpty(), issues)
    }

    fun inspect(file: File): ExportQualityReport {
        if (!file.exists()) return evaluate(false, 0L, 0, 0, 0L, false, false)
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            evaluate(true, file.length(), width, height, duration, hasVideo, hasAudio)
        } catch (t: Throwable) {
            evaluate(true, file.length(), 0, 0, 0L, false, false)
        } finally {
            runCatching { retriever.release() }
        }
    }
}
