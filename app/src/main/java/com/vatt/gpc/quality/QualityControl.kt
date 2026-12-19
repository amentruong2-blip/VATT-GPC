
package com.vatt.gpc.quality

enum class QualityLevel {
    PASS,
    WARNING,
    ERROR
}

data class QualityIssue(
    val title: String,
    val description: String,
    val level: QualityLevel
)

data class QualityReport(
    val issues: List<QualityIssue> = emptyList()
) {
    fun isReadyToExport(): Boolean {
        return issues.none {
            it.level == QualityLevel.ERROR
        }
    }

    fun errorCount(): Int {
        return issues.count {
            it.level == QualityLevel.ERROR
        }
    }

    fun warningCount(): Int {
        return issues.count {
            it.level == QualityLevel.WARNING
        }
    }
}

class QualityControl {

    fun checkVideoSettings(
        width: Int,
        height: Int,
        frameRate: Int
    ): QualityReport {

        val issues = mutableListOf<QualityIssue>()

        if (width <= 0 || height <= 0) {
            issues.add(
                QualityIssue(
                    "Invalid resolution",
                    "Kich thuoc video khong hop le.",
                    QualityLevel.ERROR
                )
            )
        }

        if (width > 0 && height > 0 &&
            (width != 1920 || height != 1080)) {
            issues.add(
                QualityIssue(
                    "Resolution warning",
                    "Video khong o do phan giai Full HD 1080p.",
                    QualityLevel.WARNING
                )
            )
        }

        if (frameRate !in 24..60) {
            issues.add(
                QualityIssue(
                    "Frame rate warning",
                    "Frame rate nam ngoai khoang 24-60 FPS.",
                    QualityLevel.WARNING
                )
            )
        }

        return QualityReport(issues)
    }
}
