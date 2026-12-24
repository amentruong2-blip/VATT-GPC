package com.vatt.gpc.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleValidatorIssueTest {

    @Test
    fun overlapIssueIdentifiesTheCurrentSegment() {
        val segments = listOf(
            SubtitleSegment(
                id = "first",
                startMs = 0L,
                endMs = 2_000L,
                text = "First"
            ),
            SubtitleSegment(
                id = "second",
                startMs = 1_500L,
                endMs = 3_000L,
                text = "Second"
            )
        )

        val issue = SubtitleValidator.validate(segments).single()

        assertEquals("second", issue.segmentId)
        assertTrue(issue.message.contains("overlaps"))
    }

    @Test
    fun adjacentSegmentsDoNotOverlap() {
        val segments = listOf(
            SubtitleSegment(
                id = "first",
                startMs = 0L,
                endMs = 2_000L,
                text = "First"
            ),
            SubtitleSegment(
                id = "second",
                startMs = 2_000L,
                endMs = 4_000L,
                text = "Second"
            )
        )

        assertTrue(SubtitleValidator.validate(segments).isEmpty())
    }
}
