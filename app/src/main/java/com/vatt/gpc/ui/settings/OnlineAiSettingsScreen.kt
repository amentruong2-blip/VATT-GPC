package com.vatt.gpc.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember;import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier;import androidx.compose.ui.res.stringResource;import com.vatt.gpc.R
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.vatt.gpc.security.OnlineAiProvider; import com.vatt.gpc.ai.OnlineAiBaseUrlValidator
import com.vatt.gpc.security.OnlineAiSettings
import com.vatt.gpc.security.SecureApiKeyStore

/**
 * Cài đặt Online AI BYOK. Mặc định tắt; chỉ lưu key đã mã hoá, không tự
 * gọi mạng. Vá 5B: nhận [modifier] từ MainActivity và [onBack] tuỳ chọn.
 */
@Composable
fun OnlineAiSettingsScreen(
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current; val savedMessage = stringResource(R.string.online_ai_saved); val baseUrlLabel = stringResource(R.string.online_ai_base_url); val baseUrlHint = stringResource(R.string.online_ai_base_url_hint); val baseUrlInvalid = stringResource(R.string.online_ai_base_url_invalid); val compatibleWarning = stringResource(R.string.online_ai_compatible_warning); val consentRequired = stringResource(R.string.online_ai_consent_required); val saveFailed = stringResource(R.string.online_ai_save_failed); val unknownError = stringResource(R.string.online_ai_unknown_error); val keysDeleted = stringResource(R.string.online_ai_keys_deleted)
    val store = remember { SecureApiKeyStore(context) }
    val initial = remember { store.loadSettings() }
    var provider by rememberSaveable { mutableStateOf(initial.provider) }
    var model by rememberSaveable { mutableStateOf(initial.model) }
    var enabled by rememberSaveable { mutableStateOf(initial.enabled) }
    var consentGiven by rememberSaveable { mutableStateOf(initial.consentGiven) }
    var apiKey by remember { mutableStateOf("") }; var baseUrl by rememberSaveable { mutableStateOf(initial.baseUrl) }
    var hasSavedKey by remember { mutableStateOf(store.hasApiKey(initial.provider)) }
    var status by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) })
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (onBack != null) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.common_back)) }
        }
        Text(stringResource(R.string.online_ai_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.online_ai_description) +
                "" +
                ""
        )
        Text(stringResource(R.string.online_ai_provider), style = MaterialTheme.typography.titleMedium)
        OnlineAiProvider.entries.forEach { item ->
            FilterChip(
                selected = provider == item,
                onClick = {
                    provider = item
                    if (model.isBlank() || OnlineAiProvider.entries.any { it.defaultModel == model }) {
                        model = item.defaultModel
                    }
                    hasSavedKey = store.hasApiKey(item)
                    status = ""
                },
                label = { Text(if (item == OnlineAiProvider.OPENAI_COMPATIBLE) stringResource(R.string.online_ai_provider_openai_compatible) else item.displayName) }
            )
        }
        if (provider == OnlineAiProvider.OPENAI_COMPATIBLE) {
            Text(compatibleWarning); OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text(baseUrlLabel) }, placeholder = { Text(baseUrlHint) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        OutlinedTextField(
            value = model,
            onValueChange = { model = it },
            label = { Text(stringResource(R.string.online_ai_model)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = {
                Text(stringResource(R.string.online_ai_api_key))
            },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = consentGiven, onCheckedChange = { consentGiven = it })
            Text(stringResource(R.string.online_ai_consent))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(
                checked = enabled,
                onCheckedChange = { enabled = it },
                enabled = consentGiven
            )
            Text(stringResource(R.string.online_ai_enable))
        }
        Button(
            onClick = {
                if (enabled && !consentGiven) {
                    status = consentRequired
                    return@Button
                }
                val normalizedBaseUrl = if (provider == OnlineAiProvider.OPENAI_COMPATIBLE) OnlineAiBaseUrlValidator.normalizeOrNull(baseUrl) else baseUrl.trim(); if (provider == OnlineAiProvider.OPENAI_COMPATIBLE && normalizedBaseUrl == null) { status = baseUrlInvalid; return@Button }; if (normalizedBaseUrl != null) baseUrl = normalizedBaseUrl; if (apiKey.isNotBlank()) {
                    val result = store.saveApiKey(provider, apiKey)
                    if (result.isFailure) {
                        status = saveFailed + " " +
                            (result.exceptionOrNull()?.message ?: unknownError)
                        return@Button
                    }
                    apiKey = ""
                    hasSavedKey = true
                }
                store.saveSettings(
                    OnlineAiSettings(
                        provider = provider,
                        model = model.trim().ifBlank { provider.defaultModel },
                        enabled = enabled && consentGiven,
                        consentGiven = consentGiven, baseUrl = normalizedBaseUrl.orEmpty()
                    )
                )
                status = savedMessage
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.common_save))
        }
        if (hasSavedKey) {
            OutlinedButton(
                onClick = {
                    store.deleteApiKey(provider)
                    hasSavedKey = false
                    status = keysDeleted
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.online_ai_clear))
            }
        }
        if (status.isNotBlank()) {
            Text(status)
        }
    }
}
