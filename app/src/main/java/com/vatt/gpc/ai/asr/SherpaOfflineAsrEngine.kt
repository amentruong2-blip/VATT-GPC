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
 *
 * Để tránh crash native khi xuất video, engine chỉ dùng một thread, mỗi
 * đoạn nhận dạng được nạp vào stream đúng một lần và mọi lỗi Kotlin/Java
 * đều được trả về dưới dạng [Result.failure] thay vì ném ra ngoài.
 */
class SherpaOfflineAsrEngine(private val descriptor: AsrModelDescriptor = VietnameseAsrModel.descriptor) : SherpaAsrEngine {

    private var recognizer: OfflineRecognizer? = null

    override val isInitialized: Boolean
        get() = recognizer != null

    @Synchronized
    override fun initialize(modelDirectory: String): Result<Unit> = try {
        close()

        val directory = File(modelDirectory)
        require(directory.isDirectory) {
            "Thư mục model ASR không tồn tại: $modelDirectory"
        }

        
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
                    encoder = modelFile(descriptor.requiredFiles.first { it.startsWith("encoder") }),
                    decoder = modelFile(descriptor.requiredFiles.first { it.startsWith("decoder") }),
                    joiner = modelFile(descriptor.requiredFiles.first { it.startsWith("joiner") })
                ),
                tokens = modelFile("tokens.txt"),
                numThreads = 1,
                debug = false,
                provider = "cpu"
            ),
            decodingMethod = "greedy_search"
        )

        recognizer = OfflineRecognizer(
            assetManager = null,
            config = config
        )
        Result.success(Unit)
    } catch (error: Throwable) {
        close()
        Result.failure(error)
    }

    @Synchronized
    override fun transcribe(
        pcm16: ShortArray,
        sampleRate: Int
    ): Result<AsrTranscriptionResult> = try {
        val activeRecognizer = recognizer
            ?: throw IllegalStateException("ASR chưa được khởi tạo.")
        require(sampleRate == descriptor.sampleRate) {
            "ASR yêu cầu PCM mono ${descriptor.sampleRate} Hz, nhận được $sampleRate Hz."
        }

        if (pcm16.isEmpty()) {
            Result.success(
                AsrTranscriptionResult(
                    segments = emptyList(),
                    language = descriptor.languageTag,
                    sampleRate = sampleRate
                )
            )
        } else {
            val durationMs = pcm16.size * 1000L / sampleRate
            // Tạo đúng một FloatArray cho toàn bộ đoạn nhận và nạp đúng một
            // lần; không gọi acceptWaveform theo từng chunk nhỏ.
            val samples = FloatArray(pcm16.size) { index ->
                pcm16[index] / 32768f
            }
            val stream = activeRecognizer.createStream()
            try {
                stream.acceptWaveform(samples, sampleRate)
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
                            endMs = if (endMs > startMs) {
                                endMs
                            } else {
                                durationMs.coerceAtLeast(startMs + 1L)
                            },
                            text = text
                        )
                    )
                }
                Result.success(
                    AsrTranscriptionResult(
                        segments = segments,
                        language = descriptor.languageTag,
                        sampleRate = sampleRate
                    )
                )
            } finally {
                try {
                    stream.release()
                } catch (_: Throwable) {
                    // Release lỗi không được làm crash quá trình xuất.
                }
            }
        }
    } catch (error: Throwable) {
        Result.failure(error)
    }

    @Synchronized
    override fun close() {
        val currentRecognizer = recognizer
        recognizer = null
        try {
            currentRecognizer?.release()
        } catch (_: Throwable) {
            // Release lỗi không được làm crash quá trình xuất.
        }
    }
}
