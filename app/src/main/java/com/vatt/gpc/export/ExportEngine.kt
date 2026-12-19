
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

data class ExportConfig(
    val format: ExportFormat = ExportFormat.MP4,
    val quality: ExportQuality = ExportQuality.FULL_HD_1080,
    val frameRate: Int = 30,
    val videoBitrate: Int = 8_000_000,
    val audioBitrate: Int = 192_000,
    val outputPath: String = ""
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

        return errors
    }

    fun resolution(config: ExportConfig): Pair<Int, Int> {
        return when (config.quality) {
            ExportQuality.HD_720 -> Pair(1280, 720)
            ExportQuality.FULL_HD_1080 -> Pair(1920, 1080)
            ExportQuality.ULTRA_HD_4K -> Pair(3840, 2160)
        }
    }
}
