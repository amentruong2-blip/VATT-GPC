package com.vatt.gpc.ui.autoedit

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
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
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember;import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vatt.gpc.R
import com.vatt.gpc.ai.asr.AsrLanguage
import com.vatt.gpc.ai.asr.AsrModelManager
import com.vatt.gpc.data.LocalProjectStore; import com.vatt.gpc.export.ExportPreset
import com.vatt.gpc.model.AppliedTemplate
import com.vatt.gpc.model.EditAspectRatio
import com.vatt.gpc.model.ProjectStatus
import com.vatt.gpc.model.SubtitleSegment
import com.vatt.gpc.model.VideoProject
import com.vatt.gpc.video.AutoEditPipeline
import java.io.File
import java.util.concurrent.Executors

@Composable
fun AutoEditScreen(
    subtitles: List<SubtitleSegment> = emptyList(),
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    appliedTemplate: AppliedTemplate = AppliedTemplate.DEFAULT
) {
    val context = LocalContext.current
    val languageTag = LocalConfiguration.current.locales[0]?.toLanguageTag()
    fun tr(key: AutoEditTextKey) = AutoEditStrings.text(languageTag, key)
    val pipeline = remember { AutoEditPipeline(context.applicationContext) }
    val projectStore = remember { LocalProjectStore(context.applicationContext) }
    var currentProject by remember { mutableStateOf<VideoProject?>(null) }
    var selectedVideo by rememberSaveable { mutableStateOf<Uri?>(null) }
    var backgroundMusicUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var backgroundMusicVolume by rememberSaveable { mutableFloatStateOf(0.35f) }
    var titleDurationSeconds by rememberSaveable { mutableFloatStateOf(3f) }
    var title by rememberSaveable { mutableStateOf(tr(AutoEditTextKey.TITLE)) }
    var enableVision by rememberSaveable { mutableStateOf(false) }
    var enableOnlineAi by rememberSaveable { mutableStateOf(false) }
    var asrLanguage by rememberSaveable { mutableStateOf(AsrLanguage.VIETNAMESE) }
    var enableMotion by rememberSaveable { mutableStateOf(true) }
    var aspectRatio by rememberSaveable { mutableStateOf(EditAspectRatio.PORTRAIT_9_16) }; var exportPreset by rememberSaveable { mutableStateOf(ExportPreset.TIKTOK) }
    var isRunning by remember { mutableStateOf(false) }; var exportFailed by rememberSaveable { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var status by rememberSaveable { mutableStateOf(tr(AutoEditTextKey.CHOOSE_VIDEO)) }
    var onlineAiSuggestionText by rememberSaveable { mutableStateOf("") }
    var qualityText by rememberSaveable { mutableStateOf("") }
    var resultPath by rememberSaveable { mutableStateOf("") }
    var galleryUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var galleryPath by rememberSaveable { mutableStateOf("") }
    val asrModelManager = remember { AsrModelManager(context.applicationContext) }
    val asrDescriptor = asrLanguage.descriptor
    fun checkAsrModelInstalled(): Boolean {
        val dir = asrModelManager.modelDirectory(asrDescriptor)
        return asrDescriptor.requiredFiles.all { File(dir, it).let { f -> f.isFile && f.length() > 0L } }
    }
    var isAsrModelInstalled by remember { mutableStateOf(checkAsrModelInstalled()) }
    var isDownloadingAsrModel by remember { mutableStateOf(false) }
    var asrDownloadProgress by remember { mutableIntStateOf(0) }
    var asrModelStatus by rememberSaveable { mutableStateOf(tr(if (checkAsrModelInstalled()) AutoEditTextKey.MODEL_INSTALLED else AutoEditTextKey.MODEL_NOT_INSTALLED)) }
    val asrDownloadExecutor = remember { Executors.newSingleThreadExecutor() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    fun startAsrModelDownload() {
        if (isDownloadingAsrModel || isRunning) return
        isDownloadingAsrModel = true; asrDownloadProgress = 0
        asrModelStatus = "${tr(AutoEditTextKey.DOWNLOADING_MODEL)}: 0%"
        try {
            asrDownloadExecutor.execute {
                val result = try {
                    asrModelManager.install(asrDescriptor) { percent ->
                        mainHandler.post {
                            asrDownloadProgress = percent.coerceIn(0, 200)
                            asrModelStatus = if (asrDownloadProgress <= 100)
                                "${tr(AutoEditTextKey.DOWNLOADING_MODEL)}: $asrDownloadProgress%"
                            else "${tr(AutoEditTextKey.EXTRACTING_MODEL)}: ${asrDownloadProgress - 100}%"
                        }
                    }
                } catch (e: Exception) { Result.failure(e) }
                mainHandler.post {
                    isDownloadingAsrModel = false
                    isAsrModelInstalled = checkAsrModelInstalled()
                    result.fold(onSuccess = { asrDownloadProgress = 200; asrModelStatus = tr(AutoEditTextKey.MODEL_INSTALLED) },
                        onFailure = { asrModelStatus = it.message?.takeIf(String::isNotBlank)?.let { detail -> "${tr(AutoEditTextKey.FAILED)}: $detail" } ?: tr(AutoEditTextKey.FAILED) })
                }
            }
        } catch (e: Exception) {
            isDownloadingAsrModel = false
            asrModelStatus = e.message?.takeIf(String::isNotBlank)?.let { detail -> "${tr(AutoEditTextKey.FAILED)}: $detail" } ?: tr(AutoEditTextKey.FAILED)
        }
    }
    DisposableEffect(asrDownloadExecutor) { onDispose { asrDownloadExecutor.shutdownNow() } }
    DisposableEffect(pipeline) { onDispose { pipeline.shutdown() } }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            selectedVideo = uri; resultPath = ""; progress = 0
            val nowMs = System.currentTimeMillis(); var w = 0; var h = 0; var dur = 0L
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val rw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val rh = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                if (rot == 90 || rot == 270) { w = rh; h = rw } else { w = rw; h = rh }
                dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } catch (_: Exception) {} finally { retriever.release() }
            val project = VideoProject(id = "project-$nowMs", name = title.ifBlank { tr(AutoEditTextKey.TITLE) }, sourceVideoPath = uri.toString(), outputWidth = if (w > 0) w else 1920, outputHeight = if (h > 0) h else 1080, status = ProjectStatus.DRAFT, progress = 0, createdAt = nowMs)
            currentProject = project
            try { projectStore.save(project, subtitles) } catch (_: Exception) {}
            val note = if (w > 0 && h > 0) " (${context.getString(R.string.auto_edit_size, w, h)}, ${context.getString(R.string.auto_edit_seconds, dur / 1000L)})" else ""
            status = "${tr(AutoEditTextKey.CHOOSE_VIDEO)}$note"
        }
    }
    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { backgroundMusicUri = it }
    Column(modifier.fillMaxSize().verticalScroll(rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack, enabled = !isRunning) { Text("← ${tr(AutoEditTextKey.BACK)}") }
        Text(tr(AutoEditTextKey.TITLE)); Text(tr(AutoEditTextKey.DESCRIPTION))
        Text("${tr(if (isAsrModelInstalled) AutoEditTextKey.MODEL_INSTALLED else AutoEditTextKey.MODEL_NOT_INSTALLED)}: ${asrLanguage.languageTag.uppercase()}")
        if (isDownloadingAsrModel) {
            LinearProgressIndicator(progress = { (if (asrDownloadProgress <= 100) asrDownloadProgress else asrDownloadProgress - 100).coerceIn(0, 100) / 100f }, modifier = Modifier.fillMaxWidth())
            Text(if (asrDownloadProgress <= 100) "${tr(AutoEditTextKey.DOWNLOADING_MODEL)}: $asrDownloadProgress%" else "${tr(AutoEditTextKey.EXTRACTING_MODEL)}: ${asrDownloadProgress - 100}%")
        }
        OutlinedButton(onClick = { startAsrModelDownload() }, enabled = !isDownloadingAsrModel && !isRunning, modifier = Modifier.fillMaxWidth()) {
            Text(when { isDownloadingAsrModel -> "${tr(if (asrDownloadProgress <= 100) AutoEditTextKey.DOWNLOADING_MODEL else AutoEditTextKey.EXTRACTING_MODEL)}: ${asrDownloadProgress.coerceAtMost(100)}%"; isAsrModelInstalled -> tr(AutoEditTextKey.RELOAD_MODEL); else -> tr(AutoEditTextKey.DOWNLOAD_MODEL) })
        }
        Text(asrModelStatus)
        OutlinedTextField(title, { title = it }, label = { Text(tr(AutoEditTextKey.PROJECT_TITLE)) }, modifier = Modifier.fillMaxWidth(), enabled = !isRunning)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { exportPreset = ExportPreset.TIKTOK; aspectRatio = EditAspectRatio.PORTRAIT_9_16 }, enabled = !isRunning) { Text((if (exportPreset == ExportPreset.TIKTOK) "✓ " else "") + "TikTok") }; OutlinedButton(onClick = { exportPreset = ExportPreset.YOUTUBE; aspectRatio = EditAspectRatio.LANDSCAPE_16_9 }, enabled = !isRunning) { Text((if (exportPreset == ExportPreset.YOUTUBE) "✓ " else "") + "YouTube") }; OutlinedButton(onClick = { exportPreset = ExportPreset.YOUTUBE_SHORTS; aspectRatio = EditAspectRatio.PORTRAIT_9_16 }, enabled = !isRunning) { Text((if (exportPreset == ExportPreset.YOUTUBE_SHORTS) "✓ " else "") + "Shorts") }; OutlinedButton(onClick = { aspectRatio = EditAspectRatio.PORTRAIT_9_16 }, enabled = !isRunning) { Text((if (aspectRatio == EditAspectRatio.PORTRAIT_9_16) "✓ " else "") + stringResource(R.string.auto_edit_portrait)) }
            OutlinedButton(onClick = { aspectRatio = EditAspectRatio.LANDSCAPE_16_9 }, enabled = !isRunning) { Text((if (aspectRatio == EditAspectRatio.LANDSCAPE_16_9) "✓ " else "") + stringResource(R.string.auto_edit_landscape)) }
        }
        if (title.isNotBlank()) {
            Text("${tr(AutoEditTextKey.TITLE_DURATION)}: ${stringResource(R.string.auto_edit_seconds, titleDurationSeconds.toInt())}")
            Slider(titleDurationSeconds, { titleDurationSeconds = it }, valueRange = 1f..5f, steps = 3, enabled = !isRunning)
        }
        Text(stringResource(R.string.auto_edit_applied_template, appliedTemplate.name))
        Row {
            Text(stringResource(R.string.auto_edit_vision_offline))
            TextButton(onClick = {
                asrLanguage = if (asrLanguage == AsrLanguage.VIETNAMESE) AsrLanguage.ENGLISH else AsrLanguage.VIETNAMESE
                isAsrModelInstalled = checkAsrModelInstalled()
                asrModelStatus = tr(if (isAsrModelInstalled) AutoEditTextKey.MODEL_INSTALLED else AutoEditTextKey.MODEL_NOT_INSTALLED)
            }) { Text(stringResource(R.string.auto_edit_asr_language) + ": " + asrLanguage.languageTag.uppercase()) }
            TextButton(onClick = { enableMotion = !enableMotion }) { Text(stringResource(if (enableMotion) R.string.auto_edit_motion_on else R.string.auto_edit_motion_off)) }
            Switch(enableVision, { enableVision = it; if (!it) enableOnlineAi = false })
        }
        Row { Text(stringResource(R.string.auto_edit_online_ai_byok)); Switch(enableOnlineAi, { enableOnlineAi = it; if (it) enableVision = true }) }
        OutlinedButton(onClick = { musicPicker.launch(arrayOf("audio/*")) }, enabled = !isRunning, modifier = Modifier.fillMaxWidth()) { Text(tr(if (backgroundMusicUri == null) AutoEditTextKey.CHOOSE_MUSIC else AutoEditTextKey.CHOOSE_OTHER_MUSIC)) }
        if (backgroundMusicUri != null) {
            Text("${tr(AutoEditTextKey.BACKGROUND_MUSIC)}: $backgroundMusicUri")
            Text("${tr(AutoEditTextKey.MUSIC_VOLUME)}: ${(backgroundMusicVolume * 100).toInt().coerceIn(0, 100)}%")
            Slider(backgroundMusicVolume, { backgroundMusicVolume = it }, valueRange = 0f..1f, enabled = !isRunning)
            TextButton(onClick = { backgroundMusicUri = null }, enabled = !isRunning) { Text(tr(AutoEditTextKey.REMOVE_MUSIC)) }
        }
        Button(onClick = { videoPicker.launch(arrayOf("video/*")) }, enabled = !isRunning, modifier = Modifier.fillMaxWidth()) { Text(tr(if (selectedVideo == null) AutoEditTextKey.CHOOSE_VIDEO else AutoEditTextKey.CHOOSE_OTHER_VIDEO)) }
        if (selectedVideo != null) Text("${tr(AutoEditTextKey.VIDEO)}: $selectedVideo")
        if (subtitles.isNotEmpty()) Text("${tr(AutoEditTextKey.ATTACHED_SUBTITLES)}: ${subtitles.size}")
        Button(onClick = {
            val uri = selectedVideo ?: return@Button
            val outputFile = File(File(context.getExternalFilesDir(null), "VATT-GPC/exports"), "VATT_AUTO_${System.currentTimeMillis()}.mp4")
            isRunning = true; exportFailed = false; progress = 0; resultPath = ""; status = tr(AutoEditTextKey.STARTING)
            try {
                pipeline.run(sourceUri = uri, title = title.ifBlank { tr(AutoEditTextKey.TITLE) }, aspectRatio = aspectRatio, subtitles = subtitles, outputFile = outputFile, backgroundMusicUri = backgroundMusicUri, backgroundMusicVolume = if (appliedTemplate.id == "default") backgroundMusicVolume else appliedTemplate.sanitized().backgroundMusicVolume, enableVisionAnalysis = enableVision, enableOnlineAi = enableOnlineAi, asrLanguage = asrLanguage, enableMotion = enableMotion, appliedTemplate = appliedTemplate, exportPreset = exportPreset, titleDurationMs = (titleDurationSeconds * 1_000f).toLong(),
                    onProgress = { message, percent -> status = message; progress = percent.coerceIn(0, 100) },
                    onCompleted = { result ->
                        isRunning = false
                        val completed = currentProject?.copy(name = title.ifBlank { tr(AutoEditTextKey.TITLE) }, outputPath = result.outputFile.absolutePath, outputWidth = result.renderPlan.outputWidth, outputHeight = result.renderPlan.outputHeight, status = ProjectStatus.COMPLETED, progress = 100)
                        val saved = completed?.let { currentProject = it; try { projectStore.save(it, subtitles, result.editPlan) } catch (_: Exception) { false } } ?: false
                        progress = 100; resultPath = result.outputFile.absolutePath; galleryUri = null; galleryPath = ""
                        Thread { val galleryResult = runCatching { copyExportToGallery(context.applicationContext, result.outputFile, tr(AutoEditTextKey.EXPORT_FILE_MISSING), tr(AutoEditTextKey.GALLERY_CREATE_FAILED), tr(AutoEditTextKey.GALLERY_WRITE_FAILED)) }.recoverCatching { Thread.sleep(500); copyExportToGallery(context.applicationContext, result.outputFile, tr(AutoEditTextKey.EXPORT_FILE_MISSING), tr(AutoEditTextKey.GALLERY_CREATE_FAILED), tr(AutoEditTextKey.GALLERY_WRITE_FAILED)) }; Handler(Looper.getMainLooper()).post { galleryResult.onSuccess { saved -> galleryUri = saved.first; galleryPath = saved.second; status = "${tr(AutoEditTextKey.COMPLETED)}: ${saved.second}" }.onFailure { error -> galleryUri = null; galleryPath = ""; status = "${tr(AutoEditTextKey.COMPLETED)}. ${tr(AutoEditTextKey.GALLERY_WRITE_FAILED)}" } } }.start()
                        qualityText = result.exportQualityReport?.let { q -> (if (q.passed) tr(AutoEditTextKey.QUALITY_OK) + " " else tr(AutoEditTextKey.QUALITY_CHECK) + " ${q.issues.joinToString()} ") + "${q.width}x${q.height} ${q.durationMs}ms ${q.fileSizeBytes} bytes" } ?: ""
                        onlineAiSuggestionText = result.onlineAiSuggestions.let { s -> listOf(s.summary, if (s.suggestedTitle.isNotBlank()) "${tr(AutoEditTextKey.AI_TITLE)}: ${s.suggestedTitle}" else "", if (s.subtitleCorrections.isNotEmpty()) "${tr(AutoEditTextKey.AI_SUBTITLE_CORRECTIONS)}: ${s.subtitleCorrections.size}" else "", if (s.cutPointsMs.isNotEmpty()) "${tr(AutoEditTextKey.AI_CUT_POINTS)}: ${s.cutPointsMs.joinToString()}" else "").filter { it.isNotBlank() }.joinToString(" | ") }
                        status = "${tr(AutoEditTextKey.COMPLETED)}: ${context.getString(R.string.auto_edit_clips, result.editPlan.clips.size)}, ${context.getString(R.string.auto_edit_seconds, result.editPlan.estimatedDurationMs / 1000)}, ${context.getString(R.string.auto_edit_size, result.renderPlan.outputWidth, result.renderPlan.outputHeight)}." + if (saved) " " + tr(AutoEditTextKey.PROJECT_SAVED) else " " + tr(AutoEditTextKey.PROJECT_SAVE_FAILED)
                    },
                    onError = { isRunning = false; exportFailed = true; status = tr(AutoEditTextKey.FAILED) })
            } catch (e: Exception) { isRunning = false; exportFailed = true; status = tr(AutoEditTextKey.FAILED) }
        }, enabled = selectedVideo != null && !isRunning && !isDownloadingAsrModel, modifier = Modifier.fillMaxWidth()) { Text(if (isRunning) tr(AutoEditTextKey.RUNNING) else if (exportFailed) stringResource(R.string.common_retry) else stringResource(R.string.auto_edit_start)) }
        if (isRunning) {
            LinearProgressIndicator(progress = { progress.coerceIn(0, 100) / 100f }, modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = { pipeline.cancel(); isRunning = false; status = tr(AutoEditTextKey.CANCEL) }, modifier = Modifier.fillMaxWidth()) { Text(tr(AutoEditTextKey.CANCEL)) }
        }
        Text(status)
        if (onlineAiSuggestionText.isNotBlank()) Text(onlineAiSuggestionText)
        if (qualityText.isNotBlank()) Text(stringResource(R.string.quality_title) + ": " + qualityText)
        if (resultPath.isNotBlank()) { Spacer(Modifier.height(4.dp)); Text("${tr(AutoEditTextKey.EXPORT_FILE)}:"); Text(resultPath) }
        if (galleryPath.isNotBlank()) {
            Text("${tr(AutoEditTextKey.GALLERY)}: $galleryPath")
            Button(onClick = { galleryUri?.let { uri -> try { context.startActivity(Intent(Intent.ACTION_VIEW).apply { setDataAndType(uri, "video/*"); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }) } catch (e: Exception) { status = tr(AutoEditTextKey.OPEN_VIDEO_FAILED) } } }, enabled = galleryUri != null, modifier = Modifier.fillMaxWidth()) { Text(tr(AutoEditTextKey.OPEN_VIDEO)) }
        }
    }
}

private fun copyExportToGallery(context: Context, source: File, missingFileMessage: String, createEntryMessage: String, writeFileMessage: String): Pair<Uri, String> {
    require(source.isFile && source.length() > 0L) { missingFileMessage }
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, source.name)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.DATE_TAKEN, System.currentTimeMillis())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/VATT-GPC")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
    }
    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    val uri = context.contentResolver.insert(collection, values) ?: throw IllegalStateException(createEntryMessage)
    try {
        context.contentResolver.openOutputStream(uri, "w")?.use { output -> source.inputStream().use { it.copyTo(output) } } ?: throw IllegalStateException(writeFileMessage)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
    } catch (e: Exception) { try { context.contentResolver.delete(uri, null, null) } catch (_: Exception) {}; throw e }
    return uri to (Environment.DIRECTORY_MOVIES + "/VATT-GPC/" + source.name)
}
