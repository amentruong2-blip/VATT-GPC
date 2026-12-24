package com.vatt.gpc.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleValidatorAggregationTest {

    @Test
    fun validationCollectsMultipleIssuesInStableOrder() {
        val segments = listOf(
            SubtitleSegment(
                id = "same",
                startMs = 0L,
                endMs = 2_000L,
                text = "   "
            ),
            SubtitleSegment(
                id = "same",
                startMs = 1_500L,
                endMs = 3_000L,
                text = "Second"
            )
        )

        val issues = SubtitleValidator.validate(segments)

        assertEquals(3, issues.size)
        assertEquals(
            listOf(
                "Subtitle text must not be blank.",
                "Duplicate subtitle segment ID.",
                "Subtitle segment overlaps the previous segment."
            ),
            issues.map { it.message }
        )
        assertEquals(
            listOf("same", "same", "same"),
            issues.map { it.segmentId }
        )
    }
}
