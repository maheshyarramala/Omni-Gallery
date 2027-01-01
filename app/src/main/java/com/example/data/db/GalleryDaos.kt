package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    @Query("SELECT * FROM photo_metadata ORDER BY date_taken DESC")
    fun observeAllMedia(): Flow<List<PhotoMetadataEntity>>

    @Query("SELECT * FROM photo_metadata WHERE id = :mediaId LIMIT 1")
    suspend fun getMediaById(mediaId: Long): PhotoMetadataEntity?

    @Query("SELECT id FROM photo_metadata WHERE is_local_import = 0 AND id NOT IN (SELECT media_id FROM hidden_media)")
    suspend fun getAllDeviceMediaIds(): List<Long>

    @Query("SELECT COUNT(*) FROM photo_metadata WHERE is_local_import = 0 AND id NOT IN (SELECT media_id FROM hidden_media)")
    suspend fun getDeviceMediaCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PhotoMetadataEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PhotoMetadataEntity)

    @Query("DELETE FROM photo_metadata WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE photo_metadata SET display_name = :newName, date_modified = :modifiedMs WHERE id = :mediaId")
    suspend fun renameMedia(mediaId: Long, newName: String, modifiedMs: Long = System.currentTimeMillis())

    @Query("UPDATE photo_metadata SET bucket_id = :newBucketId, bucket_name = :newBucketName, relative_path = :newRelativePath, content_uri = :newUri WHERE id = :mediaId")
    suspend fun moveMedia(
        mediaId: Long,
        newBucketId: Long,
        newBucketName: String,
        newRelativePath: String,
        newUri: String
    )

    @Query("UPDATE photo_metadata SET content_uri = :newUri WHERE id = :mediaId")
    suspend fun updateMediaContentUri(mediaId: Long, newUri: String)

    // Favorites
    @Query("SELECT media_id FROM favorites")
    fun observeFavoriteIds(): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavorite(favorite: FavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavorites(favorites: List<FavoriteEntity>)

    @Query("DELETE FROM favorites WHERE media_id = :mediaId")
    suspend fun deleteFavorite(mediaId: Long)

    @Query("DELETE FROM favorites WHERE media_id IN (:mediaIds)")
    suspend fun deleteFavorites(mediaIds: List<Long>)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE media_id = :mediaId)")
    suspend fun isFavorite(mediaId: Long): Boolean

    // Hidden & Private media
    @Query("SELECT * FROM hidden_media")
    fun observeHiddenMedia(): Flow<List<HiddenMediaEntity>>

    @Query("SELECT media_id FROM hidden_media WHERE reason = :reason")
    fun observeHiddenMediaIdsByReason(reason: String): Flow<List<Long>>

    @Query("SELECT media_id FROM hidden_media")
    suspend fun getAllHiddenMediaIds(): List<Long>

    @Query("SELECT * FROM hidden_media WHERE media_id IN (:mediaIds)")
    suspend fun getHiddenMediaByIds(mediaIds: List<Long>): List<HiddenMediaEntity>

    @Query("SELECT * FROM hidden_media WHERE media_id = :mediaId LIMIT 1")
    suspend fun getHiddenMediaById(mediaId: Long): HiddenMediaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHiddenMedia(items: List<HiddenMediaEntity>)

    @Query("DELETE FROM hidden_media WHERE media_id IN (:mediaIds)")
    suspend fun removeHiddenMedia(mediaIds: List<Long>)

    // Recycle Bin
    @Query("SELECT * FROM recycle_bin ORDER BY deleted_at DESC")
    fun observeRecycleBin(): Flow<List<RecycleBinEntity>>

    @Query("SELECT media_id FROM recycle_bin")
    fun observeRecycledIds(): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecycleBinItems(items: List<RecycleBinEntity>)

    @Query("DELETE FROM recycle_bin WHERE media_id IN (:mediaIds)")
    suspend fun deleteRecycleBinItems(mediaIds: List<Long>)

    @Query("DELETE FROM recycle_bin")
    suspend fun emptyRecycleBin()
}

@Dao
interface TagDao {
    @Query(
        """
        SELECT t.tag_id, t.name, t.normalized_name, t.color_hex, t.description,
               t.created_at, t.last_used_at,
               COUNT(DISTINCT CASE 
                   WHEN p.id IS NOT NULL AND rb.media_id IS NULL AND hm.media_id IS NULL 
                   THEN r.media_id ELSE NULL END
               ) AS item_count
        FROM tags t
        LEFT JOIN photo_tag_cross_ref r ON t.tag_id = r.tag_id
        LEFT JOIN photo_metadata p ON r.media_id = p.id
        LEFT JOIN recycle_bin rb ON r.media_id = rb.media_id
        LEFT JOIN hidden_media hm ON r.media_id = hm.media_id
        GROUP BY t.tag_id
        ORDER BY t.name COLLATE NOCASE ASC
        """
    )
    fun observeTagsWithCounts(): Flow<List<TagWithCount>>

    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE ASC")
    fun observeAllTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags ORDER BY last_used_at DESC LIMIT :limit")
    fun observeRecentTags(limit: Int = 12): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags WHERE normalized_name = :normalizedName LIMIT 1")
    suspend fun findByNormalizedName(normalizedName: String): TagEntity?

    @Query("SELECT * FROM tags WHERE tag_id = :tagId LIMIT 1")
    suspend fun getTagById(tagId: Long): TagEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity): Long

    @Update
    suspend fun updateTag(tag: TagEntity)

    @Query("UPDATE tags SET name = :newName, normalized_name = :normalizedName, color_hex = :colorHex, description = :description WHERE tag_id = :tagId")
    suspend fun updateTagDetails(tagId: Long, newName: String, normalizedName: String, colorHex: String, description: String)

    @Query("UPDATE tags SET last_used_at = :timestamp WHERE tag_id IN (:tagIds)")
    suspend fun touchTags(tagIds: List<Long>, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM tags WHERE tag_id = :tagId")
    suspend fun deleteTagById(tagId: Long)

    // Cross references
    @Query("SELECT * FROM photo_tag_cross_ref")
    fun observeAllCrossRefs(): Flow<List<PhotoTagCrossRef>>

    @Query(
        """
        SELECT r.media_id, t.tag_id, t.name, t.color_hex
        FROM photo_tag_cross_ref r
        INNER JOIN tags t ON r.tag_id = t.tag_id
        ORDER BY t.name COLLATE NOCASE ASC
        """
    )
    fun observeAllMediaTagPairs(): Flow<List<MediaTagPair>>

    @Query(
        """
        SELECT t.* FROM tags t
        INNER JOIN photo_tag_cross_ref r ON t.tag_id = r.tag_id
        WHERE r.media_id = :mediaId
        ORDER BY t.name COLLATE NOCASE ASC
        """
    )
    fun observeTagsForMedia(mediaId: Long): Flow<List<TagEntity>>

    @Query("SELECT tag_id FROM photo_tag_cross_ref WHERE media_id = :mediaId")
    suspend fun getTagIdsForMedia(mediaId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRefs(refs: List<PhotoTagCrossRef>)

    @Query("DELETE FROM photo_tag_cross_ref WHERE media_id = :mediaId AND tag_id IN (:tagIds)")
    suspend fun deleteCrossRefsForMedia(mediaId: Long, tagIds: List<Long>)

    @Query("DELETE FROM photo_tag_cross_ref WHERE media_id IN (:mediaIds) AND tag_id = :tagId")
    suspend fun deleteTagFromMediaBatch(mediaIds: List<Long>, tagId: Long)

    @Query("DELETE FROM photo_tag_cross_ref WHERE media_id IN (:mediaIds)")
    suspend fun deleteAllTagsForMediaIds(mediaIds: List<Long>)

    @Query("UPDATE photo_tag_cross_ref SET media_id = :newMediaId WHERE media_id = :oldMediaId")
    suspend fun remapMediaId(oldMediaId: Long, newMediaId: Long)

    // High-speed SQL tag searches (AND / OR)
    @Query(
        """
        SELECT p.* FROM photo_metadata p
        INNER JOIN photo_tag_cross_ref r ON p.id = r.media_id
        LEFT JOIN recycle_bin rb ON p.id = rb.media_id
        LEFT JOIN hidden_media hm ON p.id = hm.media_id
        WHERE r.tag_id IN (:tagIds)
          AND rb.media_id IS NULL
          AND hm.media_id IS NULL
        GROUP BY p.id
        HAVING COUNT(DISTINCT r.tag_id) = :tagCount
        ORDER BY p.date_taken DESC
        """
    )
    suspend fun findMediaMatchingAllTags(tagIds: List<Long>, tagCount: Int): List<PhotoMetadataEntity>

    @Query(
        """
        SELECT DISTINCT p.* FROM photo_metadata p
        INNER JOIN photo_tag_cross_ref r ON p.id = r.media_id
        LEFT JOIN recycle_bin rb ON p.id = rb.media_id
        LEFT JOIN hidden_media hm ON p.id = hm.media_id
        WHERE r.tag_id IN (:tagIds)
          AND rb.media_id IS NULL
          AND hm.media_id IS NULL
        ORDER BY p.date_taken DESC
        """
    )
    suspend fun findMediaMatchingAnyTag(tagIds: List<Long>): List<PhotoMetadataEntity>

    @Transaction
    suspend fun assignTagsToMediaBatch(mediaIds: List<Long>, tagIds: List<Long>) {
        if (mediaIds.isEmpty() || tagIds.isEmpty()) return
        val now = System.currentTimeMillis()
        val refs = ArrayList<PhotoTagCrossRef>(mediaIds.size * tagIds.size)
        for (mediaId in mediaIds) {
            for (tagId in tagIds) {
                refs.add(PhotoTagCrossRef(mediaId = mediaId, tagId = tagId, assignedAt = now))
            }
        }
        insertCrossRefs(refs)
        touchTags(tagIds, now)
    }

    @Transaction
    suspend fun removeTagsFromMediaBatch(mediaIds: List<Long>, tagIds: List<Long>) {
        if (mediaIds.isEmpty() || tagIds.isEmpty()) return
        for (tagId in tagIds) {
            // Chunk to stay safely below SQLite's 999 bind parameter limit
            mediaIds.chunked(400).forEach { chunk ->
                deleteTagFromMediaBatch(chunk, tagId)
            }
        }
    }
}

@Dao
interface AlbumDao {
    @Query("SELECT * FROM albums ORDER BY name COLLATE NOCASE ASC")
    fun observeAllAlbums(): Flow<List<AlbumEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAlbumsIgnore(albums: List<AlbumEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlbum(album: AlbumEntity)

    @Query("UPDATE albums SET is_hidden = :hidden WHERE bucket_id = :bucketId")
    suspend fun setAlbumHidden(bucketId: Long, hidden: Boolean)

    @Query("UPDATE albums SET is_excluded = :excluded WHERE bucket_id = :bucketId")
    suspend fun setAlbumExcluded(bucketId: Long, excluded: Boolean)

    @Query("UPDATE albums SET name = :newName WHERE bucket_id = :bucketId")
    suspend fun renameAlbum(bucketId: Long, newName: String)

    @Query("UPDATE albums SET cover_uri = :coverUri WHERE bucket_id = :bucketId")
    suspend fun setAlbumCover(bucketId: Long, coverUri: String?)

    @Query("DELETE FROM albums WHERE bucket_id = :bucketId AND is_custom_album = 1")
    suspend fun deleteCustomAlbum(bucketId: Long)

    @Query("SELECT * FROM albums WHERE bucket_id = :bucketId LIMIT 1")
    suspend fun getAlbumById(bucketId: Long): AlbumEntity?
}

@Dao
interface PreferenceDao {
    @Query("SELECT * FROM user_preferences")
    fun observeAll(): Flow<List<UserPreferencesEntity>>

    @Query("SELECT value FROM user_preferences WHERE key = :key LIMIT 1")
    suspend fun getValue(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setValue(entry: UserPreferencesEntity)
}
