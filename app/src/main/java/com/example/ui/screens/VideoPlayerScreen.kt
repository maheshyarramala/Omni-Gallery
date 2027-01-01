package com.example.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.isActive
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.media.ExifMetadata
import com.example.ui.GalleryViewModel
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.MediaDetailsBottomSheet
import com.example.ui.components.TagAssignBottomSheet
import com.example.ui.components.formatDuration
import kotlinx.coroutines.delay

@Composable
fun VideoPlayerScreen(
    mediaId: Long,
    viewModel: GalleryViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val liveGallery by viewModel.allEnrichedMedia.collectAsStateWithLifecycle()
    val allTags by viewModel.sortedTags.collectAsStateWithLifecycle()
    val recentTags by viewModel.recentTags.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val video = remember(liveGallery, mediaId) {
        liveGallery.find { it.id == mediaId } ?: viewModel.getMediaItemById(mediaId)
    }

    if (video == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    var isPlaying by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var isLandscape by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(video.durationMs.coerceAtLeast(1L)) }
    var showTagSheet by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    var decryptedTempFile by remember(video.id) { mutableStateOf<File?>(null) }
    var resolvedPlaybackUri by remember(video.id) {
        mutableStateOf(if (video.isVaultEncrypted) null else Uri.parse(video.contentUri))
    }
    var videoMetadata by remember(video.id) { mutableStateOf(ExifMetadata()) }
    var decryptGeneration by remember(video.id) { mutableStateOf(0) }
    val isDisposedRef = remember(video.id) { AtomicBoolean(false) }

    LaunchedEffect(video.id, video.contentUri, decryptGeneration) {
        if (video.isVaultEncrypted) {
            val ext = video.displayName.substringAfterLast('.', "mp4")
            val tempFile = viewModel.repository.vaultStorage.decryptToStreamFile(video.id, ext)
            if (tempFile != null) {
                if (!isActive || isDisposedRef.get()) {
                    // Screen closed while decrypting: immediately delete temp file so nothing leaks.
                    runCatching { tempFile.delete() }
                    return@LaunchedEffect
                }
                decryptedTempFile?.let { prev ->
                    if (prev.absolutePath != tempFile.absolutePath) {
                        runCatching { if (prev.exists()) prev.delete() }
                    }
                }
                decryptedTempFile = tempFile
                resolvedPlaybackUri = Uri.fromFile(tempFile)
            } else if (!isDisposedRef.get() && isActive) {
                viewModel.emitMessage("Could not decrypt vault video")
                onBack()
            }
        }
    }

    LaunchedEffect(showDetails, resolvedPlaybackUri) {
        if (showDetails) {
            val uri = resolvedPlaybackUri ?: return@LaunchedEffect
            videoMetadata = viewModel.repository.fileOps.readVideoMetadata(uri, video.entity)
        }
    }

    val exoPlayer = remember(video.id) {
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()
        ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttributes, true)
            .build()
    }

    LaunchedEffect(exoPlayer, resolvedPlaybackUri) {
        val uri = resolvedPlaybackUri ?: return@LaunchedEffect
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    BackHandler(onBack = onBack)

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (exoPlayer.duration > 0L) {
                    durationMs = exoPlayer.duration
                }
            }
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    exoPlayer.playWhenReady = false
                    exoPlayer.pause()
                }
                Lifecycle.Event.ON_START -> {
                    if (video.isVaultEncrypted && decryptedTempFile?.exists() == false) {
                        decryptGeneration++
                    }
                }
                else -> Unit
            }
        }
        exoPlayer.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            isDisposedRef.set(true)
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            exoPlayer.stop()
            exoPlayer.release()
            decryptedTempFile?.let { file -> runCatching { if (file.exists()) file.delete() } }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(exoPlayer, isPlaying) {
        positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
        while (isPlaying) {
            delay(250L)
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { controlsVisible = !controlsVisible }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    keepScreenOn = isPlaying
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { playerView ->
                playerView.keepScreenOn = isPlaying
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top Bar
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)))
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("video_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text(
                    text = video.displayName,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { showTagSheet = true }) {
                    Icon(Icons.Filled.Label, contentDescription = "Tags", tint = Color.White)
                }
                IconButton(onClick = {
                    isLandscape = !isLandscape
                    activity?.requestedOrientation = if (isLandscape) {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    }
                }) {
                    Icon(Icons.Filled.ScreenRotation, contentDescription = "Rotate orientation", tint = Color.White)
                }
                IconButton(onClick = { showDetails = true }) {
                    Icon(Icons.Filled.Info, contentDescription = "Video info", tint = Color.White)
                }
            }
        }

        // Center playback controls
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                IconButton(
                    onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) },
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(Icons.Filled.Replay10, contentDescription = "Back 10 seconds", tint = Color.White, modifier = Modifier.size(38.dp))
                }
                IconButton(
                    onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                    modifier = Modifier
                        .size(72.dp)
                        .testTag("video_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(56.dp)
                    )
                }
                IconButton(
                    onClick = { exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs)) },
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(Icons.Filled.Forward10, contentDescription = "Forward 10 seconds", tint = Color.White, modifier = Modifier.size(38.dp))
                }
            }
        }

        // Bottom seekbar & utility row
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))))
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatDuration(positionMs), color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { fraction ->
                            val target = (fraction * durationMs).toLong()
                            positionMs = target
                            exoPlayer.seekTo(target)
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp)
                    )
                    Text(formatDuration(durationMs), color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(onClick = {
                        isMuted = !isMuted
                        exoPlayer.volume = if (isMuted) 0f else 1f
                    }) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = Color.White
                        )
                    }
                    Row {
                        IconButton(onClick = {
                            viewModel.shareMedia(listOf(video.entity), stripExif = false) {
                                context.startActivity(it)
                            }
                        }) {
                            Icon(Icons.Filled.Share, contentDescription = "Share video", tint = Color.White)
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete video", tint = Color(0xFFFF8A80))
                        }
                    }
                }
            }
        }
    }

    if (showTagSheet) {
        TagAssignBottomSheet(
            title = "Tags for Video",
            subtitle = video.displayName,
            allTags = allTags,
            recentTags = recentTags,
            initiallySelectedTagIds = video.tags.mapTo(HashSet()) { it.tagId },
            onCreateTag = { n, c, d, cb -> viewModel.createTag(n, c, d, cb) },
            onApplyAssign = { ids -> viewModel.applyTagsToSingleMedia(video.id, ids) },
            onDismiss = { showTagSheet = false }
        )
    }

    if (showDetails) {
        MediaDetailsBottomSheet(
            item = video,
            exif = videoMetadata,
            onEditTags = { showTagSheet = true },
            onDismiss = { showDetails = false }
        )
    }

    if (showDeleteConfirm) {
        ConfirmActionDialog(
            title = "Delete video?",
            message = "\"${video.displayName}\" will be ${if (settings.recycleBinEnabled) "moved to the Recycle Bin." else "permanently deleted."}",
            confirmLabel = if (settings.recycleBinEnabled) "Move to Bin" else "Delete",
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteMedia(listOf(video.entity))
                onBack()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}
