package com.vatt.gpc.quality

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportQualityInspectorTest {
    @Test fun validExportPasses() {
        val report = ExportQualityInspector.evaluate(true, 1_000_000L, 1080, 1920, 30_000L, true, true)
        assertTrue(report.passed)
        assertTrue(report.issues.isEmpty())
    }

    @Test fun missingAudioFails() {
        val report = ExportQualityInspector.evaluate(true, 1_000_000L, 1080, 1920, 30_000L, true, false)
        assertFalse(report.passed)
        assertTrue(report.issues.contains("missing_audio"))
    }

    @Test fun emptyFileFails() {
        val report = ExportQualityInspector.evaluate(false, 0L, 0, 0, 0L, false, false)
        assertFalse(report.passed)
        assertTrue(report.issues.contains("missing_file"))
    }
@Test fun invalidExportMetadataFails() { val report = ExportQualityInspector.evaluate(true, 0L, 0, 0, 0L, false, false); assertFalse(report.passed); assertTrue(report.issues.containsAll(listOf("empty_file", "missing_video", "missing_duration", "missing_audio"))) } @Test fun existingFileWithUnreadableMetadataFails() { val report = ExportQualityInspector.evaluate(true, 4096L, 0, 0, 0L, false, false); assertFalse(report.passed); assertTrue(report.issues.containsAll(listOf("missing_video", "missing_duration", "missing_audio"))); assertFalse(report.issues.contains("missing_file")); assertFalse(report.issues.contains("empty_file")) } }
