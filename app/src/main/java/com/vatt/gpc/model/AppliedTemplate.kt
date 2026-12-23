package com.vatt.gpc.model

data class AppliedTemplate(
    val id: String,
    val name: String,
    val fadeDurationMs: Long = 450L,
    val backgroundMusicVolume: Float = 0.35f,
    val titleDurationMs: Long = 3_000L,
    val subtitleEnabled: Boolean = true,
    val brightness: Float = 1f,
    val contrast: Float = 1f,
    val saturation: Float = 1f
) {
    fun sanitized(): AppliedTemplate = copy(
        fadeDurationMs = fadeDurationMs.coerceIn(0L, 2_000L),
        backgroundMusicVolume = backgroundMusicVolume.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.35f,
        titleDurationMs = titleDurationMs.coerceIn(500L, 10_000L),
        brightness = brightness.takeIf { it.isFinite() }?.coerceIn(0.5f, 1.5f) ?: 1f,
        contrast = contrast.takeIf { it.isFinite() }?.coerceIn(0.5f, 1.5f) ?: 1f,
        saturation = saturation.takeIf { it.isFinite() }?.coerceIn(0f, 2f) ?: 1f
    )
    companion object {
        val DEFAULT = AppliedTemplate(id = "default", name = "Mặc định")
        val PRESETS: List<AppliedTemplate> = listOf(
            DEFAULT,
            AppliedTemplate("cinematic", "Điện ảnh", fadeDurationMs = 700L, backgroundMusicVolume = 0.25f, titleDurationMs = 4_000L, brightness = 0.95f, contrast = 1.15f, saturation = 0.9f),
            AppliedTemplate("vivid", "Rực rỡ", fadeDurationMs = 300L, backgroundMusicVolume = 0.45f, titleDurationMs = 2_500L, brightness = 1.08f, contrast = 1.1f, saturation = 1.35f),
            AppliedTemplate("minimal", "Tối giản", fadeDurationMs = 200L, backgroundMusicVolume = 0.2f, titleDurationMs = 2_000L, saturation = 0.85f)
        )
    }
}
