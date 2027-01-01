package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.db.AlbumEntity
import com.example.data.db.AlbumWithStats
import com.example.data.db.FavoriteEntity
import com.example.data.db.GalleryDatabase
import com.example.data.db.HiddenMediaEntity
import com.example.data.db.PhotoMetadataEntity
import com.example.data.db.RecycleBinEntity
import com.example.data.db.TagEntity
import com.example.data.db.TagWithCount
import com.example.data.media.MediaAccessLevel
import com.example.data.media.MediaFileOperations
import com.example.data.media.MediaStoreScanner
import com.example.data.model.DateRangeFilter
import com.example.data.model.GalleryFilterState
import com.example.data.model.MediaItemUi
import com.example.data.model.MediaTypeFilter
import com.example.data.model.TagChipInfo
import com.example.data.model.TagMatchMode
import com.example.data.model.TagPalette
import com.example.data.prefs.SettingsDataStore
import com.example.security.PrivateVaultStorage
import android.content.IntentSender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import androidx.room.withTransaction
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class GalleryRepository(
    context: Context,
    private val db: GalleryDatabase,
    val settingsDataStore: SettingsDataStore,
    val vaultStorage: PrivateVaultStorage = PrivateVaultStorage(context)
) {
    private val mediaDao = db.mediaDao()
    private val tagDao = db.tagDao()
    private val albumDao = db.albumDao()

    val scanner = MediaStoreScanner(context, mediaDao, albumDao)
    val fileOps = MediaFileOperations(context)

    fun checkMediaAccess(): MediaAccessLevel = scanner.checkMediaAccess()
    fun requiredPermissions(): Array<String> = scanner.requiredPermissions()

    suspend fun getDeviceMediaCount(): Int = withContext(Dispatchers.IO) {
        mediaDao.getDeviceMediaCount()
    }

    suspend fun rescanMedia(): Int {
        val signature = scanner.computeMediaStoreSignature()
        val count = scanner.scanAndSync()
        settingsDataStore.setLastScanInfo(System.currentTimeMillis(), signature?.token)
        return count
    }

    /**
     * Checks a lightweight MediaStore signature first and only runs a full scan/sync
     * when new, edited, or deleted media is detected (or when the cache is unexpectedly empty).
     * Returns true if a scan actually ran.
     */
    suspend fun syncMediaIfChanged(): Boolean {
        val current = scanner.computeMediaStoreSignature() ?: return false
        val stored = settingsDataStore.getLastMediaSignature()
        val cachedCount = mediaDao.getDeviceMediaCount()

        val cacheIsValid = current.token == stored && (cachedCount > 0 || current.totalItems == 0)
        if (cacheIsValid) return false

        scanner.scanAndSync()
        settingsDataStore.setLastScanInfo(System.currentTimeMillis(), current.token)
        return true
    }

    suspend fun importPickedUris(uris: List<Uri>): Int = scanner.importPickedUris(uris)

    // Base reactive stream of visible media (excludes recycle bin & private media)
    val allEnrichedMedia: Flow<List<MediaItemUi>> = combine(
        mediaDao.observeAllMedia(),
        mediaDao.observeFavoriteIds(),
        mediaDao.observeHiddenMediaIdsByReason(HiddenMediaEntity.REASON_PRIVATE),
        tagDao.observeAllMediaTagPairs(),
        mediaDao.observeRecycledIds()
    ) { mediaList, favIds, privateIds, tagPairs, recycledIds ->
        val favSet = favIds.toHashSet()
        val privateSet = privateIds.toHashSet()
        val recycledSet = recycledIds.toHashSet()
        val tagsByMedia = tagPairs.groupBy({ it.mediaId }) {
            TagChipInfo(it.tagId, it.name, it.colorHex)
        }

        mediaList
            .asSequence()
            .filterNot { it.id in recycledSet }
            .map { entity ->
                MediaItemUi(
                    entity = entity,
                    isFavorite = entity.id in favSet,
                    isPrivate = entity.id in privateSet,
                    tags = tagsByMedia[entity.id].orEmpty()
                )
            }
            .toList()
    }.flowOn(Dispatchers.Default)

    val allAlbums: Flow<List<AlbumEntity>> = albumDao.observeAllAlbums()
    val tagsWithCounts: Flow<List<TagWithCount>> = tagDao.observeTagsWithCounts()
    val recentTags: Flow<List<TagEntity>> = tagDao.observeRecentTags(16)
    val recycleBinItems: Flow<List<RecycleBinEntity>> = mediaDao.observeRecycleBin()

    val albumsWithStats: Flow<List<AlbumWithStats>> = combine(
        allEnrichedMedia,
        albumDao.observeAllAlbums()
    ) { mediaList, albumEntities ->
        val mediaByBucket = mediaList.filterNot { it.isPrivate }.groupBy { it.bucketId }
        val result = mutableListOf<AlbumWithStats>()
        val seenBuckets = mutableSetOf<Long>()

        for (album in albumEntities) {
            seenBuckets.add(album.bucketId)
            val items = mediaByBucket[album.bucketId].orEmpty()
            val cover = album.coverUri ?: items.firstOrNull()?.contentUri
            val latest = items.maxOfOrNull { it.dateTaken } ?: 0L
            result.add(
                AlbumWithStats(
                    bucketId = album.bucketId,
                    name = album.name,
                    relativePath = album.relativePath,
                    isHidden = album.isHidden,
                    isExcluded = album.isExcluded,
                    isCustomAlbum = album.isCustomAlbum,
                    coverUri = cover,
                    itemCount = items.size,
                    latestDate = latest
                )
            )
        }

        for ((bucketId, items) in mediaByBucket) {
            if (bucketId !in seenBuckets && items.isNotEmpty()) {
                result.add(
                    AlbumWithStats(
                        bucketId = bucketId,
                        name = items.first().bucketName,
                        relativePath = items.first().entity.relativePath,
                        isHidden = false,
                        isExcluded = false,
                        isCustomAlbum = false,
                        coverUri = items.first().contentUri,
                        itemCount = items.size,
                        latestDate = items.maxOf { it.dateTaken }
                    )
                )
            }
        }
        result.sortedWith(compareByDescending<AlbumWithStats> { it.itemCount }.thenBy { it.name.lowercase() })
    }

    // ---- Smart Tagging Operations ----

    suspend fun createOrGetTag(
        rawName: String,
        colorHex: String = TagPalette.Colors.first(),
        description: String = ""
    ): Result<TagEntity> = withContext(Dispatchers.IO) {
        val cleanName = rawName.trim()
        if (cleanName.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Tag name cannot be empty"))
        }
        val normalized = normalizeTagName(cleanName)
        val existing = tagDao.findByNormalizedName(normalized)
        if (existing != null) {
            return@withContext Result.success(existing)
        }
        val now = System.currentTimeMillis()
        val id = tagDao.insertTag(
            TagEntity(
                name = cleanName,
                normalizedName = normalized,
                colorHex = colorHex,
                description = description.trim(),
                createdAt = now,
                lastUsedAt = now
            )
        )
        val resolved = if (id > 0L) {
            tagDao.getTagById(id)
        } else {
            tagDao.findByNormalizedName(normalized)
        }
        if (resolved != null) {
            Result.success(resolved)
        } else {
            Result.failure(IllegalStateException("Failed to create tag"))
        }
    }

    suspend fun updateTag(
        tagId: Long,
        newName: String,
        colorHex: String,
        description: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanName = newName.trim()
        if (cleanName.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Tag name cannot be empty"))
        }
        val normalized = normalizeTagName(cleanName)
        val conflict = tagDao.findByNormalizedName(normalized)
        if (conflict != null && conflict.tagId != tagId) {
            return@withContext Result.failure(IllegalStateException("A tag with that name already exists"))
        }
        tagDao.updateTagDetails(tagId, cleanName, normalized, colorHex, description.trim())
        Result.success(Unit)
    }

    suspend fun deleteTag(tagId: Long) = withContext(Dispatchers.IO) {
        tagDao.deleteTagById(tagId)
    }

    suspend fun assignTagsToMedia(mediaIds: List<Long>, tagIds: List<Long>) = withContext(Dispatchers.IO) {
        tagDao.assignTagsToMediaBatch(mediaIds, tagIds)
    }

    suspend fun removeTagsFromMedia(mediaIds: List<Long>, tagIds: List<Long>) = withContext(Dispatchers.IO) {
        tagDao.removeTagsFromMediaBatch(mediaIds, tagIds)
    }

    suspend fun setTagsForMedia(mediaId: Long, desiredTagIds: Set<Long>) = withContext(Dispatchers.IO) {
        val current = tagDao.getTagIdsForMedia(mediaId).toSet()
        val toAdd = desiredTagIds - current
        val toRemove = current - desiredTagIds
        if (toAdd.isNotEmpty()) {
            tagDao.assignTagsToMediaBatch(listOf(mediaId), toAdd.toList())
        }
        if (toRemove.isNotEmpty()) {
            tagDao.deleteCrossRefsForMedia(mediaId, toRemove.toList())
        }
    }

    // ---- Media Actions ----

    suspend fun toggleFavorite(mediaId: Long) = withContext(Dispatchers.IO) {
        if (mediaDao.isFavorite(mediaId)) {
            mediaDao.deleteFavorite(mediaId)
        } else {
            mediaDao.insertFavorite(FavoriteEntity(mediaId))
        }
    }

    suspend fun setFavoriteBatch(mediaIds: List<Long>, favorite: Boolean) = withContext(Dispatchers.IO) {
        if (favorite) {
            mediaDao.insertFavorites(mediaIds.map { FavoriteEntity(it) })
        } else {
            mediaIds.chunked(400).forEach { mediaDao.deleteFavorites(it) }
        }
    }

    suspend fun renameMedia(media: PhotoMetadataEntity, newName: String): Result<String> {
        val clean = newName.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Filename cannot be empty"))
        val finalName = if (clean.contains('.') || !media.displayName.contains('.')) {
            clean
        } else {
            val ext = media.displayName.substringAfterLast('.')
            "$clean.$ext"
        }
        val res = fileOps.renameInMediaStore(media, finalName)
        if (res.isSuccess) {
            // Stable mediaId keeps ALL tags, favorites, and vault associations intact!
            mediaDao.renameMedia(media.id, finalName)
        }
        return res
    }

    suspend fun moveOrCopyMedia(
        items: List<PhotoMetadataEntity>,
        targetAlbum: AlbumEntity,
        isCopy: Boolean
    ): Result<MoveCopyOperationResult> = withContext(Dispatchers.IO) {
        var successCount = 0
        val originalsNeedingConsent = mutableListOf<PhotoMetadataEntity>()
        for (item in items) {
            if (targetAlbum.isCustomAlbum && !isCopy) {
                // Virtual album organization keeps original file & preserves all tags
                mediaDao.moveMedia(
                    mediaId = item.id,
                    newBucketId = targetAlbum.bucketId,
                    newBucketName = targetAlbum.name,
                    newRelativePath = targetAlbum.relativePath,
                    newUri = item.contentUri
                )
                successCount++
            } else {
                val copyResult = fileOps.copyMediaToAlbum(item, targetAlbum.name)
                if (copyResult.isSuccess) {
                    val newEntity = copyResult.getOrThrow()
                    db.withTransaction {
                        mediaDao.upsert(newEntity)
                        if (!isCopy) {
                            val existingTags = tagDao.getTagIdsForMedia(item.id)
                            if (existingTags.isNotEmpty()) {
                                tagDao.assignTagsToMediaBatch(listOf(newEntity.id), existingTags)
                            }
                            if (mediaDao.isFavorite(item.id)) {
                                mediaDao.insertFavorite(FavoriteEntity(newEntity.id))
                            }
                        }
                    }
                    if (!isCopy) {
                        val deletedDirectly = fileOps.deleteFromMediaStore(item)
                        if (deletedDirectly) {
                            removeMediaRecordsFromDb(listOf(item.id), removeFromBin = true)
                        } else {
                            // Keep old DB row until user approves Android 11+ delete consent.
                            originalsNeedingConsent.add(item)
                        }
                    }
                    successCount++
                }
            }
        }
        val deleteSender = if (originalsNeedingConsent.isNotEmpty()) {
            fileOps.createDeleteRequestSender(originalsNeedingConsent)
        } else null
        Result.success(
            MoveCopyOperationResult(
                processedCount = successCount,
                pendingDeleteIds = originalsNeedingConsent.map { it.id },
                deleteOriginalSender = deleteSender
            )
        )
    }

    suspend fun moveToRecycleBin(items: List<PhotoMetadataEntity>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entries = items.map {
            RecycleBinEntity(
                mediaId = it.id,
                originalUri = it.contentUri,
                originalBucketId = it.bucketId,
                originalRelativePath = it.relativePath,
                displayName = it.displayName,
                mimeType = it.mimeType,
                isVideo = it.isVideo,
                sizeBytes = it.sizeBytes,
                deletedAt = now,
                expiresAt = now + RecycleBinEntity.THIRTY_DAYS_MS
            )
        }
        mediaDao.insertRecycleBinItems(entries)
    }

    suspend fun restoreFromRecycleBin(mediaIds: List<Long>) = withContext(Dispatchers.IO) {
        mediaDao.deleteRecycleBinItems(mediaIds)
    }

    suspend fun permanentlyDelete(items: List<RecycleBinEntity>): DeleteOperationResult =
        withContext(Dispatchers.IO) {
            val deletedIds = ArrayList<Long>(items.size)
            val needsConsent = mutableListOf<PhotoMetadataEntity>()
            for (entry in items) {
                val media = mediaDao.getMediaById(entry.mediaId)
                val isVault = (media != null && PrivateVaultStorage.isVaultUri(media.contentUri)) ||
                    PrivateVaultStorage.isVaultUri(entry.originalUri)
                if (media == null || isVault || media.isLocalImport) {
                    vaultStorage.deleteEncryptedFile(entry.mediaId)
                    deletedIds.add(entry.mediaId)
                } else {
                    val deletedDirectly = fileOps.deleteFromMediaStore(media)
                    if (deletedDirectly) {
                        vaultStorage.deleteEncryptedFile(entry.mediaId)
                        deletedIds.add(entry.mediaId)
                    } else {
                        needsConsent.add(media)
                    }
                }
            }
            if (deletedIds.isNotEmpty()) {
                removeMediaRecordsFromDb(deletedIds, removeFromBin = true)
            }
            val deleteSender = if (needsConsent.isNotEmpty()) {
                fileOps.createDeleteRequestSender(needsConsent)
            } else null
            DeleteOperationResult(
                deletedCount = deletedIds.size,
                pendingDeleteIds = needsConsent.map { it.id },
                deleteOriginalSender = deleteSender
            )
        }

    suspend fun permanentlyDeleteMediaDirectly(items: List<PhotoMetadataEntity>): DeleteOperationResult =
        withContext(Dispatchers.IO) {
            val deletedIds = ArrayList<Long>(items.size)
            val needsConsent = mutableListOf<PhotoMetadataEntity>()
            for (item in items) {
                if (PrivateVaultStorage.isVaultUri(item.contentUri) || item.isLocalImport) {
                    vaultStorage.deleteEncryptedFile(item.id)
                    deletedIds.add(item.id)
                } else {
                    val deletedDirectly = fileOps.deleteFromMediaStore(item)
                    if (deletedDirectly) {
                        vaultStorage.deleteEncryptedFile(item.id)
                        deletedIds.add(item.id)
                    } else {
                        needsConsent.add(item)
                    }
                }
            }
            if (deletedIds.isNotEmpty()) {
                removeMediaRecordsFromDb(deletedIds, removeFromBin = false)
            }
            val deleteSender = if (needsConsent.isNotEmpty()) {
                fileOps.createDeleteRequestSender(needsConsent)
            } else null
            DeleteOperationResult(
                deletedCount = deletedIds.size,
                pendingDeleteIds = needsConsent.map { it.id },
                deleteOriginalSender = deleteSender
            )
        }

    suspend fun finalizePendingDelete(mediaIds: List<Long>, removeFromBin: Boolean) =
        withContext(Dispatchers.IO) {
            if (mediaIds.isEmpty()) return@withContext
            mediaIds.forEach { vaultStorage.deleteEncryptedFile(it) }
            removeMediaRecordsFromDb(mediaIds, removeFromBin = removeFromBin)
        }

    private suspend fun removeMediaRecordsFromDb(ids: List<Long>, removeFromBin: Boolean) {
        if (ids.isEmpty()) return
        db.withTransaction {
            ids.chunked(400).forEach { chunk ->
                if (removeFromBin) {
                    mediaDao.deleteRecycleBinItems(chunk)
                }
                mediaDao.deleteByIds(chunk)
                tagDao.deleteAllTagsForMediaIds(chunk)
                mediaDao.deleteFavorites(chunk)
                mediaDao.removeHiddenMedia(chunk)
            }
        }
    }

    suspend fun emptyRecycleBin(allItems: List<RecycleBinEntity>): DeleteOperationResult =
        permanentlyDelete(allItems)

    // ---- Private Vault & Album Management ----

    /**
     * Encrypts files into app-private AES-256-GCM storage when locking, or decrypts and
     * restores them back to MediaStore when unlocking (remapping tags/favorites to the new
     * MediaStore ID atomically so no duplicate rows appear on rescan).
     *
     * Returns an optional [IntentSender] on Android 11+ when the OS requires user
     * confirmation to delete the original unencrypted file from shared storage.
     */
    suspend fun setMediaPrivate(
        mediaIds: List<Long>,
        isPrivate: Boolean
    ): VaultOperationResult = withContext(Dispatchers.IO) {
        if (isPrivate) {
            val existingHidden = mediaDao.getHiddenMediaByIds(mediaIds).associateBy { it.mediaId }
            val originalsNeedingDeleteConsent = mutableListOf<PhotoMetadataEntity>()
            var encryptedCount = 0
            var failedCount = 0

            for (mediaId in mediaIds) {
                val media = mediaDao.getMediaById(mediaId) ?: continue
                if (PrivateVaultStorage.isVaultUri(media.contentUri) && vaultStorage.isEncrypted(mediaId)) {
                    val prev = existingHidden[mediaId]
                    mediaDao.insertHiddenMedia(
                        listOf(
                            HiddenMediaEntity(
                                mediaId = mediaId,
                                hiddenAt = prev?.hiddenAt ?: System.currentTimeMillis(),
                                reason = HiddenMediaEntity.REASON_PRIVATE,
                                encryptedPath = prev?.encryptedPath ?: vaultStorage.encryptedFileFor(mediaId).name,
                                originalUri = prev?.originalUri
                            )
                        )
                    )
                    encryptedCount++
                    continue
                }
                val sourceUri = Uri.parse(media.contentUri)
                val encResult = vaultStorage.encryptFromUri(mediaId, sourceUri)
                if (encResult.isSuccess) {
                    val encFileName = encResult.getOrThrow()
                    // Commit hidden_media + omni-vault:// BEFORE deleting from MediaStore so any
                    // ContentObserver rescan immediately skips this ID and preserves omni-vault://.
                    db.withTransaction {
                        mediaDao.insertHiddenMedia(
                            listOf(
                                HiddenMediaEntity(
                                    mediaId = mediaId,
                                    reason = HiddenMediaEntity.REASON_PRIVATE,
                                    encryptedPath = encFileName,
                                    originalUri = media.contentUri
                                )
                            )
                        )
                        mediaDao.updateMediaContentUri(mediaId, PrivateVaultStorage.vaultUri(mediaId))
                    }
                    val deletedDirectly = fileOps.deleteFromMediaStore(media)
                    if (!deletedDirectly && !media.isLocalImport) {
                        originalsNeedingDeleteConsent.add(media)
                    }
                    encryptedCount++
                } else {
                    failedCount++
                }
            }
            val deleteSender = if (originalsNeedingDeleteConsent.isNotEmpty()) {
                fileOps.createDeleteRequestSender(originalsNeedingDeleteConsent)
            } else null
            VaultOperationResult(
                processedCount = encryptedCount,
                failedCount = failedCount,
                deleteOriginalSender = deleteSender
            )
        } else {
            val existingHidden = mediaDao.getHiddenMediaByIds(mediaIds).associateBy { it.mediaId }
            var restoredCount = 0
            var failedCount = 0

            for (mediaId in mediaIds) {
                val media = mediaDao.getMediaById(mediaId)
                val hiddenRow = existingHidden[mediaId]
                if (media != null && vaultStorage.isEncrypted(mediaId)) {
                    val restoreResult = fileOps.restoreStreamToMediaStore(media) { out ->
                        vaultStorage.decryptToOutputStream(mediaId, out)
                    }
                    if (restoreResult.isSuccess) {
                        val restored = restoreResult.getOrThrow()
                        val rawId = restored.uri.lastPathSegment?.toLongOrNull()
                        val newId = if (rawId != null) {
                            if (media.isVideo) rawId or MediaStoreScanner.VIDEO_ID_BIT else rawId
                        } else {
                            mediaId
                        }
                        val now = System.currentTimeMillis()
                        val restoredEntity = media.copy(
                            id = newId,
                            contentUri = restored.uri.toString(),
                            relativePath = restored.relativePath,
                            bucketId = restored.bucketId,
                            bucketName = restored.bucketName,
                            dateModified = now,
                            isLocalImport = false
                        )
                        remapRestoredVaultEntity(oldId = mediaId, restoredEntity = restoredEntity)
                        vaultStorage.deleteEncryptedFile(mediaId)
                        restoredCount++
                    } else {
                        failedCount++
                    }
                } else {
                    // Legacy non-encrypted vault entry: simply restore its original URI & unhide.
                    db.withTransaction {
                        if (media != null && hiddenRow?.originalUri != null) {
                            mediaDao.updateMediaContentUri(mediaId, hiddenRow.originalUri)
                        }
                        mediaDao.removeHiddenMedia(listOf(mediaId))
                    }
                    restoredCount++
                }
            }
            VaultOperationResult(
                processedCount = restoredCount,
                failedCount = failedCount,
                deleteOriginalSender = null
            )
        }
    }

    internal suspend fun remapRestoredVaultEntity(
        oldId: Long,
        restoredEntity: PhotoMetadataEntity
    ) {
        db.withTransaction {
            val tagIds = tagDao.getTagIdsForMedia(oldId)
            val wasFavorite = mediaDao.isFavorite(oldId)

            // Remove old rows first so the unique content_uri index cannot conflict.
            mediaDao.removeHiddenMedia(listOf(oldId))
            mediaDao.deleteRecycleBinItems(listOf(oldId))
            if (restoredEntity.id != oldId) {
                mediaDao.deleteFavorites(listOf(oldId))
                tagDao.deleteAllTagsForMediaIds(listOf(oldId))
                mediaDao.deleteByIds(listOf(oldId))
            }

            mediaDao.upsert(restoredEntity)
            if (tagIds.isNotEmpty() && restoredEntity.id != oldId) {
                tagDao.assignTagsToMediaBatch(listOf(restoredEntity.id), tagIds)
            }
            if (wasFavorite && restoredEntity.id != oldId) {
                mediaDao.insertFavorite(FavoriteEntity(restoredEntity.id))
            }
        }
    }

    data class VaultOperationResult(
        val processedCount: Int,
        val failedCount: Int,
        val deleteOriginalSender: IntentSender?
    )

    data class MoveCopyOperationResult(
        val processedCount: Int,
        val pendingDeleteIds: List<Long>,
        val deleteOriginalSender: IntentSender?
    )

    data class DeleteOperationResult(
        val deletedCount: Int,
        val pendingDeleteIds: List<Long>,
        val deleteOriginalSender: IntentSender?
    )

    suspend fun createCustomAlbum(name: String): Result<AlbumEntity> = withContext(Dispatchers.IO) {
        val clean = name.trim()
        if (clean.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Album name cannot be empty"))
        val id = -1000L - (System.currentTimeMillis() and 0xFFFFFFFL)
        val album = AlbumEntity(
            bucketId = id,
            name = clean,
            relativePath = "Pictures/$clean/",
            isCustomAlbum = true
        )
        albumDao.upsertAlbum(album)
        Result.success(album)
    }

    suspend fun renameAlbum(bucketId: Long, newName: String) = withContext(Dispatchers.IO) {
        val clean = newName.trim()
        if (clean.isNotEmpty()) {
            albumDao.renameAlbum(bucketId, clean)
        }
    }

    suspend fun setAlbumHidden(bucketId: Long, hidden: Boolean) = withContext(Dispatchers.IO) {
        albumDao.setAlbumHidden(bucketId, hidden)
    }

    suspend fun setAlbumExcluded(bucketId: Long, excluded: Boolean) = withContext(Dispatchers.IO) {
        albumDao.setAlbumExcluded(bucketId, excluded)
    }

    companion object {
        fun normalizeTagName(name: String): String =
            name.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

        fun applyFilters(
            items: List<MediaItemUi>,
            filter: GalleryFilterState,
            allTags: List<TagWithCount>,
            hiddenAlbumIds: Set<Long>,
            excludedAlbumIds: Set<Long>,
            showHiddenFolders: Boolean
        ): List<MediaItemUi> {
            val tagLookupByNormalized = allTags.associateBy { it.normalizedName }
            val queryTokens = filter.searchQuery
                .trim()
                .lowercase(Locale.ROOT)
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }

            var dateFormatter: SimpleDateFormat? = null
            val minDateMillis = computeMinDateMillis(filter.dateRange)

            return items.filter { item ->
                // Respect hidden/excluded albums & private vault
                if (item.isPrivate) return@filter false
                if (item.bucketId in excludedAlbumIds) return@filter false
                if (!showHiddenFolders && item.bucketId in hiddenAlbumIds && filter.selectedAlbumId != item.bucketId) {
                    return@filter false
                }

                // Album filter
                if (filter.selectedAlbumId != null && item.bucketId != filter.selectedAlbumId) {
                    return@filter false
                }

                // Media type filter
                when (filter.mediaType) {
                    MediaTypeFilter.PHOTOS -> if (item.isVideo) return@filter false
                    MediaTypeFilter.VIDEOS -> if (!item.isVideo) return@filter false
                    MediaTypeFilter.ALL -> Unit
                }

                // Favorites filter
                if (filter.favoritesOnly && !item.isFavorite) return@filter false

                // Date range filter
                if (minDateMillis > 0L && item.dateTaken < minDateMillis) return@filter false

                // Explicit tag chip filter (AND / OR)
                if (filter.selectedTagIds.isNotEmpty()) {
                    val itemTagIds = item.tags.mapTo(HashSet(item.tags.size)) { it.tagId }
                    val matched = when (filter.tagMatchMode) {
                        TagMatchMode.AND -> filter.selectedTagIds.all { it in itemTagIds }
                        TagMatchMode.OR -> filter.selectedTagIds.any { it in itemTagIds }
                    }
                    if (!matched) return@filter false
                }

                // Multi-token text search across tags, filename, album, date, mimeType
                if (queryTokens.isNotEmpty()) {
                    val tagNamesLower = item.tags.map { it.name.lowercase(Locale.ROOT) }
                    val fileLower = item.displayName.lowercase(Locale.ROOT)
                    val albumLower = item.bucketName.lowercase(Locale.ROOT)
                    val mimeLower = item.mimeType.lowercase(Locale.ROOT)
                    var cachedDateLower: String? = null

                    val tokenMatches: (String) -> Boolean = { token ->
                        val exactTag = tagLookupByNormalized[token]
                        val matchesTag = if (exactTag != null) {
                            item.tags.any { it.tagId == exactTag.tagId }
                        } else {
                            tagNamesLower.any { it.contains(token) }
                        }
                        if (matchesTag ||
                            fileLower.contains(token) ||
                            albumLower.contains(token) ||
                            mimeLower.contains(token)
                        ) {
                            true
                        } else {
                            val dateLower = cachedDateLower ?: run {
                                val fmt = dateFormatter ?: SimpleDateFormat("yyyy MMMM MMM dd EEE", Locale.getDefault()).also {
                                    dateFormatter = it
                                }
                                fmt.format(Date(item.dateTaken)).lowercase(Locale.ROOT).also { cachedDateLower = it }
                            }
                            dateLower.contains(token)
                        }
                    }

                    val textMatch = when (filter.tagMatchMode) {
                        TagMatchMode.AND -> queryTokens.all(tokenMatches)
                        TagMatchMode.OR -> queryTokens.any(tokenMatches)
                    }
                    if (!textMatch) return@filter false
                }

                true
            }
        }

        private fun computeMinDateMillis(range: DateRangeFilter): Long {
            if (range == DateRangeFilter.ALL) return 0L
            val cal = Calendar.getInstance()
            return when (range) {
                DateRangeFilter.TODAY -> {
                    cal.set(Calendar.HOUR_OF_DAY, 0)
                    cal.set(Calendar.MINUTE, 0)
                    cal.set(Calendar.SECOND, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    cal.timeInMillis
                }
                DateRangeFilter.LAST_7_DAYS -> System.currentTimeMillis() - 7L * 86_400_000L
                DateRangeFilter.LAST_30_DAYS -> System.currentTimeMillis() - 30L * 86_400_000L
                DateRangeFilter.THIS_YEAR -> {
                    cal.set(Calendar.DAY_OF_YEAR, 1)
                    cal.set(Calendar.HOUR_OF_DAY, 0)
                    cal.set(Calendar.MINUTE, 0)
                    cal.set(Calendar.SECOND, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    cal.timeInMillis
                }
                DateRangeFilter.ALL -> 0L
            }
        }
    }
}
