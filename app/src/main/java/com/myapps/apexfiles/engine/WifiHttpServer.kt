package com.myapps.apexfiles.engine

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Environment
import android.util.Base64
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object WifiHttpServer {
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    @Volatile var isRunning: Boolean = false
        private set
    @Volatile var currentUrl: String = ""
        private set

    fun getLocalIpAddress(): String {
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces()
            while (ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress ?: "127.0.0.1"
                    }
                }
            }
        }
        return "127.0.0.1"
    }

    fun generateQrBitmap(text: String, size: Int = 512): Bitmap {
        val bitMatrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        for (x in 0 until size) {
            for (y in 0 until size) {
                bmp.setPixel(x, y, if (bitMatrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bmp
    }

    fun start(port: Int = 8080, password: String = "", rootDir: File = Environment.getExternalStorageDirectory()): String {
        stop()
        val ip = getLocalIpAddress()
        val ss = ServerSocket(port)
        serverSocket = ss
        isRunning = true
        currentUrl = "http://$ip:$port/"

        serverJob = CoroutineScope(Dispatchers.IO).launch {
            while (isActive && isRunning) {
                val client = runCatching { ss.accept() }.getOrNull() ?: break
                launch { handleClient(client, rootDir, password) }
            }
        }
        return currentUrl
    }

    fun stop() {
        isRunning = false
        currentUrl = ""
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
    }

    private fun handleClient(socket: Socket, rootDir: File, password: String) {
        socket.use { s ->
            val input = BufferedInputStream(s.getInputStream())
            val out = BufferedOutputStream(s.getOutputStream())
            val headerLines = mutableListOf<String>()
            val lineBuf = StringBuilder()
            var prev = -1
            while (true) {
                val b = input.read()
                if (b == -1) break
                if (prev == '\r'.code && b == '\n'.code) {
                    val line = lineBuf.toString().removeSuffix("\r")
                    lineBuf.clear()
                    if (line.isEmpty()) break
                    headerLines.add(line)
                } else {
                    lineBuf.append(b.toChar())
                }
                prev = b
            }
            if (headerLines.isEmpty()) return

            val parts = headerLines[0].split(" ")
            val method = parts.getOrElse(0) { "GET" }
            val rawTarget = parts.getOrElse(1) { "/" }
            val headers = headerLines.drop(1).associate {
                val idx = it.indexOf(':')
                if (idx > 0) it.substring(0, idx).lowercase() to it.substring(idx + 1).trim() else "" to ""
            }

            if (password.isNotEmpty()) {
                val auth = headers["authorization"] ?: ""
                val expected = "Basic " + Base64.encodeToString("apex:$password".toByteArray(), Base64.NO_WRAP)
                if (auth != expected) {
                    val resp = "HTTP/1.1 401 Unauthorized\r\nWWW-Authenticate: Basic realm=\"Apex File Manager\"\r\nContent-Length: 12\r\n\r\nUnauthorized"
                    out.write(resp.toByteArray())
                    out.flush()
                    return
                }
            }

            val pathPart = rawTarget.substringBefore("?")
            val queryPart = rawTarget.substringAfter("?", "")
            val decodedPath = URLDecoder.decode(pathPart, "UTF-8").trimStart('/')
            val targetFile = File(rootDir, decodedPath).canonicalFile
            if (!targetFile.path.startsWith(rootDir.canonicalPath)) {
                sendText(out, 403, "Forbidden")
                return
            }

            if (method == "POST" && queryPart.startsWith("upload=")) {
                val fileName = URLDecoder.decode(queryPart.removePrefix("upload="), "UTF-8").substringAfterLast('/')
                val contentLength = headers["content-length"]?.toLongOrNull() ?: 0L
                val destDir = if (targetFile.isDirectory) targetFile else targetFile.parentFile ?: rootDir
                val destFile = FileOpsEngine.uniqueTarget(destDir, fileName.ifEmpty { "upload.bin" })
                FileOutputStream(destFile).use { fos ->
                    val buf = ByteArray(16384)
                    var rem = contentLength
                    while (rem > 0) {
                        val n = input.read(buf, 0, minOf(buf.size.toLong(), rem).toInt())
                        if (n == -1) break
                        fos.write(buf, 0, n)
                        rem -= n
                    }
                }
                sendText(out, 200, "Uploaded ${destFile.name}")
                return
            }

            if (queryPart == "zip=1" && targetFile.isDirectory) {
                val zipName = "${targetFile.name.ifEmpty { "folder" }}.zip"
                val hdr = "HTTP/1.1 200 OK\r\nContent-Type: application/zip\r\nContent-Disposition: attachment; filename=\"$zipName\"\r\nConnection: close\r\n\r\n"
                out.write(hdr.toByteArray())
                ZipOutputStream(out).use { zos ->
                    targetFile.walkTopDown().filter { it.isFile }.forEach { f ->
                        val rel = f.relativeTo(targetFile).path
                        zos.putNextEntry(ZipEntry(rel))
                        FileInputStream(f).use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
                out.flush()
                return
            }

            if (targetFile.isDirectory) {
                val children = (targetFile.listFiles() ?: emptyArray())
                    .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                val html = buildString {
                    append("<!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>")
                    append("<title>Apex Wi-Fi File Server</title>")
                    append("<style>body{font-family:system-ui;background:#0f172a;color:#f8fafc;max-width:900px;margin:20px auto;padding:0 16px}")
                    append("a{color:#38bdf8;text-decoration:none}table{width:100%;border-collapse:collapse}td,th{padding:10px;border-bottom:1px solid #334155;text-align:left}")
                    append(".btn{background:#0284c7;color:#fff;padding:6px 12px;border-radius:6px;border:none;cursor:pointer}</style></head><body>")
                    append("<h2>Apex File Manager — /${decodedPath}</h2>")
                    append("<p><a class='btn' href='/${URLEncoder.encode(decodedPath, "UTF-8").replace("%2F", "/")}?zip=1'>Download Folder as ZIP</a> ")
                    append("<input type='file' id='up'><button class='btn' onclick='uploadFile()'>Upload to Here</button></p>")
                    append("<script>async function uploadFile(){const f=document.getElementById('up').files[0];if(!f)return;await fetch(location.pathname+'?upload='+encodeURIComponent(f.name),{method:'POST',body:f});location.reload();}</script>")
                    append("<table><tr><th>Name</th><th>Size</th></tr>")
                    if (decodedPath.isNotEmpty()) {
                        val parentRel = decodedPath.substringBeforeLast('/', "")
                        append("<tr><td><a href='/$parentRel'>.. (Parent Folder)</a></td><td></td></tr>")
                    }
                    for (c in children) {
                        val rel = c.relativeTo(rootDir).path.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
                        val icon = if (c.isDirectory) "📁 " else "📄 "
                        val sz = if (c.isDirectory) "Folder" else FileOpsEngine.formatSize(c.length())
                        append("<tr><td><a href='/$rel'>$icon${c.name}</a></td><td>$sz</td></tr>")
                    }
                    append("</table></body></html>")
                }
                val bytes = html.toByteArray(Charsets.UTF_8)
                val hdr = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n\r\n"
                out.write(hdr.toByteArray())
                out.write(bytes)
                out.flush()
            } else if (targetFile.isFile) {
                val hdr = "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Disposition: attachment; filename=\"${targetFile.name}\"\r\nContent-Length: ${targetFile.length()}\r\n\r\n"
                out.write(hdr.toByteArray())
                FileInputStream(targetFile).use { it.copyTo(out) }
                out.flush()
            } else {
                sendText(out, 404, "Not Found")
            }
        }
    }

    private fun sendText(out: BufferedOutputStream, code: Int, body: String) {
        val b = body.toByteArray()
        out.write("HTTP/1.1 $code OK\r\nContent-Type: text/plain\r\nContent-Length: ${b.size}\r\n\r\n".toByteArray())
        out.write(b)
        out.flush()
    }
}
