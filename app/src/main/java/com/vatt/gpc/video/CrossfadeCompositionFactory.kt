package com.vatt.gpc.video

import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItemSequence

/**
 * Creates a Media3 composition with the crossfade compositor attached.
 *
 * Each video sequence must represent exactly one timeline input and must
 * already be aligned to its intended global timeline position.
 *
 * Audio sequences are appended after video sequences so they do not change
 * the video input ordering used by CrossfadeVideoCompositorSettings.
 */
@UnstableApi
object CrossfadeCompositionFactory {

    fun create(
        timeline: CrossfadeTimelinePlan,
        videoSequences: List<EditedMediaItemSequence>,
        audioSequences: List<EditedMediaItemSequence> = emptyList()
    ): Composition {
        require(timeline.clips.isNotEmpty()) {
            "Crossfade timeline must contain at least one clip."
        }

        require(videoSequences.isNotEmpty()) {
            "Crossfade composition requires video sequences."
        }

        require(videoSequences.size == timeline.clips.size) {
            "Video sequence count must match crossfade timeline clip count."
        }

        require(
            timeline.totalDurationMs > 0L &&
                timeline.clips.all { it.timelineEndMs > it.timelineStartMs }
        ) {
            "Crossfade timeline contains invalid clip timings."
        }

        val allSequences = buildList {
            addAll(videoSequences)
            addAll(audioSequences)
        }

        require(allSequences.isNotEmpty()) {
            "Composition must contain at least one media sequence."
        }

        val compositorSettings =
            CrossfadeVideoCompositorSettings(timeline)

        return Composition.Builder(allSequences)
            .setVideoCompositorSettings(compositorSettings)
            .build()
    }
}
