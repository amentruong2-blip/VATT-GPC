package com.vatt.gpc.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnlineAiBaseUrlValidatorTest {
    @Test
    fun normalize_acceptsHttpsAndTrims() {
        assertEquals("https://api.example.com/v1", OnlineAiBaseUrlValidator.normalizeOrNull("  https://api.example.com/v1///  "))
    }

    @Test
    fun endpoint_addsChatCompletionsOnce() {
        assertEquals("https://api.example.com/v1/chat/completions", OnlineAiBaseUrlValidator.chatCompletionsEndpointOrNull("https://api.example.com/v1"))
        assertEquals("https://api.example.com/v1/chat/completions", OnlineAiBaseUrlValidator.chatCompletionsEndpointOrNull("https://api.example.com/v1/chat/completions/"))
    }

    @Test
    fun rejectsInvalidUrls() {
        val invalidUrls = listOf("", "  ", "http://api.example.com", "https://user:pass@api.example.com", "https://api.example.com?key=value", "https://api.example.com#fragment", "https://api.example.com/path with space", "https:///missing-host")
        invalidUrls.forEach {
            assertNull(OnlineAiBaseUrlValidator.normalizeOrNull(it))
            assertNull(OnlineAiBaseUrlValidator.chatCompletionsEndpointOrNull(it))
        }
    }
}
