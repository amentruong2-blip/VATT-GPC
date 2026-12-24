package com.vatt.gpc.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleValidatorOrderingTest {

    @Test
    fun outOfOrderIssueIdentifiesTheCurrentSegment() {
        val segments = listOf(
            SubtitleSegment(
                id = "later",
                startMs = 3_000L,
                endMs = 4_000L,
                text = "Later"
            ),
            SubtitleSegment(
                id = "earlier",
                startMs = 1_000L,
                endMs = 2_000L,
                text = "Earlier"
            )
        )

        val issue = SubtitleValidator.validate(segments).single()

        assertEquals("earlier", issue.segmentId)
        assertTrue(issue.message.contains("out of order"))
    }

    @Test
    fun sameStartTimeIsNotReportedAsOutOfOrder() {
        val segments = listOf(
            SubtitleSegment(
                id = "first",
                startMs = 1_000L,
                endMs = 1_500L,
                text = "First"
            ),
            SubtitleSegment(
                id = "second",
                startMs = 1_000L,
                endMs = 2_000L,
                text = "Second"
            )
        )

        val issues = SubtitleValidator.validate(segments)

        assertTrue(issues.none { it.message.contains("out of order") })
    }
}
