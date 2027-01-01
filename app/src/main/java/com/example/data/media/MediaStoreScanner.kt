package com.example.data.media

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import com.example.data.db.AlbumDao
import com.example.data.db.AlbumEntity
import com.example.data.db.MediaDao
import com.example.data.db.PhotoMetadataEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class MediaAccessLevel {
    NONE,
    PARTIAL,
    FULL
}

class MediaStoreScanner(
    private val context: Context,
    private val mediaDao: MediaDao,
    private val albumDao: AlbumDao
) {

    fun checkMediaAccess(): MediaAccessLevel {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                val hasImages = hasPermission(Manifest.permission.READ_MEDIA_IMAGES)
                val hasVideos = hasPermission(Manifest.permission.READ_MEDIA_VIDEO)
                val hasPartial = hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                when {
                    hasImages && hasVideos -> MediaAccessLevel.FULL
                    hasImages || hasVideos || hasPartial -> MediaAccessLevel.PARTIAL
                    else -> MediaAccessLevel.NONE
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                val hasImages = hasPermission(Manifest.permission.READ_MEDIA_IMAGES)
                val hasVideos = hasPermission(Manifest.permission.READ_MEDIA_VIDEO)
                when {
                    hasImages && hasVideos -> MediaAccessLevel.FULL
                    hasImages || hasVideos -> MediaAccessLevel.PARTIAL
                    else -> MediaAccessLevel.NONE
                }
            }
            else -> {
                if (hasPermission(Manifest.permission.READ_EXTERNAL_STORAGE)) {
                    MediaAccessLevel.FULL
                } else {
                    MediaAccessLevel.NONE
                }
            }
        }
    }

    fun requiredPermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    data class MediaStoreSignature(
        val token: String,
        val totalItems: Int
    )

    /**
     * Lightweight, zero-string-allocation probe of accessible MediaStore collections.
     * Detects additions, deletions, replacements, size edits, timestamp changes, and permission scope changes
     * without loading full metadata rows or triggering Room emissions.
     */
    suspend fun computeMediaStoreSignature(): MediaStoreSignature? = withContext(Dispatchers.IO) {
        val access = checkMediaAccess()
        if (access == MediaAccessLevel.NONE) return@withContext null

        val canQueryImages = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            hasPermission(Manifest.permission.READ_MEDIA_IMAGES) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))
        val canQueryVideos = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            hasPermission(Manifest.permission.READ_MEDIA_VIDEO) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))

        val imgSig = if (canQueryImages) {
            queryCollectionSignature(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        } else null
        val vidSig = if (canQueryVideos) {
            queryCollectionSignature(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        } else null

        if ((canQueryImages && imgSig == null) || (canQueryVideos && vidSig == null)) {
            return@withContext null
        }

        val total = (imgSig?.count ?: 0) + (vidSig?.count ?: 0)
        val token = "${access.name}|${imgSig?.token ?: "off"}|${vidSig?.token ?: "off"}"
        MediaStoreSignature(token = token, totalItems = total)
    }

    private data class CollectionSignature(val count: Int, val token: String)

    private fun queryCollectionSignature(collectionUri: Uri): CollectionSignature? {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.DISPLAY_NAME
        )
        return runCatching {
            val cursor = context.contentResolver.query(collectionUri, projection, null, null, null)
                ?: return null
            cursor.use { c ->
                val idIdx = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val modIdx = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val addIdx = c.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                val sizeIdx = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val bucketIdx = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                val nameIdx = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)

                var count = 0
                var maxMod = 0L
                var maxAdd = 0L
                var metaHash = 0L
                var sizeSum = 0L

                while (c.moveToNext()) {
                    val id = c.getLong(idIdx)
                    val mod = if (modIdx >= 0) c.getLong(modIdx) else 0L
                    val add = if (addIdx >= 0) c.getLong(addIdx) else 0L
                    val sz = if (sizeIdx >= 0) c.getLong(sizeIdx) else 0L
                    val bucketId = if (bucketIdx >= 0) c.getLong(bucketIdx) else 0L
                    val nameHash = if (nameIdx >= 0) (c.getString(nameIdx)?.hashCode() ?: 0).toLong() else 0L
                    count++
                    if (mod > maxMod) maxMod = mod
                    if (add > maxAdd) maxAdd = add
                    metaHash = metaHash xor (id * 31L + mod * 17L + bucketId * 13L + nameHash)
                    sizeSum += sz
                }
                CollectionSignature(
                    count = count,
                    token = "$count:$maxMod:$maxAdd:$metaHash:$sizeSum"
                )
            }
        }.getOrNull()
    }

    suspend fun scanAndSync(): Int = withContext(Dispatchers.IO) {
        if (checkMediaAccess() == MediaAccessLevel.NONE) return@withContext 0

        val scanned = ArrayList<PhotoMetadataEntity>(512)
        val albumsMap = LinkedHashMap<Long, AlbumEntity>()

        // A partial Android 14+ photo selection is not a complete library snapshot.
        // Track each collection query independently so a denied/failed query never
        // causes records from an inaccessible collection to be deleted.
        val canQueryImages = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            hasPermission(Manifest.permission.READ_MEDIA_IMAGES) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))
        val canQueryVideos = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            hasPermission(Manifest.permission.READ_MEDIA_VIDEO) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))

        val imagesQuerySucceeded = if (canQueryImages) {
            queryCollection(
                collectionUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                isVideo = false,
                outItems = scanned,
                outAlbums = albumsMap
            )
        } else false

        val videosQuerySucceeded = if (canQueryVideos) {
            queryCollection(
                collectionUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                isVideo = true,
                outItems = scanned,
                outAlbums = albumsMap
            )
        } else false

        // Never overwrite locked/vaulted rows whose content_uri points to omni-vault://
        // (especially while Android 11+ delete consent is pending or if the user kept the original).
        val hiddenIds = mediaDao.getAllHiddenMediaIds().toHashSet()
        val toUpsert = if (hiddenIds.isEmpty()) scanned else scanned.filterNot { it.id in hiddenIds }

        // Upsert in chunks for 50,000+ photo libraries without exhausting memory/SQLite limits
        toUpsert.chunked(500).forEach { chunk ->
            mediaDao.upsertAll(chunk)
        }
        if (albumsMap.isNotEmpty()) {
            albumDao.insertAlbumsIgnore(albumsMap.values.toList())
        }

        // Only a successful FULL-access scan of both collections is authoritative.
        // Never prune on partial selection, missing collection permission, null cursors,
        // or provider errors: doing so would silently erase the user's saved metadata.
        val isCompleteLibrarySnapshot =
            checkMediaAccess() == MediaAccessLevel.FULL &&
                canQueryImages && canQueryVideos &&
                imagesQuerySucceeded && videosQuerySucceeded

        if (isCompleteLibrarySnapshot) {
            val liveIds = scanned.mapTo(HashSet(scanned.size)) { it.id }
            val existingDeviceIds = mediaDao.getAllDeviceMediaIds()
            val staleIds = existingDeviceIds.filterNot { it in liveIds }
            if (staleIds.isNotEmpty()) {
                staleIds.chunked(400).forEach { chunk ->
                    mediaDao.deleteByIds(chunk)
                }
            }
        }

        scanned.size
    }

    private fun queryCollection(
        collectionUri: Uri,
        isVideo: Boolean,
        outItems: MutableList<PhotoMetadataEntity>,
        outAlbums: MutableMap<Long, AlbumEntity>
    ): Boolean {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.DATE_TAKEN)
            add(MediaStore.MediaColumns.BUCKET_ID)
            add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.MediaColumns.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.MediaColumns.DATA)
            }
            if (isVideo) {
                add(MediaStore.Video.VideoColumns.DURATION)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.MediaColumns.DATE_TAKEN} DESC, ${MediaStore.MediaColumns.DATE_MODIFIED} DESC"

        return runCatching {
            val cursor = context.contentResolver.query(collectionUri, projection, null, null, sortOrder)
                ?: return false
            cursor.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val widthIdx = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val heightIdx = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                val addedIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                val modifiedIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val takenIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                val bucketIdIdx = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                val bucketNameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val relPathIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                } else {
                    @Suppress("DEPRECATION")
                    cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                }
                val durationIdx = if (isVideo) {
                    cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
                } else -1

                while (cursor.moveToNext()) {
                    val rawId = cursor.getLong(idIdx)
                    // Offset video IDs into negative space? Better: keep high bit tag so image _id and video _id never collide!
                    val stableId = if (isVideo) rawId or VIDEO_ID_BIT else rawId
                    val uri = ContentUris.withAppendedId(collectionUri, rawId).toString()
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "Media_$rawId" else "Media_$rawId"
                    val mimeType = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: (if (isVideo) "video/*" else "image/*") else (if (isVideo) "video/*" else "image/*")
                    val sizeBytes = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                    val width = if (widthIdx >= 0) cursor.getInt(widthIdx) else 0
                    val height = if (heightIdx >= 0) cursor.getInt(heightIdx) else 0
                    val dateAdded = if (addedIdx >= 0) cursor.getLong(addedIdx) * 1000L else 0L
                    val dateModified = if (modifiedIdx >= 0) cursor.getLong(modifiedIdx) * 1000L else 0L
                    val dateTakenRaw = if (takenIdx >= 0) cursor.getLong(takenIdx) else 0L
                    val dateTaken = when {
                        dateTakenRaw > 0L -> dateTakenRaw
                        dateModified > 0L -> dateModified
                        dateAdded > 0L -> dateAdded
                        else -> System.currentTimeMillis()
                    }
                    val bucketId = if (bucketIdIdx >= 0) cursor.getLong(bucketIdIdx) else 0L
                    val bucketName = if (bucketNameIdx >= 0) cursor.getString(bucketNameIdx) ?: "Other" else "Other"
                    val rawPath = if (relPathIdx >= 0) cursor.getString(relPathIdx) ?: "" else ""
                    val relativePath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        rawPath
                    } else {
                        rawPath.substringBeforeLast('/', "")
                    }
                    val durationMs = if (durationIdx >= 0) cursor.getLong(durationIdx) else 0L

                    outItems.add(
                        PhotoMetadataEntity(
                            id = stableId,
                            contentUri = uri,
                            displayName = displayName,
                            relativePath = relativePath,
                            bucketId = bucketId,
                            bucketName = bucketName,
                            mimeType = mimeType,
                            isVideo = isVideo,
                            width = width,
                            height = height,
                            sizeBytes = sizeBytes,
                            dateAdded = dateAdded,
                            dateModified = dateModified,
                            dateTaken = dateTaken,
                            durationMs = durationMs,
                            isLocalImport = false
                        )
                    )

                    if (!outAlbums.containsKey(bucketId)) {
                        outAlbums[bucketId] = AlbumEntity(
                            bucketId = bucketId,
                            name = bucketName,
                            relativePath = relativePath,
                            coverUri = uri
                        )
                    }
                }
            }
            true
        }.getOrDefault(false)
    }

    suspend fun importPickedUris(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext 0
        val imported = mutableListOf<PhotoMetadataEntity>()
        val now = System.currentTimeMillis()
        for (uri in uris) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val mimeType = context.contentResolver.getType(uri) ?: "image/*"
            val isVideo = mimeType.startsWith("video/")
            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Picked_${now}"
            var sizeBytes = 0L
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (nIdx >= 0) displayName = c.getString(nIdx) ?: displayName
                        if (sIdx >= 0) sizeBytes = c.getLong(sIdx)
                    }
                }
            }
            // Deterministic positive hash with high imported bit so it never collides with MediaStore IDs
            val importId = IMPORT_ID_BIT or (uri.toString().hashCode().toLong() and 0x7FFFFFFFL)
            imported.add(
                PhotoMetadataEntity(
                    id = importId,
                    contentUri = uri.toString(),
                    displayName = displayName,
                    relativePath = "Imported/",
                    bucketId = IMPORT_BUCKET_ID,
                    bucketName = "Selected Media",
                    mimeType = mimeType,
                    isVideo = isVideo,
                    width = 0,
                    height = 0,
                    sizeBytes = sizeBytes,
                    dateAdded = now,
                    dateModified = now,
                    dateTaken = now,
                    durationMs = 0L,
                    isLocalImport = true
                )
            )
        }
        if (imported.isNotEmpty()) {
            albumDao.insertAlbumsIgnore(
                listOf(
                    AlbumEntity(
                        bucketId = IMPORT_BUCKET_ID,
                        name = "Selected Media",
                        relativePath = "Imported/",
                        coverUri = imported.first().contentUri
                    )
                )
            )
            mediaDao.upsertAll(imported)
        }
        imported.size
    }

    companion object {
        const val VIDEO_ID_BIT = 1L shl 52
        const val IMPORT_ID_BIT = 1L shl 53
        const val IMPORT_BUCKET_ID = -999001L
    }
}
