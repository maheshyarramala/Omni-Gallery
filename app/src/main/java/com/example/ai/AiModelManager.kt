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
 * verification, companion vocab/dictionary import, atomic installation,
 * runtime validation status persistence, corruption flagging, and deletion.
 */
class AiModelManager(
    private val context: Context,
    private val aiDao: AiDao
) {
    val modelsDir: File
        get() = File(context.filesDir, MODELS_DIR_NAME).apply { mkdirs() }

    fun modelFileFor(modelId: String): File = confinedFile(modelId, ".onnx")

    fun auxFileFor(modelId: String): File = confinedFile(modelId, ".dict.txt")

    private fun confinedFile(modelId: String, suffix: String): File {
        val safeId = modelId.replace(Regex("[^a-zA-Z0-9_-]"), "")
        require(safeId.isNotEmpty()) { "Invalid model ID" }
        val baseDir = modelsDir.canonicalFile
        val target = File(baseDir, "${safeId}${suffix}").canonicalFile
        check(target.path.startsWith(baseDir.path + File.separator)) {
            "Invalid model path"
        }
        return target
    }

    fun getAvailableStorageBytes(): Long = runCatching {
        StatFs(modelsDir.absolutePath).availableBytes
    }.getOrDefault(0L)

    fun getTotalInstalledSizeBytes(): Long = runCatching {
        modelsDir.listFiles()
            ?.filter { it.isFile && (it.name.endsWith(".onnx") || it.name.endsWith(".dict.txt")) }
            ?.sumOf { it.length() } ?: 0L
    }.getOrDefault(0L)

    fun isModelFilePresent(modelId: String): Boolean {
        val file = runCatching { modelFileFor(modelId) }.getOrNull() ?: return false
        return file.exists() && file.length() > 0L
    }

    fun isAuxFilePresent(modelId: String): Boolean {
        val file = runCatching { auxFileFor(modelId) }.getOrNull() ?: return false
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

    suspend fun importAuxFileFromUri(modelId: String, sourceUri: Uri): Result<File> = withContext(Dispatchers.IO) {
        val spec = AiModelsCatalog.findById(modelId)
            ?: return@withContext Result.failure(IllegalArgumentException("Unknown model: $modelId"))
        runCatching {
            val dest = auxFileFor(modelId)
            val tmp = File(modelsDir, "${modelId}.dict.tmp")
            try {
                val input = context.contentResolver.openInputStream(sourceUri)
                    ?: throw IllegalStateException("Could not open companion file")
                var bytes = 0L
                input.use { src ->
                    FileOutputStream(tmp).use { fos ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = src.read(buf)
                            if (read == -1) break
                            fos.write(buf, 0, read)
                            bytes += read
                        }
                        fos.flush()
                    }
                }
                check(bytes > 0L) { "Selected vocabulary/dictionary file is empty" }
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
                val existing = aiDao.getModel(modelId)
                if (existing != null) {
                    aiDao.upsertModel(existing.copy(auxFileName = dest.name, updatedAt = System.currentTimeMillis()))
                } else {
                    aiDao.upsertModel(
                        AiModelEntity(
                            modelId = spec.modelId,
                            displayName = spec.displayName,
                            version = spec.version,
                            auxFileName = dest.name,
                            status = AiModelEntity.STATUS_NOT_INSTALLED
                        )
                    )
                }
                dest
            } catch (err: Throwable) {
                tmp.delete()
                throw err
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

            val existing = aiDao.getModel(spec.modelId)
            val entity = AiModelEntity(
                modelId = spec.modelId,
                displayName = spec.displayName,
                version = spec.version,
                localFileName = destFile.name,
                expectedSha256 = normalizedExpected,
                actualSha256 = actualSha,
                sizeBytes = totalBytes,
                // Do NOT mark VERIFIED_ACTIVE until real ONNX shape validation succeeds.
                status = AiModelEntity.STATUS_INSTALLED,
                inferenceValidated = false,
                auxFileName = existing?.auxFileName,
                updatedAt = System.currentTimeMillis()
            )
            aiDao.upsertModel(entity)
            return entity
        } catch (error: Throwable) {
            tempFile.delete()
            throw error
        }
    }

    suspend fun updateValidationResult(
        modelId: String,
        validated: Boolean,
        inputShapeInfo: String,
        outputShapeInfo: String,
        incompatible: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val record = aiDao.getModel(modelId) ?: return@withContext
        val status = when {
            validated -> AiModelEntity.STATUS_VERIFIED_ACTIVE
            incompatible -> AiModelEntity.STATUS_INCOMPATIBLE
            else -> AiModelEntity.STATUS_INSTALLED
        }
        aiDao.upsertModel(
            record.copy(
                status = status,
                inferenceValidated = validated,
                inputShapeInfo = inputShapeInfo,
                outputShapeInfo = outputShapeInfo,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun verifyInstalledModel(modelId: String): Boolean = withContext(Dispatchers.IO) {
        val record = aiDao.getModel(modelId) ?: return@withContext false
        val file = runCatching { modelFileFor(modelId) }.getOrNull() ?: return@withContext false
        if (!file.exists() || file.length() <= 0L) {
            aiDao.upsertModel(
                record.copy(
                    status = AiModelEntity.STATUS_NOT_INSTALLED,
                    inferenceValidated = false,
                    updatedAt = System.currentTimeMillis()
                )
            )
            return@withContext false
        }
        val actualSha = computeSha256(file)
        val expected = record.actualSha256?.lowercase(Locale.ROOT)
            ?.ifBlank { record.expectedSha256.lowercase(Locale.ROOT) }
            .orEmpty()
        val ok = expected.isEmpty() || actualSha == expected
        aiDao.upsertModel(
            record.copy(
                status = if (!ok) {
                    AiModelEntity.STATUS_CORRUPTED
                } else if (record.inferenceValidated) {
                    AiModelEntity.STATUS_VERIFIED_ACTIVE
                } else {
                    AiModelEntity.STATUS_INSTALLED
                },
                inferenceValidated = ok && record.inferenceValidated,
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
        runCatching {
            val aux = auxFileFor(modelId)
            if (aux.exists()) aux.delete()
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
