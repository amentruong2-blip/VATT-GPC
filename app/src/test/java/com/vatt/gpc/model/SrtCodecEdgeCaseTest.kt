package com.vatt.gpc.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SrtCodecEdgeCaseTest {

    @Test
    fun parseAcceptsWindowsLineEndings() {
        val srt = "1\r\n00:00:01,000 --> 00:00:02,000\r\nHello"
        val result = SrtCodec.parse(srt)

        assertEquals(1, result.size)
        assertEquals("Hello", result.single().text)
    }

    @Test
    fun parseAcceptsUnixLineEndingsAndMultilineText() {
        val srt = "1\n00:00:01,000 --> 00:00:03,000\nLine one\nLine two"
        val result = SrtCodec.parse(srt)

        assertEquals(1, result.size)
        assertEquals("Line one\nLine two", result.single().text)
    }

    @Test
    fun parseIgnoresCoordinatesAfterTimestamp() {
        val srt = "1\n00:00:01,000 --> 00:00:02,000 X1:10 X2:20 Y1:30 Y2:40\nHello"
        val result = SrtCodec.parse(srt)

        assertEquals(1, result.size)
        assertEquals("Hello", result.single().text)
    }

    @Test
    fun parseSkipsMalformedBlockAndKeepsValidBlock() {
        val srt = "1\nnot a timestamp\nBroken\n\n2\n00:00:04,000 --> 00:00:05,000\nValid"
        val result = SrtCodec.parse(srt)

        assertEquals(1, result.size)
        assertEquals("Valid", result.single().text)
    }

    @Test
    fun parseBlankInputReturnsEmptyList() {
        assertTrue(SrtCodec.parse("").isEmpty())
        assertTrue(SrtCodec.parse("   \n\n   ").isEmpty())
    }
}
