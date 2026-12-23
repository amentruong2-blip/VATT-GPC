package com.vatt.gpc.video

/**
 * Maps output timeline timestamps to the corresponding source timestamps.
 *
 * This is used when building independently timed video inputs for a
 * crossfade composition.
 */
object CrossfadeSourceTimeMapper {

    data class SourcePosition(
        val clipId: String,
        val sourceTimeMs: Long,
        val clipLocalTimeMs: Long,
        val opacity: Float
    )

    fun positionAt(
        clip: CrossfadeClipTiming,
        timelinePositionMs: Long
    ): SourcePosition? {
        if (
            timelinePositionMs < clip.timelineStartMs ||
            timelinePositionMs >= clip.timelineEndMs
        ) {
            return null
        }

        require(clip.speed.isFinite() && clip.speed > 0f) {
            "Invalid playback speed for clip ${clip.clipId}."
        }

        val clipLocalTimeMs =
            timelinePositionMs - clip.timelineStartMs

        val sourceOffsetMs = (
            clipLocalTimeMs.toDouble() * clip.speed.toDouble()
        ).toLong()

        val sourceTimeMs = (
            clip.sourceStartMs + sourceOffsetMs
        ).coerceAtMost(clip.sourceEndMs - 1L)

        return SourcePosition(
            clipId = clip.clipId,
            sourceTimeMs = sourceTimeMs,
            clipLocalTimeMs = clipLocalTimeMs,
            opacity = clip.opacityAt(timelinePositionMs)
                .coerceIn(0f, 1f)
        )
    }

    fun activePositionsAt(
        timeline: CrossfadeTimelinePlan,
        timelinePositionMs: Long
    ): List<SourcePosition> {
        return timeline.clips.mapNotNull { clip ->
            positionAt(clip, timelinePositionMs)
        }
    }
}
