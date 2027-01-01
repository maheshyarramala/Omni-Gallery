package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.AlbumEntity
import com.example.data.db.TagWithCount
import com.example.data.media.ExifMetadata
import com.example.data.model.DateRangeFilter
import com.example.data.model.GalleryFilterState
import com.example.data.model.MediaItemUi
import com.example.data.model.MediaTypeFilter
import com.example.data.model.TagMatchMode
import com.example.data.model.TagPalette
import com.example.ui.theme.parseHexColor

@Composable
fun CreateEditTagDialog(
    title: String = "Create Tag",
    initialName: String = "",
    initialColorHex: String = TagPalette.Colors.first(),
    initialDescription: String = "",
    confirmLabel: String = "Save",
    onConfirm: (name: String, colorHex: String, description: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var colorHex by remember { mutableStateOf(initialColorHex) }
    var description by remember { mutableStateOf(initialDescription) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tag name") },
                    placeholder = { Text("e.g., Family, Receipts, Travel") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_tag_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Tag Color", style = MaterialTheme.typography.labelLarge)
                TagColorPickerRow(selectedHex = colorHex, onSelect = { colorHex = it })
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim(), colorHex, description.trim()) },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.testTag("create_tag_confirm_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RenameDialog(
    title: String,
    initialValue: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(value.trim()) },
                enabled = value.trim().isNotEmpty(),
                modifier = Modifier.testTag("rename_confirm_button")
            ) {
                Text("Rename")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmLabel: String,
    isDestructive: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (isDestructive) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier.testTag("confirm_dialog_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumPickerBottomSheet(
    title: String,
    albums: List<AlbumEntity>,
    onCreateAlbum: (String) -> Unit,
    onSelectAlbum: (AlbumEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { showCreate = true }) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                albums.forEach { album ->
                    ListItem(
                        headlineContent = { Text(album.name) },
                        supportingContent = {
                            Text(
                                text = album.relativePath.ifBlank { if (album.isCustomAlbum) "Custom Album" else "Device Folder" },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Filled.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onSelectAlbum(album)
                                onDismiss()
                            }
                    )
                }
            }
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Create Album") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Album name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateAlbum(name.trim())
                        showCreate = false
                    },
                    enabled = name.trim().isNotEmpty()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterBottomSheet(
    filter: GalleryFilterState,
    allTags: List<TagWithCount>,
    albums: List<AlbumEntity>,
    showHiddenFolders: Boolean = false,
    onApply: (GalleryFilterState) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf(filter) }
    val matchToggleEnabled = draft.selectedTagIds.size >= 2

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Text(
                    "Filter Gallery",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { draft = GalleryFilterState() }) { Text("Reset") }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp)
            ) {
                // Media Type
                Text("Media Type", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    MediaTypeFilter.entries.forEachIndexed { index, type ->
                        SegmentedButton(
                            selected = draft.mediaType == type,
                            onClick = { draft = draft.copy(mediaType = type) },
                            shape = SegmentedButtonDefaults.itemShape(index, MediaTypeFilter.entries.size)
                        ) {
                            Text(
                                text = type.name.lowercase().replaceFirstChar { it.uppercase() },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Favorites toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Favorites only", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(
                        checked = draft.favoritesOnly,
                        onCheckedChange = { draft = draft.copy(favoritesOnly = it) }
                    )
                }

                // Date range
                Text("Date Range", style = MaterialTheme.typography.titleSmall)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    DateRangeFilter.entries.forEach { range ->
                        FilterChip(
                            selected = draft.dateRange == range,
                            onClick = { draft = draft.copy(dateRange = range) },
                            label = { Text(range.label) }
                        )
                    }
                }

                // Tags with stable-height AND/OR toggle so tapping a 2nd tag never shifts chips downward
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tags", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (matchToggleEnabled) "Match mode active" else "Select 2+ tags for AND / OR",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    SingleChoiceSegmentedButtonRow {
                        TagMatchMode.entries.forEachIndexed { i, mode ->
                            SegmentedButton(
                                selected = draft.tagMatchMode == mode,
                                onClick = { draft = draft.copy(tagMatchMode = mode) },
                                enabled = matchToggleEnabled,
                                shape = SegmentedButtonDefaults.itemShape(i, 2)
                            ) {
                                Text(mode.name, maxLines = 1)
                            }
                        }
                    }
                }
                if (allTags.isEmpty()) {
                    Text(
                        "No tags created yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        allTags.forEach { tag ->
                            val selected = tag.tagId in draft.selectedTagIds
                            val color = parseHexColor(tag.colorHex)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = if (selected) draft.selectedTagIds - tag.tagId else draft.selectedTagIds + tag.tagId
                                    draft = draft.copy(selectedTagIds = next)
                                },
                                label = { Text("${tag.name} (${tag.itemCount})") },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                    )
                                }
                            )
                        }
                    }
                }

                // Album filter (respects excluded & hidden folder visibility)
                val visibleAlbums = remember(albums, showHiddenFolders) {
                    albums.filter { !it.isExcluded && (showHiddenFolders || !it.isHidden) }
                }
                if (visibleAlbums.isNotEmpty()) {
                    Text("Album", style = MaterialTheme.typography.titleSmall)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        FilterChip(
                            selected = draft.selectedAlbumId == null,
                            onClick = { draft = draft.copy(selectedAlbumId = null) },
                            label = { Text("All Albums") }
                        )
                        visibleAlbums.forEach { album ->
                            FilterChip(
                                selected = draft.selectedAlbumId == album.bucketId,
                                onClick = { draft = draft.copy(selectedAlbumId = album.bucketId) },
                                label = { Text(album.name) }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    onApply(draft)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("filter_sheet_apply_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Apply Filters", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MediaDetailsBottomSheet(
    item: MediaItemUi,
    exif: ExifMetadata,
    onEditTags: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text("Media Details & EXIF", style = MaterialTheme.typography.headlineSmall)

            DetailRow(Icons.Outlined.Info, "Filename", item.displayName)
            DetailRow(Icons.Outlined.DateRange, "Date Taken", formatDateTime(item.dateTaken))
            DetailRow(Icons.Filled.Folder, "Album / Path", "${item.bucketName}  •  ${item.entity.relativePath}")
            val dim = exif.dimensions ?: if (item.entity.width > 0 && item.entity.height > 0) {
                "${item.entity.width} × ${item.entity.height}"
            } else "Unknown"
            DetailRow(
                Icons.Outlined.PhotoSizeSelectLarge,
                "Resolution & Size",
                "$dim  •  ${formatFileSize(item.sizeBytes)}  •  ${item.mimeType}"
            )
            if (item.isVideo) {
                if (item.durationMs > 0L) {
                    DetailRow(Icons.Outlined.Timer, "Duration", formatDuration(item.durationMs))
                }
                val streamDetails = listOfNotNull(
                    exif.videoCodec,
                    exif.videoFrameRate,
                    exif.videoBitrate,
                    exif.orientation
                ).joinToString("  •  ")
                if (streamDetails.isNotBlank()) {
                    DetailRow(Icons.Outlined.Videocam, "Video Stream", streamDetails)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Smart Tags (${item.tags.size})", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    onDismiss()
                    onEditTags()
                }) {
                    Text("Edit Tags")
                }
            }
            if (item.tags.isEmpty()) {
                Text("No tags assigned yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item.tags.forEach { tag ->
                        val c = parseHexColor(tag.colorHex)
                        Surface(
                            color = c.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(Icons.Filled.Label, contentDescription = null, tint = c, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tag.name, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            if (!item.isVideo) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("EXIF Information", style = MaterialTheme.typography.titleSmall)
                if (!exif.hasAnyExif) {
                    Text(
                        "No embedded EXIF camera or GPS metadata found.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val camera = listOfNotNull(exif.cameraMake, exif.cameraModel).joinToString(" ")
                    if (camera.isNotBlank()) DetailRow(Icons.Outlined.CameraAlt, "Camera", camera)
                    val exposureSummary = listOfNotNull(exif.aperture, exif.exposureTime, exif.focalLength, exif.iso).joinToString("  •  ")
                    if (exposureSummary.isNotBlank()) DetailRow(Icons.Outlined.Tune, "Exposure", exposureSummary)
                    if (exif.dateTimeOriginal != null) DetailRow(Icons.Outlined.DateRange, "EXIF Timestamp", exif.dateTimeOriginal)
                    if (exif.orientation != null) DetailRow(Icons.Outlined.ScreenRotation, "Orientation", exif.orientation)
                    if (exif.flash != null || exif.whiteBalance != null) {
                        DetailRow(
                            Icons.Outlined.FlashOn,
                            "Flash / WB",
                            listOfNotNull(exif.flash?.let { "Flash: $it" }, exif.whiteBalance?.let { "WB: $it" }).joinToString("  •  ")
                        )
                    }
                    if (exif.gpsCoordinates != null) DetailRow(Icons.Outlined.LocationOn, "Location", exif.gpsCoordinates)
                }
            }
        }
    }
}

@Composable
private fun DetailRow(icon: ImageVector, label: String, value: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun ShareOptionsDialog(
    defaultStripExif: Boolean,
    count: Int,
    onShare: (stripExif: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var stripExif by remember { mutableStateOf(defaultStripExif) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Security, contentDescription = null) },
        title = { Text("Share $count item${if (count == 1) "" else "s"}") },
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Remove EXIF metadata", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Strips GPS location, camera info & timestamps before sharing photos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(checked = stripExif, onCheckedChange = { stripExif = it })
            }
        },
        confirmButton = {
            Button(onClick = {
                onShare(stripExif)
                onDismiss()
            }) {
                Text("Share")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun SelectionBatchActionBar(
    selectedCount: Int,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    onTag: () -> Unit,
    onFavorite: () -> Unit,
    onMoveOrCopy: () -> Unit,
    onLockPrivate: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear selection")
                }
                Text(
                    text = "$selectedCount selected",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onSelectAll) {
                    Text("Select All")
                }
            }
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onTag, modifier = Modifier.testTag("batch_tag_button")) {
                    Icon(Icons.Filled.Label, contentDescription = "Tag selected", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onFavorite, modifier = Modifier.testTag("batch_favorite_button")) {
                    Icon(Icons.Filled.Favorite, contentDescription = "Favorite selected")
                }
                IconButton(onClick = onMoveOrCopy, modifier = Modifier.testTag("batch_move_button")) {
                    Icon(Icons.Filled.DriveFileMove, contentDescription = "Move or copy selected")
                }
                IconButton(onClick = onLockPrivate, modifier = Modifier.testTag("batch_lock_button")) {
                    Icon(Icons.Filled.Lock, contentDescription = "Move to Private Vault")
                }
                IconButton(onClick = onShare, modifier = Modifier.testTag("batch_share_button")) {
                    Icon(Icons.Filled.Share, contentDescription = "Share selected")
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("batch_delete_button")) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
