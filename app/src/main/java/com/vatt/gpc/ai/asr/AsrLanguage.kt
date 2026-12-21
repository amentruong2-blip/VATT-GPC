package com.vatt.gpc.ai.asr

enum class AsrLanguage(val languageTag: String, val descriptor: AsrModelDescriptor) {
    VIETNAMESE("vi", VietnameseAsrModel.descriptor),
    ENGLISH("en", EnglishAsrModel.descriptor);

    companion object {
        fun fromTag(tag: String?): AsrLanguage =
            entries.firstOrNull { it.languageTag.equals(tag?.trim(), ignoreCase = true) } ?: VIETNAMESE
    }
}
