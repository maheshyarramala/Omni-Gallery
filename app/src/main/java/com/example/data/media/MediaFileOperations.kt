package com.example.data.media

import android.app.WallpaperManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.example.data.db.PhotoMetadataEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

import android.media.MediaMetadataRetriever

data class ExifMetadata(
    val cameraMake: String? = null,
    val cameraModel: String? = null,
    val dateTimeOriginal: String? = null,
    val focalLength: String? = null,
    val aperture: String? = null,
    val exposureTime: String? = null,
    val iso: String? = null,
    val orientation: String? = null,
    val dimensions: String? = null,
    val gpsCoordinates: String? = null,
    val flash: String? = null,
    val whiteBalance: String? = null,
    val videoBitrate: String? = null,
    val videoFrameRate: String? = null,
    val videoCodec: String? = null
) {
    val hasAnyExif: Boolean
        get() = listOfNotNull(
            cameraMake, cameraModel, dateTimeOriginal, focalLength,
            aperture, exposureTime, iso, gpsCoordinates
        ).isNotEmpty()
}

data class RestoredMediaInfo(
    val uri: Uri,
    val relativePath: String,
    val bucketId: Long,
    val bucketName: String
)

class MediaFileOperations(private val context: Context) {

    suspend fun readExifMetadata(media: PhotoMetadataEntity): ExifMetadata = withContext(Dispatchers.IO) {
        if (media.isVideo) return@withContext ExifMetadata()
        runCatching {
            val uri = Uri.parse(media.contentUri)
            val stream = context.contentResolver.openInputStream(uri) ?: return@withContext ExifMetadata()
            stream.use { input ->
                val exif = ExifInterface(input)
                val latLong = exif.latLong
                val gps = latLong?.let {
                    String.format(java.util.Locale.US, "%.5f, %.5f", it[0], it[1])
                }
                val fNum = exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { "f/$it" }
                val exp = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.let {
                    val v = it.toDoubleOrNull()
                    if (v != null && v > 0 && v < 1) "1/${(1.0 / v).toInt()} s" else "${it} s"
                }
                val isoVal = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.let { "ISO $it" }
                val focal = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH)?.let { raw ->
                    if (raw.contains('/')) {
                        val parts = raw.split('/')
                        val num = parts[0].toDoubleOrNull() ?: 0.0
                        val den = parts.getOrNull(1)?.toDoubleOrNull() ?: 1.0
                        if (den > 0) String.format(java.util.Locale.US, "%.1f mm", num / den) else raw
                    } else "${raw} mm"
                }
                val width = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, media.width)
                val height = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, media.height)
                val dimStr = if (width > 0 && height > 0) "${width} × ${height}" else null

                val orient = when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> "Rotated 90°"
                    ExifInterface.ORIENTATION_ROTATE_180 -> "Rotated 180°"
                    ExifInterface.ORIENTATION_ROTATE_270 -> "Rotated 270°"
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> "Flipped Horizontal"
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> "Flipped Vertical"
                    else -> "Normal"
                }

                ExifMetadata(
                    cameraMake = exif.getAttribute(ExifInterface.TAG_MAKE)?.takeIf { it.isNotBlank() },
                    cameraModel = exif.getAttribute(ExifInterface.TAG_MODEL)?.takeIf { it.isNotBlank() },
                    dateTimeOriginal = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.takeIf { it.isNotBlank() },
                    focalLength = focal,
                    aperture = fNum,
                    exposureTime = exp,
                    iso = isoVal,
                    orientation = orient,
                    dimensions = dimStr,
                    gpsCoordinates = gps,
                    flash = exif.getAttributeInt(ExifInterface.TAG_FLASH, -1).takeIf { it >= 0 }?.let {
                        if (it and 1 == 1) "Fired" else "Off"
                    },
                    whiteBalance = exif.getAttributeInt(ExifInterface.TAG_WHITE_BALANCE, -1).takeIf { it >= 0 }?.let {
                        if (it == ExifInterface.WHITE_BALANCE_AUTO.toInt()) "Auto" else "Manual"
                    }
                )
            }
        }.getOrDefault(ExifMetadata())
    }

    suspend fun readVideoMetadata(uri: Uri, fallbackMedia: PhotoMetadataEntity): ExifMetadata =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                if (uri.scheme == "file" && uri.path != null) {
                    retriever.setDataSource(uri.path)
                } else {
                    retriever.setDataSource(context, uri)
                }
                val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                    ?: fallbackMedia.width
                val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                    ?: fallbackMedia.height
                val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                val bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
                val frameRateRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
                val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)?.takeIf { it.isNotBlank() }

                val dimStr = if (width > 0 && height > 0) "$width × $height" else null
                val bitrateStr = bitrateBps?.takeIf { it > 0L }?.let { bps ->
                    if (bps >= 1_000_000L) String.format(java.util.Locale.US, "%.1f Mbps", bps / 1_000_000.0)
                    else "${bps / 1_000L} kbps"
                }
                val fpsStr = frameRateRaw?.takeIf { it > 0f }?.let { fps ->
                    if (fps % 1f == 0f) "${fps.toInt()} fps" else String.format(java.util.Locale.US, "%.2f fps", fps)
                }
                val orientationStr = when (rotation) {
                    90 -> "Rotated 90°"
                    180 -> "Rotated 180°"
                    270 -> "Rotated 270°"
                    else -> "Normal"
                }

                ExifMetadata(
                    dimensions = dimStr,
                    orientation = orientationStr,
                    videoBitrate = bitrateStr,
                    videoFrameRate = fpsStr,
                    videoCodec = mime
                )
            } catch (_: Throwable) {
                ExifMetadata()
            } finally {
                runCatching { retriever.release() }
            }
        }

    suspend fun renameInMediaStore(media: PhotoMetadataEntity, newDisplayName: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(media.contentUri)
                if (!media.isLocalImport) {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, newDisplayName)
                    }
                    val updatedRows = context.contentResolver.update(uri, values, null, null)
                    check(updatedRows > 0) { "Media item was not found or could not be renamed" }
                }
                newDisplayName
            }
        }

    fun createDeleteRequestSender(items: List<PhotoMetadataEntity>): IntentSender? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val uris = items.filterNot { it.isLocalImport }.map { Uri.parse(it.contentUri) }
            if (uris.isEmpty()) return null
            return runCatching {
                MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
            }.getOrNull()
        }
        return null
    }

    fun createWriteRequestSender(items: List<PhotoMetadataEntity>): IntentSender? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val uris = items.filterNot { it.isLocalImport }.map { Uri.parse(it.contentUri) }
            if (uris.isEmpty()) return null
            return runCatching {
                MediaStore.createWriteRequest(context.contentResolver, uris).intentSender
            }.getOrNull()
        }
        return null
    }

    suspend fun copyMediaToAlbum(
        media: PhotoMetadataEntity,
        targetAlbumName: String
    ): Result<PhotoMetadataEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceUri = Uri.parse(media.contentUri)
            val safeFolder = targetAlbumName.replace(Regex("[^a-zA-Z0-9 _-]"), "").trim().ifEmpty { "Omni Gallery" }
            val relativePath = if (media.isVideo) {
                "${Environment.DIRECTORY_MOVIES}/$safeFolder/"
            } else {
                "${Environment.DIRECTORY_PICTURES}/$safeFolder/"
            }

            val collection = if (media.isVideo) {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, media.displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, media.mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val destUri = context.contentResolver.insert(collection, values)
                ?: throw IllegalStateException("Could not create destination media entry")

            try {
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    context.contentResolver.openOutputStream(destUri)?.use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    } ?: throw IllegalStateException("Could not open destination output stream")
                } ?: throw IllegalStateException("Could not open source input stream")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    val publishedRows = context.contentResolver.update(destUri, done, null, null)
                    check(publishedRows > 0) { "Could not publish copied media" }
                }

                val rawId = destUri.lastPathSegment?.toLongOrNull()
                    ?: throw IllegalStateException("Could not determine copied media ID")
                val newId = if (media.isVideo) rawId or MediaStoreScanner.VIDEO_ID_BIT else rawId
                val now = System.currentTimeMillis()
                media.copy(
                    id = newId,
                    contentUri = destUri.toString(),
                    relativePath = relativePath,
                    bucketName = safeFolder,
                    bucketId = safeFolder.lowercase().hashCode().toLong(),
                    dateAdded = now,
                    dateModified = now,
                    isLocalImport = false
                )
            } catch (error: Throwable) {
                // Remove incomplete destination rows so failed copies do not leave ghost media.
                runCatching { context.contentResolver.delete(destUri, null, null) }
                throw error
            }
        }
    }

    suspend fun restoreStreamToMediaStore(
        media: PhotoMetadataEntity,
        writeContent: (java.io.OutputStream) -> Result<Long>
    ): Result<RestoredMediaInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val safeFolder = media.bucketName
                .replace(Regex("[^a-zA-Z0-9 _-]"), "")
                .trim()
                .ifEmpty { "Omni Gallery" }
            val relativePath = if (media.isVideo) {
                "${Environment.DIRECTORY_MOVIES}/$safeFolder/"
            } else {
                "${Environment.DIRECTORY_PICTURES}/$safeFolder/"
            }
            val collection = if (media.isVideo) {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, media.displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, media.mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val destUri = context.contentResolver.insert(collection, values)
                ?: throw IllegalStateException("Could not restore media to gallery")
            try {
                val writeResult = context.contentResolver.openOutputStream(destUri)?.use { out ->
                    writeContent(out)
                } ?: throw IllegalStateException("Could not open destination output stream")
                writeResult.getOrThrow()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val published = context.contentResolver.update(
                        destUri,
                        ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                        null,
                        null
                    )
                    check(published > 0) { "Could not publish restored media" }
                }
                RestoredMediaInfo(
                    uri = destUri,
                    relativePath = relativePath,
                    bucketId = safeFolder.lowercase().hashCode().toLong(),
                    bucketName = safeFolder
                )
            } catch (error: Throwable) {
                runCatching { context.contentResolver.delete(destUri, null, null) }
                throw error
            }
        }
    }

    suspend fun deleteFromMediaStore(media: PhotoMetadataEntity): Boolean = withContext(Dispatchers.IO) {
        if (media.isLocalImport) return@withContext true
        runCatching {
            val rows = context.contentResolver.delete(Uri.parse(media.contentUri), null, null)
            rows > 0
        }.getOrDefault(false)
    }

    suspend fun prepareShareIntent(
        items: List<PhotoMetadataEntity>,
        stripExif: Boolean
    ): Intent? = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext null
        val uris = ArrayList<Uri>(items.size)
        for (item in items) {
            val sourceUri = Uri.parse(item.contentUri)
            if (stripExif && !item.isVideo) {
                val strippedUri = createExifStrippedCacheUri(sourceUri, item.displayName)
                uris.add(strippedUri ?: sourceUri)
            } else {
                uris.add(sourceUri)
            }
        }
        if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = items.first().mimeType
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = if (items.all { !it.isVideo }) "image/*" else if (items.all { it.isVideo }) "video/*" else "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    private fun createExifStrippedCacheUri(sourceUri: Uri, displayName: String): Uri? = runCatching {
        val cacheDir = File(context.cacheDir, "shared_media").apply { mkdirs() }
        val baseName = displayName.substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(80)
            .ifBlank { "photo" }
        val outFile = File(cacheDir, "${baseName}_clean_${System.currentTimeMillis()}.jpg")
        val bitmap = context.contentResolver.openInputStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input)
        } ?: return null

        try {
            FileOutputStream(outFile).use { fos ->
                // Re-encoding bitmap completely strips EXIF, GPS, camera make/model, and timestamps.
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)) {
                    "Could not encode EXIF-free shared image"
                }
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        } catch (error: Throwable) {
            outFile.delete()
            throw error
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }.getOrNull()

    fun openWithExternalApp(media: PhotoMetadataEntity) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(media.contentUri), media.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Open with"))
        }
    }

    suspend fun setAsWallpaper(media: PhotoMetadataEntity): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(media.contentUri)
            val bitmap = context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input)
            } ?: throw IllegalStateException("Could not decode image")
            try {
                WallpaperManager.getInstance(context).setBitmap(bitmap)
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }
}
