package com.vatt.gpc.model

import java.util.UUID

/**
 * Immutable subtitle editing state.
 *
 * Every editing operation returns a new state. This makes the state
 * safe to use with Jetpack Compose and allows undo/redo to be added
 * later without changing the subtitle model.
 */
data class SubtitleEditorState(
    val segments: List<SubtitleSegment> = emptyList(),
    val selectedSegmentId: String? = null,
    val sourceName: String? = null,
    val isModified: Boolean = false
) {
    val selectedSegment: SubtitleSegment?
        get() = segments.firstOrNull { it.id == selectedSegmentId }

    val isEmpty: Boolean
        get() = segments.isEmpty()

    val segmentCount: Int
        get() = segments.size

    fun selectSegment(segmentId: String?): SubtitleEditorState {
        if (segmentId == null) {
            return copy(selectedSegmentId = null)
        }

        if (segments.none { it.id == segmentId }) {
            return this
        }

        return copy(selectedSegmentId = segmentId)
    }

    fun addSegment(segment: SubtitleSegment): SubtitleEditorState {
        val segmentToAdd = if (segments.any { it.id == segment.id }) {
            segment.copy(id = UUID.randomUUID().toString())
        } else {
            segment
        }

        return copy(
            segments = sortSegments(segments + segmentToAdd),
            selectedSegmentId = segmentToAdd.id,
            isModified = true
        )
    }

    fun addSegmentAfterSelected(
        text: String = "",
        defaultDurationMs: Long = DEFAULT_SEGMENT_DURATION_MS
    ): SubtitleEditorState {
        require(defaultDurationMs > 0L) {
            "Default subtitle duration must be greater than zero."
        }

        val selected = selectedSegment
        val startMs = selected?.endMs
            ?: segments.maxOfOrNull { it.endMs }
            ?: 0L

        return addSegment(
            SubtitleSegment(
                startMs = startMs,
                endMs = startMs + defaultDurationMs,
                text = text
            )
        )
    }

    fun updateSegment(updatedSegment: SubtitleSegment): SubtitleEditorState {
        if (segments.none { it.id == updatedSegment.id }) {
            return this
        }

        return copy(
            segments = sortSegments(
                segments.map { segment ->
                    if (segment.id == updatedSegment.id) {
                        updatedSegment
                    } else {
                        segment
                    }
                }
            ),
            selectedSegmentId = updatedSegment.id,
            isModified = true
        )
    }

    fun updateSelectedText(text: String): SubtitleEditorState {
        val selected = selectedSegment ?: return this
        return updateSegment(selected.copy(text = text))
    }

    fun updateSelectedTiming(
        startMs: Long,
        endMs: Long
    ): SubtitleEditorState {
        val selected = selectedSegment ?: return this

        if (startMs < 0L || endMs <= startMs) {
            return this
        }

        return updateSegment(
            selected.copy(
                startMs = startMs,
                endMs = endMs
            )
        )
    }

    fun deleteSelectedSegment(): SubtitleEditorState {
        val selectedId = selectedSegmentId ?: return this
        return deleteSegment(selectedId)
    }

    fun deleteSegment(segmentId: String): SubtitleEditorState {
        val deletedIndex = segments.indexOfFirst { it.id == segmentId }

        if (deletedIndex < 0) {
            return this
        }

        val remainingSegments = segments.filterNot { it.id == segmentId }

        val nextSelectedId = when {
            remainingSegments.isEmpty() -> null
            deletedIndex < remainingSegments.size ->
                remainingSegments[deletedIndex].id
            else -> remainingSegments.last().id
        }

        return copy(
            segments = remainingSegments,
            selectedSegmentId = nextSelectedId,
            isModified = true
        )
    }

    fun duplicateSelectedSegment(): SubtitleEditorState {
        val selected = selectedSegment ?: return this

        val duplicatedSegment = selected.copy(
            id = UUID.randomUUID().toString(),
            startMs = selected.endMs,
            endMs = selected.endMs + selected.durationMs
        )

        return addSegment(duplicatedSegment)
    }

    fun replaceAllSegments(
        newSegments: List<SubtitleSegment>,
        sourceName: String? = this.sourceName
    ): SubtitleEditorState {
        val sortedSegments = sortSegments(newSegments)

        return copy(
            segments = sortedSegments,
            selectedSegmentId = sortedSegments.firstOrNull()?.id,
            sourceName = sourceName,
            isModified = true
        )
    }

    fun importSrt(
        srtContent: String,
        sourceName: String? = null
    ): SubtitleEditorState {
        val importedSegments = SrtCodec.parse(srtContent)

        return replaceAllSegments(
            newSegments = importedSegments,
            sourceName = sourceName
        )
    }

    fun exportSrt(): String {
        return SrtCodec.export(segments)
    }

    fun markSaved(): SubtitleEditorState {
        return copy(isModified = false)
    }

    fun clear(): SubtitleEditorState {
        return SubtitleEditorState()
    }

    companion object {
        const val DEFAULT_SEGMENT_DURATION_MS: Long = 2_000L

        private fun sortSegments(
            segments: List<SubtitleSegment>
        ): List<SubtitleSegment> {
            return segments.sortedWith(
                compareBy<SubtitleSegment> { it.startMs }
                    .thenBy { it.endMs }
                    .thenBy { it.id }
            )
        }
    }
}
