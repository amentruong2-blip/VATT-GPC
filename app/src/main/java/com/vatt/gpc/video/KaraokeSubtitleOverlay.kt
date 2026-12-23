package com.vatt.gpc.video

import android.graphics.Color
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.TextOverlay
import com.vatt.gpc.model.SubtitleSegment
import java.text.BreakIterator
import java.util.Locale

/**
 * Animated karaoke subtitle overlay.
 *
 * Word highlighting is estimated from the subtitle segment duration.
 * Exact word-level timing requires word timestamps from ASR.
 */
@UnstableApi
class KaraokeSubtitleOverlay(
    segments: List<SubtitleSegment>,
    localeTag: String = "vi",
    private val normalTextColor: Int = Color.WHITE,
    private val highlightTextColor: Int = Color.BLACK,
    private val highlightBackgroundColor: Int = Color.CYAN,
    private val baseBackgroundColor: Int = Color.argb(175, 0, 0, 0)
) : TextOverlay() {

    private val locale = resolveLocale(localeTag)

    private val orderedSegments = segments
        .filter {
            it.startMs >= 0L &&
                it.endMs > it.startMs &&
                it.text.isNotBlank()
        }
        .sortedWith(
            compareBy<SubtitleSegment> { it.startMs }
                .thenBy { it.endMs }
        )

    private data class WordRange(
        val start: Int,
        val end: Int
    )

    private data class PreparedSegment(
        val segment: SubtitleSegment,
        val text: String,
        val words: List<WordRange>
    )

    private val preparedSegments = orderedSegments.map { segment ->
        val text = segment.text.trim()
        PreparedSegment(
            segment = segment,
            text = text,
            words = findWords(text)
        )
    }

    override fun getText(presentationTimeUs: Long): SpannableString {
        val timeMs = presentationTimeUs.coerceAtLeast(0L) / 1_000L

        val active = preparedSegments.firstOrNull {
            timeMs >= it.segment.startMs &&
                timeMs < it.segment.endMs
        } ?: return SpannableString("")

        val result = SpannableString(active.text)

        if (active.text.isEmpty()) return result

        result.setSpan(
            ForegroundColorSpan(normalTextColor),
            0,
            active.text.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )

        result.setSpan(
            BackgroundColorSpan(baseBackgroundColor),
            0,
            active.text.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )

        val words = active.words
        if (words.isEmpty()) return result

        val elapsedMs = (
            timeMs - active.segment.startMs
        ).coerceAtLeast(0L)

        val durationMs = (
            active.segment.endMs - active.segment.startMs
        ).coerceAtLeast(1L)

        val progress = (
            elapsedMs.toDouble() / durationMs.toDouble()
        ).coerceIn(0.0, 0.999999)

        val activeIndex = (
            progress * words.size
        ).toInt().coerceIn(0, words.lastIndex)

        val word = words[activeIndex]

        if (word.end > word.start &&
            word.start >= 0 &&
            word.end <= active.text.length
        ) {
            result.setSpan(
                ForegroundColorSpan(highlightTextColor),
                word.start,
                word.end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )

            result.setSpan(
                BackgroundColorSpan(highlightBackgroundColor),
                word.start,
                word.end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

        return result
    }

    override fun getOverlaySettings(
        presentationTimeUs: Long
    ): OverlaySettings {
        return OverlaySettings.Builder()
            .setBackgroundFrameAnchor(0f, 0.72f)
            .setOverlayFrameAnchor(0f, 0f)
            .setScale(1f, 1f)
            .build()
    }

    private fun findWords(text: String): List<WordRange> {
        if (text.isBlank()) return emptyList()

        val iterator = BreakIterator.getWordInstance(locale)
        iterator.setText(text)

        val result = mutableListOf<WordRange>()
        var start = iterator.first()
        var end = iterator.next()

        while (end != BreakIterator.DONE) {
            if (end > start && containsWordCharacter(
                    text,
                    start,
                    end
                )
            ) {
                result += WordRange(start, end)
            }

            start = end
            end = iterator.next()
        }

        return result
    }

    private fun containsWordCharacter(
        text: String,
        start: Int,
        end: Int
    ): Boolean {
        for (index in start until end) {
            val codePoint = text.codePointAt(index)

            if (Character.isLetterOrDigit(codePoint)) {
                return true
            }
        }

        return false
    }

    private fun resolveLocale(tag: String): Locale {
        val normalized = when (
            tag.trim().replace('_', '-').lowercase(Locale.ROOT)
        ) {
            "zh-rcn", "zh-cn", "zh" -> "zh-CN"
            "vi", "vi-vn" -> "vi"
            "en", "en-us", "en-gb" -> "en"
            "hi", "hi-in" -> "hi"
            "es", "es-es", "es-mx" -> "es"
            "ja", "ja-jp" -> "ja"
            "ko", "ko-kr" -> "ko"
            "ar", "ar-sa", "ar-eg" -> "ar"
            else -> "vi"
        }

        return Locale.forLanguageTag(normalized)
    }
}
