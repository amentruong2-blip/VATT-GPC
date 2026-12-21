package com.vatt.gpc.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleCoreTest {
    @Test fun timestampConversion_roundTrips() {
        assertEquals(3_723_456L, SrtCodec.timestampToMillis("01:02:03,456"))
        assertEquals("01:02:03,456", SrtCodec.millisToTimestamp(3_723_456L))
        assertEquals("00:00:00,000", SrtCodec.millisToTimestamp(0L))
    }
    @Test fun timestampToMillis_invalidInputReturnsNull() {
        assertNull(SrtCodec.timestampToMillis(""))
        assertNull(SrtCodec.timestampToMillis("not-a-timestamp"))
    }
    @Test fun parseAndExport_roundTripPreservesTimingAndText() {
        val srt = "1\n00:00:01,000 --> 00:00:03,500\nXin chào\nthế giới\n\n2\n00:00:04,000 --> 00:00:06,000\nDòng thứ hai"
        val parsed = SrtCodec.parse(srt)
        assertEquals(2, parsed.size)
        assertEquals(1_000L, parsed[0].startMs); assertEquals(3_500L, parsed[0].endMs)
        assertEquals("Xin chào\nthế giới", parsed[0].text)
        assertEquals(4_000L, parsed[1].startMs); assertEquals(6_000L, parsed[1].endMs)
        assertEquals("Dòng thứ hai", parsed[1].text)
        val reparsed = SrtCodec.parse(SrtCodec.export(parsed))
        assertEquals(parsed.size, reparsed.size)
        parsed.zip(reparsed).forEach { (expected, actual) ->
            assertEquals(expected.startMs, actual.startMs)
            assertEquals(expected.endMs, actual.endMs)
            assertEquals(expected.text, actual.text)
        }
    }
    @Test fun parse_handlesBomAndSkipsInvalidBlocks() {
        val srt = "\uFEFFinvalid block without timing\n\n1\n00:00:02,000 --> 00:00:04,000\nNội dung hợp lệ"
        val parsed = SrtCodec.parse(srt)
        assertEquals(1, parsed.size)
        assertEquals(2_000L, parsed.single().startMs)
        assertEquals(4_000L, parsed.single().endMs)
        assertEquals("Nội dung hợp lệ", parsed.single().text)
    }
    @Test fun export_sortsAndRenumbersSegments() {
        val later = SubtitleSegment(id = "later", startMs = 5_000L, endMs = 7_000L, text = "Đoạn sau")
        val earlier = SubtitleSegment(id = "earlier", startMs = 1_000L, endMs = 3_000L, text = "Đoạn trước")
        val exported = SrtCodec.export(listOf(later, earlier))
        assertTrue(exported.startsWith("1\n00:00:01,000 --> 00:00:03,000"))
        assertTrue(exported.contains("\n2\n00:00:05,000 --> 00:00:07,000"))
        assertTrue(exported.indexOf("Đoạn trước") < exported.indexOf("Đoạn sau"))
    }
    @Test fun validator_acceptsValidSegments() {
        val segments = listOf(segment("one", 0L, 2_000L, "Một"), segment("two", 2_000L, 4_000L, "Hai"))
        assertTrue(SubtitleValidator.validate(segments).isEmpty())
        assertTrue(SubtitleValidator.isValid(segments))
    }
    @Test fun validator_reportsBlankText() {
        val segments = listOf(segment("blank", 0L, 2_000L, "   "))
        assertTrue(SubtitleValidator.validate(segments).isNotEmpty())
        assertFalse(SubtitleValidator.isValid(segments))
    }
    @Test fun validator_reportsOverlap() {
        val segments = listOf(segment("one", 0L, 3_000L, "Một"), segment("two", 2_000L, 4_000L, "Hai"))
        assertTrue(SubtitleValidator.validate(segments).isNotEmpty())
        assertFalse(SubtitleValidator.isValid(segments))
    }
    @Test fun validator_reportsDuplicateIds() {
        val segments = listOf(segment("same-id", 0L, 2_000L, "Một"), segment("same-id", 2_000L, 4_000L, "Hai"))
        assertTrue(SubtitleValidator.validate(segments).isNotEmpty())
        assertFalse(SubtitleValidator.isValid(segments))
    }
    @Test fun editorState_importSelectAndExport() {
        val srt = "1\n00:00:01,000 --> 00:00:03,000\nCâu một\n\n2\n00:00:03,000 --> 00:00:05,000\nCâu hai"
        val imported = SubtitleEditorState().importSrt(srtContent = srt, sourceName = "sample.srt")
        assertFalse(imported.isEmpty); assertEquals(2, imported.segmentCount)
        assertEquals("sample.srt", imported.sourceName)
        val firstId = imported.segments.first().id
        val selected = imported.selectSegment(firstId)
        assertEquals(firstId, selected.selectedSegmentId)
        assertEquals("Câu một", selected.selectedSegment?.text)
        val reparsed = SrtCodec.parse(selected.exportSrt())
        assertEquals(2, reparsed.size)
        assertEquals("Câu một", reparsed[0].text); assertEquals("Câu hai", reparsed[1].text)
    }
    @Test fun editorState_addAfterSelected() {
        val original = segment("original", 1_000L, 3_000L, "Gốc")
        val state = SubtitleEditorState(segments = listOf(original), selectedSegmentId = original.id)
        val updated = state.addSegmentAfterSelected(text = "Đoạn mới")
        assertEquals(2, updated.segmentCount); assertTrue(updated.isModified)
        val added = updated.segments.single { it.id != original.id }
        assertEquals("Đoạn mới", added.text)
        assertEquals(SubtitleEditorState.DEFAULT_SEGMENT_DURATION_MS, added.durationMs)
    }
    @Test fun editorState_updateSelectedTextAndTiming() {
        val original = segment("original", 1_000L, 3_000L, "Cũ")
        val state = SubtitleEditorState(segments = listOf(original), selectedSegmentId = original.id)
        val updated = state.updateSelectedText("Mới").updateSelectedTiming(startMs = 1_500L, endMs = 4_000L)
        val selected = requireNotNull(updated.selectedSegment)
        assertEquals(original.id, selected.id); assertEquals("Mới", selected.text)
        assertEquals(1_500L, selected.startMs); assertEquals(4_000L, selected.endMs)
        assertTrue(updated.isModified)
    }
    @Test fun editorState_duplicateSelectedCreatesDistinctSegment() {
        val original = segment("original", 1_000L, 3_000L, "Nhân bản")
        val state = SubtitleEditorState(segments = listOf(original), selectedSegmentId = original.id)
        val updated = state.duplicateSelectedSegment()
        assertEquals(2, updated.segmentCount)
        assertEquals(2, updated.segments.count { it.text == "Nhân bản" })
        assertEquals(2, updated.segments.map { it.id }.toSet().size)
        assertTrue(updated.isModified)
    }
    @Test fun editorState_deleteSelectedRemovesSegment() {
        val first = segment("first", 0L, 2_000L, "Một")
        val second = segment("second", 2_000L, 4_000L, "Hai")
        val state = SubtitleEditorState(segments = listOf(first, second), selectedSegmentId = first.id)
        val updated = state.deleteSelectedSegment()
        assertEquals(1, updated.segmentCount)
        assertTrue(updated.segments.none { it.id == first.id })
        assertEquals(second.id, updated.segments.single().id)
        assertTrue(updated.isModified)
    }
    @Test fun editorState_replaceMarkSavedAndClear() {
        val replacement = segment("replacement", 0L, 2_000L, "Thay thế")
        val replaced = SubtitleEditorState().replaceAllSegments(newSegments = listOf(replacement), sourceName = "replacement.srt")
        assertEquals(1, replaced.segmentCount); assertEquals("replacement.srt", replaced.sourceName)
        val edited = replaced.selectSegment(replacement.id).updateSelectedText("Đã sửa")
        assertTrue(edited.isModified)
        val saved = edited.markSaved(); assertFalse(saved.isModified)
        val cleared = saved.clear()
        assertTrue(cleared.isEmpty); assertEquals(0, cleared.segmentCount); assertNull(cleared.selectedSegment)
    }
    private fun segment(id: String, startMs: Long, endMs: Long, text: String): SubtitleSegment =
        SubtitleSegment(id = id, startMs = startMs, endMs = endMs, text = text)
}
