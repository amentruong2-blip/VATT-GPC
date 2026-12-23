package com.vatt.gpc.video

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.Matrix
import android.net.Uri
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect;import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer; import androidx.media3.transformer.AudioEncoderSettings; import androidx.media3.transformer.DefaultEncoderFactory; import androidx.media3.transformer.VideoEncoderSettings; import com.vatt.gpc.export.ExportEngine; import com.vatt.gpc.export.ExportPreset
import com.vatt.gpc.ai.audio.AudioSegment; import com.vatt.gpc.ai.render.RenderPlan
import com.vatt.gpc.model.AppliedTemplate
import com.vatt.gpc.model.ClipMotion
import com.vatt.gpc.model.EditPlan
import com.vatt.gpc.model.MotionType
import com.vatt.gpc.model.SubtitleSegment
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

@OptIn(UnstableApi::class)
class AutoEditExecutor(private val context: Context) {
    private var transformer: Transformer? = null

    fun export(
        editPlan: EditPlan,
        renderPlan: RenderPlan,
        outputFile: File,
        backgroundMusicUri: Uri? = null,
        backgroundMusicVolume: Float = DEFAULT_BACKGROUND_MUSIC_VOLUME,
        titleText: String = "",
        titleDurationMs: Long = DEFAULT_TITLE_DURATION_MS,
        appliedTemplate: AppliedTemplate = AppliedTemplate.DEFAULT,
        onProgress: (Int) -> Unit = {},
        onCompleted: (File) -> Unit,
        onError: (String) -> Unit, speechSegments: List<AudioSegment> = emptyList(), exportPreset: ExportPreset? = null
    ) {
        if (transformer != null) {
            onError("Một tiến trình xuất video đang chạy.")
            return
        }
        try {
            require(editPlan.clips.isNotEmpty())
            require(renderPlan.outputWidth > 0 && renderPlan.outputHeight > 0)
            val validationErrors = editPlan.validate()
            require(validationErrors.isEmpty()) {
                validationErrors.joinToString("\n")
            }
            require(editPlan.clips.all {
                it.speed.isFinite() && it.speed > 0f
            }) {
                "Tốc độ clip không hợp lệ."
            }
            outputFile.parentFile?.let {
                require(it.exists() || it.mkdirs()) {
                    "Không thể tạo thư mục xuất video."
                }
            }
            val template = appliedTemplate.sanitized(); val effectiveMusicVolume = (if (template.id == "default") backgroundMusicVolume else template.backgroundMusicVolume).takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.35f
            val timeline = CrossfadeTimelinePlanner.plan(
                editPlan.clips, template.fadeDurationMs
            )
            val presentation = Presentation.createForWidthAndHeight(
                renderPlan.outputWidth,
                renderPlan.outputHeight,
                Presentation.LAYOUT_SCALE_TO_FIT
            )
            val subtitleLocale = context.resources
                .configuration.locales
                .get(0)
                ?.toLanguageTag()
                ?.takeIf { it.isNotBlank() }
                ?: Locale.getDefault().toLanguageTag()
            val editedItems = editPlan.clips.mapIndexed { index, clip ->
                val timing = timeline.clips[index]
                val subtitles = if (template.subtitleEnabled) {
                    editPlan.subtitles.filter {
                        it.endMs > timing.timelineStartMs &&
                            it.startMs < timing.timelineEndMs
                    }.mapNotNull {
                        val start = maxOf(it.startMs, timing.timelineStartMs)
                        val end = minOf(it.endMs, timing.timelineEndMs)
                        if (end <= start) null else SubtitleSegment(
                            id = it.id,
                            startMs = start - timing.timelineStartMs,
                            endMs = end - timing.timelineStartMs,
                            text = it.text
                        )
                    }
                } else emptyList()
                val item = MediaItem.Builder()
                    .setUri(clip.sourceUri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(clip.startMs)
                            .setEndPositionMs(clip.endMs)
                            .build()
                    ).build()
                val videoEffects = mutableListOf<Effect>(presentation); videoEffects += FrameDropEffect.createDefaultFrameDropEffect(renderPlan.frameRate.toFloat())
                videoEffects += createTemplateColorEffect(template)
                if (clip.speed != 1f) {
                    videoEffects += SpeedChangeEffect(clip.speed)
                }
                val motion = editPlan.motionByClipId[clip.id]
                if (motion != null && motion.type != MotionType.NONE) {
                    videoEffects += createMotionEffect(motion, clip.outputDurationMs)
                }
                if (index == 0 && titleText.isNotBlank()) {
                    videoEffects += OverlayEffect(
                        listOf(createTitleOverlay(titleText, minOf(
                            titleDurationMs, template.titleDurationMs
                        )))
                    )
                }
                if (subtitles.isNotEmpty()) {
                    videoEffects += OverlayEffect(
                        listOf(KaraokeSubtitleOverlay(
                            segments = subtitles,
                            localeTag = subtitleLocale
                        ))
                    )
                }
                val audioProcessors = mutableListOf<AudioProcessor>()
                if (clip.speed != 1f) {
                    audioProcessors += SonicAudioProcessor().apply {
                        setSpeed(clip.speed)
                        setPitch(1f)
                    }
                }
                EditedMediaItem.Builder(item)
                    .setEffects(Effects(audioProcessors, videoEffects))
                    .build()
            }
            val audioSequences = backgroundMusicUri?.let { uri ->
                val durationUs = timeline.totalDurationMs * 1_000L
                listOf(
                    EditedMediaItemSequence.Builder(
                        listOf(
                            EditedMediaItem.Builder(MediaItem.fromUri(uri))
                                .setDurationUs(durationUs)
                                .setEffects(Effects(
                                    listOf(AudioDuckingProcessor(speechWindowsMs = mapSpeechWindowsToOutputTimeline(timeline, speechSegments), baseGain = effectiveMusicVolume, duckGain = (effectiveMusicVolume * 0.45f).coerceIn(0f, 1f))),
                                    emptyList()
                                )).build()
                        )
                    ).setIsLooping(true).build()
                )
            } ?: emptyList()
            val composition = AutoEditCrossfadeBridge.build(
                cacheDir = context.cacheDir,
                editPlan = editPlan,
                editedItems = editedItems,
                audioSequences = audioSequences,
                fadeDurationMs = template.fadeDurationMs
            )
            val selectedPreset = exportPreset ?: if (renderPlan.outputHeight > renderPlan.outputWidth) ExportPreset.TIKTOK else ExportPreset.YOUTUBE; val exportConfig = ExportEngine().presetConfig(selectedPreset, outputFile.absolutePath); val encoderFactory = DefaultEncoderFactory.Builder(context).setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(exportConfig.videoBitrate).build()).setRequestedAudioEncoderSettings(AudioEncoderSettings.Builder().setBitrate(exportConfig.audioBitrate).build()).build(); val created = Transformer.Builder(context).setEncoderFactory(encoderFactory).setVideoMimeType(exportConfig.videoCodecMime).setAudioMimeType(exportConfig.audioCodecMime)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(
                        composition: Composition,
                        exportResult: ExportResult
                    ) {
                        transformer = null
                        if (!outputFile.isFile || outputFile.length() <= 0L) {
                            runCatching { if (outputFile.exists()) outputFile.delete() }; onError("File xuất không hợp lệ.")
                        } else {
                            onProgress(100)
                            onCompleted(outputFile)
                        }
                    }
                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        transformer = null
                        runCatching { if (outputFile.exists()) outputFile.delete() }; onError(exportException.message
                            ?: exportException.javaClass.simpleName)
                    }
                }).build()
            transformer = created
            created.start(composition, outputFile.absolutePath)
        } catch (error: Exception) {
            transformer = null
            runCatching { if (outputFile.exists()) outputFile.delete() }; onError(error.message ?: error.javaClass.simpleName)
        }
    }

    private fun mapSpeechWindowsToOutputTimeline(timeline: CrossfadeTimelinePlan, speechSegments: List<AudioSegment>): List<Pair<Long, Long>> { val windows = mutableListOf<Pair<Long, Long>>(); for (timing in timeline.clips) { for (segment in speechSegments) { val start = maxOf(segment.startMs, timing.sourceStartMs); val end = minOf(segment.endMs, timing.sourceEndMs); if (end > start && timing.speed > 0f) { val outputStart = timing.timelineStartMs + ((start - timing.sourceStartMs) / timing.speed).toLong(); val outputEnd = timing.timelineStartMs + ((end - timing.sourceStartMs) / timing.speed).toLong(); if (outputEnd > outputStart) windows += outputStart to outputEnd } } }; return if (windows.isEmpty()) listOf(Long.MAX_VALUE - 1L to Long.MAX_VALUE) else windows.sortedBy { it.first } }; private fun createTitleOverlay(title: String, durationMs: Long) =
        object : TextOverlay() {
            override fun getText(presentationTimeUs: Long): SpannableString {
                val text = if (presentationTimeUs / 1_000L < durationMs) {
                    title.trim()
                } else ""
                return styled(text)
            }
            override fun getOverlaySettings(timeUs: Long): OverlaySettings { val progress = ((timeUs / 1_000L).toFloat() / 180f).coerceIn(0f, 1f); val scale = 0.92f + 0.08f * progress; return OverlaySettings.Builder().setBackgroundFrameAnchor(0f, 0.72f).setOverlayFrameAnchor(0f, 0f).setScale(scale, scale).build() }
        }

    private fun styled(value: String): SpannableString {
        val result = SpannableString(value)
        if (value.isNotEmpty()) {
            result.setSpan(ForegroundColorSpan(Color.WHITE), 0,
                value.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            result.setSpan(BackgroundColorSpan(Color.argb(175, 0, 0, 0)),
                0, value.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            result.setSpan(StyleSpan(Typeface.BOLD), 0,
                value.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return result
    }

    private fun createTemplateColorEffect(template: AppliedTemplate): RgbMatrix {
        val t = template.sanitized()
        val k = t.brightness * t.contrast
        val s = t.saturation
        val r = (1f - s) * 0.2126f
        val g = (1f - s) * 0.7152f
        val b = (1f - s) * 0.0722f
        val offset = (1f - t.contrast) * 0.5f * t.brightness; val matrix = floatArrayOf(
            (r + s) * k, g * k, b * k, offset,
            r * k, (g + s) * k, b * k, offset,
            r * k, g * k, (b + s) * k, offset,
            0f, 0f, 0f, 1f
        )
        return object : RgbMatrix {
            override fun getMatrix(timeUs: Long, useHdr: Boolean) = matrix
        }
    }

    private fun createMotionEffect(
        motion: ClipMotion,
        durationMs: Long
    ): MatrixTransformation {
        val m = motion.sanitized()
        val duration = durationMs.coerceAtLeast(1L)
        return MatrixTransformation { timeUs ->
            val progress = ((timeUs.coerceAtLeast(0L) / 1_000L).toFloat() /
                duration).coerceIn(0f, 1f)
            val scale = m.startScale + (m.endScale - m.startScale) * progress
            val offset = m.startOffsetX + (m.endOffsetX - m.startOffsetX) * progress
            Matrix().apply {
                setScale(scale, scale)
                postTranslate(offset, 0f)
            }
        }
    }

    fun progressPercent(): Int {
        val holder = ProgressHolder()
        return if (transformer?.getProgress(holder) ==
            Transformer.PROGRESS_STATE_AVAILABLE
        ) holder.progress.coerceIn(0, 100) else 0
    }

    fun cancel() {
        transformer?.cancel()
        transformer = null
    }

    private class GainAudioProcessor(private val gain: Float) : AudioProcessor {
        private var format = AudioProcessor.AudioFormat.NOT_SET
        private var output = ByteBuffer.allocateDirect(0)
            .order(ByteOrder.nativeOrder())
        private var ended = false
        override fun configure(inputAudioFormat: AudioProcessor.AudioFormat)
            : AudioProcessor.AudioFormat {
            format = if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT)
                inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET
            return format
        }
        override fun isActive() =
            format != AudioProcessor.AudioFormat.NOT_SET && gain < 1f
        override fun queueInput(inputBuffer: ByteBuffer) {
            val buffer = ByteBuffer.allocateDirect(inputBuffer.remaining())
                .order(ByteOrder.nativeOrder())
            while (inputBuffer.hasRemaining()) {
                buffer.putShort((inputBuffer.short * gain).toInt()
                    .coerceIn(-32768, 32767).toShort())
            }
            buffer.flip()
            output = buffer
        }
        override fun queueEndOfStream() { ended = true }
        override fun getOutput(): ByteBuffer {
            val result = output
            output = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
            return result
        }
        override fun isEnded() = ended && !output.hasRemaining()
        override fun flush() {
            output = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
            ended = false
        }
        override fun reset() {
            flush()
            format = AudioProcessor.AudioFormat.NOT_SET
        }
    }

    private companion object {
        const val DEFAULT_BACKGROUND_MUSIC_VOLUME = 0.35f
        const val DEFAULT_TITLE_DURATION_MS = 3_000L
    }
}
