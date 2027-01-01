package com.example.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "photo_metadata",
    indices = [
        Index(value = ["bucket_id"]),
        Index(value = ["date_taken"]),
        Index(value = ["date_modified"]),
        Index(value = ["display_name"]),
        Index(value = ["is_video"]),
        Index(value = ["content_uri"], unique = true)
    ]
)
data class PhotoMetadataEntity(
    @PrimaryKey val id: Long,
    @ColumnInfo(name = "content_uri") val contentUri: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "relative_path") val relativePath: String,
    @ColumnInfo(name = "bucket_id") val bucketId: Long,
    @ColumnInfo(name = "bucket_name") val bucketName: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "is_video") val isVideo: Boolean,
    val width: Int,
    val height: Int,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "date_added") val dateAdded: Long,
    @ColumnInfo(name = "date_modified") val dateModified: Long,
    @ColumnInfo(name = "date_taken") val dateTaken: Long,
    @ColumnInfo(name = "duration_ms") val durationMs: Long = 0L,
    @ColumnInfo(name = "is_local_import") val isLocalImport: Boolean = false
)

@Entity(
    tableName = "tags",
    indices = [
        Index(value = ["normalized_name"], unique = true),
        Index(value = ["name"]),
        Index(value = ["last_used_at"])
    ]
)
data class TagEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "tag_id") val tagId: Long = 0L,
    val name: String,
    @ColumnInfo(name = "normalized_name") val normalizedName: String,
    @ColumnInfo(name = "color_hex") val colorHex: String,
    val description: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "photo_tag_cross_ref",
    primaryKeys = ["media_id", "tag_id"],
    foreignKeys = [
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["tag_id"],
            childColumns = ["tag_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["media_id"]),
        Index(value = ["tag_id"]),
        Index(value = ["assigned_at"])
    ]
)
data class PhotoTagCrossRef(
    @ColumnInfo(name = "media_id") val mediaId: Long,
    @ColumnInfo(name = "tag_id") val tagId: Long,
    @ColumnInfo(name = "assigned_at") val assignedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "albums",
    indices = [
        Index(value = ["name"]),
        Index(value = ["is_hidden"]),
        Index(value = ["is_excluded"])
    ]
)
data class AlbumEntity(
    @PrimaryKey @ColumnInfo(name = "bucket_id") val bucketId: Long,
    val name: String,
    @ColumnInfo(name = "relative_path") val relativePath: String,
    @ColumnInfo(name = "is_hidden") val isHidden: Boolean = false,
    @ColumnInfo(name = "is_excluded") val isExcluded: Boolean = false,
    @ColumnInfo(name = "is_custom_album") val isCustomAlbum: Boolean = false,
    @ColumnInfo(name = "cover_uri") val coverUri: String? = null,
    @ColumnInfo(name = "custom_sort_order") val customSortOrder: Int = 0
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey @ColumnInfo(name = "media_id") val mediaId: Long,
    @ColumnInfo(name = "added_at") val addedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "hidden_media",
    indices = [Index(value = ["reason"])]
)
data class HiddenMediaEntity(
    @PrimaryKey @ColumnInfo(name = "media_id") val mediaId: Long,
    @ColumnInfo(name = "hidden_at") val hiddenAt: Long = System.currentTimeMillis(),
    val reason: String = REASON_PRIVATE,
    @ColumnInfo(name = "encrypted_path") val encryptedPath: String? = null,
    @ColumnInfo(name = "original_uri") val originalUri: String? = null
) {
    companion object {
        const val REASON_PRIVATE = "PRIVATE"
        const val REASON_HIDDEN = "HIDDEN"
    }
}

@Entity(
    tableName = "recycle_bin",
    indices = [Index(value = ["deleted_at"])]
)
data class RecycleBinEntity(
    @PrimaryKey @ColumnInfo(name = "media_id") val mediaId: Long,
    @ColumnInfo(name = "original_uri") val originalUri: String,
    @ColumnInfo(name = "original_bucket_id") val originalBucketId: Long,
    @ColumnInfo(name = "original_relative_path") val originalRelativePath: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "is_video") val isVideo: Boolean,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "expires_at") val expiresAt: Long = System.currentTimeMillis() + THIRTY_DAYS_MS
) {
    companion object {
        const val THIRTY_DAYS_MS = 30L * 24L * 60L * 60L * 1000L
    }
}

@Entity(tableName = "user_preferences")
data class UserPreferencesEntity(
    @PrimaryKey val key: String,
    val value: String
)

// Query projections
data class TagWithCount(
    @ColumnInfo(name = "tag_id") val tagId: Long,
    val name: String,
    @ColumnInfo(name = "normalized_name") val normalizedName: String,
    @ColumnInfo(name = "color_hex") val colorHex: String,
    val description: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long,
    @ColumnInfo(name = "item_count") val itemCount: Int
)

data class MediaTagPair(
    @ColumnInfo(name = "media_id") val mediaId: Long,
    @ColumnInfo(name = "tag_id") val tagId: Long,
    val name: String,
    @ColumnInfo(name = "color_hex") val colorHex: String
)

data class AlbumWithStats(
    @ColumnInfo(name = "bucket_id") val bucketId: Long,
    val name: String,
    @ColumnInfo(name = "relative_path") val relativePath: String,
    @ColumnInfo(name = "is_hidden") val isHidden: Boolean,
    @ColumnInfo(name = "is_excluded") val isExcluded: Boolean,
    @ColumnInfo(name = "is_custom_album") val isCustomAlbum: Boolean,
    @ColumnInfo(name = "cover_uri") val coverUri: String?,
    @ColumnInfo(name = "item_count") val itemCount: Int,
    @ColumnInfo(name = "latest_date") val latestDate: Long
)
