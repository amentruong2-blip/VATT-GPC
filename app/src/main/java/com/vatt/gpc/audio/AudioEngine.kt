
package com.vatt.gpc.audio

enum class AudioType {
    BACKGROUND_MUSIC,
    VOICE_OVER,
    SOUND_EFFECT,
    ORIGINAL_AUDIO
}

data class AudioTrack(
    val id: String,
    val name: String,
    val sourcePath: String,
    val type: AudioType,
    val startMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 1f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val muted: Boolean = false
) {
    fun isValid(): Boolean {
        return id.isNotBlank() &&
            sourcePath.isNotBlank() &&
            startMs >= 0 &&
            durationMs >= 0 &&
            volume in 0f..1f &&
            fadeInMs >= 0 &&
            fadeOutMs >= 0
    }

    fun effectiveVolume(): Float {
        return if (muted) 0f else volume
    }
}

data class AudioProject(
    val tracks: List<AudioTrack> = emptyList()
) {
    fun addTrack(track: AudioTrack): AudioProject {
        return copy(tracks = tracks + track)
    }

    fun removeTrack(id: String): AudioProject {
        return copy(
            tracks = tracks.filterNot { it.id == id }
        )
    }

    fun isValid(): Boolean {
        return tracks.all { it.isValid() }
    }
}
