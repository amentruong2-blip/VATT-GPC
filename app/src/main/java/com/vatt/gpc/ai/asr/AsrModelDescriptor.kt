package com.vatt.gpc.ai.asr

import java.io.File

/** Mô tả một gói model ASR tải riêng, kèm thông tin giấy phép và file bắt buộc. */
data class AsrModelDescriptor(
    val id: String,
    val languageTag: String,
    val displayName: String,
    val archiveUrl: String,
    val archiveSha256: String? = null,
    val licenseId: String,
    val licenseUrl: String,
    val requiredFiles: List<String>,
    val sampleRate: Int = 16000,
    val quantized: Boolean = false, val sourceUrl: String? = null
) {
    init {
        require(SAFE_ID.matches(id)) { "id model ASR không an toàn." }
        require(languageTag.isNotBlank()) { "languageTag không được rỗng." }
        require(displayName.isNotBlank()) { "displayName không được rỗng." }
        require(archiveUrl.startsWith("https://")) { "URL archive model phải dùng HTTPS." }
        require(archiveSha256 == null || SHA256_HEX.matches(archiveSha256)) {
            "archiveSha256 phải gồm 64 ký tự hex hoặc để null khi chưa xác minh."
        }
        require(licenseId.isNotBlank()) { "licenseId không được rỗng." }
        require(licenseUrl.startsWith("https://")) { "URL giấy phép phải dùng HTTPS." }
        require(requiredFiles.isNotEmpty()) { "requiredFiles không được rỗng." }
        requiredFiles.forEach { path ->
            require(path.isNotBlank() && !File(path).isAbsolute && !path.split('/', '\\').contains("..")) {
                "Đường dẫn file model không an toàn: $path"
            }
        }
        require(sourceUrl == null || sourceUrl.startsWith("https://")); require(sampleRate > 0) { "sampleRate phải lớn hơn 0." }
    }

    val hasVerifiedChecksum: Boolean
        get() = archiveSha256 != null

    private companion object {
        val SAFE_ID = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,127}")
        val SHA256_HEX = Regex("[0-9a-fA-F]{64}")
    }
}

/** Model ASR tiếng Việt Zipformer int8 của Sherpa-ONNX; SHA-256 archive chưa xác minh. */
object VietnameseAsrModel {
    val descriptor: AsrModelDescriptor = AsrModelDescriptor(
        id = "zipformer-vi-int8-2025-04-20",
        languageTag = "vi",
        displayName = "Zipformer Vietnamese int8 (2025-04-20)",
        archiveUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-zipformer-vi-int8-2025-04-20.tar.bz2",
        archiveSha256 = null,
        licenseId = "Apache-2.0",
        licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
        requiredFiles = listOf(
            "tokens.txt",
            "encoder-epoch-12-avg-8.int8.onnx",
            "decoder-epoch-12-avg-8.onnx",
            "joiner-epoch-12-avg-8.int8.onnx"
        ),
        sampleRate = 16000,
        quantized = true, sourceUrl = "https://k2-fsa.github.io/sherpa/onnx/pretrained_models/offline-transducer/zipformer-transducer-models.html"
    )
}
