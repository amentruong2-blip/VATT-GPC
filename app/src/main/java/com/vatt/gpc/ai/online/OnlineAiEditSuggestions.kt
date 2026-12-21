package com.vatt.gpc.ai.online

import org.json.JSONObject

data class SubtitleCorrection(val startMs: Long, val endMs: Long, val text: String)

data class OnlineAiEditSuggestions(
    val summary: String = "",
    val suggestedTitle: String = "",
    val subtitleCorrections: List<SubtitleCorrection> = emptyList(),
    val cutPointsMs: List<Long> = emptyList()
) {
    val isEmpty: Boolean get() = summary.isBlank() && suggestedTitle.isBlank() && subtitleCorrections.isEmpty() && cutPointsMs.isEmpty()

    companion object {
        fun parse(raw: String?): OnlineAiEditSuggestions {
            if (raw.isNullOrBlank()) return OnlineAiEditSuggestions()
            return try {
                val start = raw.indexOf('{'); val end = raw.lastIndexOf('}')
                if (start < 0 || end <= start) return OnlineAiEditSuggestions(summary = raw.trim())
                val json = JSONObject(raw.substring(start, end + 1))
                val corrections = mutableListOf<SubtitleCorrection>()
                val arr = json.optJSONArray("subtitleCorrections")
                if (arr != null) for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val text = item.optString("text").trim()
                    if (text.isNotEmpty()) corrections += SubtitleCorrection(item.optLong("startMs"), item.optLong("endMs"), text)
                }
                val cuts = mutableListOf<Long>()
                val cutArr = json.optJSONArray("cutPointsMs")
                if (cutArr != null) for (i in 0 until cutArr.length()) cuts += cutArr.optLong(i)
                OnlineAiEditSuggestions(
                    summary = json.optString("summary").trim(),
                    suggestedTitle = json.optString("suggestedTitle").trim(),
                    subtitleCorrections = corrections,
                    cutPointsMs = cuts.filter { it > 0 }.distinct().sorted()
                )
            } catch (_: Throwable) { OnlineAiEditSuggestions(summary = raw.trim()) }
        }
    }
}
