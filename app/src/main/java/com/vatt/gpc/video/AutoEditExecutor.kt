package com.vatt.gpc.video

import android.content.Context
import android.net.Uri
import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import androidx.media3.common.MediaItem
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix;import androidx.media3.effect.MatrixTransformation;import com.vatt.gpc.model.ClipMotion;import com.vatt.gpc.model.MotionType
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.TextOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.vatt.gpc.ai.render.RenderPlan
import com.vatt.gpc.model.EditPlan;import com.vatt.gpc.model.AppliedTemplate
import com.vatt.gpc.model.SubtitleSegment
import java.io.File

@OptIn(UnstableApi::class)
class AutoEditExecutor(
    private val context: Context
) {
    private var transformer: Transformer? = null

    fun export(
        editPlan: EditPlan,
        renderPlan: RenderPlan,
        outputFile: File,
        backgroundMusicUri: Uri? = null,
        backgroundMusicVolume: Float = DEFAULT_BACKGROUND_MUSIC_VOLUME,
        titleText: String = "",
        titleDurationMs: Long = DEFAULT_TITLE_DURATION_MS, appliedTemplate: AppliedTemplate = AppliedTemplate.DEFAULT,
        onProgress: (Int) -> Unit = {},
        onCompleted: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        if (transformer != null) {
            onError("Một tiến trình xuất video đang chạy.")
            return
        }
        try {
            require(editPlan.clips.isNotEmpty()) { "Không có clip để xuất." }
            require(renderPlan.outputWidth > 0 && renderPlan.outputHeight > 0) {
                "Kích thước video xuất không hợp lệ."
            }
            val validationIssues = editPlan.validate()
            require(validationIssues.isEmpty()) {
                validationIssues.joinToString("\n")
            }
            outputFile.parentFile?.let { parent ->
                if (!parent.exists() && !parent.mkdirs()) {
                    throw IllegalStateException("Không thể tạo thư mục xuất video.")
                }
            }
            val presentation = Presentation.createForWidthAndHeight(
                renderPlan.outputWidth,
                renderPlan.outputHeight,
                Presentation.LAYOUT_SCALE_TO_FIT
            )
            var timelineOffsetMs = 0L
            val editedItems = editPlan.clips.mapIndexed { clipIndex, clip ->
                val clipOutputDurationMs = clip.outputDurationMs
                require(clipOutputDurationMs > 0L) {
                    "Thời lượng clip không hợp lệ: ${clip.id}"
                }
                val clipStartMs = timelineOffsetMs
                val clipEndMs = clipStartMs + clipOutputDurationMs
                val clipSubtitles = if (appliedTemplate.subtitleEnabled) editPlan.subtitles else emptyList<SubtitleSegment>()
                    .filter { subtitle ->
                        subtitle.endMs > clipStartMs && subtitle.startMs < clipEndMs
                    }
                    .mapNotNull { subtitle ->
                        val intersectStartMs = maxOf(subtitle.startMs, clipStartMs)
                        val intersectEndMs = minOf(subtitle.endMs, clipEndMs)
                        if (intersectEndMs <= intersectStartMs) {
                            null
                        } else {
                            SubtitleSegment(
                                id = subtitle.id,
                                startMs = intersectStartMs - clipStartMs,
                                endMs = intersectEndMs - clipStartMs,
                                text = subtitle.text
                            )
                        }
                    }
                val mediaItem = MediaItem.Builder()
                    .setUri(clip.sourceUri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(clip.startMs)
                            .setEndPositionMs(clip.endMs)
                            .build()
                    )
                    .build()
                val videoEffects = mutableListOf<androidx.media3.common.Effect>(presentation)
            videoEffects += createTimestampFadeEffect(clipOutputDurationMs, DEFAULT_FADE_DURATION_MS)
                if (clipSubtitles.isNotEmpty()) {
                    videoEffects += OverlayEffect(
                        listOf(createTimedSubtitleOverlay(clipSubtitles))
                    )
                }
                val effects = Effects(emptyList(), videoEffects)
                val editedItem = EditedMediaItem.Builder(mediaItem)
                    .setEffects(effects)
                    .build()
                timelineOffsetMs = clipEndMs
                editedItem
            }
            val sequence = EditedMediaItemSequence.Builder(editedItems).build()
            val totalOutputDurationMs = editPlan.clips.sumOf { clip ->
                ((clip.endMs - clip.startMs).coerceAtLeast(1L).toDouble() /
                    clip.speed.coerceAtLeast(0.1f).toDouble()).toLong().coerceAtLeast(1L)
            }.coerceAtLeast(1L)
            val safeBackgroundMusicVolume = backgroundMusicVolume.coerceIn(0f, 1f)
            val backgroundMusicSequence = backgroundMusicUri?.let { musicUri ->
                EditedMediaItemSequence.Builder(
                    listOf(
                        EditedMediaItem.Builder(MediaItem.fromUri(musicUri))
                            .setDurationUs(totalOutputDurationMs * 1_000L)
                            .setEffects(Effects(listOf(GainAudioProcessor(safeBackgroundMusicVolume)), emptyList()))
                            .build()
                    )
                ).setIsLooping(true).build()
            }
            val composition = Composition.Builder(
                listOf(sequence) + listOfNotNull(backgroundMusicSequence)
            ).build()
            val createdTransformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(
                        composition: Composition,
                        exportResult: ExportResult
                    ) {
                        transformer = null
                        if (!outputFile.isFile || outputFile.length() <= 0L) {
                            onError("Media3 báo hoàn tất nhưng file xuất không hợp lệ.")
                            return
                        }
                        onProgress(100)
                        onCompleted(outputFile)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        transformer = null
                        onError(
                            exportException.message
                                ?: exportException.javaClass.simpleName
                        )
                    }
                })
                .build()
            transformer = createdTransformer
            createdTransformer.start(composition, outputFile.absolutePath)
        } catch (error: Exception) {
            transformer = null
            onError(error.message ?: error.javaClass.simpleName)
        }
    }

    private fun createTimedSubtitleOverlay(
        subtitles: List<SubtitleSegment>
    ): TextOverlay {
        val orderedSubtitles = subtitles
            .filter { it.endMs > it.startMs && it.text.isNotBlank() }
            .sortedBy { it.startMs }
        return object : TextOverlay() {
            override fun getText(presentationTimeUs: Long): SpannableString {
                val currentTimeMs = presentationTimeUs / 1_000L
                val activeSubtitle = orderedSubtitles.firstOrNull { subtitle ->
                    currentTimeMs >= subtitle.startMs &&
                        currentTimeMs < subtitle.endMs
                } ?: return SpannableString("")
                val text = activeSubtitle.text.trim()
                val styledText = SpannableString(text)
                if (text.isNotEmpty()) {
                    styledText.setSpan(
                        ForegroundColorSpan(Color.WHITE),
                        0,
                        text.length,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    styledText.setSpan(
                        BackgroundColorSpan(Color.argb(175, 0, 0, 0)),
                        0,
                        text.length,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    styledText.setSpan(
                        StyleSpan(Typeface.BOLD),
                        0,
                        text.length,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                return styledText
            }
        }
    }

    private fun createTitleOverlay(title: String, durationMs: Long): TextOverlay {
        val safeTitle = title.trim()
        val safeDurationMs = durationMs.coerceAtLeast(1L)
        return object : TextOverlay() {
            override fun getText(presentationTimeUs: Long): SpannableString {
                val currentTimeMs = presentationTimeUs.coerceAtLeast(0L) / 1_000L
                val text = if (currentTimeMs < safeDurationMs) safeTitle else ""
                val styledText = SpannableString(text)
                if (text.isNotEmpty()) {
                    styledText.setSpan(ForegroundColorSpan(Color.WHITE), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    styledText.setSpan(BackgroundColorSpan(Color.argb(175, 0, 0, 0)), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    styledText.setSpan(StyleSpan(Typeface.BOLD), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                return styledText
            }
            override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
                return OverlaySettings.Builder().setBackgroundFrameAnchor(0f, 0.72f).setOverlayFrameAnchor(0f, 0f).setScale(1f, 1f).build()
            }
        }
    }

    private fun createTemplateColorEffect(template: AppliedTemplate): RgbMatrix { val t = template.sanitized(); val k = t.brightness * t.contrast; val s = t.saturation; val sr = (1f - s) * 0.2126f; val sg = (1f - s) * 0.7152f; val sb = (1f - s) * 0.0722f; val m = floatArrayOf((sr + s) * k, sg * k, sb * k, 0f, sr * k, (sg + s) * k, sb * k, 0f, sr * k, sg * k, (sb + s) * k, 0f, 0f, 0f, 0f, 1f); return object : RgbMatrix { override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray = m } }; private fun createTimestampFadeEffect(durationMs: Long, fadeDurationMs: Long): RgbMatrix {
        val safeDurationMs = durationMs.coerceAtLeast(1L)
        val safeFadeDurationMs = fadeDurationMs.coerceAtLeast(1L)
            .coerceAtMost(maxOf(1L, safeDurationMs / 2L))
        return object : RgbMatrix {
            override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
                val currentTimeMs = (presentationTimeUs.coerceAtLeast(0L) / 1_000L)
                    .coerceIn(0L, safeDurationMs)
                val fadeIn = (currentTimeMs.toFloat() / safeFadeDurationMs.toFloat()).coerceIn(0f, 1f)
                val fadeOut = ((safeDurationMs - currentTimeMs).toFloat() /
                    safeFadeDurationMs.toFloat()).coerceIn(0f, 1f)
                val brightness = minOf(fadeIn, fadeOut)
                return floatArrayOf(
                    brightness, 0f, 0f, 0f,
                    0f, brightness, 0f, 0f,
                    0f, 0f, brightness, 0f,
                    0f, 0f, 0f, 1f
                )
            }
        }
    }

    private fun createMotionEffect(motion: ClipMotion, durationMs: Long): MatrixTransformation { val m = motion.sanitized(); val safeDurationMs = durationMs.coerceAtLeast(1L); return MatrixTransformation { presentationTimeUs -> val progress = ((presentationTimeUs.coerceAtLeast(0L) / 1000L).toFloat() / safeDurationMs.toFloat()).coerceIn(0f, 1f); val scale = m.startScale + (m.endScale - m.startScale) * progress; val offsetX = m.startOffsetX + (m.endOffsetX - m.startOffsetX) * progress; floatArrayOf(scale, 0f, 0f, 0f, 0f, scale, 0f, 0f, 0f, 0f, 1f, 0f, offsetX, 0f, 0f, 1f) } }; fun progressPercent(): Int {
        val holder = ProgressHolder()
        val state = transformer?.getProgress(holder) ?: return 0
        return if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
            holder.progress.coerceIn(0, 100)
        } else {
            0
        }
    }

    fun cancel() {
        transformer?.cancel()
        transformer = null
    }

    private class GainAudioProcessor(private val gain: Float) : AudioProcessor {
        private var inputFormat = AudioProcessor.AudioFormat.NOT_SET
        private var outputBuffer: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
        private var inputEnded = false
        override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
            inputFormat = if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET
            return inputFormat
        }
        override fun isActive(): Boolean = inputFormat != AudioProcessor.AudioFormat.NOT_SET && gain < 1f
        override fun queueInput(inputBuffer: ByteBuffer) {
            val remaining = inputBuffer.remaining()
            val output = ByteBuffer.allocateDirect(remaining).order(ByteOrder.nativeOrder())
            while (inputBuffer.hasRemaining()) {
                val sample = inputBuffer.short
                output.putShort((sample * gain).toInt().coerceIn(-32768, 32767).toShort())
            }
            output.flip()
            outputBuffer = output
        }
        override fun queueEndOfStream() { inputEnded = true }
        override fun getOutput(): ByteBuffer {
            val output = outputBuffer
            outputBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
            return output
        }
        override fun isEnded(): Boolean = inputEnded && !outputBuffer.hasRemaining()
        override fun flush() {
            outputBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
            inputEnded = false
        }
        override fun reset() { flush(); inputFormat = AudioProcessor.AudioFormat.NOT_SET }
    }

    private companion object {
        const val DEFAULT_FADE_DURATION_MS = 450L
        const val DEFAULT_BACKGROUND_MUSIC_VOLUME = 0.35f
        const val DEFAULT_TITLE_DURATION_MS = 3_000L
    }
}
