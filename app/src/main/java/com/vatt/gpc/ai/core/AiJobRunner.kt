package com.vatt.gpc.ai.core

import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

class AiJobRunner {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "vatt-ai-job").apply { isDaemon = true }
    }
    @Volatile private var currentFuture: Future<*>? = null

    fun <Request, Output> run(
        brain: AiBrain<Request, Output>,
        request: Request,
        timeoutMs: Long,
        onProgress: (AiProgress) -> Unit = {}
    ): AiResult<Output> {
        require(timeoutMs > 0L) { "timeoutMs must be positive" }
        val availability = brain.availability()
        if (availability !is AiAvailability.Available) {
            return AiResult.Failure(availabilityError(availability))
        }
        val future = executor.submit(Callable { brain.execute(request, onProgress) })
        currentFuture = future
        return try {
            future.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            future.cancel(true)
            AiResult.Failure(AiError(AiErrorType.TIMEOUT, "AI xử lý quá thời gian cho phép."))
        } catch (_: CancellationException) {
            AiResult.Failure(AiError(AiErrorType.CANCELLED, "Tác vụ AI đã bị hủy."))
        } catch (error: ExecutionException) {
            val cause = error.cause
            AiResult.Failure(
                AiError(
                    type = AiErrorType.UNKNOWN,
                    message = "AI xử lý thất bại.",
                    causeMessage = cause?.message ?: cause?.javaClass?.simpleName
                )
            )
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            future.cancel(true)
            AiResult.Failure(AiError(AiErrorType.CANCELLED, "Tác vụ AI đã bị hủy."))
        } finally {
            if (currentFuture === future) currentFuture = null
        }
    }

    fun cancelCurrent(): Boolean = currentFuture?.cancel(true) ?: false
    fun shutdown() { cancelCurrent(); executor.shutdownNow() }

    private fun availabilityError(availability: AiAvailability): AiError = when (availability) {
        is AiAvailability.Available -> AiError(AiErrorType.UNKNOWN, "AI khả dụng nhưng không chạy được.")
        is AiAvailability.Unavailable -> AiError(AiErrorType.MODEL_ERROR, availability.reason)
        AiAvailability.NeedsConsent -> AiError(AiErrorType.NEEDS_CONSENT, "Cần đồng ý gửi dữ liệu online.")
        AiAvailability.NeedsModelDownload -> AiError(AiErrorType.MODEL_ERROR, "Cần tải model AI trước.")
        AiAvailability.NeedsNetwork -> AiError(AiErrorType.OFFLINE, "Cần kết nối mạng.")
        is AiAvailability.InsufficientResources -> AiError(AiErrorType.INSUFFICIENT_RAM, availability.reason)
    }
}
