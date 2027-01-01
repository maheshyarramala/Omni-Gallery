package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.data.db.RecycleBinEntity
import com.example.data.model.MediaItemUi
import com.example.data.prefs.LockMethod
import com.example.security.PrivateVaultStorage
import com.example.ui.GalleryViewModel
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MediaGridItem
import com.example.ui.components.formatDateTime
import com.example.ui.components.formatFileSize

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecycleBinScreen(
    viewModel: GalleryViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val items by viewModel.recycleBinItems.collectAsStateWithLifecycle()
    var showEmptyConfirm by remember { mutableStateOf(false) }
    var itemToDelete by remember { mutableStateOf<RecycleBinEntity?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Recycle Bin", style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${items.size} deleted item${if (items.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                if (items.isNotEmpty()) {
                    TextButton(
                        onClick = { viewModel.restoreFromRecycleBin(items.map { it.mediaId }) },
                        modifier = Modifier.testTag("recycle_restore_all_button")
                    ) {
                        Text("Restore All", maxLines = 1, softWrap = false)
                    }
                    IconButton(
                        onClick = { showEmptyConfirm = true },
                        modifier = Modifier.testTag("recycle_empty_button")
                    ) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = "Empty recycle bin", tint = MaterialTheme.colorScheme.error)
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        if (items.isEmpty()) {
            EmptyStateView(
                icon = Icons.Outlined.DeleteSweep,
                title = "Recycle Bin is empty",
                subtitle = stringResource(R.string.recycle_bin_empty)
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(items, key = { it.mediaId }, contentType = { "recycle_item" }) { entry ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(10.dp)
                        ) {
                            val isVaultEntry = remember(entry.originalUri) {
                                PrivateVaultStorage.isVaultUri(entry.originalUri)
                            }
                            val thumbRequest = remember(entry.originalUri, isVaultEntry) {
                                ImageRequest.Builder(context)
                                    .data(Uri.parse(entry.originalUri))
                                    .size(180)
                                    .allowRgb565(true)
                                    .crossfade(false)
                                    .apply {
                                        if (isVaultEntry) {
                                            diskCachePolicy(CachePolicy.DISABLED)
                                            memoryCachePolicy(CachePolicy.DISABLED)
                                        }
                                    }
                                    .build()
                            }
                            AsyncImage(
                                model = thumbRequest,
                                contentDescription = entry.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatFileSize(entry.sizeBytes)} • Deleted ${formatDateTime(entry.deletedAt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { viewModel.restoreFromRecycleBin(listOf(entry.mediaId)) },
                                modifier = Modifier.testTag("restore_item_${entry.mediaId}")
                            ) {
                                Icon(Icons.Filled.Restore, contentDescription = "Restore", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { itemToDelete = entry }) {
                                Icon(Icons.Filled.DeleteForever, contentDescription = "Delete permanently", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEmptyConfirm) {
        ConfirmActionDialog(
            title = "Empty Recycle Bin?",
            message = "All ${items.size} item${if (items.size == 1) "" else "s"} will be permanently deleted and cannot be recovered.",
            confirmLabel = "Empty Bin",
            onConfirm = {
                showEmptyConfirm = false
                viewModel.emptyRecycleBin()
            },
            onDismiss = { showEmptyConfirm = false }
        )
    }

    itemToDelete?.let { entry ->
        ConfirmActionDialog(
            title = "Delete permanently?",
            message = "\"${entry.displayName}\" will be permanently removed from your device.",
            confirmLabel = "Delete",
            onConfirm = {
                itemToDelete = null
                viewModel.permanentlyDeleteRecycled(listOf(entry))
            },
            onDismiss = { itemToDelete = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateVaultScreen(
    viewModel: GalleryViewModel,
    onBack: () -> Unit,
    onOpenMedia: (MediaItemUi, List<Long>) -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isVaultUnlocked by viewModel.isVaultUnlocked.collectAsStateWithLifecycle()
    val privateItems by viewModel.privateVaultItems.collectAsStateWithLifecycle()
    val orderedIds = remember(privateItems) { privateItems.map { it.id } }
    var showUnlockAllConfirm by remember { mutableStateOf(false) }
    var itemPendingUnlock by remember { mutableStateOf<MediaItemUi?>(null) }

    BackHandler {
        viewModel.lockVault()
        onBack()
    }

    if (settings.appLockEnabled && settings.lockMethod != LockMethod.NONE && !isVaultUnlocked) {
        LockScreen(
            title = "Private Vault",
            subtitle = "Authenticate to view locked photos and videos",
            method = settings.lockMethod,
            expectedHash = settings.lockSecretHash,
            salt = settings.lockSalt,
            biometricEnabled = settings.biometricEnabled,
            onUnlockSuccess = { viewModel.unlockVault() },
            onCancel = onBack
        )
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Private Vault", style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${privateItems.size} locked item${if (privateItems.size == 1) "" else "s"} • AES-256 encrypted",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = {
                    viewModel.lockVault()
                    onBack()
                }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                if (privateItems.isNotEmpty()) {
                    IconButton(onClick = { showUnlockAllConfirm = true }) {
                        Icon(Icons.Filled.LockOpen, contentDescription = "Unlock all to gallery")
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        if (privateItems.isEmpty()) {
            EmptyStateView(
                icon = Icons.Outlined.Lock,
                title = "Vault is empty",
                subtitle = stringResource(R.string.private_vault_empty)
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(settings.gridColumns),
                contentPadding = PaddingValues(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(privateItems, key = { it.id }, contentType = { "media" }) { item ->
                    MediaGridItem(
                        item = item,
                        isSelected = false,
                        selectionMode = false,
                        onClick = { onOpenMedia(item, orderedIds) },
                        onLongClick = { itemPendingUnlock = item }
                    )
                }
            }
        }
    }

    if (showUnlockAllConfirm) {
        ConfirmActionDialog(
            title = "Unlock all items?",
            message = "All ${privateItems.size} item${if (privateItems.size == 1) "" else "s"} will be decrypted and restored to the public gallery.",
            confirmLabel = "Unlock All",
            onConfirm = {
                showUnlockAllConfirm = false
                viewModel.setMediaPrivate(orderedIds, false)
            },
            onDismiss = { showUnlockAllConfirm = false }
        )
    }

    itemPendingUnlock?.let { item ->
        ConfirmActionDialog(
            title = "Restore to gallery?",
            message = "\"${item.displayName}\" will be decrypted and moved back to the public gallery.",
            confirmLabel = "Restore",
            onConfirm = {
                itemPendingUnlock = null
                viewModel.setMediaPrivate(listOf(item.id), false)
            },
            onDismiss = { itemPendingUnlock = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenFoldersScreen(
    viewModel: GalleryViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val albums by viewModel.allAlbumsIncludingHidden.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    "Hidden & Excluded Folders",
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(14.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Temporarily show hidden folders", style = MaterialTheme.typography.titleSmall)
                    Text("Includes hidden folders in Photos and Albums views", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = settings.showHiddenFolders,
                    onCheckedChange = { viewModel.setShowHiddenFolders(it) }
                )
            }
        }
        if (albums.isEmpty()) {
            EmptyStateView(
                icon = Icons.Outlined.FolderOff,
                title = "No folders found",
                subtitle = "Folders will appear here once photos or videos are scanned on your device."
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(albums, key = { it.bucketId }, contentType = { "folder_row" }) { album ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(album.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = buildString {
                                        append("${album.itemCount} items")
                                        if (album.isHidden) append(" • Hidden")
                                        if (album.isExcluded) append(" • Excluded")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { viewModel.setAlbumHidden(album.bucketId, !album.isHidden) }) {
                                Icon(
                                    imageVector = if (album.isHidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (album.isHidden) "Unhide folder" else "Hide folder",
                                    tint = if (album.isHidden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { viewModel.setAlbumExcluded(album.bucketId, !album.isExcluded) }) {
                                Text(if (album.isExcluded) "Include" else "Exclude", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }
}
