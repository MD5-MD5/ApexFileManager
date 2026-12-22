package com.myapps.apexfiles.ui.core

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.ui.graphics.vector.ImageVector
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {

    fun formatSize(bytes: Long): String {
        if (bytes < 0) return "—"
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unit = -1
        do {
            value /= 1024.0
            unit++
        } while (value >= 1024.0 && unit < units.lastIndex)
        return "%.1f %s".format(Locale.US, value, units[unit])
    }

    fun formatDate(timeMillis: Long): String =
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timeMillis))

    fun formatDateTime(timeMillis: Long): String =
        SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.getDefault()).format(Date(timeMillis))
}

object FileVisuals {

    private val imageExts = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "svg")
    private val videoExts = setOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "m4v")
    private val audioExts = setOf("mp3", "wav", "flac", "aac", "ogg", "m4a", "opus")
    private val archiveExts = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz")
    private val codeExts = setOf("kt", "java", "py", "js", "ts", "css", "html", "xml", "json", "yaml", "yml", "sh", "c", "cpp", "h")
    private val textExts = setOf("txt", "md", "csv", "log", "rtf")

    fun isImage(ext: String) = ext in imageExts
    fun isArchive(ext: String) = ext in archiveExts || ext == "apk" || ext == "apks" || ext == "xapk"
    fun isText(ext: String) = ext in textExts + codeExts

    fun iconFor(ext: String, isDirectory: Boolean): ImageVector = when {
        isDirectory -> Icons.Filled.Folder
        ext in imageExts -> Icons.Filled.Image
        ext in videoExts -> Icons.Filled.Movie
        ext in audioExts -> Icons.Filled.AudioFile
        ext == "pdf" -> Icons.Filled.PictureAsPdf
        ext in archiveExts -> Icons.Filled.Archive
        ext in codeExts -> Icons.Filled.Code
        ext == "doc" || ext == "docx" || ext == "xls" || ext == "xlsx" || ext == "ppt" || ext == "pptx" -> Icons.Filled.Description
        ext == "apk" || ext == "apks" -> Icons.Filled.Android
        ext in textExts -> Icons.Filled.TextSnippet
        else -> Icons.Filled.InsertDriveFile

    }
}
