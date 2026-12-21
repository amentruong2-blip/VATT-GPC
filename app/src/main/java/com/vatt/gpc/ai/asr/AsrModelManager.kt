package com.vatt.gpc.ai.asr

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream

/**
 * Manifest của một gói model ASR tải riêng.
 * [sha256] và [sizeBytes] là checksum/dung lượng của file zip tải về.
 */
data class AsrModelManifest(
    val id: String,
    val version: String,
    val downloadUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val requiredFiles: List<String>
) {
    init {
        require(SAFE_NAME.matches(id)) { "id model không an toàn." }
        require(SAFE_NAME.matches(version)) { "version model không an toàn." }
        require(downloadUrl.startsWith("https://")) { "URL tải model phải dùng HTTPS." }
        require(SHA256_HEX.matches(sha256)) { "sha256 phải gồm 64 ký tự hex." }
        require(sizeBytes > 0L) { "sizeBytes phải lớn hơn 0." }
        require(requiredFiles.isNotEmpty()) { "requiredFiles không được rỗng." }
        requiredFiles.forEach { path ->
            require(path.isNotBlank() && !File(path).isAbsolute && !path.split('/', '\\').contains("..")) {
                "Đường dẫn file model không an toàn: $path"
            }
        }
    }

    private companion object {
        val SAFE_NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,79}")
        val SHA256_HEX = Regex("[0-9a-fA-F]{64}")
    }
}

sealed interface AsrModelStatus {
    data object NotInstalled : AsrModelStatus
    data class Installed(val directory: File, val totalSizeBytes: Long) : AsrModelStatus
    data class Corrupt(val directory: File, val reason: String) : AsrModelStatus
}

/**
 * Quản lý model ASR tại filesDir/models/asr/<id>-<version>.
 * Tải/cài đặt là thao tác chặn luồng, phải gọi ngoài main thread.
 */
class AsrModelManager(private val filesDir: File) {
    constructor(context: Context) : this(context.applicationContext.filesDir)

    fun modelDirectory(manifest: AsrModelManifest): File =
        File(filesDir, "models/asr/${manifest.id}-${manifest.version}")

    fun status(manifest: AsrModelManifest): AsrModelStatus {
        val directory = modelDirectory(manifest)
        if (!directory.isDirectory) return AsrModelStatus.NotInstalled
        val marker = File(directory, MARKER_FILE)
        val installedSha = runCatching { marker.readText(Charsets.UTF_8).trim() }.getOrNull()
        if (!installedSha.equals(manifest.sha256, ignoreCase = true)) {
            return AsrModelStatus.Corrupt(directory, "Checksum model đã cài không khớp manifest.")
        }
        val missing = manifest.requiredFiles.firstOrNull { relativePath ->
            val file = safeChild(directory, relativePath)
            file == null || !file.isFile || file.length() <= 0L
        }
        if (missing != null) {
            return AsrModelStatus.Corrupt(directory, "Thiếu hoặc rỗng file model bắt buộc: $missing")
        }
        val totalSize = directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return AsrModelStatus.Installed(directory, totalSize)
    }

    fun isInstalled(manifest: AsrModelManifest): Boolean =
        status(manifest) is AsrModelStatus.Installed

    fun modelDirectory(descriptor: AsrModelDescriptor): File =
        File(filesDir, "models/asr/${descriptor.id}")

    /**
     * Tải archive tar.bz2 của descriptor qua HTTPS, giới hạn 200 MB, rồi cài model.
     * Nếu archiveSha256 khác null thì bắt buộc khớp; nếu null thì bỏ qua xác thực
     * và ghi rõ checksumStatus=unverified-null trong marker.
     * onProgress nhận 0-100 khi tải và 101-200 khi giải nén theo byte đã ghi.
     */
    fun install(
        descriptor: AsrModelDescriptor,
        onProgress: (Int) -> Unit = {}
    ): Result<File> {
        var connection: HttpURLConnection? = null
        val targetDirectory = modelDirectory(descriptor)
        val parentDirectory = targetDirectory.parentFile
            ?: return Result.failure(IOException("Không xác định được thư mục model ASR."))
        val stagingDirectory = File(parentDirectory, ".${descriptor.id}.installing")
        val archiveFile = File(parentDirectory, ".${descriptor.id}.tar.bz2.download")
        return try {
            val url = URL(descriptor.archiveUrl)
            require(url.protocol.equals("https", ignoreCase = true)) {
                "Chỉ tải model ASR qua HTTPS."
            }
            if (!parentDirectory.exists() && !parentDirectory.mkdirs()) {
                throw IOException("Không tạo được thư mục chứa model ASR.")
            }
            stagingDirectory.deleteRecursively()
            archiveFile.delete()
            val openedConnection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/x-bzip2, application/octet-stream")
            }
            connection = openedConnection
            if (openedConnection.responseCode !in 200..299) {
                throw IOException("Tải model ASR thất bại: HTTP ${openedConnection.responseCode}")
            }
            if (!openedConnection.url.protocol.equals("https", ignoreCase = true)) {
                throw IOException("Máy chủ chuyển hướng tải model ASR sang kết nối không phải HTTPS.")
            }
            val totalBytes = openedConnection.contentLengthLong
            if (totalBytes > MAX_ARCHIVE_BYTES) {
                throw IOException("Archive model ASR vượt giới hạn 200 MB.")
            }
            var downloadedBytes = 0L
            var lastProgress = -1
            openedConnection.inputStream.buffered().use { input ->
                FileOutputStream(archiveFile).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        downloadedBytes += read
                        if (downloadedBytes > MAX_ARCHIVE_BYTES) {
                            throw IOException("Archive model ASR vượt giới hạn 200 MB.")
                        }
                        output.write(buffer, 0, read)
                        if (totalBytes > 0L) {
                            val progress = ((downloadedBytes * 100L) / totalBytes)
                                .toInt().coerceIn(0, 100)
                            if (progress != lastProgress) {
                                lastProgress = progress
                                onProgress(progress)
                            }
                        }
                    }
                    output.fd.sync()
                }
            }
            if (totalBytes > 0L && downloadedBytes != totalBytes) {
                throw IOException("Archive model ASR tải chưa đủ dung lượng.")
            }
            onProgress(100)
            val actualSha256 = sha256(archiveFile)
            val expectedSha256 = descriptor.archiveSha256
            if (expectedSha256 != null &&
                !actualSha256.equals(expectedSha256, ignoreCase = true)
            ) {
                throw IOException("SHA-256 archive model ASR không khớp với descriptor.")
            }
            if (!stagingDirectory.mkdirs() && !stagingDirectory.isDirectory) {
                throw IOException("Không tạo được thư mục cài model ASR.")
            }
            onProgress(101)
            extractTarBzip2(archiveFile, stagingDirectory, descriptor, onProgress)
            onProgress(200)
            val invalidFiles = descriptor.requiredFiles.filter { fileName ->
                val file = File(stagingDirectory, fileName)
                !file.isFile || file.length() <= 0L
            }
            if (invalidFiles.isNotEmpty()) {
                throw IOException(
                    "Model ASR thiếu file hoặc file rỗng: ${invalidFiles.joinToString()}"
                )
            }
            File(stagingDirectory, DESCRIPTOR_MARKER_FILE).writeText(
                buildString {
                    appendLine("id=${descriptor.id}")
                    appendLine("version=${descriptor.id}")
                    appendLine("displayName=${descriptor.displayName}")
                    appendLine("languageTag=${descriptor.languageTag}")
                    appendLine("archiveUrl=${descriptor.archiveUrl}")
                    appendLine("licenseId=${descriptor.licenseId}")
                    appendLine("licenseUrl=${descriptor.licenseUrl}")
                    appendLine("archiveSha256=${expectedSha256 ?: "unverified"}")
                    appendLine("downloadedArchiveSha256=$actualSha256")
                    appendLine(
                        "checksumStatus=" +
                            if (expectedSha256 == null) "unverified-null" else "verified"
                    )
                    appendLine("sampleRate=${descriptor.sampleRate}")
                    appendLine("quantized=${descriptor.quantized}")
                },
                Charsets.UTF_8
            )
            if (targetDirectory.exists() && !targetDirectory.deleteRecursively()) {
                throw IOException("Không thay thế được model ASR cũ.")
            }
            if (!stagingDirectory.renameTo(targetDirectory)) {
                throw IOException("Không hoàn tất cài đặt model ASR.")
            }
            Result.success(targetDirectory)
        } catch (error: Exception) {
            stagingDirectory.deleteRecursively()
            Result.failure(error)
        } finally {
            archiveFile.delete()
            connection?.disconnect()
        }
    }

    private fun extractTarBzip2(
        archiveFile: File,
        destination: File,
        descriptor: AsrModelDescriptor,
        onProgress: (Int) -> Unit = {}
    ) {
        val requiredFiles = descriptor.requiredFiles.toSet()
        val alternateToRequired = mapOf(
            "decoder-epoch-12-avg-8.int8.onnx" to "decoder-epoch-12-avg-8.onnx",
            "decoder-epoch-12-avg-8.onnx" to "decoder-epoch-12-avg-8.int8.onnx"
        ).filterValues { it in requiredFiles }
        fun targetName(relativePath: String): String? =
            if (relativePath in requiredFiles) relativePath
            else alternateToRequired[relativePath]
        fun relativePath(entryName: String): String {
            val normalizedName = entryName.trimStart('/').removePrefix("./")
            return normalizedName.substringAfter('/', normalizedName)
        }
        val seenFiles = mutableListOf<String>()
        var totalRequiredBytes = 0L
        var entryCount = 0
        TarArchiveInputStream(
            BZip2CompressorInputStream(FileInputStream(archiveFile).buffered())
        ).use { tar ->
            while (true) {
                val entry = tar.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw IOException("Archive model ASR có quá nhiều file.")
                }
                if (entry.isDirectory) continue
                val relative = relativePath(entry.name)
                seenFiles += relative
                if (targetName(relative) != null && entry.size > 0L) {
                    totalRequiredBytes += entry.size
                }
            }
        }
        if (entryCount == 0) {
            throw IOException("Archive tar.bz2 rỗng hoặc không hợp lệ.")
        }
        var extractedBytes = 0L
        var lastProgress = 101
        val extractedFiles = mutableSetOf<String>()
        TarArchiveInputStream(
            BZip2CompressorInputStream(FileInputStream(archiveFile).buffered())
        ).use { tar ->
            while (true) {
                val entry = tar.nextEntry ?: break
                if (entry.isDirectory) continue
                val relative = relativePath(entry.name)
                val target = targetName(relative) ?: continue
                val outputFile = safeChild(destination, target)
                    ?: throw IOException(
                        "Archive model ASR chứa đường dẫn không an toàn: ${entry.name}"
                    )
                outputFile.parentFile?.mkdirs()
                FileOutputStream(outputFile).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = tar.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        extractedBytes += read
                        if (extractedBytes > MIN_MAX_UNCOMPRESSED_BYTES) {
                            throw IOException("Model ASR giải nén vượt giới hạn an toàn.")
                        }
                        output.write(buffer, 0, read)
                        if (totalRequiredBytes > 0L) {
                            val progress = (101L + extractedBytes * 99L / totalRequiredBytes)
                                .toInt().coerceIn(101, 200)
                            if (progress != lastProgress) {
                                lastProgress = progress
                                onProgress(progress)
                            }
                        }
                    }
                    output.fd.sync()
                }
                extractedFiles += target
            }
        }
        val missingFiles = requiredFiles - extractedFiles
        if (missingFiles.isNotEmpty()) {
            throw IOException(
                "Archive model ASR thiếu file bắt buộc: ${missingFiles.joinToString()}. " +
                    "File đã thấy trong archive: ${seenFiles.distinct().joinToString()}"
            )
        }
        onProgress(200)
    }

    /** Tải model qua HTTPS rồi xác thực SHA-256 trước khi giải nén. */
    fun download(
        manifest: AsrModelManifest,
        onProgress: (downloadedBytes: Long, totalBytes: Long, fraction: Float) -> Unit = { _, _, _ -> }
    ): Result<File> {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(manifest.downloadUrl)
            require(url.protocol.equals("https", ignoreCase = true)) { "Chỉ tải model qua HTTPS." }
            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("Accept", "application/zip")
            }
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IOException("Tải model thất bại: HTTP $responseCode")
            }
            val finalProtocol = connection.url.protocol
            if (!finalProtocol.equals("https", ignoreCase = true)) {
                throw IOException("Máy chủ chuyển hướng tải model sang giao thức không an toàn.")
            }
            val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: manifest.sizeBytes
            var downloadedBytes = 0L
            val progressStream = object : FilterInputStream(connection.inputStream) {
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    val read = super.read(buffer, offset, length)
                    if (read > 0) {
                        downloadedBytes += read
                        val fraction = if (totalBytes > 0L) {
                            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        onProgress(downloadedBytes, totalBytes, fraction)
                    }
                    return read
                }
            }
            progressStream.use { input -> installFromZip(manifest, input) }
        } catch (error: Exception) {
            Result.failure(error)
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Cài model từ zip: ghi file tạm, verify kích thước + SHA-256,
     * giải nén chống Zip Slip, kiểm tra requiredFiles rồi mới thay thư mục đích.
     */
    fun installFromZip(manifest: AsrModelManifest, inputStream: InputStream): Result<File> {
        val parent = File(filesDir, "models/asr")
        val target = modelDirectory(manifest)
        val tempZip = File(parent, ".${manifest.id}-${manifest.version}.download.zip")
        val staging = File(parent, ".${manifest.id}-${manifest.version}.staging")
        return try {
            if (!parent.exists() && !parent.mkdirs()) {
                throw IOException("Không tạo được thư mục chứa model ASR.")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var copiedBytes = 0L
            inputStream.use { input ->
                FileOutputStream(tempZip).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        copiedBytes += read
                        if (copiedBytes > manifest.sizeBytes) {
                            throw IOException("File model lớn hơn sizeBytes trong manifest.")
                        }
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                    }
                    output.fd.sync()
                }
            }
            if (copiedBytes != manifest.sizeBytes) {
                throw IOException("Dung lượng model không khớp manifest: $copiedBytes/${manifest.sizeBytes} byte.")
            }
            val actualSha256 = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
            if (!actualSha256.equals(manifest.sha256, ignoreCase = true)) {
                throw IOException("Checksum SHA-256 của model không khớp manifest.")
            }

            if (staging.exists()) staging.deleteRecursively()
            if (!staging.mkdirs()) throw IOException("Không tạo được thư mục giải nén model.")
            unzipSafely(tempZip, staging, manifest)
            val missing = manifest.requiredFiles.firstOrNull { relativePath ->
                val file = safeChild(staging, relativePath)
                file == null || !file.isFile || file.length() <= 0L
            }
            if (missing != null) {
                throw IOException("Gói model thiếu hoặc rỗng file bắt buộc: $missing")
            }
            File(staging, MARKER_FILE).writeText(manifest.sha256.lowercase(), Charsets.UTF_8)

            if (target.exists() && !target.deleteRecursively()) {
                throw IOException("Không xóa được bản model cũ.")
            }
            if (!staging.renameTo(target)) {
                if (!staging.copyRecursively(target, overwrite = false)) {
                    throw IOException("Không chuyển được model vào thư mục đích.")
                }
                staging.deleteRecursively()
            }
            val installedStatus = status(manifest)
            if (installedStatus !is AsrModelStatus.Installed) {
                throw IOException("Model vừa cài không qua kiểm tra trạng thái: $installedStatus")
            }
            Result.success(target)
        } catch (error: Exception) {
            staging.deleteRecursively()
            Result.failure(error)
        } finally {
            tempZip.delete()
        }
    }

    fun delete(manifest: AsrModelManifest): Result<Unit> = try {
        val directory = modelDirectory(manifest)
        if (directory.exists() && !directory.deleteRecursively()) {
            throw IOException("Không xóa được model ASR.")
        }
        Result.success(Unit)
    } catch (error: Exception) {
        Result.failure(error)
    }

    private fun unzipSafely(zipFile: File, destination: File, manifest: AsrModelManifest) {
        val destinationPath = destination.canonicalPath + File.separator
        val maxUncompressedBytes = maxOf(manifest.sizeBytes * 20L, MIN_MAX_UNCOMPRESSED_BYTES)
        var entryCount = 0
        var uncompressedBytes = 0L
        ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) throw IOException("Gói model có quá nhiều file.")
                val outputFile = File(destination, entry.name)
                val outputPath = outputFile.canonicalPath
                if (outputPath != destination.canonicalPath && !outputPath.startsWith(destinationPath)) {
                    throw IOException("Gói model chứa đường dẫn không an toàn: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outputFile.mkdirs()
                } else {
                    outputFile.parentFile?.mkdirs()
                    FileOutputStream(outputFile).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val read = zip.read(buffer)
                            if (read < 0) break
                            if (read == 0) continue
                            uncompressedBytes += read
                            if (uncompressedBytes > maxUncompressedBytes) {
                                throw IOException("Gói model giải nén vượt giới hạn an toàn.")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }
                zip.closeEntry()
            }
        }
        if (entryCount == 0) throw IOException("Gói model zip rỗng hoặc không hợp lệ.")
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read > 0) digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }

    private fun safeChild(parent: File, relativePath: String): File? {
        val child = File(parent, relativePath)
        val parentPath = parent.canonicalPath + File.separator
        return child.takeIf { it.canonicalPath.startsWith(parentPath) }
    }

    private companion object {
        const val MARKER_FILE = ".vatt-asr-sha256"
        const val DESCRIPTOR_MARKER_FILE = ".vatt-asr-model.properties"
        const val MAX_ARCHIVE_BYTES = 200L * 1024L * 1024L
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 30_000
        const val MAX_ZIP_ENTRIES = 10_000
        const val MIN_MAX_UNCOMPRESSED_BYTES = 512L * 1024L * 1024L
    }
}
