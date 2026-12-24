package com.vatt.gpc.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleValidatorAggregationTest {

    @Test
    fun validationReportsEachApplicableIssue() {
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

        assertEquals(
            1,
            issues.count {
                it.message.contains("Duplicate", ignoreCase = true)
            }
        )
        assertEquals(
            1,
            issues.count {
                it.message.contains("blank", ignoreCase = true)
            }
        )
        assertEquals(
            1,
            issues.count {
                it.message.contains("overlap", ignoreCase = true)
            }
        )
        assertTrue(issues.all { it.segmentId == "same" })
    }
}
