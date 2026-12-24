package com.vatt.gpc.ai

import java.net.URI

object OnlineAiBaseUrlValidator {
    fun normalizeOrNull(value: String): String? {
        val input = value.trim()
        if (input.isEmpty() || input.any { it.isWhitespace() || it.isISOControl() }) return null
        val uri = runCatching { URI(input) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (uri.host.isNullOrBlank()) return null
        if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
        return input.trimEnd('/').takeIf { it.isNotEmpty() }
    }

    fun chatCompletionsEndpointOrNull(value: String): String? {
        val baseUrl = normalizeOrNull(value) ?: return null
        return if (baseUrl.endsWith("/chat/completions", ignoreCase = true)) baseUrl else "$baseUrl/chat/completions"
    }
}
