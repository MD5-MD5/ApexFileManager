package com.myapps.apexfiles.engine

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.myapps.apexfiles.data.AutoSortRule
import com.myapps.apexfiles.data.ConflictAction
import com.myapps.apexfiles.data.FileItem
import com.myapps.apexfiles.data.SmartCategory
import com.myapps.apexfiles.data.SortField
import com.myapps.apexfiles.data.TransferJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

object FileOpsEngine {

    private val _jobs = MutableStateFlow<List<TransferJob>>(emptyList())
    val jobs: StateFlow<List<TransferJob>> = _jobs

    fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return "%.1f KB".format(kb)
        val mb = kb / 1024.0
        if (mb < 1024) return "%.2f MB".format(mb)
        return "%.2f GB".format(mb / 1024.0)
    }

    fun listDirectory(
        dir: File,
        showHidden: Boolean,
        sortField: SortField,
        ascending: Boolean,
        foldersFirst: Boolean = true
    ): List<FileItem> {
        val raw = dir.listFiles() ?: return emptyList()
        val filtered = raw.filter { showHidden || !it.name.startsWith(".") }.map { FileItem(it) }
        val cmp = Comparator<FileItem> { a, b ->
            if (foldersFirst && a.isDirectory != b.isDirectory) return@Comparator if (a.isDirectory) -1 else 1
            val res = when (sortField) {
                SortField.NAME -> a.name.lowercase().compareTo(b.name.lowercase())
                SortField.DATE -> a.lastModified.compareTo(b.lastModified)
                SortField.SIZE -> a.size.compareTo(b.size)
                SortField.TYPE -> a.extension.compareTo(b.extension)
            }
            if (ascending) res else -res
        }
        return filtered.sortedWith(cmp)
    }

    fun scanCategory(root: File, category: SmartCategory, limit: Int = 500): List<FileItem> {
        val results = mutableListOf<FileItem>()
        val targetDir = when (category) {
            SmartCategory.DOWNLOADS -> File(root, "Download")
            SmartCategory.SCREENSHOTS -> File(root, "Pictures/Screenshots")
            else -> root
        }
        if (!targetDir.exists()) return emptyList()

        val exts = when (category) {
            SmartCategory.IMAGES -> setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic")
            SmartCategory.VIDEOS -> setOf("mp4", "mkv", "avi", "mov", "webm", "3gp")
            SmartCategory.AUDIO -> setOf("mp3", "wav", "flac", "aac", "ogg", "m4a")
            SmartCategory.DOCUMENTS -> setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "epub")
            SmartCategory.APKS -> setOf("apk", "apks", "apkm", "xapk")
            SmartCategory.ARCHIVES -> setOf("zip", "rar", "7z", "tar", "gz", "tgz", "iso")
            else -> emptySet()
        }

        val queue = ArrayDeque<File>()
        queue.add(targetDir)
        while (queue.isNotEmpty() && results.size < limit) {
            val cur = queue.removeFirst()
            val children = cur.listFiles() ?: continue
            for (c in children) {
                if (c.name.startsWith(".") || c.name == "Android") continue
                if (c.isDirectory) {
                    queue.add(c)
                } else {
                    val match = when (category) {
                        SmartCategory.DOWNLOADS, SmartCategory.SCREENSHOTS, SmartCategory.RECENT -> true
                        else -> c.extension.lowercase() in exts
                    }
                    if (match) results.add(FileItem(c))
                    if (results.size >= limit) break
                }
            }
        }
        return if (category == SmartCategory.RECENT) {
            results.sortedByDescending { it.lastModified }.take(150)
        } else {
            results.sortedByDescending { it.lastModified }
        }
    }

    fun searchFiles(
        root: File,
        query: String,
        extFilter: String = "",
        minSizeBytes: Long = 0L,
        contentSearch: Boolean = false,
        maxResults: Int = 300
    ): List<FileItem> {
        val q = query.trim().lowercase()
        val ext = extFilter.trim().lowercase().removePrefix(".")
        val results = mutableListOf<FileItem>()
        val textExts = setOf("txt", "md", "json", "xml", "csv", "log", "html", "kt", "java", "py", "js", "css")
        val queue = ArrayDeque<File>()
        queue.add(root)
        while (queue.isNotEmpty() && results.size < maxResults) {
            val cur = queue.removeFirst()
            val children = cur.listFiles() ?: continue
            for (c in children) {
                if (c.name == ".ApexTrash") continue
                if (c.isDirectory) {
                    if (q.isNotEmpty() && ext.isEmpty() && minSizeBytes == 0L && !contentSearch && c.name.lowercase().contains(q)) {
                        results.add(FileItem(c))
                    }
                    queue.add(c)
                } else {
                    if (c.length() < minSizeBytes) continue
                    if (ext.isNotEmpty() && c.extension.lowercase() != ext) continue
                    val nameMatch = q.isEmpty() || c.name.lowercase().contains(q)
                    var contentMatch = false
                    if (!nameMatch && contentSearch && q.isNotEmpty() && c.extension.lowercase() in textExts && c.length() < 2_000_000) {
                        contentMatch = runCatching { c.readText().lowercase().contains(q) }.getOrDefault(false)
                    }
                    if (nameMatch || contentMatch) {
                        results.add(FileItem(c))
                    }
                }
                if (results.size >= maxResults) break
            }
        }
        return results
    }

    fun pauseResumeJob(jobId: String) {
        _jobs.value = _jobs.value.map { if (it.id == jobId) it.copy(isPaused = !it.isPaused) else it }
    }

    fun cancelJob(jobId: String) {
        _jobs.value = _jobs.value.map { if (it.id == jobId) it.copy(isCancelled = true) else it }
    }

    fun dismissCompletedJobs() {
        _jobs.value = _jobs.value.filter { !it.isDone && !it.isCancelled }
    }

    suspend fun runTransfer(
        sources: List<File>,
        destDir: File,
        isMove: Boolean,
        conflictAction: ConflictAction = ConflictAction.KEEP_BOTH
    ) {
        val jobId = UUID.randomUUID().toString()
        val label = (if (isMove) "Moving " else "Copying ") + "${sources.size} item(s)"
        val initial = TransferJob(jobId, label, isMove, sources.size, 0)
        _jobs.value = _jobs.value + initial

        var doneCount = 0
        var errorMsg: String? = null
        for (src in sources) {
            while (_jobs.value.find { it.id == jobId }?.isPaused == true) {
                delay(250)
            }
            if (_jobs.value.find { it.id == jobId }?.isCancelled == true) break

            _jobs.value = _jobs.value.map {
                if (it.id == jobId) it.copy(currentFileName = src.name) else it
            }

            runCatching {
                var target = File(destDir, src.name)
                if (target.exists()) {
                    when (conflictAction) {
                        ConflictAction.SKIP -> return@runCatching
                        ConflictAction.OVERWRITE -> target.deleteRecursively()
                        ConflictAction.KEEP_BOTH -> target = uniqueTarget(destDir, src.name)
                    }
                }
                if (isMove) {
                    if (!src.renameTo(target)) {
                        copyRecursive(src, target)
                        src.deleteRecursively()
                    }
                } else {
                    copyRecursive(src, target)
                }
            }.onFailure { errorMsg = it.message }

            doneCount++
            _jobs.value = _jobs.value.map {
                if (it.id == jobId) it.copy(completedFiles = doneCount) else it
            }
        }
        _jobs.value = _jobs.value.map {
            if (it.id == jobId) it.copy(isDone = true, error = errorMsg) else it
        }
    }

    fun uniqueTarget(dir: File, name: String): File {
        var f = File(dir, name)
        if (!f.exists()) return f
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (f.exists()) {
            f = File(dir, "${base}_($i)$ext")
            i++
        }
        return f
    }

    private fun copyRecursive(src: File, dst: File) {
        if (src.isDirectory) {
            dst.mkdirs()
            src.listFiles()?.forEach { child ->
                copyRecursive(child, File(dst, child.name))
            }
        } else {
            src.copyTo(dst, overwrite = true)
        }
    }

    fun batchRenamePreview(
        files: List<File>,
        prefix: String,
        suffix: String,
        find: String,
        replace: String,
        useRegex: Boolean,
        addNumbering: Boolean,
        caseMode: Int // 0=keep, 1=lower, 2=UPPER, 3=Title
    ): List<Pair<File, String>> {
        return files.mapIndexed { idx, file ->
            val ext = if (file.isDirectory || file.extension.isEmpty()) "" else ".${file.extension}"
            var base = if (ext.isNotEmpty()) file.nameWithoutExtension else file.name
            if (find.isNotEmpty()) {
                base = if (useRegex) {
                    runCatching { Regex(find).replace(base, replace) }.getOrDefault(base)
                } else {
                    base.replace(find, replace)
                }
            }
            base = when (caseMode) {
                1 -> base.lowercase()
                2 -> base.uppercase()
                3 -> base.split(" ").joinToString(" ") { w ->
                    w.lowercase().replaceFirstChar { it.uppercase() }
                }
                else -> base
            }
            val num = if (addNumbering) "_%03d".format(idx + 1) else ""
            file to "$prefix$base$suffix$num$ext"
        }
    }

    fun executeBatchRename(pairs: List<Pair<File, String>>): Int {
        var count = 0
        for ((file, newName) in pairs) {
            val target = File(file.parentFile, newName)
            if (target != file && !target.exists() && file.renameTo(target)) count++
        }
        return count
    }

    fun computeHashes(file: File): Map<String, String> {
        if (!file.isFile) return emptyMap()
        val algos = listOf("MD5", "SHA-1", "SHA-256")
        val digests = algos.associateWith { MessageDigest.getInstance(it) }
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16384)
            var n: Int
            while (fis.read(buf).also { n = it } != -1) {
                digests.values.forEach { it.update(buf, 0, n) }
            }
        }
        return digests.mapValues { (_, d) -> d.digest().joinToString("") { "%02x".format(it) } }
    }

    fun readExif(file: File): Map<String, String> = runCatching {
        val exif = ExifInterface(file.absolutePath)
        val tags = listOf(
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_IMAGE_WIDTH,
            ExifInterface.TAG_IMAGE_LENGTH,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_ISO_SPEED_RATINGS
        )
        tags.mapNotNull { t -> exif.getAttribute(t)?.let { t to it } }.toMap()
    }.getOrDefault(emptyMap())

    fun stripExifGps(file: File): Boolean = runCatching {
        val exif = ExifInterface(file.absolutePath)
        val gpsTags = listOf(
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP
        )
        gpsTags.forEach { exif.setAttribute(it, null) }
        exif.saveAttributes()
        true
    }.getOrDefault(false)

    fun splitFile(file: File, chunkMb: Int): Int {
        val chunkBytes = (chunkMb.coerceAtLeast(1)) * 1024L * 1024L
        var part = 1
        val buf = ByteArray(16384)
        FileInputStream(file).use { fis ->
            while (true) {
                var remaining = chunkBytes
                var wroteAny = false
                val outFile = File(file.parentFile, "${file.name}.part%03d".format(part))
                FileOutputStream(outFile).use { fos ->
                    while (remaining > 0) {
                        val toRead = minOf(buf.size.toLong(), remaining).toInt()
                        val read = fis.read(buf, 0, toRead)
                        if (read == -1) break
                        fos.write(buf, 0, read)
                        remaining -= read
                        wroteAny = true
                    }
                }
                if (!wroteAny) {
                    outFile.delete()
                    break
                }
                part++
            }
        }
        return part - 1
    }

    fun joinParts(firstPart: File): File? {
        val parent = firstPart.parentFile ?: return null
        val base = firstPart.name.replace(Regex("""\.part\d+$"""), "")
        val parts = parent.listFiles()
            ?.filter { it.name.startsWith("$base.part") }
            ?.sortedBy { it.name }
            ?: return null
        if (parts.isEmpty()) return null
        val output = uniqueTarget(parent, base)
        FileOutputStream(output).use { fos ->
            val buf = ByteArray(16384)
            parts.forEach { p ->
                FileInputStream(p).use { fis ->
                    var n: Int
                    while (fis.read(buf).also { n = it } != -1) fos.write(buf, 0, n)
                }
            }
        }
        return output
    }

    fun compareFolders(dirA: File, dirB: File): Triple<List<String>, List<String>, List<String>> {
        val mapA = dirA.listFiles()?.filter { it.isFile }?.associateBy { it.name } ?: emptyMap()
        val mapB = dirB.listFiles()?.filter { it.isFile }?.associateBy { it.name } ?: emptyMap()
        val onlyInA = mapA.keys.filter { it !in mapB }.sorted()
        val onlyInB = mapB.keys.filter { it !in mapA }.sorted()
        val different = mapA.keys.intersect(mapB.keys).filter {
            mapA[it]!!.length() != mapB[it]!!.length()
        }.sorted()
        return Triple(onlyInA, onlyInB, different)
    }

    fun syncFolderAtoB(dirA: File, dirB: File): Int {
        dirB.mkdirs()
        var synced = 0
        dirA.listFiles()?.filter { it.isFile }?.forEach { src ->
            val dst = File(dirB, src.name)
            if (!dst.exists() || src.lastModified() > dst.lastModified() || src.length() != dst.length()) {
                src.copyTo(dst, overwrite = true)
                synced++
            }
        }
        return synced
    }

    fun runAutoSort(rules: List<AutoSortRule>): Int {
        var moved = 0
        for (rule in rules) {
            val srcDir = File(rule.sourceDir)
            val dstDir = File(rule.targetDir).apply { mkdirs() }
            val ext = rule.extension.lowercase().removePrefix(".")
            srcDir.listFiles()?.filter { it.isFile && it.extension.lowercase() == ext }?.forEach { f ->
                val target = uniqueTarget(dstDir, f.name)
                if (f.renameTo(target)) moved++
            }
        }
        return moved
    }

    fun renameFile(file: File, newName: String): File? {
        val trimmed = newName.trim()
        if (trimmed.isEmpty() || trimmed.contains('/')) return null
        val parent = file.parentFile ?: return null
        val target = File(parent, trimmed)
        if (target.exists()) return null
        return if (file.renameTo(target)) target else null
    }

    fun mimeTypeFor(file: File): String {
        val ext = file.extension.lowercase()
        return android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "mp4", "mkv" -> "video/*"
            "mp3", "m4a", "flac", "wav", "ogg" -> "audio/*"
            "pdf" -> "application/pdf"
            "txt", "md", "log", "csv", "json", "xml", "kt", "java" -> "text/plain"
            "zip" -> "application/zip"
            "apk" -> "application/vnd.android.package-archive"
            else -> "*/*"
        }
    }

    fun openWithExternalApp(context: Context, file: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeTypeFor(file))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Open ${file.name} with"))
        true
    }.getOrDefault(false)

    fun shareFile(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeTypeFor(file)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
    }
}
