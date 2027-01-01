package com.example.data.audio

import android.net.Uri

enum class AudioTab(val label: String) {
    SONGS("Songs"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    PLAYLISTS("Playlists"),
    GENRES("Genres")
}

enum class AudioRepeatMode {
    OFF,
    ALL,
    ONE
}

data class AudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val genre: String,
    val contentUri: Uri,
    val albumArtUri: Uri?,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAdded: Long
)

data class AudioArtistGroup(
    val name: String,
    val tracks: List<AudioTrack>,
    val albumCount: Int,
    val artUri: Uri?
)

data class AudioAlbumGroup(
    val albumId: Long,
    val title: String,
    val artist: String,
    val tracks: List<AudioTrack>,
    val artUri: Uri?
)

data class AudioGenreGroup(
    val name: String,
    val tracks: List<AudioTrack>,
    val artUri: Uri?
)

data class AudioPlaylist(
    val id: String,
    val name: String,
    val trackIds: List<Long>,
    val createdAt: Long
)

data class AudioLibrarySnapshot(
    val tracks: List<AudioTrack> = emptyList(),
    val artists: List<AudioArtistGroup> = emptyList(),
    val albums: List<AudioAlbumGroup> = emptyList(),
    val genres: List<AudioGenreGroup> = emptyList()
)
