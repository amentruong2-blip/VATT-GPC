
package com.vatt.gpc.media

enum class MediaType {
    VIDEO,
    IMAGE,
    AUDIO
}

data class MediaAsset(
    val id: String,
    val name: String,
    val uri: String,
    val type: MediaType,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val fileSizeBytes: Long = 0L
) {
    fun isValid(): Boolean {
        return id.isNotBlank() &&
            name.isNotBlank() &&
            uri.isNotBlank() &&
            durationMs >= 0 &&
            width >= 0 &&
            height >= 0 &&
            fileSizeBytes >= 0
    }

    fun aspectRatio(): Float {
        return if (height > 0 && width > 0) {
            width.toFloat() / height.toFloat()
        } else {
            0f
        }
    }

    fun isVertical(): Boolean {
        return height > width && height > 0
    }

    fun isHorizontal(): Boolean {
        return width > height && width > 0
    }
}
