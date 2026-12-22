package com.myapps.apexfiles.data

import java.io.File

enum class SortField { NAME, DATE, SIZE, TYPE }
enum class ViewMode { LIST, COMPACT, GRID }
enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED }
enum class ConflictAction { KEEP_BOTH, OVERWRITE, SKIP }
enum class NetworkProtocol { SMB, FTP, FTPS, SFTP, WEBDAV }

enum class SmartCategory(val title: String) {
    IMAGES("Images"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCUMENTS("Documents"),
    APKS("APKs"),
    ARCHIVES("Archives"),
    DOWNLOADS("Downloads"),
    SCREENSHOTS("Screenshots"),
    RECENT("Recent")
}

data class FileItem(
    val file: File,
    val name: String = file.name,
    val path: String = file.absolutePath,
    val isDirectory: Boolean = file.isDirectory,
    val size: Long = if (file.isDirectory) 0L else file.length(),
    val lastModified: Long = file.lastModified(),
    val extension: String = if (file.isDirectory) "" else file.extension.lowercase(),
    val childCount: Int = if (file.isDirectory) (file.list()?.size ?: 0) else 0
)

data class TabState(
    val id: String,
    val currentPath: String,
    val title: String
)

data class TransferJob(
    val id: String,
    val label: String,
    val isMove: Boolean,
    val totalFiles: Int,
    val completedFiles: Int,
    val currentFileName: String = "",
    val isPaused: Boolean = false,
    val isCancelled: Boolean = false,
    val isDone: Boolean = false,
    val error: String? = null
)

data class TrashEntry(
    val id: String,
    val originalPath: String,
    val trashedName: String,
    val originalName: String,
    val deletedAt: Long,
    val size: Long,
    val isDirectory: Boolean
)

data class TagDefinition(
    val name: String,
    val colorHex: Long
)

data class SavedSearch(
    val name: String,
    val query: String,
    val extensionFilter: String = "",
    val minSizeMb: Int = 0,
    val contentSearch: Boolean = false
)

data class AutoSortRule(
    val id: String,
    val sourceDir: String,
    val extension: String,
    val targetDir: String
)

data class NetworkProfile(
    val id: String,
    val name: String,
    val protocol: NetworkProtocol,
    val host: String,
    val port: Int,
    val username: String,
    val password: String,
    val shareOrPath: String = "/"
)

data class RemoteEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long
)

data class InstalledAppInfo(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val apkPath: String,
    val apkSize: Long,
    val isSystem: Boolean,
    val installedTime: Long
)

data class FolderSizeEntry(
    val name: String,
    val path: String,
    val sizeBytes: Long
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val useDynamicColor: Boolean = false,
    val accentIndex: Int = 0,
    val showHidden: Boolean = false,
    val appLockEnabled: Boolean = false,
    val pinHash: String = "",
    val strictOfflineMode: Boolean = false,
    val rootModeEnabled: Boolean = false,
    val defaultViewMode: ViewMode = ViewMode.LIST,
    val foldersFirst: Boolean = true,
    val showThumbnails: Boolean = true
)
