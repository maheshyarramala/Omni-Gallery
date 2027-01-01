package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.data.db.PersonGroupWithStats
import com.example.data.model.MediaItemUi
import com.example.ui.AiViewModel
import com.example.ui.GalleryViewModel
import com.example.ui.components.EmptyStateView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(
    galleryViewModel: GalleryViewModel,
    aiViewModel: AiViewModel,
    onBack: () -> Unit,
    onOpenPerson: (Long, String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val aiSettings by aiViewModel.aiSettings.collectAsStateWithLifecycle()
    val activeBackends by aiViewModel.activeBackends.collectAsStateWithLifecycle()
    val groups by aiViewModel.personGroups.collectAsStateWithLifecycle()
    val allMedia by galleryViewModel.allEnrichedMedia.collectAsStateWithLifecycle()
    val mediaById = remember(allMedia) { allMedia.associateBy { it.id } }

    var showClearDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("People", style = MaterialTheme.typography.titleLarge) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("people_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                if (aiSettings.faceRecognitionOptIn) {
                    IconButton(
                        onClick = { aiViewModel.reprocessPeople() },
                        modifier = Modifier.testTag("people_recluster_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Recluster faces")
                    }
                    IconButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier.testTag("people_clear_button")
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear all face data")
                    }
                }
            }
        )

        if (aiSettings.faceRecognitionOptIn) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Engine: ${activeBackends.faceBackend}\nNote: Automatic grouping can make mistakes due to lighting, angles, age changes, or similar faces. Use merge/split to correct.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        if (!aiSettings.faceRecognitionOptIn) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            "Enable On-Device People Grouping?",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            "Face recognition is strictly opt-in. When enabled, Omni Gallery detects faces locally using bundled offline ML Kit models and stores descriptors encrypted with Android Keystore AES-256-GCM. No biometric data ever leaves your device, and Private Vault items are excluded.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                aiViewModel.setFaceRecognitionOptIn(true)
                                aiViewModel.runImmediateScan(forceAll = false)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("people_opt_in_button")
                        ) {
                            Icon(Icons.Filled.Face, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Enable & Scan Locally")
                        }
                    }
                }
            }
            return@Column
        }

        if (groups.isEmpty()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize()
            ) {
                EmptyStateView(
                    icon = Icons.Filled.Face,
                    title = "No people grouped yet",
                    subtitle = "Run an offline AI scan to group recurring faces locally. All descriptors remain encrypted on-device."
                )
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(
                    onClick = { aiViewModel.runImmediateScan(forceAll = false) },
                    modifier = Modifier.testTag("people_scan_button")
                ) {
                    Text("Scan Photos for People")
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("people_grid")
            ) {
                items(groups, key = { it.personId }) { group ->
                    val coverUri = group.coverMediaId?.let { mediaById[it]?.contentUri }
                    PersonAlbumCard(
                        group = group,
                        coverUri = coverUri,
                        onClick = { onOpenPerson(group.personId, group.displayName) }
                    )
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear all face data?") },
            text = { Text("Deletes all encrypted face vectors and people albums. Photos are never deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearDialog = false
                    aiViewModel.clearAllFaceData()
                }) { Text("Clear All", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PersonAlbumCard(
    group: PersonGroupWithStats,
    coverUri: String?,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("person_card_${group.personId}")
    ) {
        Column {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                if (coverUri != null) {
                    AsyncImage(
                        model = coverUri,
                        contentDescription = group.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        Icons.Filled.Face,
                        contentDescription = group.displayName,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = group.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${group.photoCount} photo${if (group.photoCount == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonDetailScreen(
    personId: Long,
    initialTitle: String,
    galleryViewModel: GalleryViewModel,
    aiViewModel: AiViewModel,
    onBack: () -> Unit,
    onOpenMedia: (MediaItemUi, List<Long>) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val groups by aiViewModel.personGroups.collectAsStateWithLifecycle()
    val currentGroup = remember(groups, personId) { groups.find { it.personId == personId } }
    val displayTitle = currentGroup?.displayName ?: initialTitle

    val faces by remember(personId) { aiViewModel.observeFacesForPerson(personId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allMedia by galleryViewModel.allEnrichedMedia.collectAsStateWithLifecycle()

    val mediaById = remember(allMedia) { allMedia.associateBy { it.id } }
    val mediaItems = remember(faces, mediaById) {
        faces.mapNotNull { mediaById[it.mediaId] }.distinctBy { it.id }
    }
    val orderedIds = remember(mediaItems) { mediaItems.map { it.id } }

    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by remember(displayTitle) { mutableStateOf(displayTitle) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var faceToSplitId by remember { mutableStateOf<Pair<Long, Long>?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(displayTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                IconButton(onClick = { showRenameDialog = true }) {
                    Icon(Icons.Filled.Edit, contentDescription = "Rename person")
                }
                if (groups.size > 1) {
                    IconButton(onClick = { showMergeDialog = true }) {
                        Icon(Icons.Filled.MergeType, contentDescription = "Merge person")
                    }
                }
                IconButton(onClick = { showDeleteDialog = true }) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete person group")
                }
            }
        )

        if (mediaItems.isEmpty()) {
            EmptyStateView(
                icon = Icons.Filled.Face,
                title = "No photos left in this group",
                subtitle = "Faces may have been moved, deleted, or placed in Private Vault."
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(mediaItems, key = { it.id }) { item ->
                    val face = faces.find { it.mediaId == item.id }
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenMedia(item, orderedIds) }
                    ) {
                        AsyncImage(
                            model = item.contentUri,
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (face != null) {
                            IconButton(
                                onClick = { faceToSplitId = face.faceId to item.id },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .background(
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                        RoundedCornerShape(topStart = 10.dp)
                                    )
                            ) {
                                Icon(
                                    Icons.Filled.CallSplit,
                                    contentDescription = "Split face to another person",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Person") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                    label = { Text("Name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    aiViewModel.renamePerson(personId, renameInput)
                    showRenameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showMergeDialog) {
        val others = groups.filter { it.personId != personId }
        AlertDialog(
            onDismissRequest = { showMergeDialog = false },
            title = { Text("Merge \"$displayTitle\" into…") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    others.forEach { target ->
                        OutlinedButton(
                            onClick = {
                                aiViewModel.mergePeople(personId, target.personId)
                                showMergeDialog = false
                                onBack()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${target.displayName} (${target.photoCount} photos)")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showMergeDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete person group?") },
            text = { Text("Removes \"$displayTitle\" and its encrypted face descriptors. Your photos are not affected.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    aiViewModel.deletePersonGroup(personId)
                    onBack()
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }

    val splitPair = faceToSplitId
    if (splitPair != null) {
        val (faceId, coverMediaId) = splitPair
        AlertDialog(
            onDismissRequest = { faceToSplitId = null },
            title = { Text("Move this face?") },
            text = { Text("Split this detection out of \"$displayTitle\" into its own new person group if it belongs to someone else.") },
            confirmButton = {
                TextButton(onClick = {
                    aiViewModel.splitFaceToNewPerson(faceId, coverMediaId)
                    faceToSplitId = null
                }) { Text("Split to New Group") }
            },
            dismissButton = {
                TextButton(onClick = { faceToSplitId = null }) { Text("Cancel") }
            }
        )
    }
}
