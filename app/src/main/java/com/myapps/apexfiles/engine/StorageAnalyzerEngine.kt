package com.myapps.apexfiles.engine

import android.os.Environment
import android.os.StatFs
import com.myapps.apexfiles.data.FileItem
import com.myapps.apexfiles.data.FolderSizeEntry
import java.io.File

data class StorageOverview(
    val totalBytes: Long,
    val freeBytes: Long,
    val usedBytes: Long,
    val topFolders: List<FolderSizeEntry>,
    val largeFiles: List<FileItem>,
    val oldFiles: List<FileItem>,
    val emptyFolders: List<File>,
    val junkFiles: List<FileItem>,
    val whatsappMedia: List<FileItem>,
    val categoryBytes: Map<String, Long> = emptyMap()
)

object StorageAnalyzerEngine {

    fun getStatFs(): Pair<Long, Long> {
        val stat = StatFs(Environment.getExternalStorageDirectory().path)
        return stat.totalBytes to stat.availableBytes
    }

    fun analyze(): StorageOverview {
        val root = Environment.getExternalStorageDirectory()
        val (total, free) = getStatFs()
        val topFolders = (root.listFiles() ?: emptyArray())
            .filter { it.isDirectory && !it.name.startsWith(".") }
            .map { dir ->
                val sz = runCatching {
                    dir.walkTopDown().maxDepth(5).filter { it.isFile }.sumOf { it.length() }
                }.getOrDefault(0L)
                FolderSizeEntry(dir.name, dir.absolutePath, sz)
            }
            .sortedByDescending { it.sizeBytes }
            .take(12)

        val large = mutableListOf<FileItem>()
        val old = mutableListOf<FileItem>()
        val emptyDirs = mutableListOf<File>()
        val junk = mutableListOf<FileItem>()
        val categoryMap = mutableMapOf(
            "Images" to 0L,
            "Videos" to 0L,
            "Audio" to 0L,
            "Documents" to 0L,
            "APKs" to 0L,
            "Archives" to 0L,
            "Other" to 0L
        )
        val imgExts = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic")
        val vidExts = setOf("mp4", "mkv", "avi", "mov", "webm", "3gp")
        val audExts = setOf("mp3", "wav", "flac", "aac", "ogg", "m4a")
        val docExts = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "epub")
        val apkExts = setOf("apk", "apks", "apkm", "xapk")
        val arcExts = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "iso")

        val ninetyDaysAgo = System.currentTimeMillis() - 90L * 86_400_000L
        val junkExts = setOf("tmp", "temp", "log", "bak", "cache")

        val queue = ArrayDeque<File>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 15000) {
            val cur = queue.removeFirst()
            visited++
            val children = cur.listFiles() ?: continue
            if (cur != root && children.isEmpty() && !cur.name.startsWith(".")) {
                emptyDirs.add(cur)
                continue
            }
            for (c in children) {
                if (c.name == "Android" || c.name == ".ApexTrash") continue
                if (c.isDirectory) {
                    queue.add(c)
                } else {
                    val len = c.length()
                    val ext = c.extension.lowercase()
                    val bucket = when (ext) {
                        in imgExts -> "Images"
                        in vidExts -> "Videos"
                        in audExts -> "Audio"
                        in docExts -> "Documents"
                        in apkExts -> "APKs"
                        in arcExts -> "Archives"
                        else -> "Other"
                    }
                    categoryMap[bucket] = (categoryMap[bucket] ?: 0L) + len
                    if (len >= 30L * 1024 * 1024) large.add(FileItem(c))
                    if (c.lastModified() < ninetyDaysAgo && len > 1024 * 1024) old.add(FileItem(c))
                    if (ext in junkExts) junk.add(FileItem(c))
                }
            }
        }

        val waDirs = listOf(
            File(root, "Android/media/com.whatsapp/WhatsApp/Media"),
            File(root, "WhatsApp/Media"),
            File(root, "Telegram")
        )
        val waMedia = mutableListOf<FileItem>()
        waDirs.filter { it.exists() }.forEach { d ->
            d.walkTopDown().maxDepth(4).filter { it.isFile && it.length() > 200_000 }.take(100).forEach {
                waMedia.add(FileItem(it))
            }
        }

        return StorageOverview(
            totalBytes = total,
            freeBytes = free,
            usedBytes = total - free,
            topFolders = topFolders,
            largeFiles = large.sortedByDescending { it.size }.take(100),
            oldFiles = old.sortedBy { it.lastModified }.take(100),
            emptyFolders = emptyDirs.take(150),
            junkFiles = junk.take(150),
            whatsappMedia = waMedia.sortedByDescending { it.size }.take(100),
            categoryBytes = categoryMap
        )
    }

    fun findDuplicates(root: File = Environment.getExternalStorageDirectory()): List<List<FileItem>> {
        val bySize = mutableMapOf<Long, MutableList<File>>()
        val queue = ArrayDeque<File>()
        queue.add(root)
        var scanned = 0
        while (queue.isNotEmpty() && scanned < 12000) {
            val cur = queue.removeFirst()
            scanned++
            val children = cur.listFiles() ?: continue
            for (c in children) {
                if (c.name == "Android" || c.name == ".ApexTrash" || c.name.startsWith(".")) continue
                if (c.isDirectory) queue.add(c)
                else if (c.length() in 4096..200_000_000L) {
                    bySize.getOrPut(c.length()) { mutableListOf() }.add(c)
                }
            }
        }
        val groups = mutableListOf<List<FileItem>>()
        bySize.values.filter { it.size > 1 }.forEach { sameSizeFiles ->
            val byHash = mutableMapOf<String, MutableList<FileItem>>()
            sameSizeFiles.forEach { f ->
                val h = runCatching { FileOpsEngine.computeHashes(f)["SHA-256"] }.getOrNull() ?: return@forEach
                byHash.getOrPut(h) { mutableListOf() }.add(FileItem(f))
            }
            byHash.values.filter { it.size > 1 }.forEach { groups.add(it) }
        }
        return groups.sortedByDescending { it.first().size * it.size }
    }
}
