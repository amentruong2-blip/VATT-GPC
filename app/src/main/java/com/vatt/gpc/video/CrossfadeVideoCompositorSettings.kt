package com.vatt.gpc.video

import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.VideoCompositorSettings

/**
 * Supplies time-based alpha values for the video inputs of a Media3
 * Composition.
 *
 * Input IDs must follow the same order as CrossfadeTimelinePlan.clips.
 *
 * This class controls opacity only. The caller must still construct
 * overlapping video sequences whose timestamps match the timeline plan.
 */
@UnstableApi
class CrossfadeVideoCompositorSettings(
    private val timeline: CrossfadeTimelinePlan
) : VideoCompositorSettings {

    init {
        require(timeline.clips.isNotEmpty()) {
            "Crossfade timeline must contain at least one clip."
        }
    }

    override fun getOutputSize(inputSizes: List<Size>): Size {
        require(inputSizes.isNotEmpty()) {
            "Video compositor requires at least one input."
        }

        return inputSizes.first()
    }

    override fun getOverlaySettings(
        inputId: Int,
        presentationTimeUs: Long
    ): OverlaySettings {
        val clip = timeline.clips.getOrNull(inputId)
            ?: return transparentSettings()

        val presentationTimeMs =
            (presentationTimeUs.coerceAtLeast(0L) / 1_000L)

        val alpha = clip.opacityAt(presentationTimeMs)
            .coerceIn(0f, 1f)

        return OverlaySettings.Builder()
            .setAlphaScale(alpha)
            .build()
    }

    private fun transparentSettings(): OverlaySettings {
        return OverlaySettings.Builder()
            .setAlphaScale(0f)
            .build()
    }
}
