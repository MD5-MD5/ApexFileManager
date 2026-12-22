package com.myapps.apexfiles.engine

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object VaultCryptoEngine {
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val ITERATIONS = 65536

    fun vaultDir(context: Context): File = File(context.filesDir, "apex_vault").apply { mkdirs() }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)
        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    fun encryptFile(input: File, output: File, password: String) {
        val random = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { random.nextBytes(it) }
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val plain = input.readBytes()
        val encrypted = cipher.doFinal(plain)
        FileOutputStream(output).use { fos ->
            fos.write(salt)
            fos.write(iv)
            fos.write(encrypted)
        }
    }

    fun decryptFile(input: File, output: File, password: String) {
        FileInputStream(input).use { fis ->
            val salt = ByteArray(SALT_LEN)
            val iv = ByteArray(IV_LEN)
            if (fis.read(salt) != SALT_LEN || fis.read(iv) != IV_LEN) {
                throw IllegalArgumentException("Invalid encrypted file")
            }
            val cipherBytes = fis.readBytes()
            val key = deriveKey(password, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(cipherBytes)
            output.writeBytes(plain)
        }
    }

    fun moveToVault(context: Context, source: File, password: String): File {
        val out = File(vaultDir(context), "${source.name}.apexvault")
        encryptFile(source, out, password)
        source.delete()
        return out
    }

    fun restoreFromVault(vaultFile: File, destDir: File, password: String): File {
        val origName = vaultFile.name.removeSuffix(".apexvault")
        val target = FileOpsEngine.uniqueTarget(destDir, origName)
        decryptFile(vaultFile, target, password)
        vaultFile.delete()
        return target
    }

    fun secureShred(file: File): Boolean = runCatching {
        if (file.isDirectory) {
            file.listFiles()?.forEach { secureShred(it) }
            return file.delete()
        }
        val length = file.length()
        if (length > 0 && length < 50_000_000L) {
            val random = SecureRandom()
            val buf = ByteArray(8192)
            RandomAccessFile(file, "rws").use { raf ->
                var pos = 0L
                while (pos < length) {
                    random.nextBytes(buf)
                    val toWrite = minOf(buf.size.toLong(), length - pos).toInt()
                    raf.write(buf, 0, toWrite)
                    pos += toWrite
                }
            }
        }
        file.delete()
    }.getOrDefault(false)
}
