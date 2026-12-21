package com.vatt.gpc.ai.asr

/**
 * Hợp đồng ASR offline dùng PCM16 mono 16 kHz, tối đa 10 phút.
 * Inference phải chạy ngoài main thread; model được tải riêng, không đóng gói trong APK.
 */
data class AsrSegment(
    val startMs: Long,
    val endMs: Long,
    val text: String
) {
    init {
        require(startMs >= 0L)
        require(endMs > startMs)
        require(text.isNotBlank())
    }
}

data class AsrTranscriptionResult(
    val segments: List<AsrSegment>,
    val language: String = "vi",
    val sampleRate: Int = 16000
) {
    init {
        require(sampleRate > 0)
    }

    val fullText: String
        get() = segments.sortedBy { it.startMs }.joinToString(" ") { it.text }
}

interface SherpaAsrEngine : AutoCloseable {
    val isInitialized: Boolean

    fun initialize(modelDirectory: String): Result<Unit>

    fun transcribe(
        pcm16: ShortArray,
        sampleRate: Int = 16000
    ): Result<AsrTranscriptionResult>

    override fun close()
}
