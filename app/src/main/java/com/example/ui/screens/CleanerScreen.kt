package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ai.CleanerFlaggedItem
import com.example.ai.CleanerGroup
import com.example.data.model.MediaItemUi
import com.example.ui.AiViewModel
import com.example.ui.GalleryViewModel
import com.example.ui.components.EmptyStateView
import com.example.ui.components.formatFileSize

private enum class CleanerCategory(val label: String) {
    DUPLICATES("Duplicates"),
    SIMILAR("Similar"),
    BLURRY("Blurry"),
    LOW_QUALITY("Low Quality"),
    SCREENSHOTS("Screenshots"),
    DOCUMENTS("Documents"),
    LARGE("Large Files")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CleanerScreen(
    galleryViewModel: GalleryViewModel,
    aiViewModel: AiViewModel,
    onBack: () -> Unit,
    onOpenMedia: (MediaItemUi, List<Long>) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val report by aiViewModel.cleanerReport.collectAsStateWithLifecycle()
    val allMedia by galleryViewModel.allEnrichedMedia.collectAsStateWithLifecycle()
    val allAlbums by galleryViewModel.albumsWithStats.collectAsStateWithLifecycle()
    val protectedFolders by aiViewModel.protectedFolders.collectAsStateWithLifecycle()
    val mediaById = remember(allMedia) { allMedia.associateBy { it.id } }
    val protectedIds = remember(protectedFolders) { protectedFolders.mapTo(HashSet()) { it.bucketId } }

    var activeCategory by remember { mutableStateOf(CleanerCategory.DUPLICATES) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showConfirmDelete by remember { mutableStateOf(false) }
    var showProtectedDialog by remember { mutableStateOf(false) }

    val selectedBytes = remember(selectedIds, mediaById) {
        selectedIds.sumOf { mediaById[it]?.sizeBytes ?: 0L }
    }
    val selectedFavoritesCount = remember(selectedIds, mediaById) {
        selectedIds.count { mediaById[it]?.isFavorite == true }
    }

    fun toggleSelect(id: Long) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("AI Gallery Cleaner", style = MaterialTheme.typography.titleLarge) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("cleaner_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                IconButton(
                    onClick = { showProtectedDialog = true },
                    modifier = Modifier.testTag("cleaner_protected_folders_button")
                ) {
                    Icon(Icons.Filled.FolderSpecial, contentDescription = "Protected folders")
                }
                FilledTonalButton(
                    onClick = { aiViewModel.runImmediateScan(forceAll = false) },
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Text("Scan")
                }
            }
        )

        // Summary Banner
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Icon(Icons.Filled.CleaningServices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Est. reclaimable: ${formatFileSize(report.estimatedReclaimableBytes)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    val protectedSuffix = if (report.protectedCountExcluded > 0) {
                        " • ${report.protectedCountExcluded} protected/vault excluded"
                    } else ""
                    Text(
                        "Nothing is ever auto-deleted. Items move safely to Recycle Bin.$protectedSuffix",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Category Tabs
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            CleanerCategory.entries.forEach { cat ->
                val count = when (cat) {
                    CleanerCategory.DUPLICATES -> report.exactDuplicates.size
                    CleanerCategory.SIMILAR -> report.visuallySimilar.size
                    CleanerCategory.BLURRY -> report.blurryPhotos.size
                    CleanerCategory.LOW_QUALITY -> report.lowQualityPhotos.size
                    CleanerCategory.SCREENSHOTS -> report.screenshots.size
                    CleanerCategory.DOCUMENTS -> report.documents.size
                    CleanerCategory.LARGE -> report.largeFiles.size
                }
                FilterChip(
                    selected = activeCategory == cat,
                    onClick = { activeCategory = cat },
                    label = { Text("${cat.label} ($count)") },
                    modifier = Modifier.testTag("cleaner_tab_${cat.name.lowercase()}")
                )
            }
        }

        // Content List
        Box(modifier = Modifier.weight(1f)) {
            when (activeCategory) {
                CleanerCategory.DUPLICATES -> CleanerGroupList(
                    groups = report.exactDuplicates,
                    emptyTitle = "No exact duplicates found",
                    emptySubtitle = "Run an offline AI scan to hash and detect identical files safely.",
                    selectedIds = selectedIds,
                    onToggleSelect = ::toggleSelect,
                    onSelectAllSuggested = { group ->
                        val drop = group.items.filter { it.id != group.suggestedKeepId && !it.isFavorite }.map { it.id }
                        selectedIds = selectedIds + drop
                    },
                    onOpenMedia = onOpenMedia
                )

                CleanerCategory.SIMILAR -> CleanerGroupList(
                    groups = report.visuallySimilar,
                    emptyTitle = "No visually similar groups found",
                    emptySubtitle = "Perceptual dHash clustering groups burst shots and near-duplicates offline.",
                    selectedIds = selectedIds,
                    onToggleSelect = ::toggleSelect,
                    onSelectAllSuggested = { group ->
                        val drop = group.items.filter { it.id != group.suggestedKeepId && !it.isFavorite }.map { it.id }
                        selectedIds = selectedIds + drop
                    },
                    onOpenMedia = onOpenMedia
                )

                CleanerCategory.BLURRY -> CleanerFlatList(
                    items = report.blurryPhotos,
                    explanations = report.explanationsByMediaId,
                    emptyTitle = "No blurry photos detected",
                    emptySubtitle = "Laplacian sharpness analysis flags soft-focus shots for review.",
                    selectedIds = selectedIds,
                    onToggleSelect = ::toggleSelect,
                    onOpenMedia = onOpenMedia
                )

                CleanerCategory.LOW_QUALITY -> CleanerFlatList(
                    items = report.lowQualityPhotos,
                    explanations = report.explanationsByMediaId,
                    emptyTitle = "No low-quality photos found",
                    emptySubtitle = "Combines resolution, file compression, and sharpness scoring offline.",
                    selectedIds = selectedIds,
                    onToggleSelect = ::toggleSelect,
                    onOpenMedia = onOpenMedia
                )

                CleanerCategory.SCREENSHOTS -> CleanerFlatList(
                    items = report.screenshots,
                    explanations = report.explanationsByMediaId,
                    emptyTitle = "No screenshots found",
                    emptySubtitle = "Review old screenshots to quickly reclaim device space.",
                    selectedIds = selectedIds,
                    onToggleSelect = ::toggleSelect,
                    onOpenMedia = onOpenMedia
                )

                CleanerCategory.DOCUMENTS -> CleanerFlatList(
                    items = report.documents,
                    explanations = report.explanationsByMediaId,
                    emptyTitle = "No document photos detected",
                    emptySubtitle = "Photos with substantial OCR text or paper/receipt labels appear here.",
                    selectedIds = selectedIds,
                    onToggleSelect = ::toggleSelect,
                    onOpenMedia = onOpenMedia
                )

                CleanerCategory.LARGE -> CleanerFlatList(
                    items = report.largeFiles,
                    explanations = report.explanationsByMediaId,
                    emptyTitle = "No large files (≥20 MB)",
                    emptySubtitle = "Large videos and high-res photos appear here sorted by size.",
                    selectedIds = selectedIds,
                    onToggleSelect = ::toggleSelect,
                    onOpenMedia = onOpenMedia
                )
            }
        }

        // Action Bar when items selected
        if (selectedIds.isNotEmpty()) {
            Surface(
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${selectedIds.size} selected (${formatFileSize(selectedBytes)})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (selectedFavoritesCount > 0) {
                            Text(
                                "Includes $selectedFavoritesCount favorite${if (selectedFavoritesCount == 1) "" else "s"}!",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    TextButton(onClick = { selectedIds = emptySet() }) {
                        Text("Clear")
                    }
                    Button(
                        onClick = { showConfirmDelete = true },
                        modifier = Modifier.testTag("cleaner_recycle_button")
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Recycle")
                    }
                }
            }
        }
    }

    if (showProtectedDialog) {
        AlertDialog(
            onDismissRequest = { showProtectedDialog = false },
            title = { Text("Protect Folders from Cleaner") },
            text = {
                if (allAlbums.isEmpty()) {
                    Text("No albums available.")
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(allAlbums.size) { index ->
                            val album = allAlbums[index]
                            val checked = album.bucketId in protectedIds
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        aiViewModel.toggleProtectedFolder(
                                            bucketId = album.bucketId,
                                            folderName = album.name,
                                            protect = !checked
                                        )
                                    }
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { c ->
                                        aiViewModel.toggleProtectedFolder(
                                            bucketId = album.bucketId,
                                            folderName = album.name,
                                            protect = c
                                        )
                                    }
                                )
                                Text(album.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(
                                    "${album.itemCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProtectedDialog = false }) { Text("Done") }
            }
        )
    }

    if (showConfirmDelete) {
        val favWarning = if (selectedFavoritesCount > 0) {
            "\n\nWarning: $selectedFavoritesCount selected item${if (selectedFavoritesCount == 1) " is" else "s are"} marked as Favorite."
        } else ""
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            title = { Text("Move ${selectedIds.size} item${if (selectedIds.size == 1) "" else "s"} to Recycle Bin?") },
            text = { Text("This frees ~${formatFileSize(selectedBytes)} once emptied. Items stay recoverable in Recycle Bin.$favWarning") },
            confirmButton = {
                TextButton(onClick = {
                    val toDelete = selectedIds.mapNotNull { mediaById[it]?.entity }
                    showConfirmDelete = false
                    selectedIds = emptySet()
                    if (toDelete.isNotEmpty()) {
                        galleryViewModel.deleteMedia(toDelete)
                    }
                }) { Text("Move to Bin", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CleanerGroupList(
    groups: List<CleanerGroup>,
    emptyTitle: String,
    emptySubtitle: String,
    selectedIds: Set<Long>,
    onToggleSelect: (Long) -> Unit,
    onSelectAllSuggested: (CleanerGroup) -> Unit,
    onOpenMedia: (MediaItemUi, List<Long>) -> Unit
) {
    if (groups.isEmpty()) {
        EmptyStateView(icon = Icons.Filled.CleaningServices, title = emptyTitle, subtitle = emptySubtitle)
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(groups, key = { it.id }) { group ->
            val groupOrder = group.items.map { it.id }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${group.title} • ${group.confidencePercent}% match",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Save ~${formatFileSize(group.reclaimableBytes)}" +
                                    if (group.keepReason.isNotBlank()) " • ${group.keepReason}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (group.explanation.isNotBlank()) {
                                Text(
                                    group.explanation,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        TextButton(onClick = { onSelectAllSuggested(group) }) {
                            Text("Select Extras")
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        group.items.forEach { item ->
                            val isSelected = item.id in selectedIds
                            val isBest = item.id == group.suggestedKeepId
                            Box(
                                modifier = Modifier
                                    .width(116.dp)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (isSelected) 3.dp else if (isBest) 2.dp else 0.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onToggleSelect(item.id) }
                            ) {
                                AsyncImage(
                                    model = item.contentUri,
                                    contentDescription = item.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (isBest) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = RoundedCornerShape(bottomEnd = 10.dp),
                                        modifier = Modifier.align(Alignment.TopStart)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(12.dp))
                                            Spacer(Modifier.width(2.dp))
                                            Text("Best", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
                                        }
                                    }
                                }
                                if (item.isFavorite) {
                                    Icon(
                                        Icons.Filled.Favorite,
                                        contentDescription = "Favorite",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(6.dp)
                                            .size(16.dp)
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                                        )
                                ) {
                                    if (isSelected) {
                                        Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.onError, modifier = Modifier.size(14.dp))
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                                    shape = RoundedCornerShape(topStart = 8.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .clickable { onOpenMedia(item, groupOrder) }
                                ) {
                                    Text(
                                        formatFileSize(item.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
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

@Composable
private fun CleanerFlatList(
    items: List<MediaItemUi>,
    explanations: Map<Long, CleanerFlaggedItem>,
    emptyTitle: String,
    emptySubtitle: String,
    selectedIds: Set<Long>,
    onToggleSelect: (Long) -> Unit,
    onOpenMedia: (MediaItemUi, List<Long>) -> Unit
) {
    if (items.isEmpty()) {
        EmptyStateView(icon = Icons.Filled.CleaningServices, title = emptyTitle, subtitle = emptySubtitle)
        return
    }
    val orderedIds = remember(items) { items.map { it.id } }
    LazyColumn(
        contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(items, key = { it.id }) { item ->
            val isSelected = item.id in selectedIds
            val flagged = explanations[item.id]
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onToggleSelect(item.id) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(10.dp)
                ) {
                    AsyncImage(
                        model = item.contentUri,
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenMedia(item, orderedIds) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.displayName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${formatFileSize(item.sizeBytes)} • ${item.bucketName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (flagged != null) {
                            Text(
                                "${flagged.reason} (${flagged.confidencePercent}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (item.isFavorite) {
                        Icon(Icons.Filled.Favorite, contentDescription = "Favorite", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                    ) {
                        if (isSelected) {
                            Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.onError, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}
