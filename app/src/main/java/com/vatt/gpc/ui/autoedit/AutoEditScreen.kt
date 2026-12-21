package com.vatt.gpc.ui.autoedit

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton;import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext;import androidx.compose.ui.res.stringResource;import com.vatt.gpc.R
import androidx.compose.ui.unit.dp
import com.vatt.gpc.model.EditAspectRatio;import com.vatt.gpc.model.AppliedTemplate
import com.vatt.gpc.model.SubtitleSegment
import com.vatt.gpc.video.AutoEditPipeline
import android.media.MediaMetadataRetriever
import com.vatt.gpc.data.LocalProjectStore
import com.vatt.gpc.model.ProjectStatus
import com.vatt.gpc.model.VideoProject
import android.os.Handler
import android.os.Looper
import com.vatt.gpc.ai.asr.AsrModelManager
import com.vatt.gpc.ai.asr.AsrLanguage
import java.io.File
import java.util.concurrent.Executors

@Composable
fun AutoEditScreen(
    subtitles: List<SubtitleSegment> = emptyList(),
    onBack: () -> Unit,
    modifier: Modifier = Modifier, appliedTemplate: AppliedTemplate = AppliedTemplate.DEFAULT
) {
    val context = LocalContext.current
    val pipeline = remember { AutoEditPipeline(context.applicationContext) }
    val projectStore = remember { LocalProjectStore(context.applicationContext) }
    var currentProject by remember { mutableStateOf<VideoProject?>(null) }
    var selectedVideo by remember { mutableStateOf<Uri?>(null) }
    var backgroundMusicUri by remember { mutableStateOf<Uri?>(null) }
    var backgroundMusicVolume by remember { mutableFloatStateOf(0.35f) }
    var titleDurationSeconds by remember { mutableFloatStateOf(3f) }
    var title by remember { mutableStateOf("Video Auto Edit") }; var enableVision by remember { mutableStateOf(false) }; var enableOnlineAi by remember { mutableStateOf(false) }; var asrLanguage by remember { mutableStateOf(AsrLanguage.VIETNAMESE) }; var enableMotion by remember { mutableStateOf(true) }
    var aspectRatio by remember { mutableStateOf(EditAspectRatio.PORTRAIT_9_16) }
    var isRunning by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("Chọn video để AI phân tích và dựng tự động.") }; var onlineAiSuggestionText by remember { mutableStateOf("") }; var qualityText by remember { mutableStateOf("") }
    var resultPath by remember { mutableStateOf("") }
    var galleryUri by remember { mutableStateOf<Uri?>(null) }
    var galleryPath by remember { mutableStateOf("") }
    val asrModelManager = remember { AsrModelManager(context.applicationContext) }
    val asrDescriptor = asrLanguage.descriptor
    fun checkAsrModelInstalled(): Boolean {
        val modelDirectory = asrModelManager.modelDirectory(asrDescriptor)
        return asrDescriptor.requiredFiles.all { fileName ->
            val file = File(modelDirectory, fileName)
            file.isFile && file.length() > 0L
        }
    }
    var isAsrModelInstalled by remember { mutableStateOf(checkAsrModelInstalled()) }
    var isDownloadingAsrModel by remember { mutableStateOf(false) }
    var asrDownloadProgress by remember { mutableIntStateOf(0) }
    var asrModelStatus by remember {
        mutableStateOf(
            if (checkAsrModelInstalled()) {
                "Model ASR tiếng Việt đã cài, sẵn sàng nhận dạng offline."
            } else {
                "Model ASR tiếng Việt chưa cài."
            }
        )
    }
    val asrDownloadExecutor = remember { Executors.newSingleThreadExecutor() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    fun startAsrModelDownload() {
        if (isDownloadingAsrModel || isRunning) return
        isDownloadingAsrModel = true
        asrDownloadProgress = 0
        asrModelStatus = "Đang tải model ASR Việt (~77MB)..."
        try {
            asrDownloadExecutor.execute {
                val result = try {
                    asrModelManager.install(asrDescriptor) { percent ->
                        mainHandler.post {
                            asrDownloadProgress = percent.coerceIn(0, 200)
                            asrModelStatus = if (asrDownloadProgress <= 100) {
                                "Đang tải model ASR Việt: $asrDownloadProgress%"
                            } else {
                                "Đang giải nén model ASR Việt: ${asrDownloadProgress - 100}%"
                            }
                        }
                    }
                } catch (error: Exception) {
                    Result.failure(error)
                }
                mainHandler.post {
                    isDownloadingAsrModel = false
                    isAsrModelInstalled = checkAsrModelInstalled()
                    result.fold(
                        onSuccess = {
                            asrDownloadProgress = 200
                            asrModelStatus = "Đã tải và cài model ASR tiếng Việt thành công."
                        },
                        onFailure = { error ->
                            asrModelStatus = "Lỗi tải model ASR Việt: " +
                                (error.message ?: error.javaClass.simpleName)
                        }
                    )
                }
            }
        } catch (error: Exception) {
            isDownloadingAsrModel = false
            asrModelStatus = "Không thể bắt đầu tải model ASR: " +
                (error.message ?: error.javaClass.simpleName)
        }
    }

    DisposableEffect(asrDownloadExecutor) {
        onDispose { asrDownloadExecutor.shutdownNow() }
    }

    DisposableEffect(pipeline) {
        onDispose { pipeline.shutdown() }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            selectedVideo = uri
            resultPath = ""
            progress = 0
            val nowMs = System.currentTimeMillis()
            var sourceWidth = 0
            var sourceHeight = 0
            var sourceDurationMs = 0L
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                if (rotation == 90 || rotation == 270) {
                    sourceWidth = rawHeight
                    sourceHeight = rawWidth
                } else {
                    sourceWidth = rawWidth
                    sourceHeight = rawHeight
                }
                sourceDurationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } catch (_: Exception) {
            } finally {
                retriever.release()
            }
            val project = VideoProject(
                id = "project-" + nowMs,
                name = title.ifBlank { "Video Auto Edit" },
                sourceVideoPath = uri.toString(),
                outputWidth = if (sourceWidth > 0) sourceWidth else 1920,
                outputHeight = if (sourceHeight > 0) sourceHeight else 1080,
                status = ProjectStatus.DRAFT,
                progress = 0,
                createdAt = nowMs
            )
            currentProject = project
            val saved = try { projectStore.save(project, subtitles) } catch (_: Exception) { false }
            val metadataNote = if (sourceWidth > 0 && sourceHeight > 0) " (" + sourceWidth + "x" + sourceHeight + ", " + (sourceDurationMs / 1000L) + "s)" else ""
            status = if (saved) {
                "Đã chọn video" + metadataNote + " và lưu dự án nháp. Bấm Auto Edit để bắt đầu."
            } else {
                "Đã chọn video" + metadataNote + ". Lưu dự án thất bại, vẫn có thể Auto Edit." 
        }
    }
    }

    val backgroundMusicPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> backgroundMusicUri = uri }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack, enabled = !isRunning) { Text("← Quay lại") }
        Text("AI Auto Edit")
        Text("AI phân tích âm thanh, cắt khoảng lặng dài, lập kế hoạch dựng, kiểm tra chất lượng và xuất 1080p.")

        Text(
            if (isAsrModelInstalled) {
                "Model ASR tiếng Việt: ĐÃ CÀI"
            } else {
                "Model ASR tiếng Việt: CHƯA CÀI"
            }
        )
        if (isDownloadingAsrModel) {
            LinearProgressIndicator(
                progress = {
                    if (asrDownloadProgress <= 100) {
                        asrDownloadProgress.coerceIn(0, 100) / 100f
                    } else {
                        (asrDownloadProgress - 100).coerceIn(0, 100) / 100f
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                if (asrDownloadProgress <= 100) {
                    "Đang tải model ASR Việt: $asrDownloadProgress%"
                } else {
                    "Đang giải nén model ASR Việt: ${asrDownloadProgress - 100}%"
                }
            )
        }
        OutlinedButton(
            onClick = { startAsrModelDownload() },
            enabled = !isDownloadingAsrModel && !isRunning,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                when {
                    isDownloadingAsrModel -> if (asrDownloadProgress <= 100) {
                        "ĐANG TẢI MODEL ASR VIỆT... $asrDownloadProgress%"
                    } else {
                        "ĐANG GIẢI NÉN MODEL ASR VIỆT... ${asrDownloadProgress - 100}%"
                    }
                    isAsrModelInstalled -> "Tải lại model ASR Việt (~77MB)"
                    else -> "Tải model ASR Việt (~77MB)"
                }
            )
        }
        Text(asrModelStatus)

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Tiêu đề dự án") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isRunning
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { aspectRatio = EditAspectRatio.PORTRAIT_9_16 },
                enabled = !isRunning
            ) { Text(if (aspectRatio == EditAspectRatio.PORTRAIT_9_16) "✓ Dọc 9:16" else "Dọc 9:16") }
            OutlinedButton(
                onClick = { aspectRatio = EditAspectRatio.LANDSCAPE_16_9 },
                enabled = !isRunning
            ) { Text(if (aspectRatio == EditAspectRatio.LANDSCAPE_16_9) "✓ Ngang 16:9" else "Ngang 16:9") }
        }

        if (title.isNotBlank()) {
            Text("Thời lượng tiêu đề: " + titleDurationSeconds.toInt() + " giây")
            Slider(value = titleDurationSeconds, onValueChange = { titleDurationSeconds = it }, valueRange = 1f..5f, steps = 3, enabled = !isRunning)
        }
        Text(stringResource(R.string.auto_edit_applied_template, appliedTemplate.name)); Row { Text(stringResource(R.string.auto_edit_vision_offline)); TextButton(onClick = { asrLanguage = if (asrLanguage == AsrLanguage.VIETNAMESE) AsrLanguage.ENGLISH else AsrLanguage.VIETNAMESE }) { Text(stringResource(R.string.auto_edit_asr_language) + ": " + asrLanguage.languageTag.uppercase()) }; TextButton(onClick = { enableMotion = !enableMotion }) { Text(stringResource(if (enableMotion) R.string.auto_edit_motion_on else R.string.auto_edit_motion_off)) }; Switch(checked = enableVision, onCheckedChange = { enableVision = it; if (!it) enableOnlineAi = false }) }; Row { Text(stringResource(R.string.auto_edit_online_ai_byok)); Switch(checked = enableOnlineAi, onCheckedChange = { enableOnlineAi = it; if (it) enableVision = true }) }; OutlinedButton(onClick = { backgroundMusicPicker.launch(arrayOf("audio/*")) }, enabled = !isRunning, modifier = Modifier.fillMaxWidth()) { Text(if (backgroundMusicUri == null) "Chọn nhạc nền" else "Chọn nhạc nền khác") }
        if (backgroundMusicUri != null) {
            Text("Nhạc nền: " + backgroundMusicUri.toString())
            Text("Âm lượng nhạc nền: " + (backgroundMusicVolume * 100).toInt() + "%")
            Slider(value = backgroundMusicVolume, onValueChange = { backgroundMusicVolume = it }, valueRange = 0f..1f, enabled = !isRunning)
            TextButton(onClick = { backgroundMusicUri = null }, enabled = !isRunning) { Text("Xoá nhạc nền") }
        }
        Button(
            onClick = { videoPicker.launch(arrayOf("video/*")) },
            enabled = !isRunning,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (selectedVideo == null) "Chọn video" else "Chọn video khác") }

        if (selectedVideo != null) {
            Text("Video: ${selectedVideo.toString()}")
        }
        if (subtitles.isNotEmpty()) {
            Text("Phụ đề kèm theo: ${subtitles.size} đoạn")
        }

        Button(
            onClick = {
                val uri = selectedVideo ?: return@Button
                val outputDir = File(context.getExternalFilesDir(null), "VATT-GPC/exports")
                val outputFile = File(outputDir, "VATT_AUTO_${System.currentTimeMillis()}.mp4")
                isRunning = true
                progress = 0
                resultPath = ""
                status = "Đang bắt đầu Auto Edit..."
                try {
                pipeline.run(
                    sourceUri = uri,
                    title = title.ifBlank { "Video Auto Edit" },
                    aspectRatio = aspectRatio,
                    subtitles = subtitles,
                    outputFile = outputFile,
                        backgroundMusicUri = backgroundMusicUri,
                        backgroundMusicVolume = backgroundMusicVolume, enableVisionAnalysis = enableVision, enableOnlineAi = enableOnlineAi, asrLanguage = asrLanguage, enableMotion = enableMotion, appliedTemplate = appliedTemplate,
                        titleDurationMs = (titleDurationSeconds * 1_000f).toLong(),
                    onProgress = { message, percent ->
                        status = message
                        progress = percent.coerceIn(0, 100)
                    },
                    onCompleted = { result ->
                        isRunning = false
                        val completedProject = currentProject?.copy(
                            name = title.ifBlank { "Video Auto Edit" },
                            outputPath = result.outputFile.absolutePath,
                            outputWidth = result.renderPlan.outputWidth,
                            outputHeight = result.renderPlan.outputHeight,
                            status = ProjectStatus.COMPLETED,
                            progress = 100
                        )
                        val savedCompleted = completedProject?.let { project ->
                            currentProject = project
                            try {
                                projectStore.save(project, subtitles, result.editPlan)
                            } catch (_: Exception) {
                                false
                            }
                        } ?: false
                        progress = 100
                        resultPath = result.outputFile.absolutePath
                            galleryUri = null
                            galleryPath = ""
                            Thread {
                                try {
                                    val saved = copyExportToGallery(context.applicationContext, result.outputFile)
                                    galleryUri = saved.first
                                    galleryPath = saved.second
                                    status = "Đã lưu vào thư viện: ${saved.second}"
                                } catch (error: Exception) {
                                    status = "Xuất xong nhưng chưa lưu được vào thư viện: " + (error.message ?: error.javaClass.simpleName)
                                }
                            }.start()
                        qualityText = result.exportQualityReport?.let { q -> (if (q.passed) "Quality: OK " else "Quality: CHECK " + q.issues.joinToString() + " ") + q.width + "x" + q.height + " " + q.durationMs + "ms " + q.fileSizeBytes + " bytes" } ?: ""; onlineAiSuggestionText = result.onlineAiSuggestions?.let { s -> listOf(s.summary, if (s.suggestedTitle.isNotBlank()) "Tiêu đề AI: " + s.suggestedTitle else "", if (s.subtitleCorrections.isNotEmpty()) "Sửa phụ đề AI: " + s.subtitleCorrections.size else "", if (s.cutPointsMs.isNotEmpty()) "Điểm cắt AI (ms): " + s.cutPointsMs.joinToString() else "").filter { it.isNotBlank() }.joinToString(" | ") } ?: ""; status = "Hoàn tất: ${result.editPlan.clips.size} clip, " +
                            "${result.editPlan.estimatedDurationMs / 1000}s, " +
                            "${result.renderPlan.outputWidth}x${result.renderPlan.outputHeight}." + if (savedCompleted) " Đã lưu dự án hoàn tất." else " Lưu dự án thất bại, file xuất vẫn giữ nguyên."
                    },
                    onError = { message ->
                        isRunning = false
                        status = "Lỗi Auto Edit: $message"
                    }
                )
                } catch (error: Exception) {
                    isRunning = false
                    status = "Lỗi khởi chạy Auto Edit: " +
                        (error.message ?: error.javaClass.simpleName)
                }
            },
            enabled = selectedVideo != null && !isRunning && !isDownloadingAsrModel,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (isRunning) "ĐANG AUTO EDIT..." else "AI AUTO EDIT + XUẤT 1080P") }

        if (isRunning) {
            LinearProgressIndicator(
                progress = { progress.coerceIn(0, 100) / 100f },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = {
                    pipeline.cancel()
                    isRunning = false
                    status = "Đã hủy Auto Edit."
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Hủy") }
        }

        Text(status); if (onlineAiSuggestionText.isNotBlank()) { Text(onlineAiSuggestionText) }; if (qualityText.isNotBlank()) { Text(stringResource(R.string.quality_title) + ": " + qualityText) }
        if (resultPath.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text("File xuất:")
            Text(resultPath)
        }
        if (galleryPath.isNotBlank()) {
            Text("Thư viện: $galleryPath")
            Button(
                onClick = {
                    galleryUri?.let { uri ->
                        try {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "video/*")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            )
                        } catch (error: Exception) {
                            status = "Không mở được video: " + (error.message ?: error.javaClass.simpleName)
                        }
                    }
                },
                enabled = galleryUri != null,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Mở video") }
        }
    }
}

private fun copyExportToGallery(context: Context, source: File): Pair<Uri, String> {
    require(source.isFile && source.length() > 0L) { "File xuất không tồn tại hoặc rỗng." }
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, source.name)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.DATE_TAKEN, System.currentTimeMillis())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/VATT-GPC")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
    }
    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    } else {
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    }
    val uri = context.contentResolver.insert(collection, values)
        ?: throw IllegalStateException("Không tạo được mục video trong thư viện.")
    try {
        context.contentResolver.openOutputStream(uri, "w")?.use { output ->
            source.inputStream().use { input -> input.copyTo(output) }
        } ?: throw IllegalStateException("Không ghi được video vào thư viện.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val done = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            context.contentResolver.update(uri, done, null, null)
        }
    } catch (error: Exception) {
        try { context.contentResolver.delete(uri, null, null) } catch (_: Exception) {}
        throw error
    }
    return uri to (Environment.DIRECTORY_MOVIES + "/VATT-GPC/" + source.name)
}
