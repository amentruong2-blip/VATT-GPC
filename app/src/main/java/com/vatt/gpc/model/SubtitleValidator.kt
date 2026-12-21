package com.vatt.gpc.model

data class SubtitleValidationIssue(
    val segmentId: String?,
    val message: String
)

object SubtitleValidator {
    fun validate(segments: List<SubtitleSegment>): List<SubtitleValidationIssue> {
        val issues = mutableListOf<SubtitleValidationIssue>()
        val seenIds = mutableSetOf<String>()
        var previous: SubtitleSegment? = null

        for (segment in segments) {
            if (!seenIds.add(segment.id)) {
                issues += SubtitleValidationIssue(segment.id, "Duplicate subtitle id")
            }
            if (segment.text.isBlank()) {
                issues += SubtitleValidationIssue(segment.id, "Subtitle text is blank")
            }
            if (segment.startMs < 0L) {
                issues += SubtitleValidationIssue(segment.id, "Start time is negative")
            }
            if (segment.endMs <= segment.startMs) {
                issues += SubtitleValidationIssue(segment.id, "End time must be after start time")
            }
            val prev = previous
            if (prev != null) {
                if (segment.startMs < prev.startMs) {
                    issues += SubtitleValidationIssue(segment.id, "Subtitle is out of order")
                } else if (segment.startMs < prev.endMs) {
                    issues += SubtitleValidationIssue(segment.id, "Subtitle overlaps previous subtitle")
                }
            }
            previous = segment
        }
        return issues
    }

    fun isValid(segments: List<SubtitleSegment>): Boolean = validate(segments).isEmpty()
}
