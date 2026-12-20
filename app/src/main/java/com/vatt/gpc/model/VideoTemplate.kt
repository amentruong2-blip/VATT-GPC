
package com.vatt.gpc.model

data class VideoTemplate(
    val id: String,
    val name: String,
    val description: String = "",
    val category: String = "General",
    val thumbnailUrl: String = "",
    val previewUrl: String = "",
    val durationSeconds: Int = 0,
    val aspectRatio: String = "16:9",
    val outputWidth: Int = 1920,
    val outputHeight: Int = 1080,
    val tags: List<String> = emptyList(),
    val isPremium: Boolean = false,
    val isActive: Boolean = true
) {
    fun isValid(): Boolean {
        return id.isNotBlank() &&
            name.isNotBlank() &&
            durationSeconds >= 0 &&
            outputWidth > 0 &&
            outputHeight > 0
    }

    fun isFullHD(): Boolean {
        return outputWidth == 1920 &&
            outputHeight == 1080
    }
}
