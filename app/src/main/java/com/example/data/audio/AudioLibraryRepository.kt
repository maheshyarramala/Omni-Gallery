package com.example.data.audio

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Queries real device audio files from MediaStore (100% offline) and groups them into
 * All Songs, Artists, Albums, and Genres.
 */
object AudioLibraryRepository {

    private val albumArtBaseUri = Uri.parse("content://media/external/audio/albumart")

    fun requiredAudioPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    fun hasAudioPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, requiredAudioPermission()) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun loadLibrary(context: Context): AudioLibrarySnapshot = withContext(Dispatchers.IO) {
        if (!hasAudioPermission(context)) return@withContext AudioLibrarySnapshot()
        val resolver = context.contentResolver

        // Build audioId -> genreName map across API levels.
        val genreByAudioId = HashMap<Long, String>()
        runCatching {
            resolver.query(
                MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
                null,
                null,
                null
            )?.use { gc ->
                val gIdIdx = gc.getColumnIndex(MediaStore.Audio.Genres._ID)
                val gNameIdx = gc.getColumnIndex(MediaStore.Audio.Genres.NAME)
                while (gc.moveToNext()) {
                    val gId = if (gIdIdx >= 0) gc.getLong(gIdIdx) else continue
                    val gName = if (gNameIdx >= 0) gc.getString(gNameIdx)?.trim() else null
                    if (gName.isNullOrBlank()) continue
                    val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", gId)
                    runCatching {
                        resolver.query(
                            membersUri,
                            arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                            null,
                            null,
                            null
                        )?.use { mc ->
                            val aIdIdx = mc.getColumnIndex(MediaStore.Audio.Genres.Members.AUDIO_ID)
                            while (mc.moveToNext()) {
                                if (aIdIdx >= 0) {
                                    genreByAudioId[mc.getLong(aIdIdx)] = gName
                                }
                            }
                        }
                    }
                }
            }
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.IS_MUSIC)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.GENRE)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        val tracks = mutableListOf<AudioTrack>()

        runCatching {
            resolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleIdx = c.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistIdx = c.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumIdx = c.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdIdx = c.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durIdx = c.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val sizeIdx = c.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val addedIdx = c.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val isMusicIdx = c.getColumnIndex(MediaStore.Audio.Media.IS_MUSIC)
                val genreIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    c.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else -1

                while (c.moveToNext()) {
                    val durationMs = if (durIdx >= 0) c.getLong(durIdx) else 0L
                    val isMusic = if (isMusicIdx >= 0) c.getInt(isMusicIdx) != 0 else true
                    // Filter out tiny UI chimes / ringtones unless flagged as music.
                    if (!isMusic && durationMs < 10_000L) continue

                    val id = c.getLong(idIdx)
                    val title = (if (titleIdx >= 0) c.getString(titleIdx) else null)
                        ?.trim()?.takeIf { it.isNotEmpty() } ?: "Unknown Track"
                    val rawArtist = (if (artistIdx >= 0) c.getString(artistIdx) else null)?.trim()
                    val artist = if (rawArtist.isNullOrBlank() || rawArtist.equals("<unknown>", true)) {
                        "Unknown Artist"
                    } else rawArtist
                    val rawAlbum = (if (albumIdx >= 0) c.getString(albumIdx) else null)?.trim()
                    val album = if (rawAlbum.isNullOrBlank() || rawAlbum.equals("<unknown>", true)) {
                        "Unknown Album"
                    } else rawAlbum
                    val albumId = if (albumIdIdx >= 0) c.getLong(albumIdIdx) else -1L
                    val rowGenre = if (genreIdx >= 0) c.getString(genreIdx)?.trim() else null
                    val genre = genreByAudioId[id]
                        ?: rowGenre?.takeIf { it.isNotBlank() && !it.equals("<unknown>", true) }
                        ?: "Unknown Genre"
                    val sizeBytes = if (sizeIdx >= 0) c.getLong(sizeIdx) else 0L
                    val dateAdded = if (addedIdx >= 0) c.getLong(addedIdx) * 1000L else 0L
                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val artUri = if (albumId > 0L) ContentUris.withAppendedId(albumArtBaseUri, albumId) else null

                    tracks.add(
                        AudioTrack(
                            id = id,
                            title = title,
                            artist = artist,
                            album = album,
                            albumId = albumId,
                            genre = genre,
                            contentUri = contentUri,
                            albumArtUri = artUri,
                            durationMs = durationMs.coerceAtLeast(0L),
                            sizeBytes = sizeBytes.coerceAtLeast(0L),
                            dateAdded = dateAdded
                        )
                    )
                }
            }
        }

        val artists = tracks.groupBy { it.artist }
            .map { (name, groupTracks) ->
                AudioArtistGroup(
                    name = name,
                    tracks = groupTracks.sortedWith(compareBy({ it.album.lowercase(Locale.ROOT) }, { it.title.lowercase(Locale.ROOT) })),
                    albumCount = groupTracks.map { it.albumId }.distinct().size,
                    artUri = groupTracks.firstNotNullOfOrNull { it.albumArtUri }
                )
            }
            .sortedBy { it.name.lowercase(Locale.ROOT) }

        val albums = tracks.groupBy { Pair(it.albumId, it.album) }
            .map { (key, groupTracks) ->
                AudioAlbumGroup(
                    albumId = key.first,
                    title = key.second,
                    artist = groupTracks.firstOrNull()?.artist ?: "Unknown Artist",
                    tracks = groupTracks,
                    artUri = groupTracks.firstNotNullOfOrNull { it.albumArtUri }
                )
            }
            .sortedBy { it.title.lowercase(Locale.ROOT) }

        val genres = tracks.groupBy { it.genre }
            .map { (name, groupTracks) ->
                AudioGenreGroup(
                    name = name,
                    tracks = groupTracks,
                    artUri = groupTracks.firstNotNullOfOrNull { it.albumArtUri }
                )
            }
            .sortedWith(
                compareBy<AudioGenreGroup> { it.name.equals("Unknown Genre", ignoreCase = true) }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
            )

        AudioLibrarySnapshot(
            tracks = tracks,
            artists = artists,
            albums = albums,
            genres = genres
        )
    }
}
