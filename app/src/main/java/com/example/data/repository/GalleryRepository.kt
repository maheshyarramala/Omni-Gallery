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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class GalleryRepository(
    context: Context,
    private val db: GalleryDatabase,
    val settingsDataStore: SettingsDataStore
) {
    private val mediaDao = db.mediaDao()
    private val tagDao = db.tagDao()
    private val albumDao = db.albumDao()

    val scanner = MediaStoreScanner(context, mediaDao, albumDao)
    val fileOps = MediaFileOperations(context)

    fun checkMediaAccess(): MediaAccessLevel = scanner.checkMediaAccess()
    fun requiredPermissions(): Array<String> = scanner.requiredPermissions()

    suspend fun rescanMedia(): Int {
        val count = scanner.scanAndSync()
        settingsDataStore.setLastScanTimestamp(System.currentTimeMillis())
        return count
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
    ): Result<Int> = withContext(Dispatchers.IO) {
        var successCount = 0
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
                    mediaDao.upsert(newEntity)
                    if (!isCopy) {
                        // Preserve tags when moving
                        val existingTags = tagDao.getTagIdsForMedia(item.id)
                        if (existingTags.isNotEmpty()) {
                            tagDao.assignTagsToMediaBatch(listOf(newEntity.id), existingTags)
                        }
                        if (mediaDao.isFavorite(item.id)) {
                            mediaDao.insertFavorite(FavoriteEntity(newEntity.id))
                        }
                        fileOps.deleteFromMediaStore(item)
                        mediaDao.deleteByIds(listOf(item.id))
                    }
                    successCount++
                }
            }
        }
        Result.success(successCount)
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

    suspend fun permanentlyDelete(items: List<RecycleBinEntity>) = withContext(Dispatchers.IO) {
        val ids = items.map { it.mediaId }
        for (entry in items) {
            val media = mediaDao.getMediaById(entry.mediaId)
            if (media != null) {
                fileOps.deleteFromMediaStore(media)
            }
        }
        mediaDao.deleteRecycleBinItems(ids)
        mediaDao.deleteByIds(ids)
        tagDao.deleteAllTagsForMediaIds(ids)
        mediaDao.deleteFavorites(ids)
        mediaDao.removeHiddenMedia(ids)
    }

    suspend fun permanentlyDeleteMediaDirectly(items: List<PhotoMetadataEntity>) = withContext(Dispatchers.IO) {
        val ids = items.map { it.id }
        items.forEach { fileOps.deleteFromMediaStore(it) }
        mediaDao.deleteByIds(ids)
        tagDao.deleteAllTagsForMediaIds(ids)
        mediaDao.deleteFavorites(ids)
        mediaDao.removeHiddenMedia(ids)
    }

    suspend fun emptyRecycleBin(allItems: List<RecycleBinEntity>) = permanentlyDelete(allItems)

    // ---- Private Vault & Album Management ----

    suspend fun setMediaPrivate(mediaIds: List<Long>, isPrivate: Boolean) = withContext(Dispatchers.IO) {
        if (isPrivate) {
            mediaDao.insertHiddenMedia(
                mediaIds.map { HiddenMediaEntity(it, reason = HiddenMediaEntity.REASON_PRIVATE) }
            )
        } else {
            mediaDao.removeHiddenMedia(mediaIds)
        }
    }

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

            val dateFormatter = SimpleDateFormat("yyyy MMMM MMM dd EEE", Locale.getDefault())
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
                    val dateLower = dateFormatter.format(Date(item.dateTaken)).lowercase(Locale.ROOT)

                    val tokenResults = queryTokens.map { token ->
                        val exactTag = tagLookupByNormalized[token]
                        val matchesTag = if (exactTag != null) {
                            item.tags.any { it.tagId == exactTag.tagId }
                        } else {
                            tagNamesLower.any { it.contains(token) }
                        }
                        matchesTag ||
                            fileLower.contains(token) ||
                            albumLower.contains(token) ||
                            mimeLower.contains(token) ||
                            dateLower.contains(token)
                    }

                    val textMatch = when (filter.tagMatchMode) {
                        TagMatchMode.AND -> tokenResults.all { it }
                        TagMatchMode.OR -> tokenResults.any { it }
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
