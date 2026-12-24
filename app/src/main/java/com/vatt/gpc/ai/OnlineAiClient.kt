package com.vatt.gpc.ai

import android.content.Context; import com.vatt.gpc.R; import com.vatt.gpc.security.OnlineAiSettings
import com.vatt.gpc.security.OnlineAiProvider
import com.vatt.gpc.security.SecureApiKeyStore
import com.vatt.gpc.video.VideoFrameSample
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject

/**
 * Client Online AI BYOK. Chỉ gọi mạng khi người dùng đã bật, đã consent
 * và có API key. Không log key. OpenAI-compatible chỉ dùng
 * base URL HTTPS đã qua validator.
 */
data class OnlineAiClientMessages(val disabled: String, val consent: String, val missingKey: String, val invalidBaseUrl: String, val emptyPrompt: String, val missingModel: String = "No model is configured.") { companion object { fun fromContext(context: Context) = OnlineAiClientMessages(context.getString(R.string.online_ai_error_disabled), context.getString(R.string.online_ai_error_consent), context.getString(R.string.online_ai_error_missing_key), context.getString(R.string.online_ai_error_invalid_base_url), context.getString(R.string.online_ai_error_empty_prompt), context.getString(R.string.online_ai_error_missing_model)) } }; class OnlineAiClient internal constructor(private val settingsProvider: () -> OnlineAiSettings, private val apiKeyProvider: (OnlineAiProvider) -> String?, private val transport: OnlineAiTransport, private val messages: OnlineAiClientMessages) { constructor(context: Context) : this(settingsProvider = SecureApiKeyStore(context)::loadSettings, apiKeyProvider = SecureApiKeyStore(context)::loadApiKey, transport = HttpOnlineAiTransport(), messages = OnlineAiClientMessages.fromContext(context))
    // Dependencies are injected for unit tests.

    fun analyzeFrames(prompt: String, frames: List<VideoFrameSample>): Result<String> =
        request(prompt, frames)

    fun chat(prompt: String): Result<String> = request(prompt, emptyList())

    private fun request(prompt: String, frames: List<VideoFrameSample>): Result<String> = try {
        val settings = settingsProvider()
        require(settings.enabled) { messages.disabled }
        require(settings.consentGiven) { messages.consent }
        require(prompt.isNotBlank()) { messages.emptyPrompt }; val compatibleEndpoint = if (settings.provider == OnlineAiProvider.OPENAI_COMPATIBLE) OnlineAiBaseUrlValidator.chatCompletionsEndpointOrNull(settings.baseUrl) ?: throw IllegalStateException(messages.invalidBaseUrl) else null
        val apiKey = apiKeyProvider(settings.provider)
            ?: throw IllegalStateException(messages.missingKey)
        val model = settings.model.ifBlank { settings.provider.defaultModel }
        require(model.isNotBlank()) { messages.missingModel }
        val text = when (settings.provider) {
            OnlineAiProvider.OPENAI -> requestOpenAi(apiKey = apiKey, model = model, prompt = prompt, frames = frames)
            OnlineAiProvider.ANTHROPIC -> requestAnthropic(apiKey, model, prompt, frames)
            OnlineAiProvider.GOOGLE_AI -> requestGoogle(apiKey, model, prompt, frames)
            OnlineAiProvider.OPENAI_COMPATIBLE -> requestOpenAi(apiKey = apiKey, model = model, prompt = prompt, frames = frames, endpoint = compatibleEndpoint ?: throw IllegalStateException(
                messages.invalidBaseUrl)
            )
        }
        Result.success(text)
    } catch (error: Throwable) {
        Result.failure(error)
    }

    private fun requestOpenAi(endpoint: String = "https://api.openai.com/v1/chat/completions",
        apiKey: String,
        model: String,
        prompt: String,
        frames: List<VideoFrameSample>
    ): String {
        val content = JSONArray().put(
            JSONObject().put("type", "text").put("text", prompt)
        )
        frames.forEach { frame ->
            content.put(
                JSONObject()
                    .put("type", "image_url")
                    .put(
                        "image_url",
                        JSONObject().put(
                            "url",
                            "data:image/jpeg;base64," + frame.jpegBase64
                        )
                    )
            )
        }
        val body = JSONObject()
            .put("model", model)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject().put("role", "user").put("content", content)
                )
            )
        val response = postJson(
            url = endpoint,
            body = body,
            headers = mapOf("Authorization" to "Bearer " + apiKey)
        )
        return JSONObject(response)
            .getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
    }

    private fun requestAnthropic(
        apiKey: String,
        model: String,
        prompt: String,
        frames: List<VideoFrameSample>
    ): String {
        val content = JSONArray()
        frames.forEach { frame ->
            content.put(
                JSONObject()
                    .put("type", "image")
                    .put(
                        "source",
                        JSONObject()
                            .put("type", "base64")
                            .put("media_type", "image/jpeg")
                            .put("data", frame.jpegBase64)
                    )
            )
        }
        content.put(JSONObject().put("type", "text").put("text", prompt))
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 1024)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject().put("role", "user").put("content", content)
                )
            )
        val response = postJson(
            url = "https://api.anthropic.com/v1/messages",
            body = body,
            headers = mapOf(
                "x-api-key" to apiKey,
                "anthropic-version" to "2023-06-01"
            )
        )
        val blocks = JSONObject(response).getJSONArray("content")
        val builder = StringBuilder()
        for (index in 0 until blocks.length()) {
            val block = blocks.getJSONObject(index)
            if (block.optString("type") == "text") {
                builder.append(block.optString("text"))
            }
        }
        return builder.toString()
    }

    private fun requestGoogle(
        apiKey: String,
        model: String,
        prompt: String,
        frames: List<VideoFrameSample>
    ): String {
        val parts = JSONArray().put(JSONObject().put("text", prompt))
        frames.forEach { frame ->
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", frame.jpegBase64)
                )
            )
        }
        val body = JSONObject().put(
            "contents",
            JSONArray().put(JSONObject().put("parts", parts))
        )
        val encodedModel = URLEncoder.encode(model, "UTF-8")
        val response = postJson(
            url = "https://generativelanguage.googleapis.com/v1beta/models/" +
                encodedModel + ":generateContent",
            body = body,
            headers = mapOf("x-goog-api-key" to apiKey)
        )
        val responseParts = JSONObject(response)
            .getJSONArray("candidates")
            .getJSONObject(0)
            .getJSONObject("content")
            .getJSONArray("parts")
        val builder = StringBuilder()
        for (index in 0 until responseParts.length()) {
            builder.append(responseParts.getJSONObject(index).optString("text"))
        }
        return builder.toString()
    }

    private fun postJson(
        url: String,
        body: JSONObject,
        headers: Map<String, String>
    ): String {
        return transport.postJson(url, body, headers); val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 30_000
            connection.readTimeout = 60_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            headers.forEach { (name, value) ->
                connection.setRequestProperty(name, value)
            }
            connection.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val response = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }.orEmpty()
            if (status !in 200..299) {
                throw IllegalStateException(
                    "Online AI HTTP " + status + ": " + response.take(500)
                )
            }
            return response
        } finally {
            connection.disconnect()
        }
    }
}
