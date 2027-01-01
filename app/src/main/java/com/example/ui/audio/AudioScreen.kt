package com.example.ui.audio

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.audio.AudioAlbumGroup
import com.example.data.audio.AudioArtistGroup
import com.example.data.audio.AudioGenreGroup
import com.example.data.audio.AudioLibraryRepository
import com.example.data.audio.AudioLibrarySnapshot
import com.example.data.audio.AudioPlaylist
import com.example.data.audio.AudioPlaylistStore
import com.example.data.audio.AudioTab
import com.example.data.audio.AudioTrack
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.formatDuration
import kotlinx.coroutines.launch

private sealed interface AudioDrillDown {
    data class Artist(val group: AudioArtistGroup) : AudioDrillDown
    data class Album(val group: AudioAlbumGroup) : AudioDrillDown
    data class Playlist(val playlistId: String) : AudioDrillDown
    data class Genre(val group: AudioGenreGroup) : AudioDrillDown
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioScreen(
    onRequestPermissionSuppressLock: () -> Unit,
    onMessage: (String) -> Unit,
    onAddToPlaylistRequest: (AudioTrack) -> Unit,
    onOpenFullPlayer: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playlistStore = remember(context) { AudioPlaylistStore(context) }
    val playlists by playlistStore.playlists.collectAsStateWithLifecycle()
    val playbackState by AudioPlayerController.state.collectAsStateWithLifecycle()

    var hasPermission by remember { mutableStateOf(AudioLibraryRepository.hasAudioPermission(context)) }
    var library by remember { mutableStateOf(AudioLibrarySnapshot()) }
    var isLoading by remember { mutableStateOf(false) }

    var selectedTab by remember { mutableStateOf(AudioTab.SONGS) }
    var drillDown by remember { mutableStateOf<AudioDrillDown?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var showCreatePlaylist by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<AudioPlaylist?>(null) }
    var deletePlaylistTarget by remember { mutableStateOf<AudioPlaylist?>(null) }

    fun refreshLibrary() {
        scope.launch {
            isLoading = true
            library = AudioLibraryRepository.loadLibrary(context)
            isLoading = false
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted || AudioLibraryRepository.hasAudioPermission(context)
        if (hasPermission) refreshLibrary()
    }

    var askedNotifPermission by remember { mutableStateOf(false) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotifPermission) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotifPermission = true
                onRequestPermissionSuppressLock()
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun startPlayback(tracks: List<AudioTrack>, startIndex: Int, shuffle: Boolean = false) {
        ensureNotificationPermission()
        AudioPlayerController.playQueue(context, tracks, startIndex, shuffle = shuffle)
        onOpenFullPlayer()
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) refreshLibrary()
    }

    BackHandler(enabled = drillDown != null || showSearch) {
        when {
            showSearch -> {
                showSearch = false
                searchQuery = ""
            }
            drillDown != null -> drillDown = null
        }
    }

    val query = remember(searchQuery) { searchQuery.trim().lowercase() }
    val filteredTracks = remember(library.tracks, query) {
        if (query.isEmpty()) library.tracks
        else library.tracks.filter {
            it.title.lowercase().contains(query) ||
                it.artist.lowercase().contains(query) ||
                it.album.lowercase().contains(query) ||
                it.genre.lowercase().contains(query)
        }
    }
    val filteredArtists = remember(library.artists, query) {
        if (query.isEmpty()) library.artists
        else library.artists.filter { it.name.lowercase().contains(query) }
    }
    val filteredAlbums = remember(library.albums, query) {
        if (query.isEmpty()) library.albums
        else library.albums.filter {
            it.title.lowercase().contains(query) || it.artist.lowercase().contains(query)
        }
    }
    val filteredGenres = remember(library.genres, query) {
        if (query.isEmpty()) library.genres
        else library.genres.filter { it.name.lowercase().contains(query) }
    }
    val tracksById = remember(library.tracks) { library.tracks.associateBy { it.id } }

    val activeDetailTitle = when (val d = drillDown) {
        is AudioDrillDown.Artist -> d.group.name
        is AudioDrillDown.Album -> d.group.title
        is AudioDrillDown.Genre -> d.group.name
        is AudioDrillDown.Playlist -> playlists.find { it.id == d.playlistId }?.name ?: "Playlist"
        null -> null
    }
    val bottomPad = 20.dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        TopAppBar(
            navigationIcon = {
                if (drillDown != null) {
                    IconButton(onClick = { drillDown = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            },
            title = {
                Column {
                    Text(
                        text = activeDetailTitle ?: "Audio",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (activeDetailTitle == null && hasPermission) {
                        Text(
                            text = "${library.tracks.size} songs • ${library.artists.size} artists",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            },
            actions = {
                if (hasPermission && library.tracks.isNotEmpty() && drillDown == null) {
                    IconButton(
                        onClick = {
                            startPlayback(library.tracks, 0, shuffle = true)
                        },
                        modifier = Modifier.testTag("audio_shuffle_all_button")
                    ) {
                        Icon(Icons.Filled.Shuffle, contentDescription = "Shuffle all songs")
                    }
                }
                if (hasPermission) {
                    IconButton(
                        onClick = {
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        },
                        modifier = Modifier.testTag("audio_search_button")
                    ) {
                        Icon(
                            imageVector = if (showSearch) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = if (showSearch) "Close search" else "Search audio"
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )

        if (!hasPermission) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(28.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    tonalElevation = 4.dp,
                    modifier = Modifier.widthIn(max = 420.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(28.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(gradientForSeed("audio_permission"))
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LibraryMusic,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Text(
                            text = "Play your local music",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Allow audio access to browse songs, artists, albums, playlists, and genres offline.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                onRequestPermissionSuppressLock()
                                permLauncher.launch(AudioLibraryRepository.requiredAudioPermission())
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("audio_grant_permission_button")
                        ) {
                            Text("Allow Audio Access", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            return@Column
        }

        if (showSearch) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search songs, artists, albums, genres") },
                singleLine = true,
                shape = RoundedCornerShape(50),
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("audio_search_input")
            )
        }

        // Category pill tabs (All Songs, Artists, Albums, Playlists, Genres)
        if (drillDown == null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                AudioTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(50),
                        onClick = { selectedTab = tab },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("audio_tab_${tab.name.lowercase()}")
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }

        if (isLoading && library.tracks.isEmpty()) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                CircularProgressIndicator()
            }
            return@Column
        }

        val currentDrill = drillDown
        if (currentDrill != null) {
            val detailTracks: List<AudioTrack>
            val detailArt = when (currentDrill) {
                is AudioDrillDown.Artist -> {
                    detailTracks = currentDrill.group.tracks
                    currentDrill.group.artUri
                }
                is AudioDrillDown.Album -> {
                    detailTracks = currentDrill.group.tracks
                    currentDrill.group.artUri
                }
                is AudioDrillDown.Genre -> {
                    detailTracks = currentDrill.group.tracks
                    currentDrill.group.artUri
                }
                is AudioDrillDown.Playlist -> {
                    val pl = playlists.find { it.id == currentDrill.playlistId }
                    detailTracks = pl?.trackIds?.mapNotNull { tracksById[it] }.orEmpty()
                    detailTracks.firstOrNull()?.albumArtUri
                }
            }
            val playlistId = (currentDrill as? AudioDrillDown.Playlist)?.playlistId

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPad),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    val (cA, cB) = paletteColorsForSeed(activeDetailTitle ?: "audio")
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.horizontalGradient(listOf(cA.copy(alpha = 0.24f), cB.copy(alpha = 0.08f))))
                                .padding(14.dp)
                        ) {
                            AudioArtwork(
                                artUri = detailArt,
                                seed = activeDetailTitle ?: "audio",
                                contentDescription = activeDetailTitle,
                                shape = RoundedCornerShape(16.dp),
                                iconSize = 32.dp,
                                modifier = Modifier.size(72.dp)
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeDetailTitle.orEmpty(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${detailTracks.size} song${if (detailTracks.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = { startPlayback(detailTracks, 0, shuffle = false) },
                                        enabled = detailTracks.isNotEmpty(),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Play")
                                    }
                                    FilledTonalButton(
                                        onClick = { startPlayback(detailTracks, 0, shuffle = true) },
                                        enabled = detailTracks.isNotEmpty(),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Shuffle")
                                    }
                                }
                            }
                        }
                    }
                }
                if (detailTracks.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Filled.MusicNote,
                            title = "No songs here yet",
                            subtitle = if (playlistId != null) "Tap the menu on any song to add it to this playlist." else "No tracks found."
                        )
                    }
                } else {
                    itemsIndexed(detailTracks, key = { idx, t -> "${t.id}_$idx" }) { idx, track ->
                        AudioTrackRow(
                            track = track,
                            isCurrent = playbackState.currentTrack?.id == track.id,
                            isPlaying = playbackState.isPlaying,
                            onPlay = { startPlayback(detailTracks, idx) },
                            onPlayNext = {
                                AudioPlayerController.playNextInQueue(context, track)
                                onMessage("Playing next: ${track.title}")
                            },
                            onAddToPlaylist = { onAddToPlaylistRequest(track) },
                            onRemoveFromPlaylist = if (playlistId != null) {
                                {
                                    playlistStore.removeTrackFromPlaylist(playlistId, track.id)
                                    onMessage("Removed from playlist")
                                }
                            } else null
                        )
                    }
                }
            }
            return@Column
        }

        // Top-level Audio tab content
        when (selectedTab) {
            AudioTab.SONGS -> {
                if (filteredTracks.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Filled.MusicNote,
                        title = "No audio files found",
                        subtitle = "Songs stored on your device will appear here automatically.",
                        illustrationRes = R.drawable.img_empty_audio_1798808225925
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPad),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize().testTag("audio_songs_list")
                    ) {
                        itemsIndexed(filteredTracks, key = { _, t -> t.id }) { idx, track ->
                            AudioTrackRow(
                                track = track,
                                isCurrent = playbackState.currentTrack?.id == track.id,
                                isPlaying = playbackState.isPlaying,
                                onPlay = { startPlayback(filteredTracks, idx) },
                                onPlayNext = {
                                    AudioPlayerController.playNextInQueue(context, track)
                                    onMessage("Playing next: ${track.title}")
                                },
                                onAddToPlaylist = { onAddToPlaylistRequest(track) }
                            )
                        }
                    }
                }
            }

            AudioTab.ARTISTS -> {
                if (filteredArtists.isEmpty()) {
                    EmptyStateView(Icons.Filled.Person, "No artists found", "Add music files to see artists.")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPad),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize().testTag("audio_artists_list")
                    ) {
                        itemsIndexed(filteredArtists, key = { _, a -> a.name }) { _, artist ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                onClick = { drillDown = AudioDrillDown.Artist(artist) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    AudioArtwork(
                                        artUri = artist.artUri,
                                        seed = artist.name,
                                        contentDescription = artist.name,
                                        shape = CircleShape,
                                        fallbackIcon = Icons.Filled.Person,
                                        iconSize = 24.dp,
                                        modifier = Modifier.size(54.dp)
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${artist.albumCount} album${if (artist.albumCount == 1) "" else "s"} • ${artist.tracks.size} song${if (artist.tracks.size == 1) "" else "s"}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { AudioPlayerController.playQueue(context, artist.tracks, 0) }) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play artist")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AudioTab.ALBUMS -> {
                if (filteredAlbums.isEmpty()) {
                    EmptyStateView(Icons.Filled.Album, "No albums found", "Add music files to browse by album.")
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val cols = if (maxWidth >= 600.dp) GridCells.Adaptive(minSize = 156.dp) else GridCells.Fixed(2)
                        LazyVerticalGrid(
                            columns = cols,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPad),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize().testTag("audio_albums_grid")
                        ) {
                            items(filteredAlbums, key = { "${it.albumId}_${it.title}" }) { album ->
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    tonalElevation = 2.dp,
                                    onClick = { drillDown = AudioDrillDown.Album(album) }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        AudioArtwork(
                                            artUri = album.artUri,
                                            seed = "${album.artist}:${album.title}",
                                            contentDescription = album.title,
                                            shape = RoundedCornerShape(14.dp),
                                            fallbackIcon = Icons.Filled.Album,
                                            iconSize = 38.dp,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = album.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${album.artist} • ${album.tracks.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AudioTab.PLAYLISTS -> {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPad),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize().testTag("audio_playlists_list")
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            onClick = { showCreatePlaylist = true },
                            modifier = Modifier.fillMaxWidth().testTag("audio_create_playlist_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primary)
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                                }
                                Spacer(Modifier.width(14.dp))
                                Column {
                                    Text("Create New Playlist", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                    Text("Organize your favorite songs offline", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    if (playlists.isEmpty()) {
                        item {
                            EmptyStateView(
                                icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                                title = "No playlists yet",
                                subtitle = "Create a playlist above or tap the menu on any song.",
                                illustrationRes = R.drawable.img_empty_audio_1798808225925
                            )
                        }
                    } else {
                        itemsIndexed(playlists, key = { _, p -> p.id }) { _, pl ->
                            val firstArt = pl.trackIds.firstNotNullOfOrNull { tracksById[it]?.albumArtUri }
                            var menuOpen by remember { mutableStateOf(false) }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                onClick = { drillDown = AudioDrillDown.Playlist(pl.id) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    AudioArtwork(
                                        artUri = firstArt,
                                        seed = pl.name,
                                        contentDescription = pl.name,
                                        shape = RoundedCornerShape(12.dp),
                                        fallbackIcon = Icons.AutoMirrored.Filled.PlaylistPlay,
                                        modifier = Modifier.size(54.dp)
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(pl.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${pl.trackIds.size} song${if (pl.trackIds.size == 1) "" else "s"}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Box {
                                        IconButton(onClick = { menuOpen = true }) {
                                            Icon(Icons.Filled.MoreVert, contentDescription = "Playlist options")
                                        }
                                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                            DropdownMenuItem(
                                                text = { Text("Rename") },
                                                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                                onClick = {
                                                    menuOpen = false
                                                    renameTarget = pl
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                                onClick = {
                                                    menuOpen = false
                                                    deletePlaylistTarget = pl
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AudioTab.GENRES -> {
                if (filteredGenres.isEmpty()) {
                    EmptyStateView(Icons.Filled.GraphicEq, "No genres found", "Add tagged music files to browse by genre.")
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val cols = if (maxWidth >= 600.dp) GridCells.Adaptive(minSize = 170.dp) else GridCells.Fixed(2)
                        LazyVerticalGrid(
                            columns = cols,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPad),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize().testTag("audio_genres_grid")
                        ) {
                            items(filteredGenres, key = { it.name }) { genre ->
                                val brush = remember(genre.name) { gradientForSeed(genre.name) }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(104.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(brush)
                                        .clickable { drillDown = AudioDrillDown.Genre(genre) }
                                        .padding(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.GraphicEq,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.25f),
                                        modifier = Modifier
                                            .size(56.dp)
                                            .align(Alignment.BottomEnd)
                                    )
                                    Column(modifier = Modifier.align(Alignment.TopStart)) {
                                        Text(
                                            text = genre.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "${genre.tracks.size} song${if (genre.tracks.size == 1) "" else "s"}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylist) {
        PlaylistNameDialog(
            title = "New Playlist",
            initialName = "",
            confirmLabel = "Create",
            onConfirm = { name ->
                playlistStore.createPlaylist(name)
                showCreatePlaylist = false
                onMessage("Playlist created")
            },
            onDismiss = { showCreatePlaylist = false }
        )
    }

    renameTarget?.let { target ->
        PlaylistNameDialog(
            title = "Rename Playlist",
            initialName = target.name,
            confirmLabel = "Save",
            onConfirm = { name ->
                playlistStore.renamePlaylist(target.id, name)
                renameTarget = null
            },
            onDismiss = { renameTarget = null }
        )
    }

    deletePlaylistTarget?.let { target ->
        ConfirmActionDialog(
            title = "Delete playlist?",
            message = "\"${target.name}\" will be removed. Your audio files stay on the device.",
            confirmLabel = "Delete",
            onConfirm = {
                playlistStore.deletePlaylist(target.id)
                deletePlaylistTarget = null
                onMessage("Playlist deleted")
            },
            onDismiss = { deletePlaylistTarget = null }
        )
    }
}

@Composable
private fun AudioTrackRow(
    track: AudioTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRemoveFromPlaylist: (() -> Unit)? = null
) {
    var menuOpen by remember { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isCurrent) primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = onPlay,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 2.dp)
        ) {
            AudioArtwork(
                artUri = track.albumArtUri,
                seed = "${track.artist}:${track.album}",
                contentDescription = track.album,
                shape = RoundedCornerShape(10.dp),
                fallbackIcon = if (isCurrent && isPlaying) Icons.Filled.GraphicEq else Icons.Filled.MusicNote,
                modifier = Modifier.size(48.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isCurrent) primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${track.artist} • ${formatDuration(track.durationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isCurrent) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = "Now playing",
                    tint = primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Song options")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Play next") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onPlayNext()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Add to playlist") },
                        leadingIcon = { Icon(Icons.Filled.PlaylistAdd, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onAddToPlaylist()
                        }
                    )
                    if (onRemoveFromPlaylist != null) {
                        DropdownMenuItem(
                            text = { Text("Remove from playlist", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuOpen = false
                                onRemoveFromPlaylist()
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    track: AudioTrack,
    playlistStore: AudioPlaylistStore,
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val playlists by playlistStore.playlists.collectAsStateWithLifecycle()
    var showCreate by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Add to Playlist",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(12.dp))
            ListItem(
                headlineContent = { Text("Create new playlist", fontWeight = FontWeight.SemiBold) },
                leadingContent = {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showCreate = true }
            )
            playlists.forEach { pl ->
                val alreadyIn = track.id in pl.trackIds
                ListItem(
                    headlineContent = { Text(pl.name) },
                    supportingContent = { Text(if (alreadyIn) "Already added" else "${pl.trackIds.size} songs") },
                    leadingContent = {
                        Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            if (playlistStore.addTrackToPlaylist(pl.id, track.id)) {
                                onMessage("Added to ${pl.name}")
                            } else {
                                onMessage("Already in ${pl.name}")
                            }
                            onDismiss()
                        }
                )
            }
        }
    }

    if (showCreate) {
        PlaylistNameDialog(
            title = "New Playlist",
            initialName = "",
            confirmLabel = "Create & Add",
            onConfirm = { name ->
                playlistStore.createPlaylist(name, initialTrackId = track.id)
                showCreate = false
                onMessage("Added to $name")
                onDismiss()
            },
            onDismiss = { showCreate = false }
        )
    }
}

@Composable
private fun PlaylistNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Playlist name") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text.trim()) },
                enabled = text.trim().isNotEmpty()
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
