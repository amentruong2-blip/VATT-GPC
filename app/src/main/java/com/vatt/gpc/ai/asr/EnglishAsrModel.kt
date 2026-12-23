package com.vatt.gpc.ai.asr

object EnglishAsrModel {
    val descriptor = AsrModelDescriptor(
        id = "sherpa-zipformer-small-en-2023-06-26",
        displayName = "Sherpa Zipformer English (int8)",
        languageTag = "en",
        /* Sherpa-ONNX official model docs do not publish an archive SHA-256. */ archiveSha256 = null, licenseId = "Apache-2.0", licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
        archiveUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-zipformer-small-en-2023-06-26.tar.bz2",
        
        requiredFiles = listOf(
            "encoder-epoch-99-avg-1.int8.onnx",
            "decoder-epoch-99-avg-1.onnx",
            "joiner-epoch-99-avg-1.int8.onnx",
            "tokens.txt"
        ),
        sampleRate = 16000, quantized = true, sourceUrl = "https://k2-fsa.github.io/sherpa/onnx/pretrained_models/offline-transducer/zipformer-transducer-models.html"
    )
}
