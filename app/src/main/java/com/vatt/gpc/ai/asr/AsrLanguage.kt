package com.vatt.gpc.ai.asr;import java.util.Locale

enum class AsrLanguage(val languageTag: String) {
    VIETNAMESE("vi"),
    ENGLISH("en");

    /** Resolve the model through the central catalog. */
    val descriptor: AsrModelDescriptor
        get() = AsrLanguageCatalog.requireDescriptor(languageTag)

    companion object {
        fun fromTag(tag: String?): AsrLanguage =
            entries.firstOrNull { entry ->
                tag?.trim()?.replace('_', '-')?.lowercase(Locale.ROOT)?.let { it == entry.languageTag || it.startsWith(entry.languageTag + "-") } == true
            } ?: VIETNAMESE
    }
}
