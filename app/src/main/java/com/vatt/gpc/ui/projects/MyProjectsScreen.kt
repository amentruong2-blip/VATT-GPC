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
import androidx.compose.foundation.ScrollState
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
import androidx.compose.runtime.remember;import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration; import androidx.compose.ui.platform.LocalContext; import android.graphics.Bitmap; import android.graphics.BitmapFactory; import java.io.File; import java.io.FileOutputStream; import android.util.LruCache; import android.media.MediaMetadataRetriever; import android.net.Uri; import androidx.compose.foundation.Image; import androidx.compose.runtime.LaunchedEffect; import androidx.compose.ui.graphics.asImageBitmap; import androidx.compose.ui.layout.ContentScale; import kotlinx.coroutines.Dispatchers; import kotlinx.coroutines.withContext;import androidx.compose.ui.res.stringResource;import com.vatt.gpc.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vatt.gpc.R;import androidx.compose.ui.res.stringResource;import com.vatt.gpc.data.LocalProjectStore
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

private object ProjectThumbnailDiskCache { private const val MAX_CACHE_BYTES = 48L * 1024L * 1024L; fun trim(dir: java.io.File, maxBytes: Long) { if (!dir.isDirectory) return; var total = dir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L; dir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() }?.forEach { file -> if (total > maxBytes) { val size = file.length(); if (file.delete()) total -= size } } } private fun file(context: android.content.Context, key: String): File = File(File(context.cacheDir, "project-thumbnails").apply { mkdirs() }, key.hashCode().toString() + ".jpg"); fun load(context: android.content.Context, key: String): Bitmap? = runCatching { val f = file(context, key); if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null }.getOrNull(); fun save(context: android.content.Context, key: String, bitmap: Bitmap) { runCatching { val f = file(context, key); FileOutputStream(f).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }; f.parentFile?.let { trim(it, MAX_CACHE_BYTES) } } } }; private object ProjectThumbnailCache { val cache = object : LruCache<String, Bitmap>(12 * 1024) { override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024 } }; private fun projectText(key: String, languageTag: String): String { val lang = languageTag.lowercase().substringBefore('-').substringBefore('_'); val table = mapOf("saved" to mapOf("vi" to "dự án đã lưu", "en" to "saved projects", "hi" to "सहेजे गए प्रोजेक्ट", "zh" to "个已保存项目", "es" to "proyectos guardados", "ja" to "件の保存済みプロジェクト", "ko" to "개의 저장된 프로젝트", "ar" to "مشروع محفوظ"), "refresh" to mapOf("vi" to "Đã tải lại danh sách dự án.", "en" to "Project list refreshed.", "hi" to "प्रोजेक्ट सूची रीफ़्रेश हो गई।", "zh" to "项目列表已刷新。", "es" to "Lista de proyectos actualizada.", "ja" to "プロジェクト一覧を更新しました。", "ko" to "프로젝트 목록을 새로고침했습니다.", "ar" to "تم تحديث قائمة المشاريع."), "unknown" to mapOf("vi" to "Chưa rõ", "en" to "Unknown", "hi" to "अज्ञात", "zh" to "未知", "es" to "Desconocido", "ja" to "不明", "ko" to "알 수 없음", "ar" to "غير معروف"), "duplicate" to mapOf("vi" to "Nhân bản", "en" to "Duplicate", "hi" to "डुप्लिकेट", "zh" to "复制", "es" to "Duplicar", "ja" to "複製", "ko" to "복제", "ar" to "تكرار"), "status" to mapOf("vi" to "Trạng thái", "en" to "Status", "hi" to "स्थिति", "zh" to "状态", "es" to "Estado", "ja" to "状態", "ko" to "상태", "ar" to "الحالة"), "progress" to mapOf("vi" to "Tiến độ", "en" to "Progress", "hi" to "प्रगति", "zh" to "进度", "es" to "Progreso", "ja" to "進捗", "ko" to "진행률", "ar" to "التقدم"), "duration" to mapOf("vi" to "Thời lượng", "en" to "Duration", "hi" to "अवधि", "zh" to "时长", "es" to "Duración", "ja" to "長さ", "ko" to "길이", "ar" to "المدة"), "resolution" to mapOf("vi" to "Độ phân giải", "en" to "Resolution", "hi" to "रिज़ॉल्यूशन", "zh" to "分辨率", "es" to "Resolución", "ja" to "解像度", "ko" to "해상도", "ar" to "الدقة"), "subtitles" to mapOf("vi" to "phụ đề", "en" to "subtitles", "hi" to "उपशीर्षक", "zh" to "条字幕", "es" to "subtítulos", "ja" to "件の字幕", "ko" to "개의 자막", "ar" to "ترجمة"), "count" to mapOf("vi" to "{count} dự án đã lưu", "en" to "{count} saved projects", "hi" to "{count} सहेजे गए प्रोजेक्ट", "zh" to "{count} 个已保存项目", "es" to "{count} proyectos guardados", "ja" to "{count} 件の保存済みプロジェクト", "ko" to "{count}개의 저장된 프로젝트", "ar" to "{count} مشروع محفوظ"), "empty_detail" to mapOf("vi" to "Hãy tạo video đầu tiên để bắt đầu.", "en" to "Create your first video to get started.", "hi" to "शुरू करने के लिए अपना पहला वीडियो बनाएं।", "zh" to "创建您的第一个视频以开始。", "es" to "Crea tu primer video para empezar.", "ja" to "最初の動画を作成して始めましょう。", "ko" to "첫 동영상을 만들어 시작하세요.", "ar" to "أنشئ أول فيديو لك للبدء."), "duplicate_ok" to mapOf("vi" to "Đã nhân bản dự án {name}.", "en" to "Duplicated project {name}.", "hi" to "प्रोजेक्ट {name} की प्रतिलिपि बनाई गई।", "zh" to "已复制项目 {name}。", "es" to "Proyecto {name} duplicado.", "ja" to "プロジェクト {name} を複製しました。", "ko" to "프로젝트 {name}을(를) 복제했습니다.", "ar" to "تم تكرار المشروع {name}."), "duplicate_fail" to mapOf("vi" to "Không nhân bản được dự án {name}.", "en" to "Could not duplicate project {name}.", "hi" to "प्रोजेक्ट {name} की प्रतिलिपि नहीं बन सकी।", "zh" to "无法复制项目 {name}。", "es" to "No se pudo duplicar el proyecto {name}.", "ja" to "プロジェクト {name} を複製できませんでした。", "ko" to "프로젝트 {name}을(를) 복제할 수 없습니다.", "ar" to "تعذر تكرار المشروع {name}."), "rename_ok" to mapOf("vi" to "Đã đổi tên dự án thành {name}.", "en" to "Renamed project to {name}.", "hi" to "प्रोजेक्ट का नाम बदलकर {name} किया गया।", "zh" to "项目已重命名为 {name}。", "es" to "Proyecto renombrado a {name}.", "ja" to "プロジェクト名を {name} に変更しました。", "ko" to "프로젝트 이름을 {name}(으)로 변경했습니다.", "ar" to "تمت إعادة تسمية المشروع إلى {name}."), "rename_fail" to mapOf("vi" to "Không đổi được tên dự án.", "en" to "Could not rename project.", "hi" to "प्रोजेक्ट का नाम नहीं बदला जा सका।", "zh" to "无法重命名项目。", "es" to "No se pudo renombrar el proyecto.", "ja" to "プロジェクト名を変更できませんでした。", "ko" to "프로젝트 이름을 변경할 수 없습니다.", "ar" to "تعذرت إعادة تسمية المشروع."), "delete_ok" to mapOf("vi" to "Đã xóa dự án {name}.", "en" to "Deleted project {name}.", "hi" to "प्रोजेक्ट {name} हटाया गया।", "zh" to "已删除项目 {name}。", "es" to "Proyecto {name} eliminado.", "ja" to "プロジェクト {name} を削除しました。", "ko" to "프로젝트 {name}을(를) 삭제했습니다.", "ar" to "تم حذف المشروع {name}."), "delete_fail" to mapOf("vi" to "Không xóa được dự án {name}.", "en" to "Could not delete project {name}.", "hi" to "प्रोजेक्ट {name} हटाया नहीं जा सका।", "zh" to "无法删除项目 {name}。", "es" to "No se pudo eliminar el proyecto {name}.", "ja" to "プロジェクト {name} を削除できませんでした。", "ko" to "프로젝트 {name}을(를) 삭제할 수 없습니다.", "ar" to "تعذر حذف المشروع {name}."), "updated" to mapOf("vi" to "Cập nhật", "en" to "Updated", "hi" to "अपडेट किया गया", "zh" to "更新于", "es" to "Actualizado", "ja" to "更新", "ko" to "업데이트", "ar" to "آخر تحديث"), "delete_confirm" to mapOf("vi" to "Dự án \"{name}\" sẽ bị xóa khỏi máy. Hành động này không thể hoàn tác.", "en" to "Project \"{name}\" will be deleted from this device. This cannot be undone.", "hi" to "प्रोजेक्ट \"{name}\" इस डिवाइस से हटा दिया जाएगा। इसे पूर्ववत नहीं किया जा सकता।", "zh" to "项目“{name}”将从此设备删除，无法撤销。", "es" to "El proyecto \"{name}\" se eliminará de este dispositivo. No se puede deshacer.", "ja" to "プロジェクト「{name}」はこの端末から削除されます。元に戻せません。", "ko" to "프로젝트 \"{name}\"이(가) 이 기기에서 삭제됩니다. 되돌릴 수 없습니다.", "ar" to "سيتم حذف المشروع \"{name}\" من هذا الجهاز. لا يمكن التراجع."), "no_plan" to mapOf("vi" to "Chưa có kế hoạch dựng", "en" to "No edit plan yet", "hi" to "अभी कोई संपादन योजना नहीं", "zh" to "尚无编辑计划", "es" to "Aún no hay plan de edición", "ja" to "編集プランはまだありません", "ko" to "아직 편집 계획이 없습니다", "ar" to "لا توجد خطة تحرير بعد"), "untitled" to mapOf("vi" to "Dự án chưa đặt tên", "en" to "Untitled project", "hi" to "बिना शीर्षक वाला प्रोजेक्ट", "zh" to "未命名项目", "es" to "Proyecto sin título", "ja" to "無題のプロジェクト", "ko" to "제목 없는 프로젝트", "ar" to "مشروع بلا عنوان"), "plan_duration" to mapOf("vi" to "Thời lượng kế hoạch", "en" to "Planned duration", "hi" to "नियोजित अवधि", "zh" to "计划时长", "es" to "Duración prevista", "ja" to "予定時間", "ko" to "예상 길이", "ar" to "المدة المخططة"), "progress_label" to mapOf("vi" to "Tiến độ", "en" to "Progress", "hi" to "प्रगति", "zh" to "进度", "es" to "Progreso", "ja" to "進捗", "ko" to "진행률", "ar" to "التقدم"), "export_resolution" to mapOf("vi" to "Độ phân giải xuất", "en" to "Export resolution", "hi" to "निर्यात रिज़ॉल्यूशन", "zh" to "导出分辨率", "es" to "Resolución de exportación", "ja" to "書き出し解像度", "ko" to "내보내기 해상도", "ar" to "دقة التصدير"), "subtitle_count" to mapOf("vi" to "Phụ đề: {count} đoạn", "en" to "Subtitles: {count} segments", "hi" to "उपशीर्षक: {count} खंड", "zh" to "字幕：{count} 段", "es" to "Subtítulos: {count} segmentos", "ja" to "字幕：{count} セグメント", "ko" to "자막: {count}개 구간", "ar" to "الترجمات: {count} مقطع")); return table[key]?.get(lang) ?: table[key]?.get("en") ?: key }; private fun projectStatusText(status: String, lang: String): String { val t = mapOf("DRAFT" to listOf("Bản nháp","Draft","मसौदा","草稿","Borrador","下書き","초안","مسودة"), "ANALYZING" to listOf("Đang phân tích","Analyzing","विश्लेषण जारी","分析中","Analizando","解析中","분석 중","جارٍ التحليل"), "EDITING" to listOf("Đang dựng","Editing","संपादन जारी","编辑中","Editando","編集中","편집 중","جارٍ التحرير"), "REVIEWING" to listOf("Đang kiểm tra","Reviewing","समीक्षा जारी","审核中","Revisando","確認中","검토 중","جارٍ المراجعة"), "EXPORTING" to listOf("Đang xuất","Exporting","निर्यात जारी","导出中","Exportando","書き出し中","내보내는 중","جارٍ التصدير"), "COMPLETED" to listOf("Hoàn tất","Completed","पूर्ण","已完成","Completado","完了","완료","اكتمل"), "FAILED" to listOf("Thất bại","Failed","विफल","失败","Fallido","失敗","실패","فشل")); val i = listOf("vi","en","hi","zh","es","ja","ko","ar").indexOf(lang).let { if (it < 0) 1 else it }; return t[status]?.getOrNull(i) ?: status }; @Composable fun MyProjectsScreen(
    onBack: () -> Unit,
    onOpenProject: (StoredProject) -> Unit,
    modifier: Modifier = Modifier
) {
    val projectLocale = LocalConfiguration.current.locales[0] ?: Locale.getDefault(); val languageTag = projectLocale.toLanguageTag(); val context = LocalContext.current
    val store = remember { LocalProjectStore(context.applicationContext) }
    var projects by remember { mutableStateOf(store.list()) }
    var status by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<StoredProject?>(null) }
    var renameText by rememberSaveable { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<StoredProject?>(null) }

    fun reload() {
        projects = store.list()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VattBackground)
            .verticalScroll(rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) })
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
                    text = projectText("count", languageTag).replace("{count}", projects.size.toString()),
                    color = VattTextSecondary,
                    fontSize = 14.sp
                )
            }
            OutlinedButton(onClick = {
                reload()
                status = projectText("refresh", languageTag)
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
                        text = projectText("empty_detail", languageTag),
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
                            status = projectText("duplicate_ok", languageTag).replace("{name}", duplicated.project.name)
                        } else {
                            status = ""
                            error = projectText("duplicate_fail", languageTag).replace("{name}", stored.project.name)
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
                            status = projectText("rename_ok", languageTag).replace("{name}", renamed.project.name)
                        } else {
                            status = ""
                            error = projectText("rename_fail", languageTag)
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
                    projectText("delete_confirm", languageTag).replace("{name}", target.project.name)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val deleted = store.delete(target.project.id)
                        if (deleted) {
                            error = ""
                            status = projectText("delete_ok", languageTag).replace("{name}", target.project.name)
                        } else {
                            status = ""
                            error = projectText("delete_fail", languageTag).replace("{name}", target.project.name)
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
    val projectLocale = LocalConfiguration.current.locales[0] ?: Locale.getDefault(); val languageTag = projectLocale.toLanguageTag(); val project = stored.project; val thumbnailContext = LocalContext.current; var thumbnail by remember(project.id, project.outputPath, project.sourceVideoPath) { mutableStateOf<Bitmap?>(ProjectThumbnailCache.cache.get(project.id + "|" + project.outputPath + "|" + project.sourceVideoPath)) }; LaunchedEffect(project.id, project.outputPath, project.sourceVideoPath) { thumbnail = withContext(Dispatchers.IO) { ProjectThumbnailDiskCache.load(thumbnailContext, project.id + "|" + project.outputPath + "|" + project.sourceVideoPath) ?: listOf(project.outputPath, project.sourceVideoPath).filter { it.isNotBlank() }.firstNotNullOfOrNull { path -> runCatching { val retriever = MediaMetadataRetriever(); try { if (path.startsWith("content://") || path.startsWith("file://")) retriever.setDataSource(thumbnailContext, Uri.parse(path)) else retriever.setDataSource(path); retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) } finally { runCatching { retriever.release() } } }.getOrNull()?.let { bmp -> val scaled = if (bmp.width > 640) Bitmap.createScaledBitmap(bmp, 640, (bmp.height * 640f / bmp.width).toInt().coerceAtLeast(1), true) else bmp; ProjectThumbnailCache.cache.put(project.id + "|" + project.outputPath + "|" + project.sourceVideoPath, scaled); ProjectThumbnailDiskCache.save(thumbnailContext, project.id + "|" + project.outputPath + "|" + project.sourceVideoPath, scaled); scaled } } } }
    val durationText = stored.editPlan?.let { plan ->
        val seconds = plan.estimatedDurationMs / 1000L
        "%d:%02d".format(seconds / 60, seconds % 60)
    } ?: projectText("no_plan", languageTag)
    val updatedText = if (stored.updatedAtEpochMs > 0L) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", projectLocale)
            .format(Date(stored.updatedAtEpochMs))
    } else {
        projectText("unknown", languageTag)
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
            if (thumbnail != null) { Image(bitmap = thumbnail!!.asImageBitmap(), contentDescription = project.name, modifier = Modifier.fillMaxWidth().height(160.dp), contentScale = ContentScale.Crop) } else { Text(projectText("unknown", languageTag)) }; Text(text = project.name.ifBlank { projectText("untitled", languageTag) },
                color = VattTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${projectText("status", languageTag)}: ${projectStatusText(project.status.name, languageTag)} · ${projectText("progress", languageTag)} ${project.progress}%",
                color = VattPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${projectText("plan_duration", languageTag)}: $durationText",
                color = VattTextSecondary,
                fontSize = 14.sp
            )
            Text(
                text = "${projectText("export_resolution", languageTag)}: ${project.outputWidth}x${project.outputHeight}",
                color = VattTextSecondary,
                fontSize = 14.sp
            )
            Text(
                text = "${projectText("subtitle_count", languageTag).replace("{count}", stored.subtitles.size.toString())} · ${projectText("updated", languageTag)}: $updatedText",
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
                    Text(projectText("duplicate", languageTag))
                }
                OutlinedButton(onClick = onDelete, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_delete), color = VattError)
                }
            }
        }
    }
}
