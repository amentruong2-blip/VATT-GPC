package com.vatt.gpc.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class OnlineAiProvider(val displayName: String, val defaultModel: String) {
    OPENAI("OpenAI", "gpt-4o-mini"),
    ANTHROPIC("Anthropic", "claude-3-5-haiku-latest"),
    GOOGLE_AI("Google AI", "gemini-2.0-flash"),
    OPENAI_COMPATIBLE("OpenAI-compatible", "")
}

data class OnlineAiSettings(
    val provider: OnlineAiProvider = OnlineAiProvider.OPENAI,
    val model: String = OnlineAiProvider.OPENAI.defaultModel,
    val enabled: Boolean = false,
    val consentGiven: Boolean = false, val baseUrl: String = ""
)

/**
 * Lưu API key BYOK đã mã hoá AES-256-GCM; khoá AES nằm trong Android
 * Keystore. Không log key, không gọi mạng. Mặc định online AI tắt và
 * chưa có consent.
 */
class SecureApiKeyStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    fun loadSettings(): OnlineAiSettings {
        val provider = runCatching {
            OnlineAiProvider.valueOf(
                preferences.getString(KEY_PROVIDER, OnlineAiProvider.OPENAI.name)
                    ?: OnlineAiProvider.OPENAI.name
            )
        }.getOrDefault(OnlineAiProvider.OPENAI)
        return OnlineAiSettings(
            provider = provider,
            model = preferences.getString(KEY_MODEL, provider.defaultModel)
                ?.takeIf { it.isNotBlank() } ?: provider.defaultModel,
            enabled = preferences.getBoolean(KEY_ENABLED, false),
            consentGiven = preferences.getBoolean(KEY_CONSENT, false), baseUrl = preferences.getString(KEY_BASE_URL, "")?.trim().orEmpty()
        )
    }

    fun saveSettings(settings: OnlineAiSettings) {
        preferences.edit()
            .putString(KEY_PROVIDER, settings.provider.name)
            .putString(KEY_MODEL, settings.model.trim())
            .putBoolean(KEY_ENABLED, settings.enabled)
            .putBoolean(KEY_CONSENT, settings.consentGiven).putString(KEY_BASE_URL, settings.baseUrl.trim())
            .apply()
    }

    fun saveApiKey(provider: OnlineAiProvider, apiKey: String): Result<Unit> = try {
        val trimmed = apiKey.trim()
        require(trimmed.isNotEmpty()) { "API key trống." }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val encrypted = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
        preferences.edit()
            .putString(keyName(provider), Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(ivName(provider), Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
        Result.success(Unit)
    } catch (error: Throwable) {
        Result.failure(error)
    }

    fun loadApiKey(provider: OnlineAiProvider): String? = try {
        val encrypted = preferences.getString(keyName(provider), null) ?: return null
        val iv = preferences.getString(ivName(provider), null) ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateSecretKey(),
            GCMParameterSpec(GCM_TAG_LENGTH_BITS, Base64.decode(iv, Base64.NO_WRAP))
        )
        String(
            cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP)),
            Charsets.UTF_8
        ).takeIf { it.isNotBlank() }
    } catch (_: Throwable) {
        null
    }

    fun hasApiKey(provider: OnlineAiProvider): Boolean =
        preferences.contains(keyName(provider)) && preferences.contains(ivName(provider))

    fun deleteApiKey(provider: OnlineAiProvider) {
        preferences.edit().remove(keyName(provider)).remove(ivName(provider)).apply()
    }

    fun clearAll() {
        preferences.edit().clear().apply()
    }

    private fun keyName(provider: OnlineAiProvider) = "api_key_" + provider.name
    private fun ivName(provider: OnlineAiProvider) = "api_key_iv_" + provider.name

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let {
            return it.secretKey
        }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFERENCES_NAME = "online_ai_secure_settings"
        const val KEY_PROVIDER = "provider"
        const val KEY_MODEL = "model"
        const val KEY_ENABLED = "enabled"
        const val KEY_CONSENT = "consent_given"; const val KEY_BASE_URL = "online_ai_base_url"
        const val KEY_ALIAS = "vatt_gpc_online_ai_key"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_LENGTH_BITS = 128
    }
}
