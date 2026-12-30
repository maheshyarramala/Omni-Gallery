package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.MediaItemUi
import com.example.ui.GalleryViewModel
import com.example.ui.components.AlbumPickerBottomSheet
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MediaGridItem
import com.example.ui.components.SelectionBatchActionBar
import com.example.ui.components.TagAssignBottomSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideosScreen(
    viewModel: GalleryViewModel,
    onOpenVideo: (MediaItemUi) -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val videos by viewModel.videoItems.collectAsStateWithLifecycle()
    val tags by viewModel.sortedTags.collectAsStateWithLifecycle()
    val recentTags by viewModel.recentTags.collectAsStateWithLifecycle()
    val albums by viewModel.allAlbumsRaw.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()

    var showBatchTag by remember { mutableStateOf(false) }
    var showMoveSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val orderedIds = remember(videos) { videos.map { it.id } }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Column {
                        Text("Videos", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "${videos.size} video${if (videos.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Filled.Search, contentDescription = "Search videos")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )

            if (videos.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Outlined.VideoLibrary,
                    title = "No videos yet",
                    subtitle = stringResource(R.string.no_videos_yet)
                )
            } else {
                val selectionMode = selectedIds.isNotEmpty()
                LazyVerticalGrid(
                    columns = GridCells.Fixed(settings.gridColumns.coerceAtMost(4)),
                    contentPadding = PaddingValues(4.dp, 4.dp, 4.dp, if (selectionMode) 128.dp else 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("videos_grid")
                ) {
                    items(videos, key = { it.id }) { video ->
                        MediaGridItem(
                            item = video,
                            isSelected = video.id in selectedIds,
                            selectionMode = selectionMode,
                            onClick = {
                                if (selectionMode) viewModel.toggleSelection(video.id)
                                else onOpenVideo(video)
                            },
                            onLongClick = { viewModel.toggleSelection(video.id) }
                        )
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
                modifier = Modifier.align(Alignment.BottomCenter)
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
