package com.vatt.gpc.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleEditorStateBoundaryTest {

    private fun segment(id: String, start: Long, end: Long) =
        SubtitleSegment(id = id, startMs = start, endMs = end, text = id)

    @Test
    fun selectingUnknownIdKeepsStateUnchanged() {
        val state = SubtitleEditorState(segments = listOf(segment("a", 0, 1000)))
        assertSame(state, state.selectSegment("missing"))
    }

    @Test
    fun deletingOnlySelectedSegmentClearsSelection() {
        val state = SubtitleEditorState(
            segments = listOf(segment("a", 0, 1000)),
            selectedSegmentId = "a"
        )
        val updated = state.deleteSelectedSegment()

        assertTrue(updated.isEmpty)
        assertNull(updated.selectedSegmentId)
        assertTrue(updated.isModified)
    }

    @Test
    fun deletingWithoutSelectionKeepsStateUnchanged() {
        val state = SubtitleEditorState(segments = listOf(segment("a", 0, 1000)))
        assertSame(state, state.deleteSelectedSegment())
    }

    @Test
    fun updatingTextWithoutSelectionKeepsStateUnchanged() {
        val state = SubtitleEditorState(segments = listOf(segment("a", 0, 1000)))
        assertSame(state, state.updateSelectedText("Changed"))
    }

    @Test
    fun emptyStateHasStableDefaults() {
        val state = SubtitleEditorState()

        assertEquals(0, state.segmentCount)
        assertTrue(state.isEmpty)
        assertFalse(state.isModified)
        assertNull(state.selectedSegment)
    }
}
