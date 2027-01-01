package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.media.ExifMetadata
import com.example.data.model.MediaItemUi
import com.example.ui.GalleryViewModel
import com.example.ui.components.AlbumPickerBottomSheet
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.MediaDetailsBottomSheet
import com.example.ui.components.RenameDialog
import com.example.ui.components.ShareOptionsDialog
import com.example.ui.components.TagAssignBottomSheet
import com.example.ui.theme.parseHexColor

@Composable
fun PhotoViewerScreen(
    initialMediaId: Long,
    orderedMediaIds: List<Long>,
    viewModel: GalleryViewModel,
    onBack: () -> Unit,
    onOpenEditor: (Long) -> Unit,
    onOpenVideoPlayer: (Long) -> Unit,
    onNavigateToTag: (Long, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val allTags by viewModel.sortedTags.collectAsStateWithLifecycle()
    val recentTags by viewModel.recentTags.collectAsStateWithLifecycle()
    val allAlbums by viewModel.allAlbumsRaw.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val liveGallery by viewModel.allEnrichedMedia.collectAsStateWithLifecycle()

    BackHandler(onBack = onBack)

    val items = remember(orderedMediaIds, liveGallery, initialMediaId) {
        val byId = liveGallery.associateBy { it.id }
        val resolved = orderedMediaIds.mapNotNull { byId[it] }
        if (resolved.isNotEmpty()) resolved
        else listOfNotNull(byId[initialMediaId] ?: viewModel.getMediaItemById(initialMediaId))
    }

    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val startIndex = remember(items, initialMediaId) {
        items.indexOfFirst { it.id == initialMediaId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = startIndex, pageCount = { items.size })
    val currentItem = items[pagerState.currentPage.coerceIn(0, items.lastIndex)]

    var chromeVisible by remember { mutableStateOf(true) }
    val rotationAngles = remember { mutableStateMapOf<Long, Float>() }
    val currentRotation = rotationAngles[currentItem.id] ?: 0f
    var showTagSheet by remember { mutableStateOf(false) }
    var showDetailsSheet by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showMoveSheet by remember { mutableStateOf(false) }
    var isCopyOperation by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var exifMetadata by remember { mutableStateOf(ExifMetadata()) }

    val topOverlayBrush = remember {
        Brush.verticalGradient(colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent))
    }
    val bottomOverlayBrush = remember {
        Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f)))
    }

    LaunchedEffect(showDetailsSheet, currentItem.id) {
        if (showDetailsSheet) {
            exifMetadata = viewModel.repository.fileOps.readExifMetadata(currentItem.entity)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        HorizontalPager(
            state = pagerState,
            key = { index -> items[index].id },
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val pageItem = items[page]
            var scale by remember(pageItem.id) { mutableFloatStateOf(1f) }
            var offset by remember(pageItem.id) { mutableStateOf(Offset.Zero) }
            var containerSize by remember { mutableStateOf(IntSize.Zero) }

            fun clampOffset(raw: Offset, targetScale: Float): Offset {
                if (targetScale <= 1f || containerSize.width == 0 || containerSize.height == 0) {
                    return Offset.Zero
                }
                val maxX = containerSize.width * (targetScale - 1f) / 2f
                val maxY = containerSize.height * (targetScale - 1f) / 2f
                return Offset(
                    x = raw.x.coerceIn(-maxX, maxX),
                    y = raw.y.coerceIn(-maxY, maxY)
                )
            }

            val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                val nextScale = (scale * zoomChange).coerceIn(1f, 5f)
                scale = nextScale
                offset = if (nextScale > 1f) {
                    clampOffset(offset + panChange, nextScale)
                } else {
                    Offset.Zero
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { containerSize = it }
                    .pointerInput(pageItem.id) {
                        detectTapGestures(
                            onTap = { chromeVisible = !chromeVisible },
                            onDoubleTap = { tapOffset ->
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    val targetScale = 2.6f
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    val focalShift = (center - tapOffset) * (targetScale - 1f)
                                    scale = targetScale
                                    offset = clampOffset(focalShift, targetScale)
                                }
                            }
                        )
                    }
                    .then(
                        if (!pageItem.isVideo && scale > 1.01f) {
                            Modifier.transformable(state = transformState)
                        } else if (!pageItem.isVideo) {
                            Modifier.transformable(state = transformState, canPan = { false })
                        } else {
                            Modifier
                        }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                            rotationZ = rotationAngles[pageItem.id] ?: 0f
                        }
                ) {
                    AsyncImage(
                        model = remember(pageItem.contentUri, pageItem.isVaultEncrypted) {
                            ImageRequest.Builder(context)
                                .data(Uri.parse(pageItem.contentUri))
                                .crossfade(true)
                                .apply {
                                    if (pageItem.isVaultEncrypted) {
                                        diskCachePolicy(CachePolicy.DISABLED)
                                        memoryCachePolicy(CachePolicy.DISABLED)
                                    }
                                }
                                .build()
                        },
                        contentDescription = pageItem.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (pageItem.isVideo) {
                    IconButton(
                        onClick = { onOpenVideoPlayer(pageItem.id) },
                        modifier = Modifier
                            .size(84.dp)
                            .testTag("viewer_play_video_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayCircleFilled,
                            contentDescription = "Play video",
                            tint = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.size(72.dp)
                        )
                    }
                }
            }
        }

        // Top Bar
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(topOverlayBrush)
                    .statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("viewer_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentItem.displayName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${pagerState.currentPage + 1} / ${items.size}  •  ${currentItem.bucketName}",
                        color = Color.White.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!currentItem.isVideo) {
                    IconButton(onClick = { rotationAngles[currentItem.id] = (currentRotation + 90f) % 360f }) {
                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate view", tint = Color.White)
                    }
                }
                IconButton(
                    onClick = { showDetailsSheet = true },
                    modifier = Modifier.testTag("viewer_details_button")
                ) {
                    Icon(Icons.Filled.Info, contentDescription = "Details and EXIF", tint = Color.White)
                }
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More actions", tint = Color.White)
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            onClick = { showMenu = false; showRenameDialog = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Move to album") },
                            onClick = { showMenu = false; isCopyOperation = false; showMoveSheet = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Copy to album") },
                            onClick = { showMenu = false; isCopyOperation = true; showMoveSheet = true }
                        )
                        DropdownMenuItem(
                            text = { Text(if (currentItem.isPrivate) "Restore from Private Vault" else "Move to Private Vault") },
                            onClick = {
                                showMenu = false
                                viewModel.setMediaPrivate(listOf(currentItem.id), !currentItem.isPrivate)
                                onBack()
                            }
                        )
                        if (!currentItem.isVideo && !currentItem.isVaultEncrypted) {
                            DropdownMenuItem(
                                text = { Text("Set as wallpaper") },
                                onClick = {
                                    showMenu = false
                                    viewModel.setAsWallpaper(currentItem.entity)
                                }
                            )
                        }
                        if (!currentItem.isVaultEncrypted) {
                            DropdownMenuItem(
                                text = { Text("Open with…") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    viewModel.repository.fileOps.openWithExternalApp(currentItem.entity)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Bottom Controls + Smart Tags Strip
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bottomOverlayBrush)
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .padding(top = 14.dp, bottom = 10.dp)
            ) {
                // Live assigned Smart Tags row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    val onPrimaryInk = MaterialTheme.colorScheme.onPrimary
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { showTagSheet = true }
                            .testTag("viewer_add_tag_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, tint = onPrimaryInk, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (currentItem.tags.isEmpty()) "Add Tag" else "Tags",
                                color = onPrimaryInk,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }

                    currentItem.tags.forEach { tag ->
                        val c = parseHexColor(tag.colorHex)
                        val tagInk = if (c.luminance() > 0.52f) Color(0xFF111116) else Color.White
                        Surface(
                            color = c.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onNavigateToTag(tag.tagId, tag.name) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Label, contentDescription = null, tint = tagInk, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tag.name, color = tagInk, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                }

                // Main Action Row
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ViewerAction(
                        icon = if (currentItem.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        label = "Favorite",
                        tint = if (currentItem.isFavorite) Color(0xFFFF5C7C) else Color.White,
                        onClick = { viewModel.toggleFavorite(currentItem.id) },
                        testTag = "viewer_favorite_button"
                    )
                    ViewerAction(
                        icon = Icons.AutoMirrored.Filled.Label,
                        label = "Tags",
                        onClick = { showTagSheet = true },
                        testTag = "viewer_tags_button"
                    )
                    if (!currentItem.isVideo) {
                        ViewerAction(
                            icon = Icons.Filled.Edit,
                            label = "Edit",
                            onClick = {
                                if (currentItem.isVaultEncrypted) {
                                    viewModel.emitMessage("Restore from Private Vault before editing")
                                } else {
                                    onOpenEditor(currentItem.id)
                                }
                            },
                            testTag = "viewer_edit_button"
                        )
                    } else {
                        ViewerAction(
                            icon = Icons.Filled.PlayCircleFilled,
                            label = "Play",
                            onClick = { onOpenVideoPlayer(currentItem.id) },
                            testTag = "viewer_play_action"
                        )
                    }
                    ViewerAction(
                        icon = Icons.Filled.Share,
                        label = "Share",
                        onClick = {
                            if (currentItem.isVaultEncrypted) {
                                viewModel.emitMessage("Restore from Private Vault before sharing")
                            } else {
                                showShareDialog = true
                            }
                        },
                        testTag = "viewer_share_button"
                    )
                    ViewerAction(
                        icon = Icons.Filled.Delete,
                        label = "Delete",
                        tint = Color(0xFFFF8A80),
                        onClick = { showDeleteConfirm = true },
                        testTag = "viewer_delete_button"
                    )
                }
            }
        }
    }

    if (showTagSheet) {
        TagAssignBottomSheet(
            title = "Tags for Photo",
            subtitle = currentItem.displayName,
            allTags = allTags,
            recentTags = recentTags,
            initiallySelectedTagIds = currentItem.tags.mapTo(HashSet()) { it.tagId },
            onCreateTag = { n, c, d, cb -> viewModel.createTag(n, c, d, cb) },
            onApplyAssign = { ids -> viewModel.applyTagsToSingleMedia(currentItem.id, ids) },
            onDismiss = { showTagSheet = false }
        )
    }

    if (showDetailsSheet) {
        MediaDetailsBottomSheet(
            item = currentItem,
            exif = exifMetadata,
            onEditTags = { showTagSheet = true },
            onDismiss = { showDetailsSheet = false }
        )
    }

    if (showRenameDialog) {
        RenameDialog(
            title = "Rename File",
            initialValue = currentItem.displayName,
            onConfirm = { newName ->
                viewModel.renameMedia(currentItem.entity, newName)
                showRenameDialog = false
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    if (showMoveSheet) {
        AlbumPickerBottomSheet(
            title = if (isCopyOperation) "Copy to Album" else "Move to Album",
            albums = allAlbums,
            onCreateAlbum = { viewModel.createAlbum(it) },
            onSelectAlbum = { album -> viewModel.moveOrCopyMedia(listOf(currentItem.entity), album, isCopyOperation) },
            onDismiss = { showMoveSheet = false }
        )
    }

    if (showShareDialog) {
        ShareOptionsDialog(
            defaultStripExif = settings.stripExifOnShare,
            count = 1,
            onShare = { stripExif ->
                viewModel.shareMedia(listOf(currentItem.entity), stripExif) { context.startActivity(it) }
            },
            onDismiss = { showShareDialog = false }
        )
    }

    if (showDeleteConfirm) {
        ConfirmActionDialog(
            title = if (settings.recycleBinEnabled) "Move to Recycle Bin?" else "Delete permanently?",
            message = "\"${currentItem.displayName}\" will be ${if (settings.recycleBinEnabled) "moved to the Recycle Bin for 30 days." else "permanently deleted."}",
            confirmLabel = if (settings.recycleBinEnabled) "Move to Bin" else "Delete",
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteMedia(listOf(currentItem.entity))
                if (items.size <= 1) onBack()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
private fun ViewerAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(testTag)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
        Text(text = label, color = tint, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}
