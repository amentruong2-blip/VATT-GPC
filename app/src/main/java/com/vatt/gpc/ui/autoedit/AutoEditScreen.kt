package com.vatt.gpc.ui.autoedit

import android.content.Intent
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vatt.gpc.model.EditAspectRatio
import com.vatt.gpc.model.SubtitleSegment
import com.vatt.gpc.video.AutoEditPipeline
import java.io.File

@Composable
fun AutoEditScreen(
    subtitles: List<SubtitleSegment> = emptyList(),
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val pipeline = remember { AutoEditPipeline(context.applicationContext) }
    var selectedVideo by remember { mutableStateOf<Uri?>(null) }
    var title by remember { mutableStateOf("Video Auto Edit") }
    var aspectRatio by remember { mutableStateOf(EditAspectRatio.PORTRAIT_9_16) }
    var isRunning by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("Chọn video để AI phân tích và dựng tự động.") }
    var resultPath by remember { mutableStateOf("") }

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
            status = "Đã chọn video. Bấm Auto Edit để bắt đầu."
        }
    }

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
                pipeline.run(
                    sourceUri = uri,
                    title = title.ifBlank { "Video Auto Edit" },
                    aspectRatio = aspectRatio,
                    subtitles = subtitles,
                    outputFile = outputFile,
                    onProgress = { message, percent ->
                        status = message
                        progress = percent
                    },
                    onCompleted = { result ->
                        isRunning = false
                        progress = 100
                        resultPath = result.outputFile.absolutePath
                        status = "Hoàn tất: ${result.editPlan.clips.size} clip, " +
                            "${result.editPlan.estimatedDurationMs / 1000}s, " +
                            "${result.renderPlan.outputWidth}x${result.renderPlan.outputHeight}."
                    },
                    onError = { message ->
                        isRunning = false
                        status = "Lỗi Auto Edit: $message"
                    }
                )
            },
            enabled = selectedVideo != null && !isRunning,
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

        Text(status)
        if (resultPath.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text("File xuất:")
            Text(resultPath)
        }
    }
}
