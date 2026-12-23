package com.vatt.gpc

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import androidx.lifecycle.Lifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class MainActivityInstrumentedTest {

    @Test fun mainActivityLaunches() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            scenario.onActivity { activity ->
                assertNotNull(activity.window)
                assertEquals("com.vatt.gpc", activity.packageName)
                assertFalse(activity.isFinishing)
                assertFalse(activity.isDestroyed)
            }
        }
    }

    @Test fun mainActivitySurvivesRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.recreate()
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            scenario.onActivity { activity ->
                assertNotNull(activity.window)
                assertFalse(activity.isFinishing)
                assertFalse(activity.isDestroyed)
                assertEquals("com.vatt.gpc", activity.packageName)
            }
        }
    }

    @Test fun mainActivityResumesAfterBackgroundTransition() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.moveToState(Lifecycle.State.STARTED)
            assertEquals(Lifecycle.State.STARTED, scenario.state)
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            scenario.onActivity { activity ->
                assertNotNull(activity.window)
                assertFalse(activity.isFinishing)
                assertFalse(activity.isDestroyed)
            }
        }
    }

    @Test fun media3ExportsGeneratedVideoAndOutputCanBeProbed() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val dir = File(context.cacheDir, "export-instrumented").apply { mkdirs() }
        val input = File(dir, "generated-input.mp4")
        val output = File(dir, "media3-output.mp4")
        input.delete(); output.delete()
        createSampleVideo(input)
        assertTrue("Generated input is empty", input.isFile && input.length() > 0L)
        val finished = CountDownLatch(1)
        val failure = AtomicReference<String?>(null)
        lateinit var transformer: Transformer
        instrumentation.runOnMainSync {
            transformer = Transformer.Builder(context)
                .setVideoMimeType("video/avc")
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) { finished.countDown() }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        failure.set(exportException.message ?: "Media3 export failed")
                        finished.countDown()
                    }
                }).build()
            transformer.start(MediaItem.fromUri(Uri.fromFile(input)), output.absolutePath)
        }
        assertTrue("Media3 export timed out", finished.await(90, TimeUnit.SECONDS))
        assertNull("Media3 export error: ${failure.get()}", failure.get())
        assertTrue("Output file is missing or empty", output.isFile && output.length() > 0L)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(output.absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            assertTrue("Output duration was not readable", duration > 0L)
            assertTrue("Output width was not readable", width > 0)
            assertTrue("Output height was not readable", height > 0); val probe = probeVideo(output); assertEquals("video/avc", probe.mime); assertTrue("Invalid output dimensions: ${probe.width}x${probe.height}", probe.width > 0 && probe.height > 0); assertTrue("Too few video samples: ${probe.samples}", probe.samples >= 27); assertTrue("Output FPS drifted from 15fps source: ${probe.measuredFps}", probe.measuredFps in 13.5..16.5)
        } finally {
            retriever.release()
            instrumentation.runOnMainSync { transformer.cancel() }
            input.delete(); output.delete()
        }
    }

    private fun createSampleVideo(file: File) {
        val width = 320; val height = 240; val fps = 15; val frameCount = 30
        val colorFormat = MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
        val encoderInfo = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.firstOrNull { info ->
            info.isEncoder && info.supportedTypes.any { it.equals("video/avc", true) } &&
                info.getCapabilitiesForType("video/avc").colorFormats.contains(colorFormat)
        } ?: error("No AVC encoder with planar YUV420 is available")
        val codec = MediaCodec.createByCodecName(encoderInfo.name)
        val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false; var trackIndex = -1
        try {
            val format = MediaFormat.createVideoFormat("video/avc", width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, colorFormat)
                setInteger(MediaFormat.KEY_BIT_RATE, 500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var frame = 0; var inputEnded = false; var outputEnded = false
            while (!outputEnded) {
                if (!inputEnded) {
                    val index = codec.dequeueInputBuffer(10_000)
                    if (index >= 0) {
                        val buffer = codec.getInputBuffer(index) ?: error("Encoder input buffer unavailable")
                        if (frame < frameCount) {
                            buffer.clear()
                            val ySize = width * height
                            repeat(ySize) { buffer.put((70 + frame % 100).toByte()) }
                            repeat(ySize / 2) { buffer.put(128.toByte()) }
                            codec.queueInputBuffer(index, 0, ySize * 3 / 2, frame * 1_000_000L / fps, 0)
                            frame++
                        } else {
                            codec.queueInputBuffer(index, 0, 0, frame * 1_000_000L / fps, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        }
                    }
                }
                val outputIndex = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start(); muxerStarted = true
                    }
                    outputIndex >= 0 -> {
                        val buffer = codec.getOutputBuffer(outputIndex)
                        if (info.size > 0 && buffer != null && muxerStarted) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            muxer.writeSampleData(trackIndex, buffer, info)
                        }
                        outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        codec.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
            if (muxerStarted) runCatching { muxer.stop() }
            muxer.release()
        }
    }
private data class VideoProbe(val mime: String, val width: Int, val height: Int, val declaredFps: Int?, val samples: Int, val measuredFps: Double); private fun probeVideo(file: File): VideoProbe { val extractor = android.media.MediaExtractor(); try { extractor.setDataSource(file.absolutePath); var track = -1; var format: MediaFormat? = null; for (i in 0 until extractor.trackCount) { val candidate = extractor.getTrackFormat(i); val mime = candidate.getString(MediaFormat.KEY_MIME).orEmpty(); if (mime.startsWith("video/")) { track = i; format = candidate; break } }; check(track >= 0 && format != null) { "No video track in output" }; extractor.selectTrack(track); var samples = 0; var firstPts = -1L; var lastPts = -1L; while (extractor.sampleTrackIndex >= 0) { val pts = extractor.sampleTime; if (firstPts < 0L) firstPts = pts; lastPts = pts; samples++; if (!extractor.advance()) break }; val durationSeconds = if (samples > 1 && lastPts > firstPts) (lastPts - firstPts) / 1_000_000.0 else 0.0; val measuredFps = if (durationSeconds > 0.0) (samples - 1) / durationSeconds else 0.0; return VideoProbe(format.getString(MediaFormat.KEY_MIME).orEmpty(), if (format.containsKey(MediaFormat.KEY_WIDTH)) format.getInteger(MediaFormat.KEY_WIDTH) else 0, if (format.containsKey(MediaFormat.KEY_HEIGHT)) format.getInteger(MediaFormat.KEY_HEIGHT) else 0, if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) format.getInteger(MediaFormat.KEY_FRAME_RATE) else null, samples, measuredFps) } finally { extractor.release() } } @Test fun projectThumbnailDiskCacheSaveLoadMissAndCorrupt() { val context = InstrumentationRegistry.getInstrumentation().targetContext; val cacheClass = Class.forName("com.vatt.gpc.ui.projects.MyProjectsScreenKt\$ProjectThumbnailDiskCache"); val instance = cacheClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null); val load = cacheClass.getDeclaredMethod("load", android.content.Context::class.java, String::class.java).apply { isAccessible = true }; val save = cacheClass.getDeclaredMethod("save", android.content.Context::class.java, String::class.java, android.graphics.Bitmap::class.java).apply { isAccessible = true }; val key = "instrumented-thumbnail-${System.nanoTime()}"; val cacheFile = File(File(context.cacheDir, "project-thumbnails"), "${key.hashCode()}.jpg"); cacheFile.delete(); val bitmap = android.graphics.Bitmap.createBitmap(64, 48, android.graphics.Bitmap.Config.ARGB_8888); try { bitmap.eraseColor(android.graphics.Color.BLUE); assertNull(load.invoke(instance, context, key)); save.invoke(instance, context, key, bitmap); assertTrue("Thumbnail cache file missing", cacheFile.isFile); assertTrue("Thumbnail cache file empty", cacheFile.length() > 0L); val restored = load.invoke(instance, context, key) as? android.graphics.Bitmap; assertNotNull("Saved thumbnail could not be decoded", restored); restored?.recycle(); cacheFile.writeText("invalid-image-data"); assertNull("Corrupt thumbnail should return cache miss", load.invoke(instance, context, key)) } finally { bitmap.recycle(); cacheFile.delete() } } @Test fun projectThumbnailDiskCacheOverwritesExistingEntry() { val context = InstrumentationRegistry.getInstrumentation().targetContext; val cacheClass = Class.forName("com.vatt.gpc.ui.projects.MyProjectsScreenKt\$ProjectThumbnailDiskCache"); val instance = cacheClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null); val load = cacheClass.getDeclaredMethod("load", android.content.Context::class.java, String::class.java).apply { isAccessible = true }; val save = cacheClass.getDeclaredMethod("save", android.content.Context::class.java, String::class.java, android.graphics.Bitmap::class.java).apply { isAccessible = true }; val key = "instrumented-thumbnail-overwrite-${System.nanoTime()}"; val cacheFile = File(File(context.cacheDir, "project-thumbnails"), key.hashCode().toString() + ".jpg"); cacheFile.delete(); val blue = android.graphics.Bitmap.createBitmap(64, 48, android.graphics.Bitmap.Config.ARGB_8888); val red = android.graphics.Bitmap.createBitmap(64, 48, android.graphics.Bitmap.Config.ARGB_8888); try { blue.eraseColor(android.graphics.Color.BLUE); red.eraseColor(android.graphics.Color.RED); save.invoke(instance, context, key, blue); val first = load.invoke(instance, context, key) as? android.graphics.Bitmap; assertNotNull(first); first?.recycle(); save.invoke(instance, context, key, red); val restored = load.invoke(instance, context, key) as? android.graphics.Bitmap; assertNotNull(restored); val pixel = restored!!.getPixel(32, 24); assertTrue("Expected red after overwrite", android.graphics.Color.red(pixel) > 180); assertTrue("Expected blue removed after overwrite", android.graphics.Color.blue(pixel) < 80); restored.recycle() } finally { blue.recycle(); red.recycle(); cacheFile.delete() } } @Test fun deviceAudioCodecProbeFindsAacEncoder() { val encoders = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.filter { it.isEncoder && it.supportedTypes.any { type -> type.equals("audio/mp4a-latm", true) } }; assertTrue("No AAC encoder found", encoders.isNotEmpty()); val supported = encoders.any { info -> val audio = info.getCapabilitiesForType("audio/mp4a-latm").audioCapabilities; audio != null && audio.supportedSampleRates.any { it == 44100 || it == 48000 } && audio.maxInputChannelCount >= 1 }; assertTrue("AAC encoder lacks 44.1/48kHz support", supported) } @Test fun deviceAudioCodecProbeFindsAacLcProfileAndBitrate() { val encoders = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.filter { it.isEncoder && it.supportedTypes.any { type -> type.equals("audio/mp4a-latm", true) } }; assertTrue(encoders.isNotEmpty()); val supported = encoders.any { info -> val caps = info.getCapabilitiesForType("audio/mp4a-latm"); val audio = caps.audioCapabilities; val hasLc = caps.profileLevels.any { it.profile == MediaCodecInfo.CodecProfileLevel.AACObjectLC }; val bitrate = audio?.bitrateRange; hasLc && bitrate != null && bitrate.lower <= 128_000 && bitrate.upper >= 128_000 }; assertTrue("No AAC-LC encoder supporting 128kbps", supported) } @Test fun mediaCodecEncodesPcmToRealAacAndProbesOutput() { val context = InstrumentationRegistry.getInstrumentation().targetContext; val output = File(context.cacheDir, "aac-sample.m4a"); output.delete(); val sampleRate = 44100; val totalSamples = sampleRate * 2; val codec = MediaCodec.createEncoderByType("audio/mp4a-latm"); val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4); var started = false; var track = -1; try { val format = MediaFormat.createAudioFormat("audio/mp4a-latm", sampleRate, 1).apply { setInteger(MediaFormat.KEY_BIT_RATE, 128_000); setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC); setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 8192) }; codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); codec.start(); val info = MediaCodec.BufferInfo(); var sample = 0; var inputEnded = false; var outputEnded = false; while (!outputEnded) { if (!inputEnded) { val index = codec.dequeueInputBuffer(10_000); if (index >= 0) { val buffer = codec.getInputBuffer(index)!!; buffer.clear(); if (sample < totalSamples) { val count = minOf(1024, totalSamples - sample); for (i in 0 until count) { val position = sample + i; val value = if (position < sampleRate) (kotlin.math.sin(2.0 * Math.PI * 440.0 * position / sampleRate) * 12000).toInt() else 0; buffer.put((value and 0xff).toByte()); buffer.put(((value shr 8) and 0xff).toByte()) }; codec.queueInputBuffer(index, 0, count * 2, sample * 1_000_000L / sampleRate, 0); sample += count } else { codec.queueInputBuffer(index, 0, 0, sample * 1_000_000L / sampleRate, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputEnded = true } } }; val outIndex = codec.dequeueOutputBuffer(info, 10_000); when { outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { track = muxer.addTrack(codec.outputFormat); muxer.start(); started = true }; outIndex >= 0 -> { val buffer = codec.getOutputBuffer(outIndex); if (info.size > 0 && buffer != null && started && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) { buffer.position(info.offset); buffer.limit(info.offset + info.size); muxer.writeSampleData(track, buffer, info) }; outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0; codec.releaseOutputBuffer(outIndex, false) } } } } finally { runCatching { codec.stop() }; codec.release(); if (started) runCatching { muxer.stop() }; muxer.release() }; assertTrue(output.isFile && output.length() > 0L); val extractor = android.media.MediaExtractor(); try { extractor.setDataSource(output.absolutePath); var audioFormat: MediaFormat? = null; var audioTrack = -1; for (i in 0 until extractor.trackCount) { val candidate = extractor.getTrackFormat(i); if (candidate.getString(MediaFormat.KEY_MIME) == "audio/mp4a-latm") { audioFormat = candidate; audioTrack = i; break } }; assertNotNull(audioFormat); assertEquals(44100, audioFormat!!.getInteger(MediaFormat.KEY_SAMPLE_RATE)); extractor.selectTrack(audioTrack); var samples = 0; var lastPts = 0L; while (extractor.sampleTrackIndex >= 0) { lastPts = extractor.sampleTime; samples++; if (!extractor.advance()) break }; assertTrue(samples >= 20); assertTrue("AAC duration drift: ${lastPts}us", lastPts in 1_800_000L..2_200_000L) } finally { extractor.release(); output.delete() } } @Test fun projectThumbnailDiskCacheEvictsOldestFileFirst() { val context = InstrumentationRegistry.getInstrumentation().targetContext; val dir = File(context.cacheDir, "thumbnail-eviction-${System.nanoTime()}").apply { mkdirs() }; try { val old = File(dir, "old.jpg").apply { writeBytes(ByteArray(100) { 1 }); setLastModified(1_000_000L) }; val newer = File(dir, "new.jpg").apply { writeBytes(ByteArray(100) { 2 }); setLastModified(2_000_000L) }; val cacheClass = Class.forName("com.vatt.gpc.ui.projects.MyProjectsScreenKt\$ProjectThumbnailDiskCache"); val instance = cacheClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null); val trim = cacheClass.getDeclaredMethod("trim", File::class.java, Long::class.javaPrimitiveType).apply { isAccessible = true }; trim.invoke(instance, dir, 150L); assertFalse(old.exists()); assertTrue(newer.exists()) } finally { dir.deleteRecursively() } } }
