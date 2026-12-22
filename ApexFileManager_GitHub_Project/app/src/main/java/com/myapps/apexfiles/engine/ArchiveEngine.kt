package com.myapps.apexfiles.engine

import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class ArchiveEntryInfo(val name: String, val size: Long, val isDirectory: Boolean)

object ArchiveEngine {

    fun createZip(files: List<File>, outputZip: File, password: String? = null) {
        val zf = if (!password.isNullOrEmpty()) ZipFile(outputZip, password.toCharArray()) else ZipFile(outputZip)
        val params = ZipParameters().apply {
            if (!password.isNullOrEmpty()) {
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
            }
        }
        files.forEach { f ->
            if (f.isDirectory) zf.addFolder(f, params) else zf.addFile(f, params)
        }
    }

    fun listArchive(archive: File, password: String? = null): List<ArchiveEntryInfo> {
        val ext = archive.extension.lowercase()
        return when {
            ext == "zip" || ext == "apk" || ext == "apks" || ext == "xapk" -> {
                val zf = if (!password.isNullOrEmpty()) ZipFile(archive, password.toCharArray()) else ZipFile(archive)
                zf.fileHeaders.map { ArchiveEntryInfo(it.fileName, it.uncompressedSize, it.isDirectory) }
            }
            ext == "7z" -> {
                val out = mutableListOf<ArchiveEntryInfo>()
                SevenZFile.builder().setFile(archive).get().use { sz ->
                    var entry = sz.nextEntry
                    while (entry != null) {
                        out.add(ArchiveEntryInfo(entry.name, entry.size, entry.isDirectory))
                        entry = sz.nextEntry
                    }
                }
                out
            }
            ext == "tar" || ext == "gz" || ext == "tgz" -> {
                val out = mutableListOf<ArchiveEntryInfo>()
                val baseStream = BufferedInputStream(FileInputStream(archive))
                val tarStream = if (ext == "gz" || ext == "tgz") {
                    TarArchiveInputStream(GzipCompressorInputStream(baseStream))
                } else {
                    TarArchiveInputStream(baseStream)
                }
                tarStream.use { tis ->
                    var entry = tis.nextEntry
                    while (entry != null) {
                        out.add(ArchiveEntryInfo(entry.name, entry.size, entry.isDirectory))
                        entry = tis.nextEntry
                    }
                }
                out
            }
            else -> emptyList()
        }
    }

    fun extractArchive(archive: File, destDir: File, password: String? = null) {
        destDir.mkdirs()
        val ext = archive.extension.lowercase()
        when {
            ext == "zip" || ext == "apks" || ext == "xapk" -> {
                val zf = if (!password.isNullOrEmpty()) ZipFile(archive, password.toCharArray()) else ZipFile(archive)
                zf.extractAll(destDir.absolutePath)
            }
            ext == "7z" -> {
                SevenZFile.builder().setFile(archive).get().use { sz ->
                    var entry = sz.nextEntry
                    val buf = ByteArray(16384)
                    while (entry != null) {
                        val outFile = safeChild(destDir, entry.name)
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                var n: Int
                                while (sz.read(buf).also { n = it } > 0) fos.write(buf, 0, n)
                            }
                        }
                        entry = sz.nextEntry
                    }
                }
            }
            ext == "tar" || ext == "gz" || ext == "tgz" -> {
                val baseStream = BufferedInputStream(FileInputStream(archive))
                val tarStream = if (ext == "gz" || ext == "tgz") {
                    TarArchiveInputStream(GzipCompressorInputStream(baseStream))
                } else {
                    TarArchiveInputStream(baseStream)
                }
                tarStream.use { tis ->
                    var entry = tis.nextEntry
                    val buf = ByteArray(16384)
                    while (entry != null) {
                        val outFile = safeChild(destDir, entry.name)
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                var n: Int
                                while (tis.read(buf).also { n = it } != -1) fos.write(buf, 0, n)
                            }
                        }
                        entry = tis.nextEntry
                    }
                }
            }
        }
    }

    fun createTarGz(files: List<File>, output: File) {
        TarArchiveOutputStream(GzipCompressorOutputStream(FileOutputStream(output))).use { tos ->
            tos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
            files.filter { it.isFile }.forEach { f ->
                val entry = TarArchiveEntry(f, f.name)
                tos.putArchiveEntry(entry)
                FileInputStream(f).use { it.copyTo(tos) }
                tos.closeArchiveEntry()
            }
        }
    }

    private fun safeChild(destDir: File, name: String): File {
        val target = File(destDir, name)
        val destCanon = destDir.canonicalPath
        val targetCanon = target.canonicalPath
        if (!targetCanon.startsWith(destCanon)) throw SecurityException("Blocked path traversal entry: $name")
        return target
    }
}
