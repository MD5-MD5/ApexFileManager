package com.myapps.apexfiles.engine

import android.os.Environment
import com.myapps.apexfiles.data.TrashEntry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

object TrashManager {
    private val trashDir: File
        get() = File(Environment.getExternalStorageDirectory(), ".ApexTrash").apply { mkdirs() }

    private val metaFile: File
        get() = File(trashDir, "index.json")

    fun listTrash(): List<TrashEntry> {
        purgeExpired()
        if (!metaFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(metaFile.readText())
            List(arr.length()) {
                val o = arr.getJSONObject(it)
                TrashEntry(
                    id = o.getString("id"),
                    originalPath = o.getString("originalPath"),
                    trashedName = o.getString("trashedName"),
                    originalName = o.getString("originalName"),
                    deletedAt = o.getLong("deletedAt"),
                    size = o.getLong("size"),
                    isDirectory = o.getBoolean("isDirectory")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveEntries(entries: List<TrashEntry>) {
        val arr = JSONArray()
        entries.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("originalPath", it.originalPath)
                    .put("trashedName", it.trashedName)
                    .put("originalName", it.originalName)
                    .put("deletedAt", it.deletedAt)
                    .put("size", it.size)
                    .put("isDirectory", it.isDirectory)
            )
        }
        metaFile.writeText(arr.toString())
    }

    fun moveToTrash(file: File): Boolean {
        val id = UUID.randomUUID().toString()
        val trashedName = "${id}_${file.name}"
        val dst = File(trashDir, trashedName)
        val size = if (file.isDirectory) file.walkTopDown().filter { it.isFile }.sumOf { it.length() } else file.length()
        val ok = file.renameTo(dst) || runCatching {
            file.copyRecursively(dst, overwrite = true)
            file.deleteRecursively()
        }.getOrDefault(false)
        if (ok) {
            val list = listTrash().toMutableList()
            list.add(
                0,
                TrashEntry(id, file.absolutePath, trashedName, file.name, System.currentTimeMillis(), size, dst.isDirectory)
            )
            saveEntries(list)
        }
        return ok
    }

    fun restore(entry: TrashEntry): Boolean {
        val src = File(trashDir, entry.trashedName)
        if (!src.exists()) return false
        val orig = File(entry.originalPath)
        orig.parentFile?.mkdirs()
        val target = if (orig.exists()) FileOpsEngine.uniqueTarget(orig.parentFile!!, orig.name) else orig
        val ok = src.renameTo(target) || runCatching {
            src.copyRecursively(target, overwrite = true)
            src.deleteRecursively()
        }.getOrDefault(false)
        if (ok) {
            saveEntries(listTrash().filter { it.id != entry.id })
        }
        return ok
    }

    fun deletePermanently(entry: TrashEntry) {
        File(trashDir, entry.trashedName).deleteRecursively()
        saveEntries(listTrash().filter { it.id != entry.id })
    }

    fun emptyTrash() {
        trashDir.listFiles()?.forEach { f ->
            if (f.name != "index.json") f.deleteRecursively()
        }
        saveEntries(emptyList())
    }

    fun purgeExpired(days: Long = 30L) {
        if (!metaFile.exists()) return
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        runCatching {
            val arr = JSONArray(metaFile.readText())
            val kept = mutableListOf<TrashEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val e = TrashEntry(
                    o.getString("id"), o.getString("originalPath"), o.getString("trashedName"),
                    o.getString("originalName"), o.getLong("deletedAt"), o.getLong("size"), o.getBoolean("isDirectory")
                )
                if (e.deletedAt < cutoff) {
                    File(trashDir, e.trashedName).deleteRecursively()
                } else {
                    kept.add(e)
                }
            }
            saveEntries(kept)
        }
    }
}
