package com.example.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PrivateVaultStorageTest {

    private lateinit var storage: PrivateVaultStorage
    private lateinit var keyProvider: VaultKeyProvider

    @Before
    fun setup() {
        val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        keyProvider = object : VaultKeyProvider {
            override fun getOrCreateKey(): SecretKey = key
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        storage = PrivateVaultStorage(context, keyProvider)
        storage.vaultDir.listFiles()?.forEach { it.delete() }
        storage.clearStreamCache()
    }

    @After
    fun tearDown() {
        storage.vaultDir.listFiles()?.forEach { it.delete() }
        storage.clearStreamCache()
    }

    @Test
    fun multiChunkEncryptAndDecryptRoundTripPreservesExactBytes() {
        // 160 KB spans 3 chunks (64 KB + 64 KB + 32 KB) to verify TAG_CHUNK, AAD index, and TAG_EOF.
        val payload = ByteArray(160 * 1024) { idx -> ((idx * 31 + 17) and 0xFF).toByte() }
        val fileName = storage.encryptStream(42L, ByteArrayInputStream(payload))

        assertEquals("vault_42.enc", fileName)
        assertTrue(storage.isEncrypted(42L))

        val decrypted = storage.decryptToBytes(42L)
        assertNotNull(decrypted)
        assertArrayEquals(payload, decrypted)
    }

    @Test
    fun decryptToBytesEnforcesLimitWhileStreaming() {
        val payload = ByteArray(96 * 1024) { (it % 239).toByte() }
        storage.encryptStream(88L, ByteArrayInputStream(payload))

        assertNull(storage.decryptToBytes(88L, maxBytes = payload.size.toLong() - 1L))
        assertArrayEquals(payload, storage.decryptToBytes(88L, maxBytes = payload.size.toLong()))
        assertNull(storage.decryptToBytes(88L, maxBytes = -1L))
    }

    @Test
    fun failedReplacementKeepsPreviousEncryptedItemReadable() {
        val original = "original private photo".toByteArray()
        storage.encryptStream(89L, ByteArrayInputStream(original))

        val failingInput = object : InputStream() {
            override fun read(): Int = throw IOException("simulated source failure")
        }
        try {
            storage.encryptStream(89L, failingInput)
        } catch (_: IOException) {
            // Expected: a failed replacement must not destroy the previous vault file.
        }

        assertArrayEquals(original, storage.decryptToBytes(89L))
    }

    @Test
    fun trailingBytesAfterEndMarkerAreRejected() {
        storage.encryptStream(90L, ByteArrayInputStream("valid".toByteArray()))
        storage.encryptedFileFor(90L).appendBytes(byteArrayOf(0x55))

        val result = storage.decryptToOutputStream(90L, ByteArrayOutputStream())
        assertTrue(result.isFailure)
    }

    @Test
    fun emptyStreamEncryptsAndDecryptsCleanly() {
        storage.encryptStream(7L, ByteArrayInputStream(ByteArray(0)))
        val out = ByteArrayOutputStream()
        val result = storage.decryptToOutputStream(7L, out)
        assertTrue(result.isSuccess)
        assertEquals(0L, result.getOrNull())
        assertEquals(0, out.size())
    }

    @Test
    fun tamperedCiphertextFailsGcmAuthentication() {
        val payload = ByteArray(80 * 1024) { idx -> (idx % 251).toByte() }
        storage.encryptStream(99L, ByteArrayInputStream(payload))

        val encryptedFile = storage.encryptedFileFor(99L)
        RandomAccessFile(encryptedFile, "rw").use { raf ->
            raf.seek(40L)
            val original = raf.readByte()
            raf.seek(40L)
            raf.writeByte(original.toInt() xor 0xFF)
        }

        val out = ByteArrayOutputStream()
        val result = storage.decryptToOutputStream(99L, out)
        assertTrue(result.isFailure)
        assertNull(storage.decryptToBytes(99L))
    }

    @Test
    fun truncatedCiphertextFileFailsInsteadOfReturningPartialData() {
        val payload = ByteArray(140 * 1024) { idx -> (idx % 199).toByte() }
        storage.encryptStream(123L, ByteArrayInputStream(payload))

        val encryptedFile = storage.encryptedFileFor(123L)
        RandomAccessFile(encryptedFile, "rw").use { raf ->
            // Remove the trailing TAG_EOF byte to simulate truncation.
            raf.setLength(encryptedFile.length() - 1)
        }

        val result = storage.decryptToOutputStream(123L, ByteArrayOutputStream())
        assertTrue(result.isFailure)
    }

    @Test
    fun decryptToStreamFileAndClearStreamCacheRemoveTemporaryFiles() = runBlocking {
        val payload = "sample-video-stream-bytes".toByteArray()
        storage.encryptStream(555L, ByteArrayInputStream(payload))

        val streamFile = storage.decryptToStreamFile(555L, "mp4")
        assertNotNull(streamFile)
        assertTrue(streamFile!!.exists())
        assertArrayEquals(payload, streamFile.readBytes())

        storage.clearStreamCache()
        assertFalse(streamFile.exists())

        storage.deleteEncryptedFile(555L)
        assertFalse(storage.isEncrypted(555L))
    }

    @Test
    fun vaultUriHelpersRoundTripProperly() {
        val uriString = PrivateVaultStorage.vaultUri(987654L)
        assertTrue(PrivateVaultStorage.isVaultUri(uriString))
        assertFalse(PrivateVaultStorage.isVaultUri("content://media/external/images/media/1"))
        assertEquals(987654L, PrivateVaultStorage.parseMediaId(android.net.Uri.parse(uriString)))
    }
}
