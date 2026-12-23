package com.vatt.gpc.ai.asr

enum class AsrLanguage(val languageTag: String) {
    VIETNAMESE("vi"),
    ENGLISH("en");

    /** Resolve the model through the central catalog. */
    val descriptor: AsrModelDescriptor
        get() = AsrLanguageCatalog.requireDescriptor(languageTag)

    companion object {
        fun fromTag(tag: String?): AsrLanguage =
            entries.firstOrNull {
                it.languageTag.equals(tag?.trim(), ignoreCase = true)
            } ?: VIETNAMESE
    }
}
