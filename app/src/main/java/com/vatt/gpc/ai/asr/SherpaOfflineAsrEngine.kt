package com.vatt.gpc.ai.asr

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import java.io.File
import kotlin.math.roundToLong

class SherpaOfflineAsrEngine(
    private val descriptor: AsrModelDescriptor = VietnameseAsrModel.descriptor
) : SherpaAsrEngine {
    private var recognizer: OfflineRecognizer? = null
    override val isInitialized: Boolean get() = recognizer != null

    @Synchronized
    override fun initialize(modelDirectory: String): Result<Unit> = try {
        close()
        val directory = File(modelDirectory)
        require(directory.isDirectory) { "Thư mục model ASR không tồn tại: $modelDirectory" }
        val missingFiles = descriptor.requiredFiles.filter { !File(directory, it).isFile }
        require(missingFiles.isEmpty()) { "Thiếu file model ASR: ${missingFiles.joinToString()}" }
        fun modelFile(name: String) = File(directory, name).absolutePath
        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = descriptor.sampleRate, featureDim = 80),
            modelConfig = OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    encoder = modelFile(descriptor.requiredFiles.first { it.startsWith("encoder") }),
                    decoder = modelFile(descriptor.requiredFiles.first { it.startsWith("decoder") }),
                    joiner = modelFile(descriptor.requiredFiles.first { it.startsWith("joiner") })
                ),
                tokens = modelFile("tokens.txt"), numThreads = 1, debug = false, provider = "cpu"
            ),
            decodingMethod = "greedy_search"
        )
        recognizer = OfflineRecognizer(assetManager = null, config = config)
        Result.success(Unit)
    } catch (error: Throwable) { close(); Result.failure(error) }

    @Synchronized
    override fun transcribe(pcm16: ShortArray, sampleRate: Int): Result<AsrTranscriptionResult> = try {
        val activeRecognizer = recognizer ?: throw IllegalStateException("ASR chưa được khởi tạo.")
        require(sampleRate == descriptor.sampleRate) { "ASR yêu cầu PCM mono ${descriptor.sampleRate} Hz, nhận được $sampleRate Hz." }
        if (pcm16.isEmpty()) {
            Result.success(AsrTranscriptionResult(emptyList(), descriptor.languageTag, sampleRate))
        } else {
            val durationMs = pcm16.size * 1000L / sampleRate
            val samples = FloatArray(pcm16.size) { pcm16[it] / 32768f }
            val stream = activeRecognizer.createStream()
            try {
                stream.acceptWaveform(samples, sampleRate)
                activeRecognizer.decode(stream)
                val result = activeRecognizer.getResult(stream)
                val text = result.text.trim()
                val segments = if (text.isEmpty()) emptyList() else
                    buildWordSegments(result.tokens, result.timestamps, text, durationMs)
                        ?: buildFallbackSegment(result.timestamps, text, durationMs)
                Result.success(AsrTranscriptionResult(segments, descriptor.languageTag, sampleRate))
            } finally { try { stream.release() } catch (_: Throwable) {} }
        }
    } catch (error: Throwable) { Result.failure(error) }

    private fun buildWordSegments(tokens: Array<String>, timestamps: FloatArray, transcript: String, durationMs: Long): List<AsrSegment>? {
        if (tokens.isEmpty() || timestamps.size != tokens.size) return null
        data class WordBuilder(val startMs: Long, val text: StringBuilder)
        val words = mutableListOf<WordBuilder>()
        var current: WordBuilder? = null
        var foundBoundary = false
        tokens.forEachIndexed { index, rawToken ->
            val token = rawToken.trim()
            if (token.isEmpty()) return@forEachIndexed
            val startsWord = token.startsWith("▁") || token.startsWith("Ġ")
            if (startsWord) {
                foundBoundary = true
                current?.let { if (it.text.isNotEmpty()) words += it }
                val tokenText = token.removePrefix("▁").removePrefix("Ġ")
                val startMs = (timestamps[index] * 1000f).roundToLong().coerceIn(0L, durationMs)
                current = WordBuilder(startMs, StringBuilder(tokenText))
            } else {
                val active = current ?: return null
                active.text.append(token)
            }
        }
        current?.let { if (it.text.isNotEmpty()) words += it }
        if (!foundBoundary || words.size < 2) return null
        val cleanWords = words.map { it.text.toString().trim() }.filter { it.isNotEmpty() }
        if (cleanWords.size != words.size) return null
        fun comparable(value: String) = value.replace(Regex("\\s+"), "")
        if (comparable(cleanWords.joinToString(" ")) != comparable(transcript)) return null
        val result = mutableListOf<AsrSegment>()
        for (index in words.indices) {
            val startMs = words[index].startMs
            val endMs = if (index < words.lastIndex) words[index + 1].startMs else durationMs
            if (startMs < 0L || endMs <= startMs || endMs > durationMs) return null
            result += AsrSegment(startMs, endMs, cleanWords[index])
        }
        return result.takeIf { it.isNotEmpty() }
    }

    private fun buildFallbackSegment(timestamps: FloatArray, text: String, durationMs: Long): List<AsrSegment> {
        val startMs = timestamps.firstOrNull()?.let { (it * 1000f).roundToLong() }?.coerceIn(0L, durationMs) ?: 0L
        val last = timestamps.lastOrNull()?.let { (it * 1000f).roundToLong() }?.coerceIn(0L, durationMs) ?: durationMs
        val endMs = if (last > startMs) last else durationMs.coerceAtLeast(startMs + 1L)
        return listOf(AsrSegment(startMs, endMs, text))
    }

    @Synchronized
    override fun close() {
        val current = recognizer; recognizer = null
        try { current?.release() } catch (_: Throwable) {}
    }
}
