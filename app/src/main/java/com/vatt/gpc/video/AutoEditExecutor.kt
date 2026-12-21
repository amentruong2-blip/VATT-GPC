package com.vatt.gpc.video

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.vatt.gpc.ai.render.RenderPlan
import com.vatt.gpc.model.EditPlan
import java.io.File

class AutoEditExecutor(private val context: Context) {
    private var transformer: Transformer? = null

    fun export(
        editPlan: EditPlan,
        renderPlan: RenderPlan,
        outputFile: File,
        onProgress: (Int) -> Unit = {},
        onCompleted: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            outputFile.parentFile?.mkdirs()
            val presentation = Presentation.createForWidthAndHeight(
                renderPlan.outputWidth,
                renderPlan.outputHeight,
                Presentation.LAYOUT_SCALE_TO_FIT
            )
            val effects = Effects(listOf(presentation), emptyList())
            val editedItems = editPlan.clips.map { clip ->
                val mediaItem = MediaItem.Builder()
                    .setUri(Uri.parse(clip.sourceUri))
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(clip.startMs)
                            .setEndPositionMs(clip.endMs)
                            .build()
                    )
                    .build()
                EditedMediaItem.Builder(mediaItem)
                    .setEffects(effects)
                    .build()
            }
            val sequence = EditedMediaItemSequence.Builder(editedItems).build()
            val composition = Composition.Builder(sequence).build()
            val createdTransformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        transformer = null
                        onProgress(100)
                        onCompleted(outputFile)
                    }
                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        transformer = null
                        onError(exportException.message ?: exportException.javaClass.simpleName)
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

    fun progressPercent(): Int {
        val holder = ProgressHolder()
        val state = transformer?.getProgress(holder) ?: return 0
        return if (state == Transformer.PROGRESS_STATE_AVAILABLE) holder.progress.coerceIn(0, 100) else 0
    }

    fun cancel() {
        transformer?.cancel()
        transformer = null
    }
}
