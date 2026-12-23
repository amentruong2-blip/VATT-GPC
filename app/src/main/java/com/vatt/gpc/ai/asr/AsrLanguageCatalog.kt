package com.vatt.gpc.ai.asr;import java.util.Locale

enum class AsrModelAvailability {
    MODEL_AVAILABLE,
    MODEL_NOT_VERIFIED
}

data class AsrLanguageInfo(
    val languageTag: String,
    val displayName: String,
    val availability: AsrModelAvailability,
    val descriptor: AsrModelDescriptor? = null
) {
    init {
        require(languageTag.isNotBlank())
        require(displayName.isNotBlank())
        require((availability == AsrModelAvailability.MODEL_AVAILABLE) == (descriptor != null)) {
            "Trạng thái model và descriptor không nhất quán."
        }
        if (descriptor != null) {
            require(descriptor.languageTag.equals(languageTag, ignoreCase = true)) {
                "Language tag không khớp descriptor model."
            }
        }
    }
    val canRunOffline: Boolean
        get() = availability == AsrModelAvailability.MODEL_AVAILABLE; fun availabilityLabel(localeTag: String?): String { val tag = localeTag?.trim()?.replace('_', '-')?.lowercase(Locale.ROOT).orEmpty(); val index = when { tag.startsWith("vi") -> 0; tag.startsWith("hi") -> 2; tag.startsWith("zh") -> 3; tag.startsWith("es") -> 4; tag.startsWith("ja") -> 5; tag.startsWith("ko") -> 6; tag.startsWith("ar") -> 7; else -> 1 }; val available = arrayOf("Sẵn sàng ngoại tuyến", "Offline ready", "ऑफ़लाइन उपलब्ध", "离线可用", "Disponible sin conexión", "オフライン利用可能", "오프라인 사용 가능", "متاح دون اتصال"); val unavailable = arrayOf("Chưa xác minh mô hình", "Model not verified", "मॉडल सत्यापित नहीं", "模型尚未验证", "Modelo no verificado", "モデル未検証", "모델 미검증", "النموذج غير موثّق"); return if (canRunOffline) available[index] else unavailable[index] }
}

object AsrLanguageCatalog {
    val languages: List<AsrLanguageInfo> = listOf(
        AsrLanguageInfo("vi", "Tiếng Việt", AsrModelAvailability.MODEL_AVAILABLE, VietnameseAsrModel.descriptor),
        AsrLanguageInfo("en", "English", AsrModelAvailability.MODEL_AVAILABLE, EnglishAsrModel.descriptor),
        AsrLanguageInfo("hi", "हिन्दी", AsrModelAvailability.MODEL_NOT_VERIFIED),
        AsrLanguageInfo("zh-rCN", "简体中文", AsrModelAvailability.MODEL_NOT_VERIFIED),
        AsrLanguageInfo("es", "Español", AsrModelAvailability.MODEL_NOT_VERIFIED),
        AsrLanguageInfo("ja", "日本語", AsrModelAvailability.MODEL_NOT_VERIFIED),
        AsrLanguageInfo("ko", "한국어", AsrModelAvailability.MODEL_NOT_VERIFIED),
        AsrLanguageInfo("ar", "العربية", AsrModelAvailability.MODEL_NOT_VERIFIED)
    )

    fun find(languageTag: String?): AsrLanguageInfo? {
        val normalized = languageTag?.trim()?.replace('_', '-')?.lowercase() ?: return null
        return languages.firstOrNull {
            it.languageTag.replace('_', '-').lowercase().let { c -> c == normalized || (c == "zh-rcn" && normalized == "zh-cn") || (c == "zh-cn" && normalized == "zh-rcn") }
        }
    }

    fun supportedOfflineLanguages(): List<AsrLanguageInfo> = languages.filter { it.canRunOffline }
    fun pendingLanguages(): List<AsrLanguageInfo> = languages.filter { !it.canRunOffline }

    fun requireDescriptor(languageTag: String): AsrModelDescriptor {
        val info = find(languageTag)
            ?: throw IllegalArgumentException("Ngôn ngữ ASR không được hỗ trợ: $languageTag")
        return info.descriptor
            ?: throw IllegalStateException("Model ASR ${info.displayName} chưa được xác minh và tích hợp.")
    }
}
