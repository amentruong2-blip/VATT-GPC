package com.vatt.gpc.ai.asr

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import java.io.File
import kotlin.math.roundToLong

/**
 * Triển khai ASR offline bằng Sherpa-ONNX Zipformer tiếng Việt.
 *
 * Model được tải riêng vào bộ nhớ trong của ứng dụng; engine này chỉ đọc
 * các file model từ thư mục được truyền vào [initialize]. Việc suy luận
 * phải chạy ngoài main thread.
 */
class SherpaOfflineAsrEngine : SherpaAsrEngine {

    private var recognizer: OfflineRecognizer? = null

    override val isInitialized: Boolean
        get() = recognizer != null

    @Synchronized
    override fun initialize(modelDirectory: String): Result<Unit> = runCatching {
        close()

        val directory = File(modelDirectory)
        require(directory.isDirectory) {
            "Thư mục model ASR không tồn tại: $modelDirectory"
        }

        val descriptor = VietnameseAsrModel.descriptor
        val missingFiles = descriptor.requiredFiles.filter { fileName ->
            !File(directory, fileName).isFile
        }
        require(missingFiles.isEmpty()) {
            "Thiếu file model ASR: ${missingFiles.joinToString()}"
        }

        fun modelFile(fileName: String): String =
            File(directory, fileName).absolutePath

        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(
                sampleRate = descriptor.sampleRate,
                featureDim = 80
            ),
            modelConfig = OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    encoder = modelFile("encoder-epoch-12-avg-8.int8.onnx"),
                    decoder = modelFile("decoder-epoch-12-avg-8.onnx"),
                    joiner = modelFile("joiner-epoch-12-avg-8.int8.onnx")
                ),
                tokens = modelFile("tokens.txt"),
                numThreads = 2,
                debug = false,
                provider = "cpu"
            ),
            decodingMethod = "greedy_search"
        )

        recognizer = OfflineRecognizer(
            assetManager = null,
            config = config
        )
    }

    @Synchronized
    override fun transcribe(
        pcm16: ShortArray,
        sampleRate: Int
    ): Result<AsrTranscriptionResult> = runCatching {
        val activeRecognizer = recognizer
            ?: throw IllegalStateException("ASR chưa được khởi tạo.")
        require(sampleRate == VietnameseAsrModel.descriptor.sampleRate) {
            "ASR yêu cầu PCM mono ${VietnameseAsrModel.descriptor.sampleRate} Hz, nhận được $sampleRate Hz."
        }
        if (pcm16.isEmpty()) {
            return@runCatching AsrTranscriptionResult(
                segments = emptyList(),
                language = VietnameseAsrModel.descriptor.languageTag,
                sampleRate = sampleRate
            )
        }

        val durationMs = pcm16.size * 1000L / sampleRate
        val stream = activeRecognizer.createStream()
        try {
            var offset = 0
            while (offset < pcm16.size) {
                val end = minOf(offset + CHUNK_SAMPLES, pcm16.size)
                val chunk = FloatArray(end - offset) { index ->
                    pcm16[offset + index] / 32768f
                }
                stream.acceptWaveform(chunk, sampleRate)
                offset = end
            }

            activeRecognizer.decode(stream)
            val result = activeRecognizer.getResult(stream)
            val text = result.text.trim()
            val segments = if (text.isEmpty()) {
                emptyList()
            } else {
                val timestamps = result.timestamps
                val startMs = if (timestamps.isNotEmpty()) {
                    (timestamps.first() * 1000f).roundToLong()
                        .coerceIn(0L, durationMs)
                } else {
                    0L
                }
                val endMs = if (timestamps.isNotEmpty()) {
                    (timestamps.last() * 1000f).roundToLong()
                        .coerceIn(0L, durationMs)
                } else {
                    durationMs
                }
                listOf(
                    AsrSegment(
                        startMs = startMs,
                        endMs = if (endMs > startMs) endMs else durationMs.coerceAtLeast(startMs + 1L),
                        text = text
                    )
                )
            }

            AsrTranscriptionResult(
                segments = segments,
                language = VietnameseAsrModel.descriptor.languageTag,
                sampleRate = sampleRate
            )
        } finally {
            stream.release()
        }
    }

    @Synchronized
    override fun close() {
        recognizer?.release()
        recognizer = null
    }

    private companion object {
        const val CHUNK_SAMPLES = 16_000
    }
}
