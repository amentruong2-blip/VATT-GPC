package com.vatt.gpc.ui.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration; import androidx.compose.ui.platform.LocalContext; import android.graphics.Bitmap; import android.media.MediaMetadataRetriever; import android.net.Uri; import androidx.compose.foundation.Image; import androidx.compose.runtime.LaunchedEffect; import androidx.compose.ui.graphics.asImageBitmap; import androidx.compose.ui.layout.ContentScale; import kotlinx.coroutines.Dispatchers; import kotlinx.coroutines.withContext;import androidx.compose.ui.res.stringResource;import com.vatt.gpc.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vatt.gpc.data.LocalProjectStore
import com.vatt.gpc.data.StoredProject
import com.vatt.gpc.ui.theme.VattBackground
import com.vatt.gpc.ui.theme.VattCard
import com.vatt.gpc.ui.theme.VattError
import com.vatt.gpc.ui.theme.VattPrimary
import com.vatt.gpc.ui.theme.VattSecondary
import com.vatt.gpc.ui.theme.VattSuccess
import com.vatt.gpc.ui.theme.VattTextPrimary
import com.vatt.gpc.ui.theme.VattTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MyProjectsScreen(
    onBack: () -> Unit,
    onOpenProject: (StoredProject) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val store = remember { LocalProjectStore(context.applicationContext) }
    var projects by remember { mutableStateOf(store.list()) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<StoredProject?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<StoredProject?>(null) }

    fun reload() {
        projects = store.list()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VattBackground)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack) {
            Text("← " + stringResource(R.string.common_back), color = VattSecondary)
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_projects),
                    color = VattTextPrimary,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${projects.size} dự án đã lưu trên máy",
                    color = VattTextSecondary,
                    fontSize = 14.sp
                )
            }
            OutlinedButton(onClick = {
                reload()
                status = "Đã tải lại danh sách dự án."
                error = ""
            }) {
                Text(stringResource(R.string.diagnostics_refresh))
            }
        }

        if (error.isNotBlank()) {
            Text(error, color = VattError, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        if (status.isNotBlank()) {
            Text(status, color = VattSuccess, fontSize = 14.sp)
        }

        if (projects.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = VattCard)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = stringResource(R.string.projects_empty),
                        color = VattTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Dự án bạn lưu sẽ xuất hiện tại đây. Hiện chưa có dữ liệu dự án trên máy.",
                        color = VattTextSecondary,
                        fontSize = 14.sp
                    )
                }
            }
        } else {
            projects.forEach { stored ->
                ProjectCard(
                    stored = stored,
                    onOpen = { onOpenProject(stored) },
                    onRename = {
                        renameTarget = stored
                        renameText = stored.project.name
                    },
                    onDuplicate = {
                        val duplicated = store.duplicate(stored.project.id)
                        if (duplicated != null) {
                            error = ""
                            status = "Đã nhân bản dự án \"${duplicated.project.name}\"."
                        } else {
                            status = ""
                            error = "Không nhân bản được dự án \"${stored.project.name}\"."
                        }
                        reload()
                    },
                    onDelete = { deleteTarget = stored }
                )
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.projects_rename)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text(stringResource(R.string.projects_rename_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val renamed = store.rename(target.project.id, renameText)
                        if (renamed != null) {
                            error = ""
                            status = "Đã đổi tên dự án thành \"${renamed.project.name}\"."
                        } else {
                            status = ""
                            error = "Không đổi tên được dự án. Tên không được để trống."
                        }
                        renameTarget = null
                        reload()
                    }
                ) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.projects_delete)) },
            text = {
                Text(
                    "Dự án \"${target.project.name}\" sẽ bị xóa khỏi máy. Hành động này không hoàn tác được."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val deleted = store.delete(target.project.id)
                        if (deleted) {
                            error = ""
                            status = "Đã xóa dự án \"${target.project.name}\"."
                        } else {
                            status = ""
                            error = "Không xóa được dự án \"${target.project.name}\"."
                        }
                        deleteTarget = null
                        reload()
                    }
                ) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
}

@Composable
private fun ProjectCard(
    stored: StoredProject,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val project = stored.project; val thumbnailContext = LocalContext.current; var thumbnail by remember(project.id, project.outputPath, project.sourceVideoPath) { mutableStateOf<Bitmap?>(null) }; LaunchedEffect(project.id, project.outputPath, project.sourceVideoPath) { thumbnail = withContext(Dispatchers.IO) { listOf(project.outputPath, project.sourceVideoPath).filter { it.isNotBlank() }.firstNotNullOfOrNull { path -> runCatching { val retriever = MediaMetadataRetriever(); try { if (path.startsWith("content://") || path.startsWith("file://")) retriever.setDataSource(thumbnailContext, Uri.parse(path)) else retriever.setDataSource(path); retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) } finally { runCatching { retriever.release() } } }.getOrNull() } } }
    val durationText = stored.editPlan?.let { plan ->
        val seconds = plan.estimatedDurationMs / 1000L
        "%d:%02d".format(seconds / 60, seconds % 60)
    } ?: "Chưa có kế hoạch dựng"
    val updatedText = if (stored.updatedAtEpochMs > 0L) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("vi", "VN"))
            .format(Date(stored.updatedAtEpochMs))
    } else {
        "Chưa rõ"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = VattCard)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (thumbnail != null) { Image(bitmap = thumbnail!!.asImageBitmap(), contentDescription = project.name, modifier = Modifier.fillMaxWidth().height(160.dp), contentScale = ContentScale.Crop) }; Text(text = project.name.ifBlank { "Dự án chưa đặt tên" },
                color = VattTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Trạng thái: ${project.status.name} · Tiến độ ${project.progress}%",
                color = VattPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Thời lượng kế hoạch: $durationText",
                color = VattTextSecondary,
                fontSize = 14.sp
            )
            Text(
                text = "Độ phân giải xuất: ${project.outputWidth}x${project.outputHeight}",
                color = VattTextSecondary,
                fontSize = 14.sp
            )
            Text(
                text = "Phụ đề: ${stored.subtitles.size} đoạn · Cập nhật: $updatedText",
                color = VattTextSecondary,
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onOpen, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.projects_open))
                }
                OutlinedButton(onClick = onRename, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.projects_rename))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onDuplicate, modifier = Modifier.weight(1f)) {
                    Text("Nhân bản")
                }
                OutlinedButton(onClick = onDelete, modifier = Modifier.weight(1f)) {
                    Text("Xóa", color = VattError)
                }
            }
        }
    }
}
