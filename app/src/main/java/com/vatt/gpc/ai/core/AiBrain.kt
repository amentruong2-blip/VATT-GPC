package com.vatt.gpc.ai.core

enum class AiBrainId { DIRECTOR, VISION, AUDIO, SCRIPT, SUBTITLE, TEMPLATE, RENDER, QUALITY }
enum class AiExecutionMode { OFFLINE, ONLINE, RULE_BASED }
enum class AiCapability { PLAN_EDIT, ANALYZE_VIDEO, ANALYZE_AUDIO, WRITE_SCRIPT, TRANSCRIBE, APPLY_TEMPLATE, PLAN_RENDER, CHECK_QUALITY }

sealed interface AiAvailability {
    data class Available(val mode: AiExecutionMode, val provider: String, val modelVersion: String? = null) : AiAvailability
    data class Unavailable(val reason: String) : AiAvailability
    data object NeedsConsent : AiAvailability
    data object NeedsModelDownload : AiAvailability
    data object NeedsNetwork : AiAvailability
    data class InsufficientResources(val reason: String) : AiAvailability
}

data class AiProgress(val fraction: Float, val message: String) {
    init { require(fraction in 0f..1f) { "fraction must be between 0 and 1" } }
}

enum class AiErrorType { INVALID_INPUT, NEEDS_CONSENT, OFFLINE, TIMEOUT, MODEL_ERROR, INSUFFICIENT_STORAGE, INSUFFICIENT_RAM, CANCELLED, PROVIDER_ERROR, UNKNOWN }

data class AiError(val type: AiErrorType, val message: String, val causeMessage: String? = null)

data class AiProvenance(
    val brainId: AiBrainId,
    val mode: AiExecutionMode,
    val provider: String,
    val modelVersion: String? = null,
    val startedAtEpochMs: Long,
    val durationMs: Long,
    val confidence: Float? = null,
    val warnings: List<String> = emptyList()
) {
    init {
        require(startedAtEpochMs >= 0L) { "startedAtEpochMs must not be negative" }
        require(durationMs >= 0L) { "durationMs must not be negative" }
        require(confidence == null || confidence in 0f..1f) { "confidence must be between 0 and 1" }
    }
}

sealed interface AiResult<out T> {
    data class Success<T>(val output: T, val provenance: AiProvenance) : AiResult<T>
    data class Failure(val error: AiError, val provenance: AiProvenance? = null) : AiResult<Nothing>
}

interface AiBrain<Request, Output> {
    val id: AiBrainId
    val capabilities: Set<AiCapability>
    fun availability(): AiAvailability
    fun execute(request: Request, onProgress: (AiProgress) -> Unit = {}): AiResult<Output>
}
