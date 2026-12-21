package com.vatt.gpc.data

import android.content.Context
import com.vatt.gpc.model.EditAspectRatio
import com.vatt.gpc.model.EditClip
import com.vatt.gpc.model.EditPlan
import com.vatt.gpc.model.ProjectStatus
import com.vatt.gpc.model.SubtitleSegment
import com.vatt.gpc.model.VideoProject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

data class StoredProject(
    val project: VideoProject,
    val subtitles: List<SubtitleSegment> = emptyList(),
    val editPlan: EditPlan? = null,
    val updatedAtEpochMs: Long = 0L
)

class LocalProjectStore(context: Context) {
    private val projectsDir = File(context.filesDir, "projects")

    @Synchronized
    fun save(
        project: VideoProject,
        subtitles: List<SubtitleSegment> = emptyList(),
        editPlan: EditPlan? = null
    ): Boolean {
        val target = projectFile(project.id) ?: return false
        return try {
            if (!projectsDir.exists()) projectsDir.mkdirs()
            val root = JSONObject()
                .put("schemaVersion", SCHEMA_VERSION)
                .put("updatedAtEpochMs", System.currentTimeMillis())
                .put("project", projectToJson(project))
                .put("subtitles", subtitlesToJson(subtitles))
                .put("editPlan", editPlan?.let { editPlanToJson(it) } ?: JSONObject.NULL)
            writeAtomically(target, root.toString())
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun load(id: String): StoredProject? {
        val file = projectFile(id) ?: return null
        if (!file.isFile) return null
        return try {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            if (root.optInt("schemaVersion", -1) != SCHEMA_VERSION) return null
            val project = projectFromJson(root.getJSONObject("project"))
            if (project.id != id) return null
            StoredProject(
                project = project,
                subtitles = subtitlesFromJson(root.optJSONArray("subtitles")),
                editPlan = root.optJSONObject("editPlan")?.let { editPlanFromJson(it) },
                updatedAtEpochMs = root.optLong("updatedAtEpochMs", file.lastModified())
            )
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun list(): List<StoredProject> {
        val files = projectsDir.listFiles { file ->
            file.isFile && file.name.endsWith(".json")
        } ?: return emptyList()
        return files.mapNotNull { file ->
            load(file.name.removeSuffix(".json"))
        }.sortedByDescending { it.updatedAtEpochMs }
    }

    @Synchronized
    fun delete(id: String): Boolean {
        val file = projectFile(id) ?: return false
        return try {
            !file.exists() || file.delete()
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun rename(id: String, title: String): StoredProject? {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return null
        val stored = load(id) ?: return null
        val renamed = stored.copy(project = stored.project.copy(name = cleanTitle))
        return if (save(renamed.project, renamed.subtitles, renamed.editPlan)) {
            load(id)
        } else {
            null
        }
    }

    @Synchronized
    fun duplicate(id: String): StoredProject? {
        val stored = load(id) ?: return null
        val newId = UUID.randomUUID().toString()
        val copyName = "${stored.project.name} (bản sao)"
        val copiedProject = stored.project.copy(
            id = newId,
            name = copyName,
            status = ProjectStatus.DRAFT,
            progress = 0,
            createdAt = System.currentTimeMillis()
        )
        val copiedPlan = stored.editPlan?.copy(
            id = UUID.randomUUID().toString(),
            title = copyName,
            createdAtEpochMs = System.currentTimeMillis(),
            updatedAtEpochMs = System.currentTimeMillis()
        )
        return if (save(copiedProject, stored.subtitles, copiedPlan)) load(newId) else null
    }

    private fun projectFile(id: String): File? {
        if (!SAFE_ID.matches(id)) return null
        return try {
            val dir = projectsDir.canonicalFile
            val file = File(dir, "$id.json").canonicalFile
            if (file.parentFile == dir) file else null
        } catch (_: Exception) {
            null
        }
    }

    private fun writeAtomically(target: File, content: String): Boolean {
        val temp = File(target.parentFile, "${target.name}.tmp-${UUID.randomUUID()}")
        return try {
            FileOutputStream(temp).use { output ->
                output.write(content.toByteArray(Charsets.UTF_8))
                output.flush()
                output.fd.sync()
            }
            if (temp.renameTo(target)) {
                true
            } else {
                if (target.exists() && !target.delete()) {
                    false
                } else {
                    temp.renameTo(target)
                }
            }
        } catch (_: Exception) {
            false
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    private fun projectToJson(project: VideoProject): JSONObject = JSONObject()
        .put("id", project.id)
        .put("name", project.name)
        .put("sourceVideoPath", project.sourceVideoPath)
        .put("templateId", project.templateId)
        .put("outputPath", project.outputPath)
        .put("outputWidth", project.outputWidth)
        .put("outputHeight", project.outputHeight)
        .put("status", project.status.name)
        .put("progress", project.progress)
        .put("createdAt", project.createdAt)

    private fun projectFromJson(json: JSONObject): VideoProject = VideoProject(
        id = json.getString("id"),
        name = json.optString("name", "Dự án chưa đặt tên"),
        sourceVideoPath = json.optString("sourceVideoPath", ""),
        templateId = json.optString("templateId", ""),
        outputPath = json.optString("outputPath", ""),
        outputWidth = json.optInt("outputWidth", 1920),
        outputHeight = json.optInt("outputHeight", 1080),
        status = runCatching { ProjectStatus.valueOf(json.optString("status")) }
            .getOrDefault(ProjectStatus.DRAFT),
        progress = json.optInt("progress", 0).coerceIn(0, 100),
        createdAt = json.optLong("createdAt", 0L)
    )

    private fun subtitlesToJson(subtitles: List<SubtitleSegment>): JSONArray {
        val array = JSONArray()
        subtitles.forEach { segment ->
            array.put(
                JSONObject()
                    .put("id", segment.id)
                    .put("startMs", segment.startMs)
                    .put("endMs", segment.endMs)
                    .put("text", segment.text)
            )
        }
        return array
    }

    private fun subtitlesFromJson(array: JSONArray?): List<SubtitleSegment> {
        if (array == null) return emptyList()
        val result = mutableListOf<SubtitleSegment>()
        for (index in 0 until array.length()) {
            val json = array.optJSONObject(index) ?: continue
            try {
                result += SubtitleSegment(
                    id = json.optString("id", UUID.randomUUID().toString()),
                    startMs = json.getLong("startMs"),
                    endMs = json.getLong("endMs"),
                    text = json.optString("text", "")
                )
            } catch (_: Exception) {
                // Bỏ qua đoạn phụ đề hỏng, không làm hỏng cả dự án.
            }
        }
        return result
    }

    private fun editPlanToJson(plan: EditPlan): JSONObject {
        val clips = JSONArray()
        plan.clips.forEach { clip ->
            clips.put(
                JSONObject()
                    .put("id", clip.id)
                    .put("sourceUri", clip.sourceUri)
                    .put("startMs", clip.startMs)
                    .put("endMs", clip.endMs)
                    .put("speed", clip.speed.toDouble())
                    .put("volumeDb", clip.volumeDb.toDouble())
            )
        }
        return JSONObject()
            .put("id", plan.id)
            .put("title", plan.title)
            .put("clips", clips)
            .put("subtitles", subtitlesToJson(plan.subtitles))
            .put("aspectRatio", plan.aspectRatio.name)
            .put("outputWidth", plan.outputWidth)
            .put("outputHeight", plan.outputHeight)
            .put("templateId", plan.templateId ?: JSONObject.NULL)
            .put("createdAtEpochMs", plan.createdAtEpochMs)
            .put("updatedAtEpochMs", plan.updatedAtEpochMs)
    }

    private fun editPlanFromJson(json: JSONObject): EditPlan? = try {
        val clipsArray = json.getJSONArray("clips")
        val clips = mutableListOf<EditClip>()
        for (index in 0 until clipsArray.length()) {
            val clip = clipsArray.getJSONObject(index)
            clips += EditClip(
                id = clip.optString("id", UUID.randomUUID().toString()),
                sourceUri = clip.getString("sourceUri"),
                startMs = clip.getLong("startMs"),
                endMs = clip.getLong("endMs"),
                speed = clip.optDouble("speed", 1.0).toFloat(),
                volumeDb = clip.optDouble("volumeDb", 0.0).toFloat()
            )
        }
        EditPlan(
            id = json.optString("id", UUID.randomUUID().toString()),
            title = json.getString("title"),
            clips = clips,
            subtitles = subtitlesFromJson(json.optJSONArray("subtitles")),
            aspectRatio = runCatching { EditAspectRatio.valueOf(json.optString("aspectRatio")) }
                .getOrDefault(EditAspectRatio.PORTRAIT_9_16),
            outputWidth = json.optInt("outputWidth", 1080),
            outputHeight = json.optInt("outputHeight", 1920),
            templateId = if (json.isNull("templateId")) null else json.optString("templateId"),
            createdAtEpochMs = json.optLong("createdAtEpochMs", 0L),
            updatedAtEpochMs = json.optLong("updatedAtEpochMs", 0L)
        )
    } catch (_: Exception) {
        null
    }

    companion object {
        const val SCHEMA_VERSION = 1
        private val SAFE_ID = Regex("[A-Za-z0-9_-]{1,80}")
    }
}
