package com.vatt.gpc.video

import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence

/**
 * Builds one independently timed video sequence per timeline clip.
 *
 * A leading gap aligns each clip with its global timeline start. Audio is
 * removed here; background music and other audio are attached separately.
 */
@UnstableApi
object CrossfadeSequenceBuilder {

    fun build(
        timeline: CrossfadeTimelinePlan
    ): List<EditedMediaItemSequence> {
        require(timeline.clips.isNotEmpty()) {
            "Crossfade timeline must contain at least one clip."
        }

        return timeline.clips.map(::buildClipSequence)
    }

    private fun buildClipSequence(
        clip: CrossfadeClipTiming
    ): EditedMediaItemSequence {
        require(clip.sourceEndMs > clip.sourceStartMs) {
            "Invalid source range for clip ${clip.clipId}."
        }
        require(clip.speed.isFinite() && clip.speed > 0f) {
            "Invalid speed for clip ${clip.clipId}."
        }

        val clipping = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(clip.sourceStartMs)
            .setEndPositionMs(clip.sourceEndMs)
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(clip.sourceUri.toUri())
            .setClippingConfiguration(clipping)
            .build()

        val editedItem = EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(true)
            .build()

        val builder = EditedMediaItemSequence.Builder()

        if (clip.timelineStartMs > 0L) {
            builder.addGap(clip.timelineStartMs * 1_000L)
        }

        builder.addItem(editedItem)

        return builder.build()
    }
}
