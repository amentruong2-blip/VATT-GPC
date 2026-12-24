package com.vatt.gpc.ui.subtitle

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember;import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext;import androidx.compose.ui.res.stringResource;import com.vatt.gpc.R
import androidx.compose.ui.unit.dp
import com.vatt.gpc.model.SubtitleEditorState
import com.vatt.gpc.model.SubtitleValidator

@Composable
fun SubtitleEditorRoute(
    state: SubtitleEditorState,
    onStateChange: (SubtitleEditorState) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var status by rememberSaveable { mutableStateOf("") }

    fun sourceName(uri: Uri): String {
        var name = "phu-de.srt"
        runCatching { context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index)?.takeIf { it.isNotBlank() }?.let { name = it }
            }
        }
        }; return name
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val content = context.contentResolver.openInputStream(uri)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                ?: throw IllegalStateException(context.getString(R.string.subtitle_route_read_failed))
            val imported = state.importSrt(content, sourceName(uri))
            onStateChange(imported)
            val issues = SubtitleValidator.validate(imported.segments)
            status = if (issues.isEmpty()) {
                context.getString(R.string.subtitle_route_import_success, imported.segmentCount)
            } else {
                context.getString(R.string.subtitle_route_import_warnings, imported.segmentCount, issues.size)
            }
        } catch (error: Exception) {
            status = context.getString(R.string.subtitle_route_import_error, error.message ?: error.javaClass.simpleName)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-subrip")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            context.contentResolver.openOutputStream(uri, "wt")
                ?.bufferedWriter(Charsets.UTF_8)
                ?.use { it.write(state.exportSrt()) }
                ?: throw IllegalStateException(context.getString(R.string.subtitle_route_write_failed))
            onStateChange(state.markSaved())
            status = "Đã xuất ${state.segmentCount} đoạn phụ đề."
        } catch (error: Exception) {
            status = context.getString(R.string.subtitle_route_export_error, error.message ?: error.javaClass.simpleName)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        TextButton(onClick = onBack) { Text("← " + stringResource(R.string.common_back)) }
        if (status.isNotBlank()) {
            Text(text = status, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
        SubtitleEditorScreen(
            state = state,
            onStateChange = onStateChange,
            modifier = Modifier.weight(1f),
            onImportRequested = { importLauncher.launch(arrayOf("application/x-subrip", "text/plain", "*/*")) },
            onExportRequested = { exportLauncher.launch(state.sourceName ?: "phu-de.srt") }
        )
    }
}
