package com.vatt.gpc.ai.online

import android.content.Context
import com.vatt.gpc.security.SecureApiKeyStore
import com.vatt.gpc.video.VideoFrameSample

/** Consent-gated entry point for Online AI. Delegates transport to the BYOK client. */
class OnlineAiClient(context: Context) {
    private val appContext = context.applicationContext
    private val store = SecureApiKeyStore(appContext)
    private val delegate = com.vatt.gpc.ai.OnlineAiClient(appContext)

    fun isReady(): Boolean {
        val s = store.loadSettings()
        return s.enabled && s.consentGiven && store.hasApiKey(s.provider) && s.model.isNotBlank()
    }

    suspend fun chat(prompt: String): Result<String> {
        if (!isReady()) return Result.failure(IllegalStateException("Online AI chưa bật hoặc chưa có consent/API key."))
        return delegate.chat(prompt)
    }

    suspend fun analyzeFrames(prompt: String, frames: List<VideoFrameSample>): Result<String> {
        if (!isReady()) return Result.failure(IllegalStateException("Online AI chưa bật hoặc chưa có consent/API key."))
        return delegate.analyzeFrames(prompt, frames)
    }
}
