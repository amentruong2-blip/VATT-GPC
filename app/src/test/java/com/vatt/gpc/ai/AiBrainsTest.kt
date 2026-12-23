package com.vatt.gpc.ai

import com.vatt.gpc.ai.audio.AudioAnalysisRequest
import com.vatt.gpc.ai.audio.AudioBrain
import com.vatt.gpc.ai.core.AiResult
import com.vatt.gpc.ai.quality.QualityBrain
import com.vatt.gpc.ai.quality.QualityCheckRequest
import com.vatt.gpc.model.SubtitleSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class AiBrainsTest {
    @Test fun qualityBrain_acceptsValid1080pVideo() {
        val result = QualityBrain().execute(
            QualityCheckRequest(
                videoDurationMs = 10_000L,
                videoWidth = 1920,
                videoHeight = 1080,
                hasAudio = true,
                subtitles = listOf(SubtitleSegment(id = "one", startMs = 0L, endMs = 2_000L, text = "Xin chào")),
                expectedWidth = 1920,
                expectedHeight = 1080
            )
        )
        assertTrue(result is AiResult.Success)
        val report = (result as AiResult.Success).output
        assertTrue(report.isPublishable)
        assertEquals(1, report.subtitleCount)
    }

    @Test fun qualityBrain_reportsWrongResolutionAndSubtitlePastEnd() {
        val result = QualityBrain().execute(
            QualityCheckRequest(
                videoDurationMs = 5_000L,
                videoWidth = 1280,
                videoHeight = 720,
                hasAudio = false,
                subtitles = listOf(SubtitleSegment(id = "late", startMs = 4_000L, endMs = 6_000L, text = "Muộn")),
                expectedWidth = 1920,
                expectedHeight = 1080
            )
        )
        assertTrue(result is AiResult.Success)
        val report = (result as AiResult.Success).output
        assertTrue(report.hasErrors)
        assertFalse(report.isPublishable)
    }

    @Test fun audioBrain_detectsSpeechAndSilence() {
        val sampleRate = 16_000
        val samples = ShortArray(sampleRate * 2)
        for (index in 0 until sampleRate) {
            samples[index] = (sin(2.0 * PI * 440.0 * index / sampleRate) * 12_000.0).toInt().toShort()
        }
        val result = AudioBrain().execute(
            AudioAnalysisRequest(pcm16MonoSamples = samples, sampleRateHz = sampleRate)
        )
        assertTrue(result is AiResult.Success)
        val report = (result as AiResult.Success).output
        assertEquals(2_000L, report.durationMs)
        assertTrue(report.speechSegments.isNotEmpty())
        assertTrue(report.silenceSegments.isNotEmpty())
        assertTrue(report.rmsDbfs > -40.0)
        assertTrue(report.peakDbfs > -20.0)
    }

    @Test fun audioBrain_rejectsEmptyPcm() {
        val result = AudioBrain().execute(
            AudioAnalysisRequest(pcm16MonoSamples = ShortArray(0), sampleRateHz = 16_000)
        )
        assertTrue(result is AiResult.Failure)
    }
@Test fun directorBrain_fallsBackToFullClipWithoutSpeech() { val result = com.vatt.gpc.ai.director.DirectorBrain().execute(com.vatt.gpc.ai.director.DirectorRequest(title = "Test", sourceUri = "content://test/video", sourceDurationMs = 10_000L)); assertTrue(result is AiResult.Success); val plan = (result as AiResult.Success).output; assertEquals(1, plan.clips.size); assertEquals(0L, plan.clips.first().startMs); assertEquals(10_000L, plan.clips.first().endMs) } @Test fun directorBrain_trimsLongSilenceAroundSpeech() { val result = com.vatt.gpc.ai.director.DirectorBrain().execute(com.vatt.gpc.ai.director.DirectorRequest(title = "Test", sourceUri = "content://test/video", sourceDurationMs = 5_000L, speechSegments = listOf(com.vatt.gpc.ai.audio.AudioSegment(1_000L, 2_000L, true)), paddingMs = 150L)); assertTrue(result is AiResult.Success); val clips = (result as AiResult.Success).output.clips; assertEquals(1, clips.size); assertEquals(850L, clips.first().startMs); assertEquals(2_150L, clips.first().endMs) } @Test fun audioBrain_reportsSilenceForZeroPcm() { val result = AudioBrain().execute(AudioAnalysisRequest(pcm16MonoSamples = ShortArray(16_000), sampleRateHz = 16_000)); assertTrue(result is AiResult.Success); val report = (result as AiResult.Success).output; assertEquals(1_000L, report.durationMs); assertTrue(report.speechSegments.isEmpty()); assertTrue(report.rmsDbfs <= -100.0) } @Test fun qualityBrain_flagsInvalidDuration() { val result = QualityBrain().execute(QualityCheckRequest(videoDurationMs = 0L, videoWidth = 1920, videoHeight = 1080, hasAudio = true)); assertTrue(result is AiResult.Success); assertTrue((result as AiResult.Success).output.hasErrors); assertFalse(result.output.isPublishable) } @Test fun directorBrain_rejectsInvalidDuration() { val result = com.vatt.gpc.ai.director.DirectorBrain().execute(com.vatt.gpc.ai.director.DirectorRequest(title = "Test", sourceUri = "content://test/video", sourceDurationMs = 0L)); assertTrue(result is AiResult.Failure) } @Test fun audioBrain_rejectsInvalidSampleRate() { val result = AudioBrain().execute(AudioAnalysisRequest(pcm16MonoSamples = ShortArray(16_000), sampleRateHz = 0)); assertTrue(result is AiResult.Failure) } @Test fun directorBrain_rejectsNegativePadding() { val result = com.vatt.gpc.ai.director.DirectorBrain().execute(com.vatt.gpc.ai.director.DirectorRequest(title = "Test", sourceUri = "content://test/video", sourceDurationMs = 5_000L, paddingMs = -1L)); assertTrue(result is AiResult.Failure) } @Test fun qualityBrain_warnsWithoutBlockingPublishWhenAudioAndSubtitlesMissing() { val result = QualityBrain().execute(QualityCheckRequest(videoDurationMs = 10_000L, videoWidth = 1920, videoHeight = 1080, hasAudio = false)); assertTrue(result is AiResult.Success); val report = (result as AiResult.Success).output; assertFalse(report.hasErrors); assertTrue(report.isPublishable); assertEquals(0, report.subtitleCount); assertEquals(2, report.issues.count { it.severity == com.vatt.gpc.ai.quality.QualitySeverity.WARNING }) } @Test fun audioBrain_filtersSpeechShorterThanMinimumDuration() { val sampleRate = 16_000; val samples = ShortArray(10_000); for (index in samples.indices) { val isSpeech = index in 1_600 until 2_240 || index in 3_840 until 7_040; if (isSpeech) { samples[index] = (sin(2.0 * PI * 440.0 * index / sampleRate) * 12_000.0).toInt().toShort() } }; val result = AudioBrain().execute(AudioAnalysisRequest(pcm16MonoSamples = samples, sampleRateHz = sampleRate, minSpeechMs = 80L, minSilenceMs = 50L)); assertTrue(result is AiResult.Success); val report = (result as AiResult.Success).output; assertEquals(1, report.speechSegments.size); assertEquals(240L, report.speechSegments.first().startMs); assertEquals(440L, report.speechSegments.first().endMs) } @Test fun directorBrain_keepsFullClipWhenOnlySilenceSegmentsExist() { val result = com.vatt.gpc.ai.director.DirectorBrain().execute(com.vatt.gpc.ai.director.DirectorRequest(title = "Silence test", sourceUri = "content://test/video", sourceDurationMs = 8_000L, speechSegments = listOf(com.vatt.gpc.ai.audio.AudioSegment(startMs = 1_000L, endMs = 3_000L, isSpeech = false)))); assertTrue(result is AiResult.Success); val clips = (result as AiResult.Success).output.clips; assertEquals(1, clips.size); assertEquals(0L, clips.first().startMs); assertEquals(8_000L, clips.first().endMs) } }
