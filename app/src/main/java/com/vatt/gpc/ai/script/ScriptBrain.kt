package com.vatt.gpc.ai.script

import com.vatt.gpc.ai.core.AiAvailability
import com.vatt.gpc.ai.core.AiBrain
import com.vatt.gpc.ai.core.AiBrainId
import com.vatt.gpc.ai.core.AiCapability
import com.vatt.gpc.ai.core.AiError
import com.vatt.gpc.ai.core.AiErrorType
import com.vatt.gpc.ai.core.AiExecutionMode
import com.vatt.gpc.ai.core.AiProgress
import com.vatt.gpc.ai.core.AiProvenance
import com.vatt.gpc.ai.core.AiResult
import com.vatt.gpc.model.SubtitleSegment
import java.text.Normalizer

enum class ScriptPlatform { TIKTOK, YOUTUBE_SHORTS, YOUTUBE, FACEBOOK_REELS, INSTAGRAM_REELS, GENERIC }

data class ScriptSuggestionRequest(
    val title: String,
    val transcript: String = "",
    val subtitles: List<SubtitleSegment> = emptyList(),
    val durationMs: Long = 0L,
    val platform: ScriptPlatform = ScriptPlatform.GENERIC
)

data class ScriptChapter(
    val startMs: Long,
    val timestampLabel: String,
    val title: String
)

data class ScriptSuggestionReport(
    val hook: String,
    val titleSuggestions: List<String>,
    val caption: String,
    val hashtags: List<String>,
    val chapters: List<ScriptChapter>,
    val keywords: List<String>,
    val warnings: List<String> = emptyList()
)

class ScriptBrain : AiBrain<ScriptSuggestionRequest, ScriptSuggestionReport> {
    override val id: AiBrainId = AiBrainId.SCRIPT
    override val capabilities: Set<AiCapability> = setOf(AiCapability.WRITE_SCRIPT)

    override fun availability(): AiAvailability = AiAvailability.Available(
        mode = AiExecutionMode.RULE_BASED,
        provider = "VATT Script Rules",
        modelVersion = "1"
    )

    override fun execute(
        request: ScriptSuggestionRequest,
        onProgress: (AiProgress) -> Unit
    ): AiResult<ScriptSuggestionReport> {
        val startedAt = System.currentTimeMillis()
        val cleanTitle = clean(request.title)
        val sortedSubtitles = request.subtitles.sortedBy { it.startMs }
        val subtitleText = sortedSubtitles.joinToString(" ") { clean(it.text) }
        val transcript = clean(request.transcript).ifBlank { subtitleText }
        if (request.durationMs < 0L) {
            return AiResult.Failure(
                AiError(AiErrorType.INVALID_INPUT, "Thời lượng video không được âm.")
            )
        }
        if (cleanTitle.isBlank() && transcript.isBlank()) {
            return AiResult.Failure(
                AiError(AiErrorType.INVALID_INPUT, "Cần tiêu đề hoặc transcript để gợi ý kịch bản.")
            )
        }

        onProgress(AiProgress(0.15f, "Trích câu và từ khóa từ transcript"))
        val warnings = mutableListOf<String>()
        val sentences = extractSentences(sortedSubtitles, transcript)
        if (transcript.isBlank()) {
            warnings += "Transcript rỗng, gợi ý chỉ dựa trên tiêu đề."
        } else if (sentences.size < 3) {
            warnings += "Transcript ngắn, số gợi ý có thể bị giới hạn."
        }
        if (cleanTitle.length > 100) {
            warnings += "Tiêu đề dài hơn 100 ký tự, nên rút gọn trước khi đăng."
        }
        if (request.durationMs > 0L && sortedSubtitles.any { it.endMs > request.durationMs }) {
            warnings += "Có phụ đề kết thúc sau thời lượng video."
        }

        val keywords = extractKeywords(transcript.ifBlank { cleanTitle })
        val hook = buildHook(sentences, cleanTitle)
        val titleSuggestions = buildTitleSuggestions(cleanTitle, hook, sentences, keywords, request.platform)
        val hashtags = buildHashtags(keywords, request.platform)
        val caption = buildCaption(hook, sentences, hashtags, request.platform)

        onProgress(AiProgress(0.7f, "Tạo chương từ mốc phụ đề"))
        val chapters = buildChapters(sortedSubtitles, cleanTitle, hook)
        if (sortedSubtitles.isEmpty() && request.durationMs >= 60_000L) {
            warnings += "Chưa có phụ đề nên chưa chia chương chi tiết được."
        }

        onProgress(AiProgress(1f, "Gợi ý kịch bản hoàn tất"))
        return AiResult.Success(
            output = ScriptSuggestionReport(
                hook = hook,
                titleSuggestions = titleSuggestions,
                caption = caption,
                hashtags = hashtags,
                chapters = chapters,
                keywords = keywords,
                warnings = warnings
            ),
            provenance = AiProvenance(
                brainId = id,
                mode = AiExecutionMode.RULE_BASED,
                provider = "VATT Script Rules",
                modelVersion = "1",
                startedAtEpochMs = startedAt,
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                warnings = warnings
            )
        )
    }

    private fun extractSentences(subtitles: List<SubtitleSegment>, transcript: String): List<String> {
        val fromSubtitles = subtitles.map { clean(it.text) }.filter { it.length >= 3 }
        if (fromSubtitles.isNotEmpty()) return fromSubtitles
        return transcript
            .split(Regex("[.!?…\\n]+"))
            .map { clean(it) }
            .filter { it.length >= 3 }
    }

    private fun buildHook(sentences: List<String>, title: String): String {
        val questionOrExclaim = sentences.take(3).firstOrNull { it.contains('?') || it.contains('!') }
        val candidate = questionOrExclaim ?: sentences.firstOrNull() ?: title
        return truncate(candidate, 90)
    }

    private fun buildTitleSuggestions(
        title: String,
        hook: String,
        sentences: List<String>,
        keywords: List<String>,
        platform: ScriptPlatform
    ): List<String> {
        val longest = sentences.maxByOrNull { it.length }
        val suggestions = mutableListOf<String>()
        fun add(value: String) {
            val cleaned = truncate(clean(value), 100)
            if (cleaned.isNotBlank() && suggestions.none { it.equals(cleaned, ignoreCase = true) }) {
                suggestions += cleaned
            }
        }
        add(title.ifBlank { hook })
        longest?.let { add(it) }
        val keyword = keywords.firstOrNull()
        if (keyword != null) {
            add("${keyword.replaceFirstChar { it.uppercaseChar() }}: ${title.ifBlank { hook }}")
        }
        add(hook)
        if (suggestions.size < 3) {
            val suffix = when (platform) {
                ScriptPlatform.YOUTUBE_SHORTS -> "#Shorts"
                ScriptPlatform.TIKTOK -> "| TikTok"
                ScriptPlatform.FACEBOOK_REELS, ScriptPlatform.INSTAGRAM_REELS -> "| Reels"
                ScriptPlatform.YOUTUBE -> "| YouTube"
                ScriptPlatform.GENERIC -> ""
            }
            add("${title.ifBlank { hook }} $suffix")
        }
        return suggestions.take(3)
    }

    private fun buildCaption(
        hook: String,
        sentences: List<String>,
        hashtags: List<String>,
        platform: ScriptPlatform
    ): String {
        val limit = when (platform) {
            ScriptPlatform.TIKTOK -> 300
            ScriptPlatform.YOUTUBE_SHORTS, ScriptPlatform.FACEBOOK_REELS,
            ScriptPlatform.INSTAGRAM_REELS -> 500
            ScriptPlatform.YOUTUBE, ScriptPlatform.GENERIC -> 1000
        }
        val summary = sentences.take(2).joinToString(". ") { it.trimEnd('.', '!', '?') }
        val body = listOf(hook, summary)
            .map { clean(it) }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("\n")
        val tags = hashtags.joinToString(" ")
        val full = if (tags.isBlank()) body else "$body\n$tags"
        return truncate(full, limit)
    }

    private fun buildHashtags(keywords: List<String>, platform: ScriptPlatform): List<String> {
        val limit = when (platform) {
            ScriptPlatform.TIKTOK -> 5
            ScriptPlatform.YOUTUBE_SHORTS -> 3
            else -> 8
        }
        val tags = keywords.mapNotNull { keyword ->
            val slug = removeDiacritics(keyword).replace(Regex("[^A-Za-z0-9]"), "")
            if (slug.length >= 3) "#$slug" else null
        }.toMutableList()
        when (platform) {
            ScriptPlatform.YOUTUBE_SHORTS -> tags.add(0, "#Shorts")
            ScriptPlatform.TIKTOK -> tags.add(0, "#TikTok")
            else -> Unit
        }
        return tags.distinct().take(limit)
    }

    private fun buildChapters(
        subtitles: List<SubtitleSegment>,
        title: String,
        hook: String
    ): List<ScriptChapter> {
        if (subtitles.isEmpty()) {
            val chapterTitle = truncate(title.ifBlank { hook }, 48)
            return listOf(ScriptChapter(0L, formatTimestamp(0L), chapterTitle))
        }
        val chapters = mutableListOf<ScriptChapter>()
        var lastChapterStartMs = Long.MIN_VALUE / 2
        var previousEndMs: Long? = null
        for (segment in subtitles) {
            val gapMs = previousEndMs?.let { segment.startMs - it } ?: Long.MAX_VALUE
            val sinceLastChapter = segment.startMs - lastChapterStartMs
            val isFirst = chapters.isEmpty()
            if (isFirst || sinceLastChapter >= 30_000L || (gapMs >= 2_000L && sinceLastChapter >= 20_000L)) {
                chapters += ScriptChapter(
                    startMs = segment.startMs,
                    timestampLabel = formatTimestamp(segment.startMs),
                    title = truncate(clean(segment.text), 48)
                )
                lastChapterStartMs = segment.startMs
                if (chapters.size >= 12) break
            }
            previousEndMs = segment.endMs
        }
        return chapters
    }

    private fun extractKeywords(text: String): List<String> {
        val counts = linkedMapOf<String, Int>()
        Regex("[\\p{L}\\p{N}]+").findAll(text.lowercase()).forEach { match ->
            val word = match.value
            if (word.length >= 3 && word !in STOP_WORDS && word.any { it.isLetter() }) {
                counts[word] = (counts[word] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(8)
            .map { it.key }
    }

    private fun formatTimestamp(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    private fun removeDiacritics(text: String): String {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFD)
        return normalized.replace(Regex("\\p{Mn}+"), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
    }

    private fun clean(text: String): String = text.replace(Regex("\\s+"), " ").trim()

    private fun truncate(text: String, maxLength: Int): String {
        if (text.length <= maxLength) return text
        val cut = text.take(maxLength).substringBeforeLast(' ', text.take(maxLength))
        return cut.trimEnd(',', ';', ':') + "…"
    }

    private companion object {
        val STOP_WORDS = setOf(
            "và", "là", "của", "cho", "với", "trong", "một", "các", "này", "đó",
            "khi", "đã", "sẽ", "không", "có", "được", "người", "mình", "bạn", "thì",
            "mà", "ở", "đến", "từ", "về", "như", "rất", "cũng", "nên", "nếu",
            "the", "and", "for", "with", "this", "that", "from", "you", "your", "are"
        )
    }
}
