package com.myapps.apexfiles.engine

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader

data class SafItem(val name: String, val uri: Uri, val isDirectory: Boolean, val size: Long)

object SystemToolsEngine {

    fun isRootAvailable(): Boolean = runCatching {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
        val out = BufferedReader(InputStreamReader(p.inputStream)).readText()
        p.waitFor()
        out.contains("uid=0")
    }.getOrDefault(false)

    fun runRootCommand(cmd: String): String = runCatching {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
        val out = BufferedReader(InputStreamReader(p.inputStream)).readText()
        val err = BufferedReader(InputStreamReader(p.errorStream)).readText()
        p.waitFor()
        if (err.isNotBlank()) "$out\n$err" else out
    }.getOrElse { "Root command failed: ${it.message}" }

    fun isShizukuInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo("moe.shizuku.privileged.api", PackageManager.GET_ACTIVITIES)
        true
    }.getOrDefault(false)

    fun listSafTree(context: Context, treeUri: Uri): List<SafItem> {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
        return root.listFiles().map { df ->
            SafItem(df.name ?: "Unnamed", df.uri, df.isDirectory, df.length())
        }.sortedWith(compareByDescending<SafItem> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    fun copySafToLocal(context: Context, uri: Uri, name: String, destDir: File): File? = runCatching {
        val out = FileOpsEngine.uniqueTarget(destDir, name)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(out).use { fos -> input.copyTo(fos) }
        }
        out
    }.getOrNull()
}
