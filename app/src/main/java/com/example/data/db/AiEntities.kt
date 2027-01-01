package com.example.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ai_index_state",
    indices = [
        Index(value = ["date_modified"]),
        Index(value = ["ocr_version"]),
        Index(value = ["labels_version"]),
        Index(value = ["embedding_version"]),
        Index(value = ["faces_version"]),
        Index(value = ["cleaner_version"])
    ]
)
data class AiIndexStateEntity(
    @PrimaryKey @ColumnInfo(name = "media_id") val mediaId: Long,
    @ColumnInfo(name = "date_modified") val dateModified: Long,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "ocr_version") val ocrVersion: Int = 0,
    @ColumnInfo(name = "labels_version") val labelsVersion: Int = 0,
    @ColumnInfo(name = "embedding_version") val embeddingVersion: Int = 0,
    @ColumnInfo(name = "faces_version") val facesVersion: Int = 0,
    @ColumnInfo(name = "cleaner_version") val cleanerVersion: Int = 0,
    @ColumnInfo(name = "last_error") val lastError: String? = null,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ai_ocr_text",
    indices = [
        Index(value = ["normalized_text"]),
        Index(value = ["word_count"])
    ]
)
data class AiOcrTextEntity(
    @PrimaryKey @ColumnInfo(name = "media_id") val mediaId: Long,
    @ColumnInfo(name = "recognized_text") val recognizedText: String,
    @ColumnInfo(name = "normalized_text") val normalizedText: String,
    @ColumnInfo(name = "language_hint") val languageHint: String = "en",
    @ColumnInfo(name = "word_count") val wordCount: Int = 0,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ai_photo_labels",
    primaryKeys = ["media_id", "normalized_label"],
    indices = [
        Index(value = ["media_id"]),
        Index(value = ["normalized_label"]),
        Index(value = ["is_dismissed"])
    ]
)
data class AiPhotoLabelEntity(
    @ColumnInfo(name = "media_id") val mediaId: Long,
    @ColumnInfo(name = "normalized_label") val normalizedLabel: String,
    val label: String,
    val confidence: Float,
    val source: String = "MLKIT",
    @ColumnInfo(name = "is_dismissed") val isDismissed: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ai_embeddings",
    indices = [Index(value = ["model_id"])]
)
data class AiEmbeddingEntity(
    @PrimaryKey @ColumnInfo(name = "media_id") val mediaId: Long,
    @ColumnInfo(name = "model_id") val modelId: String,
    val dimension: Int,
    @ColumnInfo(name = "vector_bytes") val vectorBytes: ByteArray,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AiEmbeddingEntity) return false
        return mediaId == other.mediaId &&
            modelId == other.modelId &&
            dimension == other.dimension &&
            vectorBytes.contentEquals(other.vectorBytes) &&
            updatedAt == other.updatedAt
    }

    override fun hashCode(): Int {
        var result = mediaId.hashCode()
        result = 31 * result + modelId.hashCode()
        result = 31 * result + dimension
        result = 31 * result + vectorBytes.contentHashCode()
        result = 31 * result + updatedAt.hashCode()
        return result
    }
}

@Entity(
    tableName = "ai_person_groups",
    indices = [Index(value = ["display_name"])]
)
data class AiPersonGroupEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "person_id") val personId: Long = 0L,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "cover_media_id") val coverMediaId: Long? = null,
    @ColumnInfo(name = "is_named_by_user") val isNamedByUser: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ai_faces",
    indices = [
        Index(value = ["media_id"]),
        Index(value = ["person_id"]),
        Index(value = ["model_id"])
    ]
)
data class AiFaceEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "face_id") val faceId: Long = 0L,
    @ColumnInfo(name = "media_id") val mediaId: Long,
    @ColumnInfo(name = "person_id") val personId: Long? = null,
    @ColumnInfo(name = "left_norm") val leftNorm: Float,
    @ColumnInfo(name = "top_norm") val topNorm: Float,
    @ColumnInfo(name = "right_norm") val rightNorm: Float,
    @ColumnInfo(name = "bottom_norm") val bottomNorm: Float,
    @ColumnInfo(name = "embedding_iv") val embeddingIv: ByteArray,
    @ColumnInfo(name = "encrypted_embedding") val encryptedEmbedding: ByteArray,
    @ColumnInfo(name = "model_id") val modelId: String,
    @ColumnInfo(name = "quality_score") val qualityScore: Float = 0.5f,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AiFaceEntity) return false
        return faceId == other.faceId &&
            mediaId == other.mediaId &&
            personId == other.personId &&
            leftNorm == other.leftNorm &&
            topNorm == other.topNorm &&
            rightNorm == other.rightNorm &&
            bottomNorm == other.bottomNorm &&
            embeddingIv.contentEquals(other.embeddingIv) &&
            encryptedEmbedding.contentEquals(other.encryptedEmbedding) &&
            modelId == other.modelId &&
            qualityScore == other.qualityScore &&
            createdAt == other.createdAt
    }

    override fun hashCode(): Int {
        var result = faceId.hashCode()
        result = 31 * result + mediaId.hashCode()
        result = 31 * result + (personId?.hashCode() ?: 0)
        result = 31 * result + leftNorm.hashCode()
        result = 31 * result + topNorm.hashCode()
        result = 31 * result + rightNorm.hashCode()
        result = 31 * result + bottomNorm.hashCode()
        result = 31 * result + embeddingIv.contentHashCode()
        result = 31 * result + encryptedEmbedding.contentHashCode()
        result = 31 * result + modelId.hashCode()
        result = 31 * result + qualityScore.hashCode()
        result = 31 * result + createdAt.hashCode()
        return result
    }
}

@Entity(
    tableName = "ai_cleaner_metrics",
    indices = [
        Index(value = ["sha256_hash"]),
        Index(value = ["dhash_64"]),
        Index(value = ["is_blurry"]),
        Index(value = ["is_screenshot"]),
        Index(value = ["is_document"])
    ]
)
data class AiCleanerMetricsEntity(
    @PrimaryKey @ColumnInfo(name = "media_id") val mediaId: Long,
    @ColumnInfo(name = "sha256_hash") val sha256Hash: String? = null,
    @ColumnInfo(name = "dhash_64") val dhash64: Long? = null,
    @ColumnInfo(name = "sharpness_score") val sharpnessScore: Float = 0f,
    @ColumnInfo(name = "is_blurry") val isBlurry: Boolean = false,
    @ColumnInfo(name = "is_screenshot") val isScreenshot: Boolean = false,
    @ColumnInfo(name = "is_document") val isDocument: Boolean = false,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ai_models")
data class AiModelEntity(
    @PrimaryKey @ColumnInfo(name = "model_id") val modelId: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    val version: String,
    @ColumnInfo(name = "local_file_name") val localFileName: String? = null,
    @ColumnInfo(name = "expected_sha256") val expectedSha256: String = "",
    @ColumnInfo(name = "actual_sha256") val actualSha256: String? = null,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long = 0L,
    val status: String = STATUS_NOT_INSTALLED,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val STATUS_NOT_INSTALLED = "NOT_INSTALLED"
        const val STATUS_INSTALLED = "INSTALLED"
        const val STATUS_CORRUPTED = "CORRUPTED"
        const val STATUS_VERIFYING = "VERIFYING"
    }
}

data class PersonGroupWithStats(
    @ColumnInfo(name = "person_id") val personId: Long,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "cover_media_id") val coverMediaId: Long?,
    @ColumnInfo(name = "is_named_by_user") val isNamedByUser: Boolean,
    @ColumnInfo(name = "face_count") val faceCount: Int,
    @ColumnInfo(name = "photo_count") val photoCount: Int
)

data class AiLabelSummary(
    @ColumnInfo(name = "normalized_label") val normalizedLabel: String,
    val label: String,
    @ColumnInfo(name = "item_count") val itemCount: Int
)
