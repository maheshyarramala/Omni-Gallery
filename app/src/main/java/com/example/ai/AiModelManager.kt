package com.example.ai

import android.content.Context
import android.net.Uri
import android.os.StatFs
import com.example.data.db.AiDao
import com.example.data.db.AiModelEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

/**
 * Manages optional local ONNX model storage inside app-private files with
 * strict path confinement, available-space checks, SHA-256 integrity
 * verification, atomic installation, corruption flagging, and deletion.
 *
 * Keeps the app strictly offline with zero INTERNET permission by importing
 * models through Android's Storage Access Framework (OpenDocument).
 */
class AiModelManager(
    private val context: Context,
    private val aiDao: AiDao
) {
    val modelsDir: File
        get() = File(context.filesDir, MODELS_DIR_NAME).apply { mkdirs() }

    fun modelFileFor(modelId: String): File {
        val safeId = modelId.replace(Regex("[^a-zA-Z0-9_-]"), "")
        require(safeId.isNotEmpty()) { "Invalid model ID" }
        val baseDir = modelsDir.canonicalFile
        val target = File(baseDir, "${safeId}.onnx").canonicalFile
        check(target.path.startsWith(baseDir.path + File.separator)) {
            "Invalid model path"
        }
        return target
    }

    fun getAvailableStorageBytes(): Long = runCatching {
        val stat = StatFs(modelsDir.absolutePath)
        stat.availableBytes
    }.getOrDefault(0L)

    fun getTotalInstalledSizeBytes(): Long = runCatching {
        modelsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".onnx") }
            ?.sumOf { it.length() } ?: 0L
    }.getOrDefault(0L)

    fun isModelFilePresent(modelId: String): Boolean {
        val file = runCatching { modelFileFor(modelId) }.getOrNull() ?: return false
        return file.exists() && file.length() > 0L
    }

    suspend fun importModelFromUri(
        modelId: String,
        sourceUri: Uri,
        expectedSha256: String? = null
    ): Result<AiModelEntity> = withContext(Dispatchers.IO) {
        val spec = AiModelsCatalog.findById(modelId)
            ?: return@withContext Result.failure(IllegalArgumentException("Unknown model: $modelId"))
        val available = getAvailableStorageBytes()
        if (available > 0L && available < spec.requiredFreeBytes) {
            return@withContext Result.failure(
                IllegalStateException("Not enough free storage (need at least ${spec.requiredFreeBytes / (1024 * 1024)} MB)")
            )
        }
        runCatching {
            val input = context.contentResolver.openInputStream(sourceUri)
                ?: throw IllegalStateException("Could not open selected model file")
            input.use { stream ->
                importModelStream(spec, stream, expectedSha256)
            }
        }
    }

    internal suspend fun importModelStream(
        spec: AiModelSpec,
        source: InputStream,
        expectedSha256: String? = null
    ): AiModelEntity {
        val destFile = modelFileFor(spec.modelId)
        val tempFile = File(modelsDir, "${spec.modelId}.tmp")
        val normalizedExpected = (expectedSha256 ?: spec.expectedSha256)
            .trim()
            .lowercase(Locale.ROOT)

        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            FileOutputStream(tempFile).use { fos ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = source.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                    fos.write(buffer, 0, read)
                    totalBytes += read
                }
                fos.flush()
            }
            if (totalBytes <= 0L) {
                throw IllegalStateException("Model file is empty")
            }
            val actualSha = digest.digest().toHex()
            if (normalizedExpected.isNotEmpty() && actualSha != normalizedExpected) {
                throw SecurityException("SHA-256 mismatch: file integrity check failed")
            }

            if (destFile.exists()) destFile.delete()
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }

            val entity = AiModelEntity(
                modelId = spec.modelId,
                displayName = spec.displayName,
                version = spec.version,
                localFileName = destFile.name,
                expectedSha256 = normalizedExpected,
                actualSha256 = actualSha,
                sizeBytes = totalBytes,
                status = AiModelEntity.STATUS_INSTALLED,
                updatedAt = System.currentTimeMillis()
            )
            aiDao.upsertModel(entity)
            return entity
        } catch (error: Throwable) {
            tempFile.delete()
            throw error
        }
    }

    suspend fun verifyInstalledModel(modelId: String): Boolean = withContext(Dispatchers.IO) {
        val record = aiDao.getModel(modelId) ?: return@withContext false
        val file = runCatching { modelFileFor(modelId) }.getOrNull() ?: return@withContext false
        if (!file.exists() || file.length() <= 0L) {
            aiDao.upsertModel(record.copy(status = AiModelEntity.STATUS_NOT_INSTALLED, updatedAt = System.currentTimeMillis()))
            return@withContext false
        }
        val actualSha = computeSha256(file)
        val expected = record.actualSha256?.lowercase(Locale.ROOT)
            ?.ifBlank { record.expectedSha256.lowercase(Locale.ROOT) }
            .orEmpty()
        val ok = expected.isEmpty() || actualSha == expected
        aiDao.upsertModel(
            record.copy(
                status = if (ok) AiModelEntity.STATUS_INSTALLED else AiModelEntity.STATUS_CORRUPTED,
                updatedAt = System.currentTimeMillis()
            )
        )
        ok
    }

    suspend fun deleteModel(modelId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val file = modelFileFor(modelId)
            if (file.exists()) file.delete()
        }
        aiDao.deleteModelRecord(modelId)
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = fis.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    companion object {
        private const val MODELS_DIR_NAME = "ai_models"
    }
}
