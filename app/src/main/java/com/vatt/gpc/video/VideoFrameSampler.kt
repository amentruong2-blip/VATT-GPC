package com.vatt.gpc.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class VideoFrameSample(
    val timestampMs: Long,
    val jpegBase64: String,
    val width: Int,
    val height: Int
)

/**
 * Lấy tối đa [maxFrames] frame phân bố đều trong video, thu nhỏ và mã hoá
 * JPEG base64 để gửi cho vision model. Chạy ngoài main thread.
 */
class VideoFrameSampler(context: Context) {
    private val appContext = context.applicationContext

    fun sampleFrames(
        videoUri: Uri,
        maxFrames: Int = DEFAULT_MAX_FRAMES,
        maxDimension: Int = DEFAULT_MAX_DIMENSION,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY
    ): Result<List<VideoFrameSample>> = try {
        val safeMaxFrames = maxFrames.coerceIn(1, 20)
        val safeMaxDimension = maxDimension.coerceIn(64, 1024)
        val safeQuality = jpegQuality.coerceIn(30, 95)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, videoUri)
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(1L)
                ?: 1L
            val samples = mutableListOf<VideoFrameSample>()
            for (index in 0 until safeMaxFrames) {
                val timestampMs = if (safeMaxFrames == 1) {
                    durationMs / 2L
                } else {
                    (durationMs.toDouble() * index.toDouble() /
                        (safeMaxFrames - 1).toDouble()).toLong()
                        .coerceIn(0L, durationMs)
                }
                val frame = retriever.getFrameAtTime(
                    timestampMs * 1_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: continue
                try {
                    val scaled = scaleBitmap(frame, safeMaxDimension)
                    try {
                        val output = ByteArrayOutputStream()
                        if (scaled.compress(Bitmap.CompressFormat.JPEG, safeQuality, output)) {
                            samples += VideoFrameSample(
                                timestampMs = timestampMs,
                                jpegBase64 = Base64.encodeToString(
                                    output.toByteArray(),
                                    Base64.NO_WRAP
                                ),
                                width = scaled.width,
                                height = scaled.height
                            )
                        }
                    } finally {
                        if (scaled !== frame) scaled.recycle()
                    }
                } finally {
                    frame.recycle()
                }
            }
            Result.success(samples)
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
            }
        }
    } catch (error: Throwable) {
        Result.failure(error)
    }

    private fun scaleBitmap(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val longestSide = max(bitmap.width, bitmap.height)
        if (longestSide <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / longestSide.toFloat()
        val width = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    companion object {
        const val DEFAULT_MAX_FRAMES = 8
        const val DEFAULT_MAX_DIMENSION = 512
        const val DEFAULT_JPEG_QUALITY = 70
    }
}
