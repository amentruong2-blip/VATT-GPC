
package com.vatt.gpc.model

enum class ProjectStatus {
    DRAFT,
    ANALYZING,
    EDITING,
    REVIEWING,
    EXPORTING,
    COMPLETED,
    FAILED
}

data class VideoProject(
    val id: String,
    val name: String,
    val sourceVideoPath: String = "",
    val templateId: String = "",
    val outputPath: String = "",
    val outputWidth: Int = 1920,
    val outputHeight: Int = 1080,
    val status: ProjectStatus = ProjectStatus.DRAFT,
    val progress: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun isFullHD(): Boolean {
        return outputWidth == 1920 &&
            outputHeight == 1080
    }

    fun isValid(): Boolean {
        return id.isNotBlank() &&
            name.isNotBlank() &&
            progress in 0..100
    }
}
