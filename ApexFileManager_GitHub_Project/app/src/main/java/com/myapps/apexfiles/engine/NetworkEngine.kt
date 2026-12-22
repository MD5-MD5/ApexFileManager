package com.myapps.apexfiles.engine

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.myapps.apexfiles.data.NetworkProfile
import com.myapps.apexfiles.data.NetworkProtocol
import com.myapps.apexfiles.data.RemoteEntry
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPSClient
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.EnumSet

object NetworkEngine {

    private val httpClient = OkHttpClient()

    fun listRemote(profile: NetworkProfile, subPath: String, strictOffline: Boolean): List<RemoteEntry> {
        if (strictOffline) throw IllegalStateException("Strict Offline Mode is ON. Disable it in Settings to use Network.")
        return when (profile.protocol) {
            NetworkProtocol.SMB -> listSmb(profile, subPath)
            NetworkProtocol.FTP -> listFtp(profile, subPath, false)
            NetworkProtocol.FTPS -> listFtp(profile, subPath, true)
            NetworkProtocol.SFTP -> listSftp(profile, subPath)
            NetworkProtocol.WEBDAV -> listWebDav(profile, subPath)
        }
    }

    fun downloadRemote(profile: NetworkProfile, remotePath: String, localDest: File, strictOffline: Boolean) {
        if (strictOffline) throw IllegalStateException("Strict Offline Mode is ON.")
        when (profile.protocol) {
            NetworkProtocol.SMB -> downloadSmb(profile, remotePath, localDest)
            NetworkProtocol.FTP -> downloadFtp(profile, remotePath, localDest, false)
            NetworkProtocol.FTPS -> downloadFtp(profile, remotePath, localDest, true)
            NetworkProtocol.SFTP -> downloadSftp(profile, remotePath, localDest)
            NetworkProtocol.WEBDAV -> downloadWebDav(profile, remotePath, localDest)
        }
    }

    fun uploadRemote(profile: NetworkProfile, localFile: File, remoteDir: String, strictOffline: Boolean) {
        if (strictOffline) throw IllegalStateException("Strict Offline Mode is ON.")
        when (profile.protocol) {
            NetworkProtocol.SMB -> uploadSmb(profile, localFile, remoteDir)
            NetworkProtocol.FTP -> uploadFtp(profile, localFile, remoteDir, false)
            NetworkProtocol.FTPS -> uploadFtp(profile, localFile, remoteDir, true)
            NetworkProtocol.SFTP -> uploadSftp(profile, localFile, remoteDir)
            NetworkProtocol.WEBDAV -> uploadWebDav(profile, localFile, remoteDir)
        }
    }

    private fun listSmb(p: NetworkProfile, subPath: String): List<RemoteEntry> {
        val shareName = p.shareOrPath.trim('/').substringBefore('/').ifEmpty { "Public" }
        val relPath = subPath.trim('/').replace('/', '\\')
        SMBClient().use { client ->
            client.connect(p.host, p.port).use { conn ->
                val auth = if (p.username.isBlank()) AuthenticationContext.anonymous()
                else AuthenticationContext(p.username, p.password.toCharArray(), "")
                val session = conn.authenticate(auth)
                val share = session.connectShare(shareName) as DiskShare
                return share.list(relPath)
                    .filter { it.fileName != "." && it.fileName != ".." }
                    .map { info ->
                        val isDir = EnumWithValue.EnumUtils.isSet(
                            info.fileAttributes,
                            FileAttributes.FILE_ATTRIBUTE_DIRECTORY
                        )
                        val nextPath = if (subPath.trim('/').isEmpty()) info.fileName else "${subPath.trim('/')}/${info.fileName}"
                        RemoteEntry(info.fileName, nextPath, isDir, info.endOfFile)
                    }
                    .sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
            }
        }
    }

    private fun downloadSmb(p: NetworkProfile, remotePath: String, localDest: File) {
        val shareName = p.shareOrPath.trim('/').substringBefore('/').ifEmpty { "Public" }
        SMBClient().use { client ->
            client.connect(p.host, p.port).use { conn ->
                val auth = if (p.username.isBlank()) AuthenticationContext.anonymous()
                else AuthenticationContext(p.username, p.password.toCharArray(), "")
                val share = conn.authenticate(auth).connectShare(shareName) as DiskShare
                val smbFile = share.openFile(
                    remotePath.trim('/').replace('/', '\\'),
                    EnumSet.of(AccessMask.GENERIC_READ),
                    null,
                    SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OPEN,
                    null
                )
                smbFile.use { sf ->
                    FileOutputStream(localDest).use { fos -> sf.inputStream.copyTo(fos) }
                }
            }
        }
    }

    private fun uploadSmb(p: NetworkProfile, localFile: File, remoteDir: String) {
        val shareName = p.shareOrPath.trim('/').substringBefore('/').ifEmpty { "Public" }
        val target = if (remoteDir.trim('/').isEmpty()) localFile.name else "${remoteDir.trim('/')}/${localFile.name}"
        SMBClient().use { client ->
            client.connect(p.host, p.port).use { conn ->
                val auth = if (p.username.isBlank()) AuthenticationContext.anonymous()
                else AuthenticationContext(p.username, p.password.toCharArray(), "")
                val share = conn.authenticate(auth).connectShare(shareName) as DiskShare
                val smbFile = share.openFile(
                    target.replace('/', '\\'),
                    EnumSet.of(AccessMask.GENERIC_WRITE),
                    null,
                    SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OVERWRITE_IF,
                    null
                )
                smbFile.use { sf ->
                    FileInputStream(localFile).use { fis -> fis.copyTo(sf.outputStream) }
                }
            }
        }
    }

    private fun listFtp(p: NetworkProfile, subPath: String, ftps: Boolean): List<RemoteEntry> {
        val ftp = if (ftps) FTPSClient() else FTPClient()
        try {
            ftp.connect(p.host, p.port)
            ftp.login(p.username.ifEmpty { "anonymous" }, p.password)
            ftp.enterLocalPassiveMode()
            ftp.setFileType(FTP.BINARY_FILE_TYPE)
            val dir = subPath.ifEmpty { "/" }
            return ftp.listFiles(dir).filter { it.name != "." && it.name != ".." }.map { f ->
                val next = if (dir.endsWith("/")) "$dir${f.name}" else "$dir/${f.name}"
                RemoteEntry(f.name, next, f.isDirectory, f.size)
            }.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        } finally {
            runCatching { ftp.logout(); ftp.disconnect() }
        }
    }

    private fun downloadFtp(p: NetworkProfile, remotePath: String, localDest: File, ftps: Boolean) {
        val ftp = if (ftps) FTPSClient() else FTPClient()
        try {
            ftp.connect(p.host, p.port)
            ftp.login(p.username.ifEmpty { "anonymous" }, p.password)
            ftp.enterLocalPassiveMode()
            ftp.setFileType(FTP.BINARY_FILE_TYPE)
            FileOutputStream(localDest).use { fos -> ftp.retrieveFile(remotePath, fos) }
        } finally {
            runCatching { ftp.logout(); ftp.disconnect() }
        }
    }

    private fun uploadFtp(p: NetworkProfile, localFile: File, remoteDir: String, ftps: Boolean) {
        val ftp = if (ftps) FTPSClient() else FTPClient()
        try {
            ftp.connect(p.host, p.port)
            ftp.login(p.username.ifEmpty { "anonymous" }, p.password)
            ftp.enterLocalPassiveMode()
            ftp.setFileType(FTP.BINARY_FILE_TYPE)
            val target = if (remoteDir.endsWith("/")) "$remoteDir${localFile.name}" else "$remoteDir/${localFile.name}"
            FileInputStream(localFile).use { fis -> ftp.storeFile(target, fis) }
        } finally {
            runCatching { ftp.logout(); ftp.disconnect() }
        }
    }

    private fun listSftp(p: NetworkProfile, subPath: String): List<RemoteEntry> {
        val jsch = JSch()
        val session = jsch.getSession(p.username, p.host, p.port)
        session.setPassword(p.password)
        session.setConfig("StrictHostKeyChecking", "no")
        session.connect(10000)
        val ch = session.openChannel("sftp") as ChannelSftp
        ch.connect(10000)
        try {
            val dir = subPath.ifEmpty { "/" }
            val entries = ch.ls(dir)
            val list = mutableListOf<RemoteEntry>()
            for (item in entries) {
                val e = item as ChannelSftp.LsEntry
                if (e.filename == "." || e.filename == "..") continue
                val next = if (dir.endsWith("/")) "$dir${e.filename}" else "$dir/${e.filename}"
                list.add(RemoteEntry(e.filename, next, e.attrs.isDir, e.attrs.size))
            }
            return list.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        } finally {
            ch.disconnect()
            session.disconnect()
        }
    }

    private fun downloadSftp(p: NetworkProfile, remotePath: String, localDest: File) {
        val session = JSch().getSession(p.username, p.host, p.port)
        session.setPassword(p.password)
        session.setConfig("StrictHostKeyChecking", "no")
        session.connect(10000)
        val ch = session.openChannel("sftp") as ChannelSftp
        ch.connect(10000)
        try {
            FileOutputStream(localDest).use { fos -> ch.get(remotePath, fos) }
        } finally {
            ch.disconnect()
            session.disconnect()
        }
    }

    private fun uploadSftp(p: NetworkProfile, localFile: File, remoteDir: String) {
        val session = JSch().getSession(p.username, p.host, p.port)
        session.setPassword(p.password)
        session.setConfig("StrictHostKeyChecking", "no")
        session.connect(10000)
        val ch = session.openChannel("sftp") as ChannelSftp
        ch.connect(10000)
        try {
            val target = if (remoteDir.endsWith("/")) "$remoteDir${localFile.name}" else "$remoteDir/${localFile.name}"
            FileInputStream(localFile).use { fis -> ch.put(fis, target) }
        } finally {
            ch.disconnect()
            session.disconnect()
        }
    }

    private fun listWebDav(p: NetworkProfile, subPath: String): List<RemoteEntry> {
        val baseUrl = p.host.trimEnd('/')
        val url = "$baseUrl/${subPath.trimStart('/')}"
        val reqBuilder = Request.Builder()
            .url(url)
            .method("PROPFIND", "".toRequestBody("text/xml".toMediaTypeOrNull()))
            .header("Depth", "1")
        if (p.username.isNotBlank()) {
            reqBuilder.header("Authorization", Credentials.basic(p.username, p.password))
        }
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val xml = resp.body?.string() ?: ""
            val hrefRegex = Regex("<(?:[a-zA-Z0-9]+:)?href>([^<]+)</(?:[a-zA-Z0-9]+:)?href>")
            val matches = hrefRegex.findAll(xml).map { it.groupValues[1] }.toList()
            return matches.drop(1).map { href ->
                val isDir = href.endsWith("/")
                val clean = href.trimEnd('/')
                val name = clean.substringAfterLast('/')
                RemoteEntry(name, clean, isDir, 0L)
            }
        }
    }

    private fun downloadWebDav(p: NetworkProfile, remotePath: String, localDest: File) {
        val url = if (remotePath.startsWith("http")) remotePath else "${p.host.trimEnd('/')}/${remotePath.trimStart('/')}"
        val req = Request.Builder().url(url).apply {
            if (p.username.isNotBlank()) header("Authorization", Credentials.basic(p.username, p.password))
        }.build()
        httpClient.newCall(req).execute().use { resp ->
            resp.body?.byteStream()?.use { input ->
                FileOutputStream(localDest).use { output -> input.copyTo(output) }
            }
        }
    }

    private fun uploadWebDav(p: NetworkProfile, localFile: File, remoteDir: String) {
        val url = "${p.host.trimEnd('/')}/${remoteDir.trim('/')}/${localFile.name}"
        val req = Request.Builder().url(url)
            .put(localFile.asRequestBody("application/octet-stream".toMediaTypeOrNull()))
            .apply {
                if (p.username.isNotBlank()) header("Authorization", Credentials.basic(p.username, p.password))
            }.build()
        httpClient.newCall(req).execute().close()
    }
}
