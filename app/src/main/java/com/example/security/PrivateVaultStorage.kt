package com.example.security

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface VaultKeyProvider {
    fun getOrCreateKey(): SecretKey
}

class AndroidKeyStoreProvider(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : VaultKeyProvider {

    override fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val DEFAULT_KEY_ALIAS = "omni_gallery_private_vault_key_v1"
    }
}

/**
 * Encrypts and decrypts Private Vault media inside app-private storage using
 * chunked AES-256-GCM authenticated encryption backed by Android Keystore.
 *
 * File format:
 *   [8 bytes magic "OMNIVLT1"]
 *   [4 bytes chunkSize int]
 *   Repeated records:
 *     [1 byte tag: 0x01 = chunk, 0x00 = EOF]
 *     For chunk (0x01):
 *       [12 bytes random IV]
 *       [4 bytes ciphertextLength int (> 0)]
 *       [ciphertext + 16 bytes GCM tag] (AAD = magic + 4-byte chunkIndex)
 */
class PrivateVaultStorage(
    private val context: Context,
    private val keyProvider: VaultKeyProvider = AndroidKeyStoreProvider()
) {
    private val secureRandom = SecureRandom()

    val vaultDir: File
        get() = File(context.filesDir, VAULT_DIR_NAME).apply { mkdirs() }

    val streamCacheDir: File
        get() = File(context.cacheDir, STREAM_CACHE_DIR_NAME).apply { mkdirs() }

    fun encryptedFileFor(mediaId: Long): File {
        val baseDir = vaultDir.canonicalFile
        val target = File(baseDir, "vault_${mediaId}.enc").canonicalFile
        check(target.path.startsWith(baseDir.path + File.separator)) {
            "Invalid vault path"
        }
        return target
    }

    fun isEncrypted(mediaId: Long): Boolean {
        val file = runCatching { encryptedFileFor(mediaId) }.getOrNull() ?: return false
        return file.exists() && file.length() > HEADER_BYTES
    }

    suspend fun encryptFromUri(mediaId: Long, sourceUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val input = context.contentResolver.openInputStream(sourceUri)
                ?: throw IOException("Unable to open source media for vault encryption")
            input.use { encryptStream(mediaId, it) }
        }
    }

    fun encryptStream(mediaId: Long, source: InputStream): String {
        val destFile = encryptedFileFor(mediaId)
        val tempFile = File(vaultDir, "vault_${mediaId}.tmp")
        val key = keyProvider.getOrCreateKey()

        try {
            FileOutputStream(tempFile).use { fos ->
                DataOutputStream(BufferedOutputStream(fos, IO_BUFFER_SIZE)).use { out ->
                    out.write(MAGIC)
                    out.writeInt(CHUNK_SIZE)

                    val plainBuffer = ByteArray(CHUNK_SIZE)
                    var chunkIndex = 0
                    while (true) {
                        val read = readUpTo(source, plainBuffer)
                        if (read <= 0) break

                        val iv = ByteArray(GCM_IV_LENGTH).also { secureRandom.nextBytes(it) }
                        val cipher = Cipher.getInstance(TRANSFORMATION)
                        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                        cipher.updateAAD(buildChunkAad(chunkIndex))
                        val encrypted = cipher.doFinal(plainBuffer, 0, read)

                        out.writeByte(TAG_CHUNK)
                        out.write(iv)
                        out.writeInt(encrypted.size)
                        out.write(encrypted)
                        chunkIndex++
                    }
                    // Explicit end-of-stream marker detects truncated ciphertext files.
                    out.writeByte(TAG_EOF)
                    out.flush()
                }
            }
            // Keep the previous encrypted copy until the new ciphertext is fully committed.
            val backupFile = File(vaultDir, "vault_${mediaId}.bak")
            backupFile.delete()
            val hadPreviousFile = destFile.exists()
            if (hadPreviousFile && !destFile.renameTo(backupFile)) {
                throw IOException("Unable to preserve the existing vault item")
            }

            val committed = runCatching {
                if (tempFile.renameTo(destFile)) {
                    true
                } else {
                    tempFile.copyTo(destFile, overwrite = false)
                    tempFile.delete()
                    true
                }
            }.getOrDefault(false)

            if (!committed) {
                destFile.delete()
                if (hadPreviousFile && !backupFile.renameTo(destFile)) {
                    throw IOException("Unable to restore the previous vault item after encryption failed")
                }
                throw IOException("Unable to commit encrypted vault item")
            }
            backupFile.delete()
            return destFile.name
        } catch (error: Throwable) {
            tempFile.delete()
            val backupFile = File(vaultDir, "vault_${mediaId}.bak")
            if (backupFile.exists() && !destFile.exists()) backupFile.renameTo(destFile)
            throw error
        }
    }

    fun decryptToOutputStream(mediaId: Long, output: OutputStream): Result<Long> = runCatching {
        val sourceFile = encryptedFileFor(mediaId)
        if (!sourceFile.exists()) {
            throw IOException("Encrypted vault file missing")
        }
        val key = keyProvider.getOrCreateKey()
        var totalWritten = 0L

        FileInputStream(sourceFile).use { fis ->
            DataInputStream(BufferedInputStream(fis, IO_BUFFER_SIZE)).use { input ->
                val header = ByteArray(MAGIC.size)
                input.readFully(header)
                if (!header.contentEquals(MAGIC)) {
                    throw SecurityException("Invalid vault file header")
                }
                val chunkSize = input.readInt()
                if (chunkSize <= 0 || chunkSize > MAX_CHUNK_SIZE) {
                    throw SecurityException("Invalid vault chunk size")
                }

                var chunkIndex = 0
                val bufferedOut = BufferedOutputStream(output, IO_BUFFER_SIZE)
                while (true) {
                    when (val recordTag = input.readUnsignedByte()) {
                        TAG_EOF -> {
                            if (input.read() != -1) {
                                throw SecurityException("Unexpected trailing data after vault end marker")
                            }
                            break
                        }
                        TAG_CHUNK -> {
                            val iv = ByteArray(GCM_IV_LENGTH)
                            input.readFully(iv)
                            val cipherLen = input.readInt()
                            if (cipherLen <= GCM_TAG_BYTES || cipherLen > chunkSize + GCM_TAG_BYTES) {
                                throw SecurityException("Corrupted vault chunk length")
                            }
                            val cipherBytes = ByteArray(cipherLen)
                            input.readFully(cipherBytes)

                            val cipher = Cipher.getInstance(TRANSFORMATION)
                            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                            cipher.updateAAD(buildChunkAad(chunkIndex))
                            val plain = cipher.doFinal(cipherBytes)
                            bufferedOut.write(plain)
                            totalWritten += plain.size
                            chunkIndex++
                        }
                        else -> throw SecurityException("Invalid vault record tag: $recordTag")
                    }
                }
                bufferedOut.flush()
            }
        }
        totalWritten
    }

    /**
     * Decrypts a vault image strictly in memory so no plaintext image touches disk.
     */
    fun decryptToBytes(mediaId: Long, maxBytes: Long = MAX_IN_MEMORY_IMAGE_BYTES): ByteArray? {
        val file = runCatching { encryptedFileFor(mediaId) }.getOrNull() ?: return null
        if (!file.exists()) return null
        if (maxBytes < 0L) return null
        val out = java.io.ByteArrayOutputStream()
        var written = 0L
        val boundedOutput = object : OutputStream() {
            override fun write(value: Int) {
                if (written >= maxBytes) throw IOException("Decrypted image exceeds the in-memory size limit")
                out.write(value)
                written++
            }

            override fun write(buffer: ByteArray, offset: Int, length: Int) {
                if (length < 0 || written + length > maxBytes) {
                    throw IOException("Decrypted image exceeds the in-memory size limit")
                }
                out.write(buffer, offset, length)
                written += length
            }
        }
        val result = decryptToOutputStream(mediaId, boundedOutput)
        return result.getOrNull()?.let { out.toByteArray() }
    }

    /**
     * Decrypts a vault video to an app-private transient cache file for Media3 seeking.
     * Caller MUST delete this file on dispose, and [clearStreamCache] wipes any leftovers
     * on vault lock and application startup.
     */
    suspend fun decryptToStreamFile(mediaId: Long, extension: String = "mp4"): File? = withContext(Dispatchers.IO) {
        val safeExt = extension.replace(Regex("[^a-zA-Z0-9]"), "").take(8).ifBlank { "mp4" }
        val baseDir = streamCacheDir.canonicalFile
        val outFile = File(baseDir, "stream_${mediaId}_${System.nanoTime()}.$safeExt").canonicalFile
        if (!outFile.path.startsWith(baseDir.path + File.separator)) return@withContext null

        val result = FileOutputStream(outFile).use { fos ->
            decryptToOutputStream(mediaId, fos)
        }
        if (result.isSuccess) {
            outFile
        } else {
            outFile.delete()
            null
        }
    }

    fun deleteEncryptedFile(mediaId: Long) {
        runCatching {
            val file = encryptedFileFor(mediaId)
            if (file.exists()) file.delete()
        }
    }

    fun clearStreamCache() {
        runCatching {
            streamCacheDir.listFiles()?.forEach { child ->
                if (child.isFile) child.delete()
            }
        }
    }

    private fun readUpTo(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val read = input.read(buffer, total, buffer.size - total)
            if (read == -1) break
            if (read == 0) {
                val singleByte = input.read()
                if (singleByte == -1) break
                buffer[total++] = singleByte.toByte()
            } else {
                total += read
            }
        }
        return total
    }

    private fun buildChunkAad(chunkIndex: Int): ByteArray {
        val aad = ByteArray(MAGIC.size + 4)
        System.arraycopy(MAGIC, 0, aad, 0, MAGIC.size)
        aad[MAGIC.size] = (chunkIndex ushr 24).toByte()
        aad[MAGIC.size + 1] = (chunkIndex ushr 16).toByte()
        aad[MAGIC.size + 2] = (chunkIndex ushr 8).toByte()
        aad[MAGIC.size + 3] = chunkIndex.toByte()
        return aad
    }

    companion object {
        const val VAULT_SCHEME = "omni-vault"
        private const val VAULT_DIR_NAME = "private_vault"
        private const val STREAM_CACHE_DIR_NAME = "vault_stream"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_EOF = 0
        private const val TAG_CHUNK = 1
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = 16
        private const val CHUNK_SIZE = 64 * 1024
        private const val MAX_CHUNK_SIZE = 1024 * 1024
        private const val IO_BUFFER_SIZE = 64 * 1024
        private const val MAX_IN_MEMORY_IMAGE_BYTES = 48L * 1024L * 1024L
        private val MAGIC = "OMNIVLT1".toByteArray(Charsets.US_ASCII)
        private const val HEADER_BYTES = 12L

        fun vaultUri(mediaId: Long): String = "$VAULT_SCHEME://media/$mediaId"

        fun isVaultUri(uriString: String): Boolean = uriString.startsWith("$VAULT_SCHEME://")

        fun parseMediaId(uri: Uri): Long? {
            if (uri.scheme != VAULT_SCHEME) return null
            return uri.lastPathSegment?.toLongOrNull()
        }
    }
}
