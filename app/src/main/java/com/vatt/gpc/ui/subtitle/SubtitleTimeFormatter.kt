package com.vatt.gpc.ui.subtitle

import java.util.Locale

/**
 * Converts subtitle timestamps between milliseconds
 * and HH:MM:SS,mmm format.
 */
object SubtitleTimeFormatter {

    private val timestampPattern = Regex(
        """^(\d{1,3}):(\d{2}):(\d{2})[,\.](\d{3})$"""
    )

    fun format(milliseconds: Long): String {
        require(milliseconds >= 0L) {
            "Time cannot be negative."
        }

        val totalSeconds = milliseconds / 1000L
        val millis = milliseconds % 1000L

        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L

        return String.format(
            Locale.US,
            "%02d:%02d:%02d,%03d",
            hours,
            minutes,
            seconds,
            millis
        )
    }

    fun parseToMillis(timestamp: String): Long? {
        val match = timestampPattern.matchEntire(
            timestamp.trim()
        ) ?: return null

        val hours = match.groupValues[1].toLongOrNull()
            ?: return null

        val minutes = match.groupValues[2].toLongOrNull()
            ?: return null

        val seconds = match.groupValues[3].toLongOrNull()
            ?: return null

        val millis = match.groupValues[4].toLongOrNull()
            ?: return null

        if (minutes !in 0L..59L) return null
        if (seconds !in 0L..59L) return null
        if (millis !in 0L..999L) return null

        return try {
            Math.addExact(
                Math.multiplyExact(
                    Math.addExact(
                        Math.multiplyExact(hours, 3600L),
                        Math.addExact(
                            Math.multiplyExact(minutes, 60L),
                            seconds
                        )
                    ),
                    1000L
                ),
                millis
            )
        } catch (_: ArithmeticException) {
            null
        }
    }
}
