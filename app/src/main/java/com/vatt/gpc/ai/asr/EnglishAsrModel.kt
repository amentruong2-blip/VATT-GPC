package com.vatt.gpc.ai.asr

object EnglishAsrModel {
    val descriptor = AsrModelDescriptor(
        id = "sherpa-zipformer-en-2023-06-21",
        displayName = "Sherpa Zipformer English (int8)",
        languageTag = "en",
        modelType = AsrModelType.STREAMING_TRANSDUCER,
        archiveUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-streaming-zipformer-en-2023-06-21.tar.bz2",
        archiveRootDirectory = "sherpa-onnx-streaming-zipformer-en-2023-06-21",
        requiredFiles = listOf(
            "encoder-epoch-99-avg-1-chunk-16-left-128.int8.onnx",
            "decoder-epoch-99-avg-1-chunk-16-left-128.onnx",
            "joiner-epoch-99-avg-1-chunk-16-left-128.int8.onnx",
            "tokens.txt"
        ),
        approximateArchiveSizeBytes = 310_000_000L
    )
}
