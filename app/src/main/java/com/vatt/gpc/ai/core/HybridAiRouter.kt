package com.vatt.gpc.ai.core

enum class HybridAiPolicy { OFFLINE_ONLY, ONLINE_IF_AVAILABLE, ONLINE_REQUIRED }

data class HybridAiRoute<Request, Output>(
    val brain: AiBrain<Request, Output>,
    val availability: AiAvailability.Available,
    val usedFallback: Boolean,
    val warning: String? = null
)

sealed interface HybridAiRouteResult<Request, Output> {
    data class Selected<Request, Output>(val route: HybridAiRoute<Request, Output>) : HybridAiRouteResult<Request, Output>
    data class Blocked<Request, Output>(val error: AiError) : HybridAiRouteResult<Request, Output>
}

class HybridAiRouter {
    fun <Request, Output> select(
        offlineBrain: AiBrain<Request, Output>?,
        onlineBrain: AiBrain<Request, Output>?,
        policy: HybridAiPolicy,
        onlineConsentGranted: Boolean
    ): HybridAiRouteResult<Request, Output> {
        val offlineAvailability = offlineBrain?.availability()
        val onlineAvailability = onlineBrain?.availability()

        fun selected(
            brain: AiBrain<Request, Output>,
            availability: AiAvailability,
            usedFallback: Boolean,
            warning: String? = null
        ): HybridAiRouteResult<Request, Output> =
            if (availability is AiAvailability.Available) {
                HybridAiRouteResult.Selected(HybridAiRoute(brain, availability, usedFallback, warning))
            } else {
                HybridAiRouteResult.Blocked(blockedError(availability))
            }

        return when (policy) {
            HybridAiPolicy.OFFLINE_ONLY -> {
                if (offlineBrain == null) blocked("Chưa cấu hình AI offline.")
                else selected(offlineBrain, offlineAvailability!!, usedFallback = false)
            }
            HybridAiPolicy.ONLINE_REQUIRED -> {
                if (!onlineConsentGranted) {
                    HybridAiRouteResult.Blocked(AiError(AiErrorType.NEEDS_CONSENT, "Cần đồng ý gửi dữ liệu online."))
                } else if (onlineBrain == null) {
                    blocked("Chưa cấu hình AI online.")
                } else {
                    selected(onlineBrain, onlineAvailability!!, usedFallback = false)
                }
            }
            HybridAiPolicy.ONLINE_IF_AVAILABLE -> {
                if (onlineConsentGranted && onlineBrain != null && onlineAvailability is AiAvailability.Available) {
                    selected(onlineBrain, onlineAvailability, usedFallback = false)
                } else if (offlineBrain != null && offlineAvailability is AiAvailability.Available) {
                    val warning = when {
                        !onlineConsentGranted -> "Chưa đồng ý online, đang dùng AI offline."
                        onlineBrain == null -> "Chưa cấu hình AI online, đang dùng AI offline."
                        else -> "AI online không khả dụng, đang dùng AI offline."
                    }
                    selected(offlineBrain, offlineAvailability, usedFallback = true, warning = warning)
                } else if (offlineBrain != null) {
                    selected(offlineBrain, offlineAvailability!!, usedFallback = true)
                } else if (!onlineConsentGranted) {
                    HybridAiRouteResult.Blocked(AiError(AiErrorType.NEEDS_CONSENT, "Cần đồng ý gửi dữ liệu online."))
                } else if (onlineBrain != null) {
                    selected(onlineBrain, onlineAvailability!!, usedFallback = false)
                } else {
                    blocked("Chưa cấu hình AI online hoặc offline.")
                }
            }
        }
    }

    private fun <Request, Output> blocked(message: String): HybridAiRouteResult<Request, Output> =
        HybridAiRouteResult.Blocked(AiError(AiErrorType.MODEL_ERROR, message))

    private fun blockedError(availability: AiAvailability): AiError = when (availability) {
        is AiAvailability.Available -> AiError(AiErrorType.UNKNOWN, "AI khả dụng nhưng không chọn được tuyến.")
        is AiAvailability.Unavailable -> AiError(AiErrorType.MODEL_ERROR, availability.reason)
        AiAvailability.NeedsConsent -> AiError(AiErrorType.NEEDS_CONSENT, "Cần đồng ý gửi dữ liệu online.")
        AiAvailability.NeedsModelDownload -> AiError(AiErrorType.MODEL_ERROR, "Cần tải model AI trước.")
        AiAvailability.NeedsNetwork -> AiError(AiErrorType.OFFLINE, "Cần kết nối mạng.")
        is AiAvailability.InsufficientResources -> AiError(AiErrorType.INSUFFICIENT_RAM, availability.reason)
    }
}
