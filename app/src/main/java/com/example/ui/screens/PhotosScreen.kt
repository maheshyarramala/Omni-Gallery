package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewCompact
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import android.net.Uri
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.media.MediaAccessLevel
import com.example.data.model.MediaItemUi
import com.example.data.model.TagMatchMode
import com.example.data.prefs.MediaSortOrder
import com.example.data.prefs.ThumbnailSize
import com.example.ui.GalleryViewModel
import com.example.ui.components.AlbumPickerBottomSheet
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FilterBottomSheet
import com.example.ui.components.GalleryFastScroller
import com.example.ui.components.MediaGridItem
import com.example.ui.components.MemoriesHeroCarousel
import com.example.ui.components.PartialAccessBanner
import com.example.ui.components.PermissionGateCard
import com.example.ui.components.SelectionBatchActionBar
import com.example.ui.components.ShareOptionsDialog
import com.example.ui.components.TagAssignBottomSheet
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.components.buildMemoryHighlights
import com.example.ui.components.formatFastScrollDateLabel
import com.example.ui.theme.parseHexColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotosScreen(
    viewModel: GalleryViewModel,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMedia: (MediaItemUi, List<Long>) -> Unit,
    onRequestPermissions: () -> Unit,
    onPickPhotos: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenFavorites: () -> Unit = {},
    onOpenHighlight: (String, List<Long>) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mediaAccess by viewModel.mediaAccess.collectAsStateWithLifecycle()
    val items by viewModel.mainGalleryItems.collectAsStateWithLifecycle()
    val tags by viewModel.sortedTags.collectAsStateWithLifecycle()
    val recentTags by viewModel.recentTags.collectAsStateWithLifecycle()
    val albums by viewModel.allAlbumsRaw.collectAsStateWithLifecycle()
    val filter by viewModel.galleryFilter.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()

    var showMenu by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showBatchTagSheet by remember { mutableStateOf(false) }
    var showMoveCopySheet by remember { mutableStateOf(false) }
    var isCopyMode by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val thumbPx = when (settings.thumbnailSize) {
        ThumbnailSize.SMALL -> 192
        ThumbnailSize.MEDIUM -> 288
        ThumbnailSize.LARGE -> 400
    }

    val grouped by viewModel.mainGalleryGrouped.collectAsStateWithLifecycle()
    val orderedIds = remember(items) { items.map { it.id } }
    val gridState = rememberLazyGridState()
    val primaryAccent = MaterialTheme.colorScheme.primary
    val tertiaryAccent = MaterialTheme.colorScheme.tertiary
    val memoryHighlights = remember(items, filter.isActive, primaryAccent, tertiaryAccent) {
        if (filter.isActive) emptyList()
        else buildMemoryHighlights(items, primaryAccent, tertiaryAccent)
    }
    val showMemories = memoryHighlights.isNotEmpty() && selectedIds.isEmpty()

    // Flat timestamp + media index arrays aligned to LazyVerticalGrid positions (including date headers)
    // for O(1) fast-scroll date bubble lookups and exact thumbnail prefetching.
    val (gridTimestamps, gridMediaIndices) = remember(items, grouped, settings.groupByDate, showMemories) {
        val offset = if (showMemories) 1 else 0
        if (settings.groupByDate && grouped.isNotEmpty()) {
            val total = offset + grouped.sumOf { 1 + it.items.size }
            val timestamps = LongArray(total)
            val mediaIndices = IntArray(total) { -1 }
            val idToItemIndex = HashMap<Long, Int>(items.size)
            items.forEachIndexed { idx, item -> idToItemIndex[item.id] = idx }
            var pos = offset
            if (showMemories) {
                timestamps[0] = items.firstOrNull()?.dateTaken ?: 0L
            }
            for (group in grouped) {
                timestamps[pos] = group.items.firstOrNull()?.dateTaken ?: 0L
                mediaIndices[pos] = -1
                pos++
                for (item in group.items) {
                    timestamps[pos] = item.dateTaken
                    mediaIndices[pos] = idToItemIndex[item.id] ?: -1
                    pos++
                }
            }
            timestamps to mediaIndices
        } else {
            val total = offset + items.size
            val timestamps = LongArray(total)
            val mediaIndices = IntArray(total) { -1 }
            if (showMemories) {
                timestamps[0] = items.firstOrNull()?.dateTaken ?: 0L
            }
            items.forEachIndexed { idx, item ->
                timestamps[offset + idx] = item.dateTaken
                mediaIndices[offset + idx] = idx
            }
            timestamps to mediaIndices
        }
    }

    // Lightweight Coil thumbnail prefetching ahead of the visible viewport for smooth fast scrolling.
    LaunchedEffect(gridState, items, gridMediaIndices, thumbPx) {
        if (items.isEmpty() || gridMediaIndices.isEmpty()) return@LaunchedEffect
        val imageLoader = context.imageLoader
        var lastPrefetchedEnd = -1
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        }
            .distinctUntilChanged()
            .collect { lastVisible ->
                if (lastVisible < 0) return@collect
                val start = (lastVisible + 1).coerceAtLeast(lastPrefetchedEnd + 1)
                val end = (lastVisible + 12).coerceAtMost(gridMediaIndices.lastIndex)
                if (start <= end) {
                    for (gridIdx in start..end) {
                        val itemIdx = gridMediaIndices[gridIdx]
                        if (itemIdx !in items.indices) continue
                        val candidate = items[itemIdx]
                        if (!candidate.isVaultEncrypted) {
                            val prefetchKey = "thumb_${candidate.id}_${candidate.dateModified}_$thumbPx"
                            imageLoader.enqueue(
                                ImageRequest.Builder(context)
                                    .data(Uri.parse(candidate.contentUri))
                                    .size(thumbPx)
                                    .memoryCacheKey(prefetchKey)
                                    .diskCacheKey(prefetchKey)
                                    .allowRgb565(true)
                                    .crossfade(false)
                                    .build()
                            )
                        }
                    }
                    lastPrefetchedEnd = end
                }
            }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_full_name),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (items.isNotEmpty()) {
                            Text(
                                text = if (filter.isActive) {
                                    "${items.size} matching item${if (items.size == 1) "" else "s"}"
                                } else {
                                    "${items.size} photo${if (items.size == 1) "" else "s"} & video${if (items.size == 1) "" else "s"}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("photos_search_button")
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = "Search")
                    }
                    IconButton(
                        onClick = { showFilterSheet = true },
                        modifier = Modifier.testTag("photos_filter_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (filter.activeCount > 0) {
                                    Badge { Text(filter.activeCount.toString()) }
                                }
                            }
                        ) {
                            Icon(Icons.Filled.FilterList, contentDescription = "Filter")
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("nav_settings")
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("photos_menu_button")
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Columns: ${settings.gridColumns}") },
                                leadingIcon = { Icon(Icons.Outlined.ViewCompact, contentDescription = null) },
                                onClick = {
                                    val next = if (settings.gridColumns >= 5) 2 else settings.gridColumns + 1
                                    viewModel.setGridColumns(next)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (settings.groupByDate) "Hide date headers" else "Group by date") },
                                onClick = {
                                    showMenu = false
                                    viewModel.setGroupByDate(!settings.groupByDate)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Newest first") },
                                trailingIcon = if (settings.sortOrder == MediaSortOrder.NEWEST) {
                                    { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = {
                                    showMenu = false
                                    viewModel.setSortOrder(MediaSortOrder.NEWEST)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Oldest first") },
                                trailingIcon = if (settings.sortOrder == MediaSortOrder.OLDEST) {
                                    { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = {
                                    showMenu = false
                                    viewModel.setSortOrder(MediaSortOrder.OLDEST)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Rescan media") },
                                leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    viewModel.rescanMedia()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Saved / Favorites") },
                                leadingIcon = { Icon(Icons.Filled.FavoriteBorder, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onOpenFavorites()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Add photos") },
                                leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onPickPhotos()
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = androidx.compose.ui.graphics.Color.Transparent
                )
            )

            Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (mediaAccess == MediaAccessLevel.NONE && items.isEmpty()) {
                PermissionGateCard(
                    onGrantAccess = onRequestPermissions,
                    onPickPhotos = onPickPhotos,
                    onOpenSettings = onOpenAppSettings
                )
                return@Column
            }

            if (mediaAccess == MediaAccessLevel.PARTIAL) {
                PartialAccessBanner(
                    onManageAccess = onRequestPermissions,
                    onPickMore = onPickPhotos
                )
            }

            // Quick Smart Tag filter bar
            if (tags.isNotEmpty() || filter.isActive) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    if (filter.isActive) {
                        FilterChip(
                            selected = true,
                            onClick = { viewModel.clearGalleryFilters() },
                            label = { Text("Clear") },
                            leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    if (filter.selectedTagIds.size >= 2) {
                        FilterChip(
                            selected = true,
                            onClick = {
                                val next = if (filter.tagMatchMode == TagMatchMode.AND) TagMatchMode.OR else TagMatchMode.AND
                                viewModel.setTagMatchMode(next, forSearch = false)
                            },
                            label = { Text("Match: ${filter.tagMatchMode.name}") }
                        )
                    }
                    tags.take(15).forEach { tag ->
                        val selected = tag.tagId in filter.selectedTagIds
                        val color = parseHexColor(tag.colorHex)
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.toggleGalleryTagFilter(tag.tagId) },
                            label = { Text("${tag.name} (${tag.itemCount})") },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = color.copy(alpha = 0.2f),
                                selectedLabelColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.testTag("gallery_quick_tag_${tag.tagId}")
                        )
                    }
                }
            }

            if (items.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Outlined.PhotoLibrary,
                    title = if (filter.isActive) "No matching media" else "No media found",
                    subtitle = if (filter.isActive) {
                        "Try adjusting your active tag or album filters."
                    } else {
                        stringResource(R.string.no_media_found)
                    },
                    actionLabel = if (filter.isActive) "Clear Filters" else "Pick Photos",
                    onAction = {
                        if (filter.isActive) viewModel.clearGalleryFilters() else onPickPhotos()
                    },
                    illustrationRes = R.drawable.img_empty_gallery_1798808225480
                )
            } else {
                val selectionMode = selectedIds.isNotEmpty()
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(settings.gridColumns),
                        contentPadding = PaddingValues(
                            start = 2.dp,
                            end = 2.dp,
                            top = 2.dp,
                            bottom = if (selectionMode) 128.dp else 16.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("photos_grid")
                    ) {
                        if (showMemories) {
                            item(
                                key = "memories_hero_row",
                                contentType = "hero",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                MemoriesHeroCarousel(
                                    highlights = memoryHighlights,
                                    onOpenHighlight = { highlight ->
                                        onOpenHighlight(highlight.title, highlight.orderedIds)
                                    }
                                )
                            }
                        }
                        if (settings.groupByDate) {
                            grouped.forEach { group ->
                                item(
                                    key = "header_${group.header}",
                                    contentType = "header",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    Text(
                                        text = group.header,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                    )
                                }
                                items(
                                    items = group.items,
                                    key = { it.id },
                                    contentType = { "media" }
                                ) { item ->
                                    MediaGridItem(
                                        item = item,
                                        isSelected = item.id in selectedIds,
                                        selectionMode = selectionMode,
                                        thumbPixelSize = thumbPx,
                                        onClick = {
                                            if (selectionMode) viewModel.toggleSelection(item.id)
                                            else onOpenMedia(item, orderedIds)
                                        },
                                        onLongClick = { viewModel.toggleSelection(item.id) }
                                    )
                                }
                            }
                        } else {
                            items(
                                items = items,
                                key = { it.id },
                                contentType = { "media" }
                            ) { item ->
                                MediaGridItem(
                                    item = item,
                                    isSelected = item.id in selectedIds,
                                    selectionMode = selectionMode,
                                    thumbPixelSize = thumbPx,
                                    onClick = {
                                        if (selectionMode) viewModel.toggleSelection(item.id)
                                        else onOpenMedia(item, orderedIds)
                                    },
                                    onLongClick = { viewModel.toggleSelection(item.id) }
                                )
                            }
                        }
                    }

                    GalleryFastScroller(
                        gridState = gridState,
                        totalItems = gridTimestamps.size,
                        labelForIndex = { idx ->
                            val ts = gridTimestamps.getOrElse(idx) { 0L }
                            formatFastScrollDateLabel(ts)
                        }
                    )
                }
            }
                }
                if (isScanning) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                    )
                }
            }
        }

        if (selectedIds.isNotEmpty()) {
            SelectionBatchActionBar(
                selectedCount = selectedIds.size,
                onClear = { viewModel.clearSelection() },
                onSelectAll = { viewModel.selectAll(orderedIds) },
                onTag = { showBatchTagSheet = true },
                onFavorite = { viewModel.setFavoriteBatch(selectedIds.toList(), true) },
                onMoveOrCopy = {
                    isCopyMode = false
                    showMoveCopySheet = true
                },
                onLockPrivate = { viewModel.setMediaPrivate(selectedIds.toList(), true) },
                onShare = { showShareDialog = true },
                onDelete = { showDeleteConfirm = true },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }

    if (showFilterSheet) {
        FilterBottomSheet(
            filter = filter,
            allTags = tags,
            albums = albums,
            showHiddenFolders = settings.showHiddenFolders,
            onApply = { newFilter -> viewModel.updateGalleryFilter { newFilter } },
            onDismiss = { showFilterSheet = false }
        )
    }

    if (showBatchTagSheet) {
        TagAssignBottomSheet(
            title = "Batch Tag (${selectedIds.size})",
            subtitle = "Add or remove tags across all selected photos and videos",
            allTags = tags,
            recentTags = recentTags,
            initiallySelectedTagIds = emptySet(),
            showRemoveOption = true,
            onCreateTag = { name, color, desc, onCreated ->
                viewModel.createTag(name, color, desc, onCreated)
            },
            onApplyAssign = { tagIds ->
                viewModel.assignTagsToBatch(selectedIds.toList(), tagIds.toList())
                viewModel.clearSelection()
            },
            onApplyRemove = { tagIds ->
                viewModel.removeTagsFromBatch(selectedIds.toList(), tagIds.toList())
                viewModel.clearSelection()
            },
            onDismiss = { showBatchTagSheet = false }
        )
    }

    if (showMoveCopySheet) {
        AlbumPickerBottomSheet(
            title = if (isCopyMode) "Copy to Album" else "Move to Album",
            albums = albums,
            onCreateAlbum = { viewModel.createAlbum(it) },
            onSelectAlbum = { album ->
                viewModel.moveOrCopyMedia(viewModel.getSelectedEntities(), album, isCopy = isCopyMode)
            },
            onDismiss = { showMoveCopySheet = false }
        )
    }

    if (showShareDialog) {
        ShareOptionsDialog(
            defaultStripExif = settings.stripExifOnShare,
            count = selectedIds.size,
            onShare = { stripExif ->
                viewModel.shareMedia(viewModel.getSelectedEntities(), stripExif) { intent ->
                    context.startActivity(intent)
                }
            },
            onDismiss = { showShareDialog = false }
        )
    }

    if (showDeleteConfirm) {
        ConfirmActionDialog(
            title = if (settings.recycleBinEnabled) "Move to Recycle Bin?" else "Delete permanently?",
            message = if (settings.recycleBinEnabled) {
                "${selectedIds.size} item${if (selectedIds.size == 1) "" else "s"} will be moved to the Recycle Bin for 30 days."
            } else {
                "${selectedIds.size} item${if (selectedIds.size == 1) "" else "s"} will be permanently deleted."
            },
            confirmLabel = if (settings.recycleBinEnabled) "Move to Bin" else "Delete",
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteMedia(viewModel.getSelectedEntities())
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}
