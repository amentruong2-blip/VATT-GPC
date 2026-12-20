package com.vatt.gpc.model

import java.util.Locale
import java.util.UUID

/**
 * Represents one subtitle segment in the video timeline.
 *
 * @property id Stable identifier used by the editor.
 * @property startMs Segment start time in milliseconds.
 * @property endMs Segment end time in milliseconds.
 * @property text Subtitle text. It may contain multiple lines.
 */
data class SubtitleSegment(
    val id: String = UUID.randomUUID().toString(),
    val startMs: Long,
    val endMs: Long,
    val text: String
) {
    init {
        require(startMs >= 0L) {
            "Subtitle start time cannot be negative."
        }
        require(endMs > startMs) {
            "Subtitle end time must be greater than start time."
        }
    }

    val durationMs: Long
        get() = endMs - startMs
}

/**
 * Converts subtitle segments to and from the SubRip (.srt) format.
 *
 * This object does not read or write files. It only processes text,
 * making it safe to use from the UI, storage layer or future AI module.
 */
object SrtCodec {

    private val timestampPattern = Regex(
        """^(\d{1,3}):(\d{2}):(\d{2})[,.](\d{3})$"""
    )

    /**
     * Converts an SRT timestamp such as 00:01:23,456 to milliseconds.
     *
     * Returns null when the timestamp is invalid.
     */
    fun timestampToMillis(timestamp: String): Long? {
        val match = timestampPattern.matchEntire(timestamp.trim())
            ?: return null

        val hours = match.groupValues[1].toLongOrNull() ?: return null
        val minutes = match.groupValues[2].toLongOrNull() ?: return null
        val seconds = match.groupValues[3].toLongOrNull() ?: return null
        val milliseconds = match.groupValues[4].toLongOrNull() ?: return null

        if (minutes !in 0L..59L) return null
        if (seconds !in 0L..59L) return null
        if (milliseconds !in 0L..999L) return null

        return try {
            val totalSeconds = Math.addExact(
                Math.multiplyExact(
                    Math.addExact(
                        Math.multiplyExact(hours, 60L),
                        minutes
                    ),
                    60L
                ),
                seconds
            )

            Math.addExact(
                Math.multiplyExact(totalSeconds, 1_000L),
                milliseconds
            )
        } catch (_: ArithmeticException) {
            null
        }
    }

    /**
     * Converts milliseconds to an SRT timestamp.
     */
    fun millisToTimestamp(milliseconds: Long): String {
        require(milliseconds >= 0L) {
            "Timestamp cannot be negative."
        }

        val totalSeconds = milliseconds / 1_000L
        val millis = milliseconds % 1_000L
        val seconds = totalSeconds % 60L
        val totalMinutes = totalSeconds / 60L
        val minutes = totalMinutes % 60L
        val hours = totalMinutes / 60L

        return String.format(
            Locale.US,
            "%02d:%02d:%02d,%03d",
            hours,
            minutes,
            seconds,
            millis
        )
    }

    /**
     * Parses SRT content into subtitle segments.
     *
     * Invalid blocks are ignored so that one damaged block does not
     * prevent the remaining subtitles from being loaded.
     */
    fun parse(srtContent: String): List<SubtitleSegment> {
        if (srtContent.isBlank()) {
            return emptyList()
        }

        val normalizedContent = srtContent
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()

        if (normalizedContent.isEmpty()) {
            return emptyList()
        }

        return normalizedContent
            .split(Regex("\\n\\s*\\n"))
            .mapNotNull { block ->
                parseBlock(block)
            }
            .sortedWith(
                compareBy<SubtitleSegment> { it.startMs }
                    .thenBy { it.endMs }
            )
    }

    /**
     * Exports subtitle segments as valid SRT content.
     */
    fun export(segments: List<SubtitleSegment>): String {
        if (segments.isEmpty()) {
            return ""
        }

        return segments
            .sortedWith(
                compareBy<SubtitleSegment> { it.startMs }
                    .thenBy { it.endMs }
            )
            .mapIndexed { index, segment ->
                val safeText = segment.text
                    .replace("\r\n", "\n")
                    .replace('\r', '\n')
                    .trim()

                buildString {
                    append(index + 1)
                    append('\n')
                    append(millisToTimestamp(segment.startMs))
                    append(" --> ")
                    append(millisToTimestamp(segment.endMs))
                    append('\n')
                    append(safeText)
                }
            }
            .joinToString("\n\n", postfix = "\n")
    }

    private fun parseBlock(block: String): SubtitleSegment? {
        val lines = block
            .lines()
            .map { it.trimEnd() }
            .dropWhile { it.isBlank() }
            .dropLastWhile { it.isBlank() }

        if (lines.size < 2) {
            return null
        }

        val timingLineIndex = when {
            lines[0].contains("-->") -> 0
            lines.size >= 3 && lines[1].contains("-->") -> 1
            else -> return null
        }

        val timingParts = lines[timingLineIndex]
            .split("-->")
            .map { it.trim() }

        if (timingParts.size != 2) {
            return null
        }

        val startMs = timestampToMillis(timingParts[0])
            ?: return null

        // Some SRT files include display coordinates after the end time,
        // for example: 00:00:04,000 X1:10 X2:600.
        val endTimestamp = timingParts[1]
            .split(Regex("\\s+"))
            .firstOrNull()
            ?: return null

        val endMs = timestampToMillis(endTimestamp)
            ?: return null

        if (endMs <= startMs) {
            return null
        }

        val subtitleText = lines
            .drop(timingLineIndex + 1)
            .joinToString("\n")
            .trim()

        if (subtitleText.isEmpty()) {
            return null
        }

        return SubtitleSegment(
            startMs = startMs,
            endMs = endMs,
            text = subtitleText
        )
    }
}
