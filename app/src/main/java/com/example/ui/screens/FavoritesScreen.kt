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
import androidx.compose.material.icons.outlined.FavoriteBorder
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
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.components.ShareOptionsDialog
import com.example.ui.components.TagAssignBottomSheet
import com.example.ui.components.atmosphericBackdrop

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    viewModel: GalleryViewModel,
    onOpenMedia: (MediaItemUi, List<Long>) -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val items by viewModel.favoriteItems.collectAsStateWithLifecycle()
    val tags by viewModel.sortedTags.collectAsStateWithLifecycle()
    val recentTags by viewModel.recentTags.collectAsStateWithLifecycle()
    val albums by viewModel.allAlbumsRaw.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()

    var showBatchTag by remember { mutableStateOf(false) }
    var showMoveSheet by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val orderedIds = remember(items) { items.map { it.id } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Column {
                        Text("Saved", style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${items.size} item${if (items.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Filled.Search, contentDescription = "Search favorites")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent)
            )

            if (items.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Outlined.FavoriteBorder,
                    title = "No favorites yet",
                    subtitle = stringResource(R.string.no_favorites_yet),
                    illustrationRes = R.drawable.img_empty_gallery_1798808225480
                )
            } else {
                val selectionMode = selectedIds.isNotEmpty()
                LazyVerticalGrid(
                    columns = GridCells.Fixed(settings.gridColumns),
                    contentPadding = PaddingValues(2.dp, 2.dp, 2.dp, if (selectionMode) 128.dp else 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("favorites_grid")
                ) {
                    items(items, key = { it.id }, contentType = { "media" }) { item ->
                        MediaGridItem(
                            item = item,
                            isSelected = item.id in selectedIds,
                            selectionMode = selectionMode,
                            onClick = {
                                if (selectionMode) viewModel.toggleSelection(item.id)
                                else onOpenMedia(item, orderedIds)
                            },
                            onLongClick = { viewModel.toggleSelection(item.id) }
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
                onFavorite = { viewModel.setFavoriteBatch(selectedIds.toList(), false) },
                onMoveOrCopy = { showMoveSheet = true },
                onLockPrivate = { viewModel.setMediaPrivate(selectedIds.toList(), true) },
                onShare = { showShareDialog = true },
                onDelete = { showDeleteConfirm = true },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }

    if (showBatchTag) {
        TagAssignBottomSheet(
            title = "Tag Favorites (${selectedIds.size})",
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
            title = "Move to Album",
            albums = albums,
            onCreateAlbum = { viewModel.createAlbum(it) },
            onSelectAlbum = { album -> viewModel.moveOrCopyMedia(viewModel.getSelectedEntities(), album, false) },
            onDismiss = { showMoveSheet = false }
        )
    }

    if (showShareDialog) {
        ShareOptionsDialog(
            defaultStripExif = settings.stripExifOnShare,
            count = selectedIds.size,
            onShare = { stripExif ->
                viewModel.shareMedia(viewModel.getSelectedEntities(), stripExif) { context.startActivity(it) }
            },
            onDismiss = { showShareDialog = false }
        )
    }

    if (showDeleteConfirm) {
        ConfirmActionDialog(
            title = "Delete selected items?",
            message = "${selectedIds.size} item${if (selectedIds.size == 1) "" else "s"} will be ${if (settings.recycleBinEnabled) "moved to the Recycle Bin" else "permanently deleted"}.",
            confirmLabel = if (settings.recycleBinEnabled) "Move to Bin" else "Delete",
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteMedia(viewModel.getSelectedEntities())
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}
