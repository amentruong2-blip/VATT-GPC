package com.vatt.gpc

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable;import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*;import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.util.Locale
import com.vatt.gpc.model.SubtitleEditorState
import com.vatt.gpc.ui.subtitle.SubtitleEditorRoute
import com.vatt.gpc.ui.autoedit.AutoEditScreen
import com.vatt.gpc.ui.settings.OnlineAiSettingsScreen;import com.vatt.gpc.diagnostics.AppLogStore;import com.vatt.gpc.ui.diagnostics.DiagnosticsScreen
import com.vatt.gpc.ui.components.VattHomeCard
import com.vatt.gpc.ui.theme.VattGpcTheme
import com.vatt.gpc.ui.ai.AiStudioScreen
import com.vatt.gpc.ui.template.TemplateStudioScreen;import com.vatt.gpc.model.AppliedTemplate
import com.vatt.gpc.ui.projects.MyProjectsScreen
import com.vatt.gpc.core.i18n.LanguagePreferences
import com.vatt.gpc.ui.settings.LanguageSelectorScreen

private val BackgroundColor = Color(0xFF101014)
private val CardColor = Color(0xFF1A1A20)
private val AccentColor = Color(0xFF35C9A5)
private val MainTextColor = Color.White
private val SubTextColor = Color(0xFFB8B8C8)

data class VideoInfo(
    val name: String,
    val size: Long,
    val duration: Long,
    val width: Int,
    val height: Int,
    val aspectRatio: String,
    val isFullHD: Boolean
)

private fun readVideoInfo(
    context: Context,
    uri: Uri
): VideoInfo? {
    val retriever = MediaMetadataRetriever()

    return try {
        retriever.setDataSource(context, uri)

        val duration = retriever.extractMetadata(
            MediaMetadataRetriever.METADATA_KEY_DURATION
        )?.toLongOrNull() ?: 0L

        val width = retriever.extractMetadata(
            MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
        )?.toIntOrNull() ?: 0

        val height = retriever.extractMetadata(
            MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
        )?.toIntOrNull() ?: 0

        var name = "Video không tên"
        var size = 0L

        context.contentResolver.query(
            uri, null, null, null, null
        )?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(
                OpenableColumns.DISPLAY_NAME
            )
            val sizeIndex = cursor.getColumnIndex(
                OpenableColumns.SIZE
            )

            if (cursor.moveToFirst()) {
                if (nameIndex >= 0) {
                    name = cursor.getString(nameIndex) ?: name
                }
                if (sizeIndex >= 0) {
                    size = cursor.getLong(sizeIndex)
                }
            }
        }

        val gcd = if (width > 0 && height > 0) {
            var a = width
            var b = height
            while (b != 0) {
                val temp = b
                b = a % b
                a = temp
            }
            a
        } else 1

        val ratio = if (width > 0 && height > 0) {
            "${width / gcd}:${height / gcd}"
        } else {
            "Không xác định"
        }

        VideoInfo(
            name,
            size,
            duration,
            width,
            height,
            ratio,
            minOf(width, height) >= 1080
        )
    } catch (e: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = durationMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60

    return if (hours > 0) {
        String.format(
            Locale.getDefault(),
            "%02d:%02d:%02d",
            hours, minutes, seconds
        )
    } else {
        String.format(
            Locale.getDefault(),
            "%02d:%02d",
            minutes, seconds
        )
    }
}

private fun formatSize(size: Long): String {
    if (size <= 0L) return "Không xác định"

    val mb = size / (1024.0 * 1024.0)

    return if (mb >= 1024) {
        String.format(Locale.getDefault(), "%.2f GB", mb / 1024)
    } else {
        String.format(Locale.getDefault(), "%.2f MB", mb)
    }
}

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguagePreferences(newBase).applyLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); AppLogStore.init(this); AppLogStore.installCrashHandler(); AppLogStore.log("APP", "MainActivity created")

        setContent {
            VattGpcTheme {
                Box(modifier = Modifier.fillMaxSize().background(BackgroundColor).statusBarsPadding().navigationBarsPadding()) {
                    VattGpcApp(onLanguageSelected = { recreate() })
                }
            }
        }
    }
}

private enum class AppScreen {
    HOME,
    AUTO_VIDEO,
    AI_STUDIO,
    TEMPLATE_STUDIO,
    MY_PROJECTS,
    SUBTITLE_EDITOR,
    AUTO_EDIT,
    ONLINE_AI, DIAGNOSTICS,
    LANGUAGE
}

@Composable
private fun VattGpcApp(onLanguageSelected: () -> Unit = {}) {
    var currentScreen by remember {
        mutableStateOf(AppScreen.HOME) }; var appliedTemplate by remember { mutableStateOf(AppliedTemplate.DEFAULT)
    }

    var subtitleState by remember {
        mutableStateOf(SubtitleEditorState())
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = BackgroundColor
    ) {
        if (currentScreen == AppScreen.SUBTITLE_EDITOR) {
            SubtitleEditorRoute(
                state = subtitleState,
                onStateChange = { subtitleState = it },
                onBack = { currentScreen = AppScreen.HOME },
                modifier = Modifier.fillMaxSize()
            )
        } else if (currentScreen == AppScreen.AUTO_EDIT) {
            AutoEditScreen(appliedTemplate = appliedTemplate,
                subtitles = subtitleState.segments,
                onBack = { currentScreen = AppScreen.HOME },
                modifier = Modifier.fillMaxSize()
            )
        } else if (currentScreen == AppScreen.DIAGNOSTICS) { DiagnosticsScreen(onBack = { currentScreen = AppScreen.HOME }, modifier = Modifier.fillMaxSize()) } else if (currentScreen == AppScreen.ONLINE_AI) {
            OnlineAiSettingsScreen(
                onBack = { currentScreen = AppScreen.HOME },
                modifier = Modifier.fillMaxSize()
            )
        } else if (currentScreen == AppScreen.AI_STUDIO) {
            AiStudioScreen(
                onBack = { currentScreen = AppScreen.HOME },
                modifier = Modifier.fillMaxSize()
            )
        } else if (currentScreen == AppScreen.TEMPLATE_STUDIO) {
            TemplateStudioScreen(onApplyTemplate = { appliedTemplate = it.sanitized(); AppLogStore.log("TEMPLATE", "Applied " + it.id); currentScreen = AppScreen.AUTO_EDIT },
                onBack = { currentScreen = AppScreen.HOME },
                modifier = Modifier.fillMaxSize()
            )
        } else if (currentScreen == AppScreen.MY_PROJECTS) {
            MyProjectsScreen(
                onBack = { currentScreen = AppScreen.HOME },
                onOpenProject = { stored ->
                    subtitleState = subtitleState.replaceAllSegments(
                        newSegments = stored.subtitles,
                        sourceName = stored.project.name
                    )
                    currentScreen = AppScreen.SUBTITLE_EDITOR
                },
                modifier = Modifier.fillMaxSize()
            )
        } else if (currentScreen == AppScreen.LANGUAGE) {
                LanguageSelectorScreen(
                    onBack = { currentScreen = AppScreen.HOME },
                    onLanguageSelected = { onLanguageSelected() },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) })
                .padding(20.dp)
        ) {
            Text(
                "VATT-GPC",
                color = AccentColor,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                "AI VIDEO AUTO STUDIO",
                color = SubTextColor,
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(28.dp))

            if (currentScreen == AppScreen.HOME) {
                HomeScreen {
                    currentScreen = it
                }
            } else {
                DetailScreen(
                    screen = currentScreen,
                    onBack = {
                        currentScreen = AppScreen.HOME
                    }
                )
            }
        }
        }
    }
}

@Composable
private fun HomeScreen(onOpen: (AppScreen) -> Unit) {
    Text(
        stringResource(R.string.home_title),
        color = MainTextColor,
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold
    )

    Text(
        stringResource(R.string.home_subtitle),
        color = SubTextColor,
        fontSize = 14.sp
    )

    Spacer(modifier = Modifier.height(24.dp))

    VattHomeCard(
        "🎬",
        stringResource(R.string.auto_edit_title),
        stringResource(R.string.auto_edit_description)
    ) {
        onOpen(AppScreen.AUTO_VIDEO)
    }

    VattHomeCard(
        "🧠",
        stringResource(R.string.home_ai_studio),
        stringResource(R.string.home_ai_studio_description)
    ) {
        onOpen(AppScreen.AI_STUDIO)
    }

    VattHomeCard(
        "🎨",
        stringResource(R.string.home_template),
        stringResource(R.string.home_template_description)
    ) {
        onOpen(AppScreen.TEMPLATE_STUDIO)
    }

    VattHomeCard(
        "📁",
        stringResource(R.string.home_projects),
        stringResource(R.string.home_projects_description)
    ) {
        onOpen(AppScreen.MY_PROJECTS)
    }

    VattHomeCard(
        "✏️",
        stringResource(R.string.home_subtitle_editor),
        stringResource(R.string.home_subtitle_description)
    ) {
        onOpen(AppScreen.SUBTITLE_EDITOR)
    }
    VattHomeCard(
        "🤖",
        stringResource(R.string.home_auto_edit),
        stringResource(R.string.home_auto_edit_description),
        highlight = true
    ) {
        onOpen(AppScreen.AUTO_EDIT)
        }
        VattHomeCard(
            "☁️",
            stringResource(R.string.online_ai_settings_title),
            stringResource(R.string.online_ai_settings_description)
        ) {
            onOpen(AppScreen.ONLINE_AI) }; VattHomeCard("🩺", stringResource(R.string.diagnostics_title), stringResource(R.string.diagnostics_description)) { onOpen(AppScreen.DIAGNOSTICS)
        }
        VattHomeCard(
            "🌐",
            stringResource(R.string.settings_language),
            stringResource(R.string.settings_language_description)
        ) {
            onOpen(AppScreen.LANGUAGE)
        }
}

@Composable
private fun HomeCard(
    icon: String,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = CardColor
        )
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(icon, fontSize = 30.sp)

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    color = MainTextColor,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(5.dp))

                Text(
                    description,
                    color = SubTextColor,
                    fontSize = 12.sp
                )
            }

            Text("›", color = AccentColor, fontSize = 30.sp)
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    content: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = SubTextColor,
            fontSize = 13.sp
        )

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            content,
            color = MainTextColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun DetailScreen(
    screen: AppScreen,
    onBack: () -> Unit
) {
    var selectedVideo by remember {
        mutableStateOf<Uri?>(null)
    }

    val context = androidx.compose.ui.platform.LocalContext.current

    val videoInfo = remember(selectedVideo) {
        selectedVideo?.let {
            readVideoInfo(context, it)
        }
    }

    val durationSeconds =
        ((videoInfo?.duration ?: 0L) / 1000f).coerceAtLeast(0f)

    var trimStart by remember(selectedVideo) {
        mutableFloatStateOf(0f)
    }

    var trimEnd by remember(selectedVideo) {
        mutableFloatStateOf(durationSeconds)
    }

    var exportStatus by remember {
        mutableStateOf("")
    }

    var isExporting by remember {
        mutableStateOf(false)
    }

    var exportedPath by remember {
        mutableStateOf("")
    }

    var previewStatus by remember {
        mutableStateOf("Chưa phát thử")
    }

    val previewView = remember {
        mutableStateOf<VideoView?>(null)
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            selectedVideo = uri
            previewStatus = "Chưa phát thử"
            exportStatus = ""
            exportedPath = ""
        }
    }

    val title = when (screen) {
        AppScreen.AUTO_VIDEO -> "🎬 ${stringResource(R.string.auto_edit_title)}"
        AppScreen.AI_STUDIO -> "🧠 ${stringResource(R.string.ai_studio_title)}"
        AppScreen.TEMPLATE_STUDIO -> "🎨 ${stringResource(R.string.template_title)}"
        AppScreen.MY_PROJECTS -> "📁 ${stringResource(R.string.projects_title)}"
        else -> "VATT-GPC"
    }

    val description = when (screen) {
        AppScreen.AUTO_VIDEO ->
            stringResource(R.string.auto_edit_choose_video)
        AppScreen.AI_STUDIO ->
            stringResource(R.string.home_ai_studio_description)
        AppScreen.TEMPLATE_STUDIO ->
            stringResource(R.string.home_template_description)
        AppScreen.MY_PROJECTS ->
            stringResource(R.string.home_projects_description)
        else -> ""
    }

    TextButton(onClick = onBack) {
        Text("← ${stringResource(R.string.common_back)}", color = AccentColor)
    }

    Spacer(modifier = Modifier.height(12.dp))

    Text(
        title,
        color = MainTextColor,
        fontSize = 23.sp,
        fontWeight = FontWeight.Bold
    )

    Spacer(modifier = Modifier.height(16.dp))

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = CardColor
        )
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(description, color = MainTextColor)

            Spacer(modifier = Modifier.height(20.dp))

            if (screen == AppScreen.AUTO_VIDEO) {

                Button(
                    onClick = {
                        videoPicker.launch("video/*")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentColor
                    )
                ) {
                    Text(
                        "📂 ${stringResource(R.string.auto_edit_choose_video)}",
                        color = BackgroundColor
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (selectedVideo != null) {

                    Text(
                        "✓ Đã chọn video",
                        color = AccentColor,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                previewView.value = this
                                setVideoURI(selectedVideo)
                            }
                        },
                        update = { view ->
                            previewView.value = view
                        }
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        "PHÂN TÍCH VIDEO",
                        color = MainTextColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    if (videoInfo != null) {

                        InfoRow("Tên video", videoInfo.name)
                        InfoRow("Dung lượng", formatSize(videoInfo.size))
                        InfoRow(
                            "Thời lượng",
                            formatDuration(videoInfo.duration)
                        )
                        InfoRow(
                            "Độ phân giải",
                            "${videoInfo.width} × ${videoInfo.height}"
                        )
                        InfoRow(
                            "Tỷ lệ khung hình",
                            videoInfo.aspectRatio
                        )

                        Text(
                            if (videoInfo.isFullHD) {
                                "✓ Đạt mức Full HD 1080"
                            } else {
                                "⚠ Video thấp hơn Full HD 1080"
                            },
                            color = if (videoInfo.isFullHD) {
                                AccentColor
                            } else {
                                Color(0xFFFFC266)
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        HorizontalDivider(
                            color = Color(0xFF39465A)
                        )

                        Spacer(modifier = Modifier.height(18.dp))

                        Text(
                            "✂️ AUTO CUT – CẮT VIDEO",
                            color = AccentColor,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        if (durationSeconds > 1f) {

                            Text(
                                "Điểm bắt đầu: ${
                                    formatDuration(
                                        (trimStart * 1000).toLong()
                                    )
                                }",
                                color = MainTextColor
                            )

                            Slider(
                                value = trimStart.coerceIn(
                                    0f,
                                    durationSeconds - 1f
                                ),
                                onValueChange = {
                                    trimStart = it
                                    if (trimEnd <= it) {
                                        trimEnd = (it + 1f).coerceAtMost(
                                            durationSeconds
                                        )
                                    }
                                },
                                valueRange = 0f..(durationSeconds - 1f)
                            )

                            Text(
                                "Điểm kết thúc: ${
                                    formatDuration(
                                        (trimEnd * 1000).toLong()
                                    )
                                }",
                                color = MainTextColor
                            )

                            Slider(
                                value = trimEnd.coerceIn(
                                    trimStart + 1f,
                                    durationSeconds
                                ),
                                onValueChange = {
                                    trimEnd = it.coerceAtLeast(
                                        trimStart + 1f
                                    )
                                },
                                valueRange = (trimStart + 1f)..durationSeconds
                            )

                            Text(
                                "Độ dài đoạn giữ lại: ${
                                    formatDuration(
                                        ((trimEnd - trimStart) * 1000).toLong()
                                    )
                                }",
                                color = AccentColor,
                                fontSize = 13.sp
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            Button(
                                onClick = {
                                    val view = previewView.value
                                        ?: return@Button

                                    view.setOnPreparedListener {
                                        view.seekTo(
                                            (trimStart * 1000).toInt()
                                        )
                                        view.start()
                                    }

                                    view.setOnCompletionListener {
                                        previewStatus =
                                            "Đã phát hết đoạn chọn"
                                    }

                                    view.seekTo(
                                        (trimStart * 1000).toInt()
                                    )
                                    view.start()

                                    previewStatus =
                                        "Đang phát thử đoạn đã chọn"
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF426A91)
                                )
                            ) {
                                Text(
                                    "▶ PHÁT THỬ ĐOẠN ĐÃ CHỌN",
                                    color = Color.White
                                )
                            }

                            Text(
                                previewStatus,
                                color = SubTextColor,
                                fontSize = 12.sp
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Button(
                                onClick = {
                                    previewView.value?.pause()
                                    previewStatus = "Đã dừng phát thử"
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("⏸ DỪNG XEM THỬ")
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Button(
                                onClick = {
                                    if (isExporting) return@Button

                                    val startMs =
                                        (trimStart * 1000).toLong()

                                    val endMs =
                                        (trimEnd * 1000).toLong()

                                    if (endMs <= startMs) {
                                        exportStatus =
                                            "Khoảng cắt không hợp lệ."
                                        return@Button
                                    }

                                    try {
                                        val outputDir = File(
                                            context.getExternalFilesDir(null),
                                            "VATT-GPC/exports"
                                        )

                                        if (!outputDir.exists()) {
                                            runCatching { outputDir.mkdirs() }
                                        }

                                        if (!outputDir.exists()) {
                                            exportStatus =
                                                "${context.getString(R.string.export_dir_error_prefix)} ${outputDir.absolutePath}"
                                            return@Button
                                        }

                                        val outputFile = File(
                                            outputDir,
                                            "VATT_${System.currentTimeMillis()}.mp4"
                                        )

                                        val sourceUri = selectedVideo ?: return@Button; val mediaItem = MediaItem.Builder().setUri(sourceUri)
                                            .setClippingConfiguration(
                                                MediaItem.ClippingConfiguration
                                                    .Builder()
                                                    .setStartPositionMs(startMs)
                                                    .setEndPositionMs(endMs)
                                                    .build()
                                            )
                                            .build()

                                        val editedMediaItem =
                                            EditedMediaItem.Builder(mediaItem)
                                                .build()

                                        isExporting = true
                                        exportStatus =
                                            context.getString(R.string.export_in_progress)

                                        val transformer =
                                            Transformer.Builder(context)
                                                .addListener(
                                                    object : Transformer.Listener {

                                                        override fun onCompleted(
                                                            composition: Composition,
                                                            exportResult: ExportResult
                                                        ) {
                                                            isExporting = false
                                                            exportedPath =
                                                                outputFile.absolutePath
                                                            exportStatus =
                                                                "${context.getString(R.string.export_success_prefix)} ${outputFile.absolutePath}"
                                                        }

                                                        override fun onError(
                                                            composition: Composition,
                                                            exportResult: ExportResult,
                                                            exportException: ExportException
                                                        ) {
                                                            isExporting = false
                                                            exportStatus =
                                                                "${context.getString(R.string.export_error_prefix)} ${
                                                                    exportException.message ?: context.getString(R.string.export_error_unknown)
                                                                }"
                                                        }
                                                    }
                                                )
                                                .build()

                                        runCatching { transformer.start(editedMediaItem, outputFile.absolutePath) }.onFailure { error -> isExporting = false; exportStatus = "${context.getString(R.string.export_error_prefix)} ${error.message?: context.getString(R.string.export_error_unknown)}" }

                                    } catch (e: Exception) {
                                        isExporting = false
                                        exportStatus =
                                            "${context.getString(R.string.export_error_prefix)} ${e.message ?: context.getString(R.string.export_error_unknown)}"
                                    }
                                },
                                enabled = !isExporting,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AccentColor
                                )
                            ) {
                                Text(
                                    if (isExporting) {
                                        context.getString(R.string.export_in_progress)
                                    } else {
                                        "📤 XUẤT VIDEO ĐÃ CẮT"
                                    },
                                    color = BackgroundColor
                                )
                            }

                            if (exportStatus.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(12.dp))

                                Text(
                                    exportStatus,
                                    color = if (
                                        exportedPath.isNotEmpty()
                                    ) AccentColor else SubTextColor,
                                    fontSize = 13.sp
                                )
                            }

                            if (exportedPath.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    "Đường dẫn lưu:",
                                    color = SubTextColor,
                                    fontSize = 12.sp
                                )

                                Text(
                                    exportedPath,
                                    color = MainTextColor,
                                    fontSize = 11.sp
                                )
                            }

                        } else {
                            Text(
                                "Không đọc được thời lượng video.",
                                color = Color(0xFFFFC266)
                            )
                        }

                    } else {
                        Text(
                            "Không thể phân tích video.",
                            color = Color(0xFFFFC266)
                        )
                    }

                } else {
                    Text(
                        "Chưa có video được chọn.",
                        color = SubTextColor
                    )
                }

            } else {

                when (screen) {
                    AppScreen.AI_STUDIO -> {
                        InfoRow("AI Brain", "8 bộ não AI")
                        InfoRow("Chế độ", "Hybrid AI")
                        InfoRow("Kết nối", "Online + Offline")
                    }

                    AppScreen.TEMPLATE_STUDIO -> {
                        Text(
                            "Thư viện template sẽ được phát triển tại đây.",
                            color = SubTextColor
                        )
                    }

                    AppScreen.MY_PROJECTS -> {
                        Text(
                            "Danh sách dự án sẽ được phát triển tại đây.",
                            color = SubTextColor
                        )
                    }

                    else -> Unit
                }
            }
        }
    }
}
