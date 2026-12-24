package com.vatt.gpc.ai

import com.vatt.gpc.security.OnlineAiProvider
import com.vatt.gpc.security.OnlineAiSettings
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineAiClientTest {
    private val messages = OnlineAiClientMessages("disabled", "consent", "missing", "invalid", "empty")

    private class FakeTransport : OnlineAiTransport {
        var calls = 0; var response = "{\"choices\":[{\"message\":{\"content\":\"OK\"}}]}"
        var url: String? = null
        var body: JSONObject? = null
        var headers: Map<String, String> = emptyMap()
        override fun postJson(url: String, body: JSONObject, headers: Map<String, String>): String {
            calls++
            this.url = url
            this.body = body
            this.headers = headers
            return response
        }
    }

    private fun settings(enabled: Boolean = true, baseUrl: String = "https://api.example.com/v1/", model: String = "test-model") = OnlineAiSettings(
        provider = OnlineAiProvider.OPENAI_COMPATIBLE,
        model = model,
        enabled = enabled,
        consentGiven = true,
        baseUrl = baseUrl
    )

    @Test
    fun compatibleChatUsesValidatedEndpointAndBearerKey() {
        val transport = FakeTransport()
        val client = OnlineAiClient({ settings() }, { "test-key" }, transport, messages)
        val result = client.chat("hello")
        assertEquals("OK", result.getOrThrow())
        assertEquals(1, transport.calls)
        assertEquals("https://api.example.com/v1/chat/completions", transport.url)
        assertEquals("Bearer test-key", transport.headers["Authorization"])
        assertEquals("test-model", transport.body?.getString("model"))
        val content = transport.body?.getJSONArray("messages")?.getJSONObject(0)?.getJSONArray("content")
        assertEquals("hello", content?.getJSONObject(0)?.getString("text"))
    }

    @Test
    fun invalidBaseUrlFailsBeforeReadingKeyOrTransport() {
        val transport = FakeTransport()
        var keyReads = 0
        val client = OnlineAiClient({ settings(baseUrl = "http://api.example.com/v1") }, { keyReads++; "test-key" }, transport, messages)
        val result = client.chat("hello")
        assertTrue(result.isFailure)
        assertEquals("invalid", result.exceptionOrNull()?.message)
        assertEquals(0, transport.calls)
        assertEquals(0, keyReads)
    }

    @Test
    fun disabledAndMissingKeyFailWithoutTransport() {
        val transport = FakeTransport()
        val disabled = OnlineAiClient({ settings(enabled = false) }, { "test-key" }, transport, messages)
        assertEquals("disabled", disabled.chat("hello").exceptionOrNull()?.message)
        val missing = OnlineAiClient({ settings() }, { null }, transport, messages)
        assertEquals("missing", missing.chat("hello").exceptionOrNull()?.message)
        assertEquals(0, transport.calls)
    }
@Test fun missingModelFailsWithoutTransport() { val transport = FakeTransport(); var keyReads = 0; val client = OnlineAiClient({ settings(model = "") }, { keyReads++; "test-key" }, transport, messages.copy(missingModel = "model-missing")); val result = client.chat("hello"); assertTrue(result.isFailure); assertEquals("model-missing", result.exceptionOrNull()?.message); assertEquals(0, transport.calls); assertEquals(0, keyReads) } @Test fun emptyResponseFailsWithLocalizedMessage() { val transport = FakeTransport().apply { response = "{\"choices\":[{\"message\":{\"content\":\"\"}}]}" }; val client = OnlineAiClient({ settings() }, { "test-key" }, transport, messages.copy(emptyResponse = "empty-response")); val result = client.chat("hello"); assertTrue(result.isFailure); assertEquals("empty-response", result.exceptionOrNull()?.message); assertEquals(1, transport.calls) } }
