package com.vatt.gpc.core.i18n

/** Danh mục ngôn ngữ giao diện và gói ASR offline hiện hỗ trợ. */
enum class SupportedLanguage(
    val localeTag: String,
    val nativeName: String,
    val isRtl: Boolean = false,
    val asrPackId: String? = null
) {
    VIETNAMESE("vi", "Tiếng Việt", asrPackId = "vi"),
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी"),
    CHINESE_SIMPLIFIED("zh-Hans", "简体中文"),
    SPANISH("es", "Español"),
    JAPANESE("ja", "日本語"),
    KOREAN("ko", "한국어"),
    ARABIC("ar", "العربية", isRtl = true);

    val hasAsrPack: Boolean
        get() = asrPackId != null

    companion object {
        val DEFAULT: SupportedLanguage = VIETNAMESE

        fun all(): List<SupportedLanguage> = entries.toList()

        fun fromLocaleTag(localeTag: String?): SupportedLanguage {
            val normalized = localeTag
                ?.trim()
                ?.replace('_', '-')
                ?.lowercase()
                .orEmpty()
            if (normalized.isBlank()) return DEFAULT
            entries.firstOrNull { it.localeTag.equals(normalized, ignoreCase = true) }
                ?.let { return it }
            val language = normalized.substringBefore('-')
            return when (language) {
                "vi" -> VIETNAMESE
                "en" -> ENGLISH
                "hi" -> HINDI
                "zh" -> CHINESE_SIMPLIFIED
                "es" -> SPANISH
                "ja" -> JAPANESE
                "ko" -> KOREAN
                "ar" -> ARABIC
                else -> DEFAULT
            }
        }
    }
}
