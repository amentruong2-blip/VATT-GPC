package com.vatt.gpc.ai

import com.vatt.gpc.ai.core.AiResult
import com.vatt.gpc.ai.script.ScriptBrain
import com.vatt.gpc.ai.script.ScriptPlatform
import com.vatt.gpc.ai.script.ScriptSuggestionRequest
import com.vatt.gpc.ai.subtitle.SubtitleBrain
import com.vatt.gpc.ai.subtitle.SubtitleOptimizationRequest
import com.vatt.gpc.ai.template.TemplateBrain
import com.vatt.gpc.ai.template.TemplateRecommendationRequest
import com.vatt.gpc.ai.vision.FrameSample
import com.vatt.gpc.ai.vision.VisionAnalysisRequest
import com.vatt.gpc.ai.vision.VisionBrain
import com.vatt.gpc.model.EditAspectRatio
import com.vatt.gpc.model.SubtitleSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewAiBrainsTest {
    @Test fun visionBrain_detectsSceneCut() {
        val dark = listOf(0.9, 0.1)
        val bright = listOf(0.1, 0.9)
        val result = VisionBrain().execute(
            VisionAnalysisRequest(
                frames = listOf(
                    FrameSample(0L, dark, 0.1),
                    FrameSample(1_000L, dark, 0.1),
                    FrameSample(2_000L, bright, 0.9),
                    FrameSample(3_000L, bright, 0.9)
                ),
                sceneCutThreshold = 0.35
            )
        )
        assertTrue(result is AiResult.Success)
        val report = (result as AiResult.Success).output
        assertEquals(listOf(2_000L), report.sceneCutsMs)
        assertEquals(listOf(0L, 2_000L), report.keyframeTimesMs)
        assertEquals(2, report.sceneCount)
    }

    @Test fun scriptBrain_buildsHookTitlesAndHashtagsFromTranscript() {
        val transcript = "Bạn dựng video mãi vẫn chưa đẹp? " +
            "Video ngắn cần hook rõ ngay từ đầu. " +
            "Hãy cắt video theo nhịp nói và thêm phụ đề cho video. " +
            "Video đẹp giúp người xem ở lại lâu hơn."
        val result = ScriptBrain().execute(
            ScriptSuggestionRequest(
                title = "Học dựng video ngắn",
                transcript = transcript,
                durationMs = 45_000L,
                platform = ScriptPlatform.TIKTOK
            )
        )
        assertTrue(result is AiResult.Success)
        val report = (result as AiResult.Success).output
        assertTrue(report.hook.contains("dựng video"))
        assertEquals(3, report.titleSuggestions.size)
        assertTrue(report.keywords.contains("video"))
        assertTrue(report.hashtags.contains("#video"))
        assertTrue(report.caption.isNotBlank())
        assertTrue(report.chapters.isNotEmpty())
    }

    @Test fun templateBrain_choosesPortraitForVerticalHighSpeechVideo() {
        val result = TemplateBrain().execute(
            TemplateRecommendationRequest(
                videoWidth = 1080,
                videoHeight = 1920,
                durationMs = 60_000L,
                speechRatio = 0.85,
                sceneCount = 5,
                hasSubtitles = true
            )
        )
        assertTrue(result is AiResult.Success)
        val report = (result as AiResult.Success).output
        assertEquals(EditAspectRatio.PORTRAIT_9_16, report.aspectRatio)
        assertEquals(1080, report.outputWidth)
        assertEquals(1920, report.outputHeight)
        assertTrue(report.templateId.endsWith("-vertical"))
        assertTrue(report.reasons.isNotEmpty())
    }

    @Test fun subtitleBrain_splitsLongSegment() {
        val longText = "Đây là một câu phụ đề rất dài cần được tách thành nhiều đoạn ngắn hơn " +
            "để người xem đọc kịp trên màn hình điện thoại"
        val result = SubtitleBrain().execute(
            SubtitleOptimizationRequest(
                segments = listOf(
                    SubtitleSegment(id = "long", startMs = 0L, endMs = 10_000L, text = longText)
                ),
                durationMs = 10_000L,
                maxCharsPerLine = 42,
                maxDurationMs = 7_000L
            )
        )
        assertTrue(result is AiResult.Success)
        val report = (result as AiResult.Success).output
        assertTrue(report.optimizedSegments.size >= 2)
        assertTrue(report.optimizedSegments.all { it.text.length <= 42 })
        assertTrue(report.optimizedSegments.all { it.endMs > it.startMs })
        assertEquals(0L, report.optimizedSegments.first().startMs)
        assertEquals(10_000L, report.optimizedSegments.last().endMs)
        assertTrue(report.warnings.any { it.contains("ASR") })
    }

    @Test fun subtitleBrain_fixesOverlap() {
        val result = SubtitleBrain().execute(
            SubtitleOptimizationRequest(
                segments = listOf(
                    SubtitleSegment(id = "one", startMs = 0L, endMs = 3_000L, text = "Đoạn một"),
                    SubtitleSegment(id = "two", startMs = 2_000L, endMs = 4_000L, text = "Đoạn hai")
                ),
                durationMs = 5_000L
            )
        )
        assertTrue(result is AiResult.Success)
        val report = (result as AiResult.Success).output
        assertEquals(2, report.optimizedSegments.size)
        report.optimizedSegments.zipWithNext().forEach { (previous, next) ->
            assertTrue(next.startMs >= previous.endMs)
        }
        assertTrue(report.issuesFixed.isNotEmpty())
    }
@Test fun visionBrain_sortsFramesAndSuppressesRapidCuts() { val dark = listOf(0.9, 0.1); val bright = listOf(0.1, 0.9); val result = VisionBrain().execute(VisionAnalysisRequest(frames = listOf(FrameSample(1_200L, dark, 0.1), FrameSample(0L, dark, 0.1), FrameSample(1_000L, bright, 0.9)), sceneCutThreshold = 0.35, minSceneDurationMs = 500L)); assertTrue(result is AiResult.Success); val report = (result as AiResult.Success).output; assertEquals(listOf(1_000L), report.sceneCutsMs); assertEquals(listOf(0L, 1_000L), report.keyframeTimesMs); assertEquals(2, report.warnings.size); assertTrue(report.warnings.all { it.isNotBlank() }) } @Test fun renderBrain_warnsOnLowRamUpscaleAndCapsFps() { val planResult = com.vatt.gpc.ai.director.DirectorBrain().execute(com.vatt.gpc.ai.director.DirectorRequest(title = "Render test", sourceUri = "content://test/video", sourceDurationMs = 10_000L)); assertTrue(planResult is AiResult.Success); val plan = (planResult as AiResult.Success).output; val result = com.vatt.gpc.ai.render.RenderBrain().execute(com.vatt.gpc.ai.render.RenderRequest(editPlan = plan, sourceWidth = 1280, sourceHeight = 720, sourceFps = 60, availableRamMb = 1024L)); assertTrue(result is AiResult.Success); val report = (result as AiResult.Success).output; assertEquals(1080, report.outputWidth); assertEquals(1920, report.outputHeight); assertEquals(30, report.frameRate); assertEquals(12_000_000, report.videoBitrateBps); assertEquals(192_000, report.audioBitrateBps); assertEquals(15_240_000L, report.estimatedOutputBytes); assertEquals(3, report.warnings.size); assertTrue(report.warnings.all { it.isNotBlank() }) } @Test fun visionBrain_rejectsEmptyFrames() { val result = VisionBrain().execute(VisionAnalysisRequest(emptyList())); assertTrue(result is AiResult.Failure) } @Test fun templateBrain_rejectsInvalidDimensions() { val result = TemplateBrain().execute(TemplateRecommendationRequest(videoWidth = 0, videoHeight = 1920, durationMs = 30_000L, speechRatio = 0.5, sceneCount = 3, hasSubtitles = true)); assertTrue(result is AiResult.Failure) } @Test fun subtitleBrain_handlesEmptySegments() { val result = SubtitleBrain().execute(SubtitleOptimizationRequest(segments = emptyList(), durationMs = 10_000L)); assertTrue(result is AiResult.Success); val report = (result as AiResult.Success).output; assertTrue(report.optimizedSegments.isEmpty()); assertTrue(report.warnings.isNotEmpty()) } @Test fun scriptBrain_rejectsEmptyTitleAndTranscript() { val result = ScriptBrain().execute(ScriptSuggestionRequest(title = "", transcript = "", durationMs = 30_000L)); assertTrue(result is AiResult.Failure) } @Test fun renderBrain_rejectsInvalidSourceWidth() { val plan = (com.vatt.gpc.ai.director.DirectorBrain().execute(com.vatt.gpc.ai.director.DirectorRequest(title = "Test", sourceUri = "content://test/video", sourceDurationMs = 10_000L)) as AiResult.Success).output; val result = com.vatt.gpc.ai.render.RenderBrain().execute(com.vatt.gpc.ai.render.RenderRequest(editPlan = plan, sourceWidth = 0, sourceHeight = 720)); assertTrue(result is AiResult.Failure) } }
