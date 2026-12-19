
package com.vatt.gpc.editor

enum class ClipType {
    VIDEO,
    IMAGE,
    AUDIO,
    TEXT
}

data class TimelineClip(
    val id: String,
    val sourcePath: String,
    val type: ClipType,
    val startMs: Long,
    val durationMs: Long,
    val trackIndex: Int = 0,
    val volume: Float = 1f,
    val speed: Float = 1f
) {
    fun isValid(): Boolean {
        return id.isNotBlank() &&
            startMs >= 0 &&
            durationMs > 0 &&
            trackIndex >= 0 &&
            volume in 0f..1f &&
            speed > 0f
    }

    fun endMs(): Long {
        return startMs + durationMs
    }
}

data class EditTimeline(
    val clips: List<TimelineClip> = emptyList()
) {
    fun addClip(clip: TimelineClip): EditTimeline {
        return copy(clips = clips + clip)
    }

    fun removeClip(id: String): EditTimeline {
        return copy(
            clips = clips.filterNot { it.id == id }
        )
    }

    fun sortedClips(): List<TimelineClip> {
        return clips.sortedWith(
            compareBy<TimelineClip> { it.trackIndex }
                .thenBy { it.startMs }
        )
    }

    fun totalDurationMs(): Long {
        return clips.maxOfOrNull { it.endMs() } ?: 0L
    }

    fun isValid(): Boolean {
        return clips.all { it.isValid() }
    }
}
