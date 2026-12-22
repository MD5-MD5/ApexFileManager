package com.myapps.apexfiles.engine

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import com.myapps.apexfiles.data.InstalledAppInfo
import net.lingala.zip4j.ZipFile
import java.io.File
import java.io.FileInputStream

data class ApkInspection(
    val packageName: String,
    val versionName: String,
    val permissions: List<String>
)

object AppManagerEngine {

    fun listInstalledApps(context: Context, includeSystem: Boolean): List<InstalledAppInfo> {
        val pm = context.packageManager
        val packages = pm.getInstalledPackages(0)
        return packages.mapNotNull { pkg ->
            val appInfo = pkg.applicationInfo ?: return@mapNotNull null
            val isSys = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (!includeSystem && isSys) return@mapNotNull null
            val apkFile = File(appInfo.sourceDir)
            InstalledAppInfo(
                appName = pm.getApplicationLabel(appInfo).toString(),
                packageName = pkg.packageName,
                versionName = pkg.versionName ?: "1.0",
                apkPath = appInfo.sourceDir,
                apkSize = if (apkFile.exists()) apkFile.length() else 0L,
                isSystem = isSys,
                installedTime = pkg.firstInstallTime
            )
        }.sortedBy { it.appName.lowercase() }
    }

    fun backupApk(app: InstalledAppInfo): File {
        val outDir = File(Environment.getExternalStorageDirectory(), "ApexBackups/APKs").apply { mkdirs() }
        val safeName = app.appName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dest = File(outDir, "${safeName}_${app.versionName}.apk")
        File(app.apkPath).copyTo(dest, overwrite = true)
        return dest
    }

    fun uninstallApp(context: Context, packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun getAppIcon(context: Context, packageName: String): android.graphics.drawable.Drawable? = runCatching {
        context.packageManager.getApplicationIcon(packageName)
    }.getOrNull()

    fun openAppInfo(context: Context, packageName: String) {
        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun shareApk(context: Context, app: InstalledAppInfo) {
        runCatching {
            val out = backupApk(app)
            FileOpsEngine.shareFile(context, out)
        }
    }

    fun inspectApk(context: Context, apkFile: File): ApkInspection? {
        val pm = context.packageManager
        val info = pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_PERMISSIONS) ?: return null
        return ApkInspection(
            packageName = info.packageName ?: "Unknown",
            versionName = info.versionName ?: "Unknown",
            permissions = info.requestedPermissions?.toList() ?: emptyList()
        )
    }

    fun installApkOrSplitBundle(context: Context, file: File): String = runCatching {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)

        val ext = file.extension.lowercase()
        if (ext == "apk") {
            writeApkToSession(session, "base.apk", file)
        } else {
            val tempDir = File(context.cacheDir, "split_extract_${System.currentTimeMillis()}").apply { mkdirs() }
            ZipFile(file).extractAll(tempDir.absolutePath)
            val apks = tempDir.walkTopDown().filter { it.isFile && it.extension.lowercase() == "apk" }.toList()
            if (apks.isEmpty()) throw IllegalStateException("No APK files found inside bundle")
            apks.forEachIndexed { idx, apk ->
                writeApkToSession(session, "split_$idx.apk", apk)
            }
            tempDir.deleteRecursively()
        }

        val intent = Intent(context, context.javaClass)
        val pi = PendingIntent.getActivity(
            context, sessionId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        session.commit(pi.intentSender)
        session.close()
        "Install prompt launched for ${file.name}"
    }.getOrElse { "Install failed: ${it.message}" }

    private fun writeApkToSession(session: PackageInstaller.Session, name: String, apk: File) {
        session.openWrite(name, 0, apk.length()).use { out ->
            FileInputStream(apk).use { it.copyTo(out) }
            session.fsync(out)
        }
    }
}
