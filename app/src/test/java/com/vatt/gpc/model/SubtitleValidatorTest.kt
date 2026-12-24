package com.vatt.gpc.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleValidatorTest {

    @Test
    fun emptySegmentsAreValid() {
        assertTrue(SubtitleValidator.isValid(emptyList()))
    }

    @Test
    fun blankSubtitleTextIsReported() {
        val segments = listOf(
            SubtitleSegment(startMs = 0L, endMs = 1_000L, text = "   ")
        )
        val issues = SubtitleValidator.validate(segments)

        assertEquals(1, issues.size)
        assertTrue(issues.first().message.contains("blank"))
    }

    @Test
    fun overlappingSegmentsAreReported() {
        val segments = listOf(
            SubtitleSegment(
                startMs = 0L,
                endMs = 2_000L,
                text = "First"
            ),
            SubtitleSegment(
                startMs = 1_500L,
                endMs = 3_000L,
                text = "Second"
            )
        )
        val issues = SubtitleValidator.validate(segments)

        assertFalse(SubtitleValidator.isValid(segments))
        assertEquals(1, issues.size)
        assertTrue(issues.first().message.contains("overlaps"))
    }

    @Test
    fun outOfOrderSegmentsAreReported() {
        val segments = listOf(
            SubtitleSegment(
                startMs = 2_000L,
                endMs = 3_000L,
                text = "First"
            ),
            SubtitleSegment(
                startMs = 0L,
                endMs = 1_000L,
                text = "Second"
            )
        )
        val issues = SubtitleValidator.validate(segments)

        assertTrue(issues.any { it.message.contains("out of order") })
    }

    @Test
    fun duplicateIdsAreReported() {
        val segments = listOf(
            SubtitleSegment(
                id = "same",
                startMs = 0L,
                endMs = 1_000L,
                text = "First"
            ),
            SubtitleSegment(
                id = "same",
                startMs = 1_000L,
                endMs = 2_000L,
                text = "Second"
            )
        )
        val issues = SubtitleValidator.validate(segments)

        assertTrue(issues.any { it.message.contains("Duplicate") })
    }
}
