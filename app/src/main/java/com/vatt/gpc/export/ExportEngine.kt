
package com.vatt.gpc.export

enum class ExportFormat {
    MP4,
    WEBM
}

enum class ExportQuality {
    HD_720,
    FULL_HD_1080,
    ULTRA_HD_4K
}

enum class ExportPreset { CUSTOM, TIKTOK, YOUTUBE, YOUTUBE_SHORTS }; data class ExportConfig(
    val format: ExportFormat = ExportFormat.MP4,
    val quality: ExportQuality = ExportQuality.FULL_HD_1080,
    val frameRate: Int = 30,
    val videoBitrate: Int = 8_000_000,
    val audioBitrate: Int = 192_000,
    val outputPath: String = "", val preset: ExportPreset = ExportPreset.CUSTOM, val outputWidth: Int = 1920, val outputHeight: Int = 1080, val videoCodecMime: String = "video/avc", val audioCodecMime: String = "audio/mp4a-latm"
)

class ExportEngine {

    fun validate(config: ExportConfig): List<String> {
        val errors = mutableListOf<String>()

        if (config.frameRate !in 24..60) {
            errors.add("Frame rate phai tu 24 den 60 FPS")
        }

        if (config.videoBitrate <= 0) {
            errors.add("Video bitrate khong hop le")
        }

        if (config.audioBitrate <= 0) {
            errors.add("Audio bitrate khong hop le")
        }

        if (config.outputPath.isBlank()) {
            errors.add("Chua chon duong dan xuat video")
        }

        if (config.outputWidth <= 0 || config.outputWidth % 2 != 0) errors.add("Chieu rong xuat khong hop le"); if (config.outputHeight <= 0 || config.outputHeight % 2 != 0) errors.add("Chieu cao xuat khong hop le"); return errors
    }

    fun presetConfig(preset: ExportPreset, outputPath: String): ExportConfig = when (preset) { ExportPreset.TIKTOK -> ExportConfig(outputPath = outputPath, preset = preset, outputWidth = 1080, outputHeight = 1920, frameRate = 30, videoBitrate = 12_000_000, audioBitrate = 192_000); ExportPreset.YOUTUBE -> ExportConfig(outputPath = outputPath, preset = preset, outputWidth = 1920, outputHeight = 1080, frameRate = 30, videoBitrate = 16_000_000, audioBitrate = 192_000); ExportPreset.YOUTUBE_SHORTS -> ExportConfig(outputPath = outputPath, preset = preset, outputWidth = 1080, outputHeight = 1920, frameRate = 30, videoBitrate = 10_000_000, audioBitrate = 160_000); ExportPreset.CUSTOM -> ExportConfig(outputPath = outputPath, preset = preset) }; fun tiktokConfig(outputPath: String) = ExportConfig(outputPath = outputPath, preset = ExportPreset.TIKTOK, outputWidth = 1080, outputHeight = 1920, frameRate = 30, videoBitrate = 12_000_000, audioBitrate = 192_000); fun youtubeConfig(outputPath: String) = ExportConfig(outputPath = outputPath, preset = ExportPreset.YOUTUBE, outputWidth = 1920, outputHeight = 1080, frameRate = 30, videoBitrate = 16_000_000, audioBitrate = 192_000); fun youtubeShortsConfig(outputPath: String) = ExportConfig(outputPath = outputPath, preset = ExportPreset.YOUTUBE_SHORTS, outputWidth = 1080, outputHeight = 1920, frameRate = 30, videoBitrate = 12_000_000, audioBitrate = 192_000); fun resolution(config: ExportConfig): Pair<Int, Int> {
        if (config.preset != ExportPreset.CUSTOM) return Pair(config.outputWidth, config.outputHeight); return when (config.quality) {
            ExportQuality.HD_720 -> Pair(1280, 720)
            ExportQuality.FULL_HD_1080 -> Pair(1920, 1080)
            ExportQuality.ULTRA_HD_4K -> Pair(3840, 2160)
        }
    }
}
