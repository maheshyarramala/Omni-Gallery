package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.MediaItemUi
import com.example.data.prefs.MediaSortOrder
import com.example.ui.GalleryViewModel
import com.example.ui.audio.AudioPlayerController
import com.example.ui.components.AlbumPickerBottomSheet
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.ContinueWatchingCarousel
import com.example.ui.components.ContinueWatchingEntry
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MediaGridItem
import com.example.ui.components.SelectionBatchActionBar
import com.example.ui.components.TagAssignBottomSheet
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.components.formatDuration
import com.example.ui.components.formatFileSize
import com.example.ui.components.formatShortDate
import com.example.ui.theme.parseHexColor

private enum class VideosBrowseTab(val label: String) {
    ALL("All Videos"),
    FOLDERS("Folders")
}

private data class VideoFolderSummary(
    val bucketId: Long,
    val name: String,
    val videos: List<MediaItemUi>,
    val coverVideo: MediaItemUi,
    val totalSizeBytes: Long,
    val totalDurationMs: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideosScreen(
    viewModel: GalleryViewModel,
    onOpenVideo: (MediaItemUi, List<Long>) -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val allVideos by viewModel.videoItems.collectAsStateWithLifecycle()
    val tags by viewModel.sortedTags.collectAsStateWithLifecycle()
    val recentTags by viewModel.recentTags.collectAsStateWithLifecycle()
    val albums by viewModel.allAlbumsRaw.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
    val positionsVersion by viewModel.playbackStore.positionsVersion.collectAsStateWithLifecycle()
    val audioState by AudioPlayerController.state.collectAsStateWithLifecycle()
    val resumePositions = remember(positionsVersion) {
        viewModel.playbackStore.getResumePositionsSnapshot()
    }

    var browseTab by remember { mutableStateOf(VideosBrowseTab.ALL) }
    var activeFolderId by remember { mutableStateOf<Long?>(null) }

    var showBatchTag by remember { mutableStateOf(false) }
    var showMoveSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    val folders = remember(allVideos) {
        allVideos.groupBy { it.bucketId }
            .map { (bucketId, list) ->
                VideoFolderSummary(
                    bucketId = bucketId,
                    name = list.firstOrNull()?.bucketName?.takeIf { it.isNotBlank() } ?: "Other Videos",
                    videos = list,
                    coverVideo = list.first(),
                    totalSizeBytes = list.sumOf { it.sizeBytes.coerceAtLeast(0L) },
                    totalDurationMs = list.sumOf { it.durationMs.coerceAtLeast(0L) }
                )
            }
            .sortedByDescending { it.videos.size }
    }

    val activeFolder = remember(folders, activeFolderId) {
        activeFolderId?.let { id -> folders.find { it.bucketId == id } }
    }

    BackHandler(enabled = activeFolder != null && selectedIds.isEmpty()) {
        activeFolderId = null
    }

    val displayedVideos = activeFolder?.videos ?: allVideos
    val orderedIds = remember(displayedVideos) { displayedVideos.map { it.id } }
    val isListMode = settings.videosListMode
    val extraBottomPad = 0.dp
    val continueWatchingEntries = remember(allVideos, resumePositions) {
        allVideos.mapNotNull { video ->
            val pos = resumePositions[video.id] ?: return@mapNotNull null
            if (video.durationMs <= 0L) return@mapNotNull null
            val ratio = (pos.toFloat() / video.durationMs.toFloat()).coerceIn(0f, 1f)
            if (ratio < 0.02f || ratio > 0.96f) return@mapNotNull null
            ContinueWatchingEntry(item = video, positionMs = pos, progress = ratio)
        }.take(10)
    }
    val showContinueWatching = activeFolder == null &&
        browseTab == VideosBrowseTab.ALL &&
        selectedIds.isEmpty() &&
        continueWatchingEntries.isNotEmpty()

    Box(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                navigationIcon = {
                    if (activeFolder != null) {
                        IconButton(onClick = {
                            viewModel.clearSelection()
                            activeFolderId = null
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to folders")
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            text = activeFolder?.name ?: "Videos",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (browseTab == VideosBrowseTab.FOLDERS && activeFolder == null) {
                                "${folders.size} folder${if (folders.size == 1) "" else "s"} • ${allVideos.size} videos"
                            } else {
                                "${displayedVideos.size} video${if (displayedVideos.size == 1) "" else "s"}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (browseTab == VideosBrowseTab.ALL || activeFolder != null) {
                        Box {
                            IconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier.testTag("videos_sort_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Sort,
                                    contentDescription = "Sort videos"
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                MediaSortOrder.entries.forEach { order ->
                                    val label = when (order) {
                                        MediaSortOrder.NEWEST -> "Newest first"
                                        MediaSortOrder.OLDEST -> "Oldest first"
                                        MediaSortOrder.NAME_ASC -> "Name (A–Z)"
                                        MediaSortOrder.NAME_DESC -> "Name (Z–A)"
                                        MediaSortOrder.SIZE_DESC -> "Largest first"
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = label,
                                                fontWeight = if (settings.sortOrder == order) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        trailingIcon = if (settings.sortOrder == order) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            viewModel.setSortOrder(order)
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { viewModel.setVideosListMode(!isListMode) },
                            modifier = Modifier.testTag("videos_layout_toggle")
                        ) {
                            Icon(
                                imageVector = if (isListMode) Icons.Filled.GridView else Icons.AutoMirrored.Filled.ViewList,
                                contentDescription = if (isListMode) "Switch to grid view" else "Switch to list view"
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("videos_search_button")
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = "Search videos")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )

            // All Videos | Folders toggle (hidden when drilled into a specific folder)
            if (activeFolder == null) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .heightIn(min = 48.dp)
                ) {
                    VideosBrowseTab.entries.forEachIndexed { index, tab ->
                        SegmentedButton(
                            selected = browseTab == tab,
                            onClick = {
                                viewModel.clearSelection()
                                browseTab = tab
                            },
                            shape = SegmentedButtonDefaults.itemShape(index, VideosBrowseTab.entries.size),
                            modifier = Modifier.testTag("videos_tab_${tab.name.lowercase()}")
                        ) {
                            Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            if (allVideos.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Outlined.VideoLibrary,
                    title = "No videos yet",
                    subtitle = stringResource(R.string.no_videos_yet),
                    illustrationRes = R.drawable.img_empty_video_1798808226466
                )
            } else if (browseTab == VideosBrowseTab.FOLDERS && activeFolder == null) {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 6.dp,
                        bottom = 24.dp + extraBottomPad
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("videos_folders_list")
                ) {
                    items(folders, key = { it.bucketId }) { folder ->
                        VideoFolderCard(
                            folder = folder,
                            onClick = {
                                viewModel.clearSelection()
                                activeFolderId = folder.bucketId
                            },
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                }
            } else {
                val selectionMode = selectedIds.isNotEmpty()
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isWide = maxWidth >= 600.dp
                    if (isListMode) {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 12.dp,
                                end = 12.dp,
                                top = 6.dp,
                                bottom = (if (selectionMode) 128.dp else 20.dp) + extraBottomPad
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("videos_list")
                        ) {
                            if (showContinueWatching) {
                                item(key = "continue_watching_row", contentType = "hero") {
                                    ContinueWatchingCarousel(
                                        entries = continueWatchingEntries,
                                        onOpenVideo = { video -> onOpenVideo(video, orderedIds) },
                                        modifier = Modifier.widthIn(max = 840.dp)
                                    )
                                }
                            }
                            items(displayedVideos, key = { it.id }, contentType = { "video_row" }) { video ->
                                val savedPos = resumePositions[video.id]
                                val progress = if (savedPos != null && video.durationMs > 0L) {
                                    (savedPos.toFloat() / video.durationMs.toFloat()).coerceIn(0f, 1f)
                                } else null
                                VideoListItem(
                                    item = video,
                                    isSelected = video.id in selectedIds,
                                    selectionMode = selectionMode,
                                    resumeProgress = progress,
                                    onClick = {
                                        if (selectionMode) viewModel.toggleSelection(video.id)
                                        else onOpenVideo(video, orderedIds)
                                    },
                                    onLongClick = { viewModel.toggleSelection(video.id) },
                                    modifier = Modifier.widthIn(max = 840.dp)
                                )
                            }
                        }
                    } else {
                        val gridColumns = if (isWide) {
                            GridCells.Adaptive(minSize = 132.dp)
                        } else {
                            GridCells.Fixed(settings.gridColumns.coerceAtMost(4))
                        }
                        LazyVerticalGrid(
                            columns = gridColumns,
                            contentPadding = PaddingValues(
                                start = 2.dp,
                                end = 2.dp,
                                top = 2.dp,
                                bottom = (if (selectionMode) 128.dp else 16.dp) + extraBottomPad
                            ),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("videos_grid")
                        ) {
                            if (showContinueWatching) {
                                item(
                                    key = "continue_watching_row",
                                    contentType = "hero",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    ContinueWatchingCarousel(
                                        entries = continueWatchingEntries,
                                        onOpenVideo = { video -> onOpenVideo(video, orderedIds) }
                                    )
                                }
                            }
                            items(displayedVideos, key = { it.id }, contentType = { "media" }) { video ->
                                val savedPos = resumePositions[video.id]
                                val progress = if (savedPos != null && video.durationMs > 0L) {
                                    (savedPos.toFloat() / video.durationMs.toFloat()).coerceIn(0f, 1f)
                                } else null
                                MediaGridItem(
                                    item = video,
                                    isSelected = video.id in selectedIds,
                                    selectionMode = selectionMode,
                                    resumeProgress = progress,
                                    onClick = {
                                        if (selectionMode) viewModel.toggleSelection(video.id)
                                        else onOpenVideo(video, orderedIds)
                                    },
                                    onLongClick = { viewModel.toggleSelection(video.id) }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selectedIds.isNotEmpty()) {
            SelectionBatchActionBar(
                selectedCount = selectedIds.size,
                onClear = { viewModel.clearSelection() },
                onSelectAll = { viewModel.selectAll(orderedIds) },
                onTag = { showBatchTag = true },
                onFavorite = { viewModel.setFavoriteBatch(selectedIds.toList(), true) },
                onMoveOrCopy = { showMoveSheet = true },
                onLockPrivate = { viewModel.setMediaPrivate(selectedIds.toList(), true) },
                onShare = {
                    viewModel.shareMedia(viewModel.getSelectedEntities(), stripExif = false) {
                        context.startActivity(it)
                    }
                },
                onDelete = { showDeleteConfirm = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = extraBottomPad)
            )
        }
    }

    if (showBatchTag) {
        TagAssignBottomSheet(
            title = "Tag Videos (${selectedIds.size})",
            allTags = tags,
            recentTags = recentTags,
            initiallySelectedTagIds = emptySet(),
            showRemoveOption = true,
            onCreateTag = { n, c, d, cb -> viewModel.createTag(n, c, d, cb) },
            onApplyAssign = { ids ->
                viewModel.assignTagsToBatch(selectedIds.toList(), ids.toList())
                viewModel.clearSelection()
            },
            onApplyRemove = { ids ->
                viewModel.removeTagsFromBatch(selectedIds.toList(), ids.toList())
                viewModel.clearSelection()
            },
            onDismiss = { showBatchTag = false }
        )
    }

    if (showMoveSheet) {
        AlbumPickerBottomSheet(
            title = "Move Videos to Album",
            albums = albums,
            onCreateAlbum = { viewModel.createAlbum(it) },
            onSelectAlbum = { album -> viewModel.moveOrCopyMedia(viewModel.getSelectedEntities(), album, false) },
            onDismiss = { showMoveSheet = false }
        )
    }

    if (showDeleteConfirm) {
        ConfirmActionDialog(
            title = "Delete selected videos?",
            message = "${selectedIds.size} video${if (selectedIds.size == 1) "" else "s"} will be ${if (settings.recycleBinEnabled) "moved to the Recycle Bin" else "permanently deleted"}.",
            confirmLabel = if (settings.recycleBinEnabled) "Move to Bin" else "Delete",
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteMedia(viewModel.getSelectedEntities())
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
private fun VideoFolderCard(
    folder: VideoFolderSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    val cacheKey = remember(folder.coverVideo.id, folder.coverVideo.dateModified) {
        "vid_wide_${folder.coverVideo.id}_${folder.coverVideo.dateModified}"
    }
    val imageRequest = remember(folder.coverVideo.contentUri, folder.coverVideo.isVaultEncrypted, cacheKey) {
        ImageRequest.Builder(context)
            .data(Uri.parse(folder.coverVideo.contentUri))
            .size(320, 180)
            .allowRgb565(true)
            .crossfade(false)
            .apply {
                if (folder.coverVideo.isVaultEncrypted) {
                    diskCachePolicy(CachePolicy.DISABLED)
                    memoryCachePolicy(CachePolicy.DISABLED)
                } else {
                    memoryCacheKey(cacheKey)
                    diskCacheKey(cacheKey)
                    memoryCachePolicy(CachePolicy.ENABLED)
                    diskCachePolicy(CachePolicy.ENABLED)
                }
            }
            .build()
    }
    val summary = remember(folder.videos.size, folder.totalSizeBytes, folder.totalDurationMs) {
        buildList {
            add("${folder.videos.size} video${if (folder.videos.size == 1) "" else "s"}")
            if (folder.totalSizeBytes > 0L) add(formatFileSize(folder.totalSizeBytes))
            if (folder.totalDurationMs > 0L) add(formatDuration(folder.totalDurationMs))
        }.joinToString(" • ")
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("video_folder_${folder.bucketId}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .height(70.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = folder.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                            )
                        )
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = folder.videos.size.toString(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open folder",
                tint = primary
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoListItem(
    item: MediaItemUi,
    isSelected: Boolean,
    selectionMode: Boolean,
    resumeProgress: Float?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val rowShape = RoundedCornerShape(14.dp)
    val cacheKey = remember(item.id, item.dateModified) {
        "vid_wide_${item.id}_${item.dateModified}"
    }
    val imageRequest = remember(item.contentUri, item.isVaultEncrypted, cacheKey) {
        ImageRequest.Builder(context)
            .data(Uri.parse(item.contentUri))
            .size(320, 180)
            .allowRgb565(true)
            .crossfade(false)
            .apply {
                if (item.isVaultEncrypted) {
                    diskCachePolicy(CachePolicy.DISABLED)
                    memoryCachePolicy(CachePolicy.DISABLED)
                } else {
                    memoryCacheKey(cacheKey)
                    diskCacheKey(cacheKey)
                    memoryCachePolicy(CachePolicy.ENABLED)
                    diskCachePolicy(CachePolicy.ENABLED)
                }
            }
            .build()
    }
    val metaLine = remember(item.entity.width, item.entity.height, item.sizeBytes, item.dateTaken) {
        buildList {
            if (item.entity.width > 0 && item.entity.height > 0) {
                add("${item.entity.width}×${item.entity.height}")
            }
            if (item.sizeBytes > 0L) add(formatFileSize(item.sizeBytes))
            val d = formatShortDate(item.dateTaken)
            if (d.isNotEmpty()) add(d)
        }.joinToString(" • ")
    }
    val hasResumeBar = resumeProgress != null && resumeProgress > 0.02f

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(
                if (isSelected) primaryColor.copy(alpha = 0.12f)
                else MaterialTheme.colorScheme.surfaceContainerLow
            )
            .then(
                if (isSelected) Modifier.border(1.5.dp, primaryColor, rowShape) else Modifier
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(8.dp)
            .testTag("video_list_item_${item.id}")
    ) {
        Box(
            modifier = Modifier
                .width(120.dp)
                .height(68.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (item.isVaultEncrypted) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xA6000000))
                        .padding(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Encrypted in Private Vault",
                        tint = primaryColor,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(start = 4.dp, end = 4.dp, bottom = if (hasResumeBar) 7.dp else 4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xB3000000))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(10.dp)
                )
                if (item.durationMs > 0L) {
                    Text(
                        text = formatDuration(item.durationMs),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
            if (hasResumeBar) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color(0x66000000))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(resumeProgress!!.coerceIn(0.02f, 1f))
                            .background(primaryColor)
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (metaLine.isNotEmpty()) {
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (item.bucketName.isNotBlank()) {
                    Text(
                        text = item.bucketName,
                        style = MaterialTheme.typography.labelSmall,
                        color = primaryColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                if (item.isFavorite) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = "Favorite",
                        tint = Color(0xFFFF5C7C),
                        modifier = Modifier.size(12.dp)
                    )
                }
                if (item.tags.isNotEmpty()) {
                    val tagSummary = remember(item.tags) {
                        "Tags: " + item.tags.joinToString(", ") { it.name }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.semantics(mergeDescendants = true) {
                            contentDescription = tagSummary
                        }
                    ) {
                        item.tags.take(4).forEach { tag ->
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(tag.colorHex))
                            )
                        }
                    }
                }
            }
        }

        if (selectionMode) {
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (isSelected) "Selected" else "Not selected",
                tint = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
