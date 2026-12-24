package com.vatt.gpc.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SrtCodecTimestampBoundaryTest {

    @Test
    fun rejectsInvalidMinuteAndSecondFields() {
        assertNull(SrtCodec.timestampToMillis("00:60:00,000"))
        assertNull(SrtCodec.timestampToMillis("00:00:60,000"))
        assertNull(SrtCodec.timestampToMillis("00:99:99,000"))
    }

    @Test
    fun acceptsMaximumValidMinuteAndSecondFields() {
        assertEquals(
            3_599_999L,
            SrtCodec.timestampToMillis("00:59:59,999")
        )
    }

    @Test
    fun rejectsOverflowingHourField() {
        assertNull(
            SrtCodec.timestampToMillis(
                "999999999999999999:00:00,000"
            )
        )
    }
}
