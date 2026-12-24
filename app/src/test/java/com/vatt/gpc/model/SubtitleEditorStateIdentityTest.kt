package com.vatt.gpc.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleEditorStateIdentityTest {

    @Test
    fun addSegmentWithDuplicateIdCreatesUniqueIdentity() {
        val original = SubtitleSegment(
            id = "same",
            startMs = 0L,
            endMs = 1_000L,
            text = "Original"
        )
        val state = SubtitleEditorState(segments = listOf(original))

        val updated = state.addSegment(
            original.copy(text = "Duplicate")
        )

        assertEquals(2, updated.segmentCount)
        assertEquals(
            2,
            updated.segments.map { it.id }.distinct().size
        )
        assertNotEquals(
            updated.segments[0].id,
            updated.segments[1].id
        )
    }

    @Test
    fun replacingSegmentsWithEmptyListClearsSelection() {
        val segment = SubtitleSegment(
            id = "a",
            startMs = 0L,
            endMs = 1_000L,
            text = "A"
        )
        val state = SubtitleEditorState(
            segments = listOf(segment),
            selectedSegmentId = "a"
        )

        val updated = state.replaceAllSegments(emptyList())

        assertTrue(updated.isEmpty)
        assertNull(updated.selectedSegmentId)
        assertTrue(updated.isModified)
    }
}
