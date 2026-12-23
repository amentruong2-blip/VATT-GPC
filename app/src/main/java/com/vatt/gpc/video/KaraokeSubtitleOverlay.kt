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
    private data class WordRange(val start: Int, val end: Int)
    private data class TimedWord(val text: String, val startMs: Long, val endMs: Long, val startIndex: Int, val endIndex: Int)
    private data class PreparedSegment(val startMs: Long, val endMs: Long, val text: String, val words: List<WordRange>, val timedWords: List<TimedWord> = emptyList())
    private val orderedSegments = segments.filter { it.startMs >= 0L && it.endMs > it.startMs && it.text.isNotBlank() }.sortedWith(compareBy<SubtitleSegment> { it.startMs }.thenBy { it.endMs })
    private val hasWordTimestamps = orderedSegments.size >= 2 && orderedSegments.all { findWords(it.text.trim()).size == 1 } && orderedSegments.zipWithNext().all { (a, b) -> a.endMs <= b.startMs }
    private val preparedSegments: List<PreparedSegment> = if (hasWordTimestamps) buildTimedWordGroups(orderedSegments) else orderedSegments.map { segment -> val text = segment.text.trim(); PreparedSegment(segment.startMs, segment.endMs, text, findWords(text)) }
    override fun getText(presentationTimeUs: Long): SpannableString {
        val timeMs = presentationTimeUs.coerceAtLeast(0L) / 1_000L
        val active = preparedSegments.firstOrNull { timeMs >= it.startMs && timeMs < it.endMs } ?: return SpannableString("")
        val alpha = minOf(((timeMs - active.startMs).toFloat() / 120f).coerceIn(0f, 1f), ((active.endMs - timeMs).toFloat() / 100f).coerceIn(0f, 1f)); val result = SpannableString(active.text)
        if (active.text.isEmpty()) return result
        result.setSpan(ForegroundColorSpan(withAlpha(normalTextColor, alpha)), 0, active.text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        result.setSpan(BackgroundColorSpan(withAlpha(baseBackgroundColor, alpha)), 0, active.text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (active.timedWords.isNotEmpty()) {
            val word = active.timedWords.firstOrNull { timeMs >= it.startMs && timeMs < it.endMs } ?: return result
            applyHighlight(result, word.startIndex, word.endIndex, alpha); return result
        }
        val words = active.words; if (words.isEmpty()) return result
        val elapsedMs = (timeMs - active.startMs).coerceAtLeast(0L)
        val durationMs = (active.endMs - active.startMs).coerceAtLeast(1L)
        val progress = (elapsedMs.toDouble() / durationMs.toDouble()).coerceIn(0.0, 0.999999)
        val word = words[(progress * words.size).toInt().coerceIn(0, words.lastIndex)]
        applyHighlight(result, word.start, word.end, alpha); return result
    }
    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings { val timeMs = presentationTimeUs.coerceAtLeast(0L) / 1_000L; val active = preparedSegments.firstOrNull { timeMs >= it.startMs && timeMs < it.endMs }; val progress = if (active == null) 1f else ((timeMs - active.startMs).toFloat() / 140f).coerceIn(0f, 1f); val scale = 0.94f + 0.06f * progress; return OverlaySettings.Builder().setBackgroundFrameAnchor(0f, 0.72f).setOverlayFrameAnchor(0f, 0f).setScale(scale, scale).build() }
    private fun buildTimedWordGroups(segments: List<SubtitleSegment>): List<PreparedSegment> {
        val result = mutableListOf<PreparedSegment>(); val group = mutableListOf<SubtitleSegment>()
        fun flushGroup() {
            if (group.isEmpty()) return
            val noSpaceLanguage = locale.language == "zh" || locale.language == "ja"
            val textBuilder = StringBuilder(); val timedWords = mutableListOf<TimedWord>()
            group.forEachIndexed { index, segment ->
                val wordText = segment.text.trim(); if (wordText.isEmpty()) return@forEachIndexed
                if (index > 0 && !noSpaceLanguage) textBuilder.append(' ')
                val startIndex = textBuilder.length; textBuilder.append(wordText)
                timedWords += TimedWord(wordText, segment.startMs, segment.endMs, startIndex, textBuilder.length)
            }
            val text = textBuilder.toString()
            if (text.isNotBlank() && timedWords.isNotEmpty()) result += PreparedSegment(timedWords.first().startMs, timedWords.last().endMs, text, emptyList(), timedWords)
            group.clear()
        }
        segments.forEach { segment ->
            val previous = group.lastOrNull()
            if (previous != null && segment.startMs - previous.endMs > MAX_WORD_GROUP_GAP_MS) flushGroup()
            group += segment
            if (group.size >= MAX_WORDS_PER_GROUP) flushGroup()
        }
        flushGroup(); return result
    }
    private fun withAlpha(color: Int, factor: Float): Int = Color.argb((Color.alpha(color) * factor.coerceIn(0f, 1f)).toInt(), Color.red(color), Color.green(color), Color.blue(color)); private fun applyHighlight(result: SpannableString, start: Int, end: Int, alpha: Float) {
        if (start < 0 || end <= start || end > result.length) return
        result.setSpan(ForegroundColorSpan(withAlpha(highlightTextColor, alpha)), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        result.setSpan(BackgroundColorSpan(withAlpha(highlightBackgroundColor, alpha)), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    private fun findWords(text: String): List<WordRange> {
        if (text.isBlank()) return emptyList()
        val iterator = BreakIterator.getWordInstance(locale); iterator.setText(text)
        val result = mutableListOf<WordRange>(); var start = iterator.first(); var end = iterator.next()
        while (end != BreakIterator.DONE) {
            if (end > start && containsWordCharacter(text, start, end)) result += WordRange(start, end)
            start = end; end = iterator.next()
        }
        return result
    }
    private fun containsWordCharacter(text: String, start: Int, end: Int): Boolean {
        var index = start
        while (index < end) { val codePoint = text.codePointAt(index); if (Character.isLetterOrDigit(codePoint)) return true; index += Character.charCount(codePoint) }
        return false
    }
    private fun resolveLocale(tag: String): Locale {
        val normalized = when (tag.trim().replace('_', '-').lowercase(Locale.ROOT)) {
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
    private companion object { const val MAX_WORD_GROUP_GAP_MS = 700L; const val MAX_WORDS_PER_GROUP = 8 }
}
