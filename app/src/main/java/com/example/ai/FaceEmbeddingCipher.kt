package com.example.ai

import com.example.security.AndroidKeyStoreProvider
import com.example.security.VaultKeyProvider
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and decrypts face embedding vectors using Android Keystore-backed
 * AES-256-GCM so biometric-derived vectors are protected at rest inside Room.
 */
class FaceEmbeddingCipher(
    private val keyProvider: VaultKeyProvider = AndroidKeyStoreProvider(FACE_KEY_ALIAS)
) {
    private val secureRandom = SecureRandom()

    data class EncryptedVector(
        val iv: ByteArray,
        val ciphertext: ByteArray
    )

    fun encrypt(vector: FloatArray): EncryptedVector {
        val plaintext = VectorMath.packFloatArray(vector)
        val iv = ByteArray(GCM_IV_LENGTH).also { secureRandom.nextBytes(it) }
        val key = keyProvider.getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(AAD)
        val ciphertext = cipher.doFinal(plaintext)
        plaintext.fill(0)
        return EncryptedVector(iv = iv, ciphertext = ciphertext)
    }

    fun decrypt(iv: ByteArray, ciphertext: ByteArray): FloatArray? = runCatching {
        if (iv.size != GCM_IV_LENGTH || ciphertext.isEmpty()) return@runCatching null
        val key = keyProvider.getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(AAD)
        val plain = cipher.doFinal(ciphertext)
        val vector = VectorMath.unpackFloatArray(plain)
        plain.fill(0)
        vector.takeIf { it.isNotEmpty() }
    }.getOrNull()

    companion object {
        const val FACE_KEY_ALIAS = "omni_gallery_face_embeddings_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
        private val AAD = "OMNIFACE_V1".toByteArray(Charsets.US_ASCII)
    }
}
