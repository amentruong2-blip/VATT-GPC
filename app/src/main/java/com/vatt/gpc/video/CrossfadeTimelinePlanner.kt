package com.vatt.gpc.video

import com.vatt.gpc.model.EditClip

/**
 * Timeline position of one clip in an overlapping video composition.
 *
 * sourceStartMs/sourceEndMs refer to the original media.
 * timelineStartMs/timelineEndMs refer to the final output timeline.
 */
data class CrossfadeClipTiming(
    val clipId: String,
    val sourceUri: String,
    val sourceStartMs: Long,
    val sourceEndMs: Long,
    val speed: Float,
    val timelineStartMs: Long,
    val timelineEndMs: Long,
    val fadeInDurationMs: Long,
    val fadeOutDurationMs: Long
) {
    val outputDurationMs: Long
        get() = timelineEndMs - timelineStartMs

    init {
        require(clipId.isNotBlank())
        require(sourceUri.isNotBlank())
        require(sourceStartMs >= 0L)
        require(sourceEndMs > sourceStartMs)
        require(speed > 0f)
        require(timelineStartMs >= 0L)
        require(timelineEndMs > timelineStartMs)
        require(fadeInDurationMs >= 0L)
        require(fadeOutDurationMs >= 0L)
        require(fadeInDurationMs <= outputDurationMs)
        require(fadeOutDurationMs <= outputDurationMs)
        require(
            fadeInDurationMs + fadeOutDurationMs <= outputDurationMs
        )
    }

    /**
     * Linear opacity for this clip at an output timeline position.
     * The executor can use this value when applying a real video layer.
     */
    fun opacityAt(timelinePositionMs: Long): Float {
        if (
            timelinePositionMs < timelineStartMs ||
            timelinePositionMs >= timelineEndMs
        ) {
            return 0f
        }

        val elapsedMs = timelinePositionMs - timelineStartMs
        val remainingMs = timelineEndMs - timelinePositionMs

        val fadeInAlpha = if (fadeInDurationMs <= 0L) {
            1f
        } else {
            (elapsedMs.toFloat() / fadeInDurationMs.toFloat())
                .coerceIn(0f, 1f)
        }

        val fadeOutAlpha = if (fadeOutDurationMs <= 0L) {
            1f
        } else {
            (remainingMs.toFloat() / fadeOutDurationMs.toFloat())
                .coerceIn(0f, 1f)
        }

        return minOf(fadeInAlpha, fadeOutAlpha)
    }
}

/**
 * Complete timeline for a multi-clip crossfade composition.
 */
data class CrossfadeTimelinePlan(
    val clips: List<CrossfadeClipTiming>,
    val requestedFadeDurationMs: Long,
    val totalDurationMs: Long
) {
    init {
        require(clips.isNotEmpty())
        require(requestedFadeDurationMs >= 0L)
        require(totalDurationMs > 0L)
        require(clips.last().timelineEndMs == totalDurationMs)
    }

    val totalOverlapDurationMs: Long
        get() = clips.drop(1).sumOf { it.fadeInDurationMs }
}

/**
 * Calculates actual overlapping timeline positions.
 *
 * The overlap between adjacent clips is limited by:
 * - requested fade duration;
 * - half of the previous clip duration;
 * - half of the next clip duration.
 *
 * This prevents a short middle clip from being consumed by two transitions.
 */
object CrossfadeTimelinePlanner {

    private const val MAX_FADE_DURATION_MS = 5_000L

    fun plan(
        clips: List<EditClip>,
        requestedFadeDurationMs: Long = DEFAULT_FADE_DURATION_MS
    ): CrossfadeTimelinePlan {
        require(clips.isNotEmpty()) {
            "Không có clip để lập timeline crossfade."
        }

        val safeRequestedFadeMs =
            requestedFadeDurationMs.coerceIn(
                0L,
                MAX_FADE_DURATION_MS
            )

        val durations = clips.mapIndexed { index, clip ->
            require(clip.endMs > clip.startMs) {
                "Clip ${clip.id} có thời lượng nguồn không hợp lệ."
            }
            require(clip.speed.isFinite() && clip.speed > 0f) {
                "Tốc độ clip ${clip.id} không hợp lệ."
            }

            val duration = clip.outputDurationMs

            require(duration > 0L) {
                "Thời lượng đầu ra clip ${clip.id} phải lớn hơn 0."
            }

            duration
        }

        val overlaps = clips.indices.map { index ->
            if (index >= clips.lastIndex) {
                0L
            } else {
                minOf(
                    safeRequestedFadeMs,
                    durations[index] / 2L,
                    durations[index + 1] / 2L
                )
            }
        }

        val timings = mutableListOf<CrossfadeClipTiming>()
        var timelineStartMs = 0L

        clips.forEachIndexed { index, clip ->
            val durationMs = durations[index]
            val timelineEndMs = safeAdd(
                timelineStartMs,
                durationMs
            )

            val fadeInMs = if (index == 0) {
                0L
            } else {
                overlaps[index - 1]
            }

            val fadeOutMs = overlaps[index]

            timings += CrossfadeClipTiming(
                clipId = clip.id,
                sourceUri = clip.sourceUri,
                sourceStartMs = clip.startMs,
                sourceEndMs = clip.endMs,
                speed = clip.speed,
                timelineStartMs = timelineStartMs,
                timelineEndMs = timelineEndMs,
                fadeInDurationMs = fadeInMs,
                fadeOutDurationMs = fadeOutMs
            )

            if (index < clips.lastIndex) {
                timelineStartMs = timelineEndMs - overlaps[index]
            }
        }

        return CrossfadeTimelinePlan(
            clips = timings,
            requestedFadeDurationMs = safeRequestedFadeMs,
            totalDurationMs = timings.last().timelineEndMs
        )
    }

    private fun safeAdd(first: Long, second: Long): Long {
        require(first >= 0L && second >= 0L)

        if (Long.MAX_VALUE - first < second) {
            throw IllegalArgumentException(
                "Timeline video vượt giới hạn thời lượng."
            )
        }

        return first + second
    }

    const val DEFAULT_FADE_DURATION_MS = 450L
}
