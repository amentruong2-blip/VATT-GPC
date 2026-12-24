package com.vatt.gpc.ui.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitleTimeFormatterTest {

    @Test
    fun formatAndParseRoundTrip() {
        val values = listOf(0L, 999L, 1_000L, 3_723_456L)

        values.forEach { milliseconds ->
            assertEquals(
                milliseconds,
                SubtitleTimeFormatter.parseToMillis(
                    SubtitleTimeFormatter.format(milliseconds)
                )
            )
        }
    }

    @Test
    fun knownTimestampsAreFormatted() {
        assertEquals("00:00:00,000", SubtitleTimeFormatter.format(0L))
        assertEquals("00:00:01,001", SubtitleTimeFormatter.format(1_001L))
        assertEquals("01:02:03,456", SubtitleTimeFormatter.format(3_723_456L))
    }

    @Test
    fun invalidTimestampsReturnNull() {
        assertNull(SubtitleTimeFormatter.parseToMillis(""))
        assertNull(SubtitleTimeFormatter.parseToMillis("00:00:01.000"))
        assertNull(SubtitleTimeFormatter.parseToMillis("00:00:60,000"))
        assertNull(SubtitleTimeFormatter.parseToMillis("00:60:00,000"))
        assertNull(SubtitleTimeFormatter.parseToMillis("-00:00:01,000"))
    }
}
