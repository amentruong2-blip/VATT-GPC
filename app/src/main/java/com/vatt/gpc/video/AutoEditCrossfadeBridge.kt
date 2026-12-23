package com.vatt.gpc.video

import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import com.vatt.gpc.model.EditPlan
import java.io.File

/**
 * Builds the overlapping composition for AutoEditExecutor.
 * Edited items must remain in the same order as EditPlan.clips.
 */
@UnstableApi
object AutoEditCrossfadeBridge {

    fun build(
        cacheDir: File,
        editPlan: EditPlan,
        editedItems: List<EditedMediaItem>,
        audioSequences: List<EditedMediaItemSequence> = emptyList(),
        fadeDurationMs: Long = CrossfadeTimelinePlanner.DEFAULT_FADE_DURATION_MS
    ): Composition {
        require(editPlan.clips.isNotEmpty()) {
            "Auto Edit has no clips."
        }
        require(editedItems.size == editPlan.clips.size) {
            "Edited items do not match the edit plan."
        }

        val timeline = CrossfadeTimelinePlanner.plan(
            clips = editPlan.clips,
            requestedFadeDurationMs = fadeDurationMs
        )

        require(timeline.clips.indices.all { index ->
            timeline.clips[index].clipId == editPlan.clips[index].id
        }) {
            "Crossfade timeline clip order mismatch."
        }

        return CrossfadeExportCompositionBuilder.build(
            cacheDir = cacheDir,
            timeline = timeline,
            editedItems = editedItems,
            audioSequences = audioSequences
        )
    }
}
