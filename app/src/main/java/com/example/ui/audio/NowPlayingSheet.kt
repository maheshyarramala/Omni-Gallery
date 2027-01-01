package com.example.ui.audio

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.audio.AudioRepeatMode
import com.example.data.audio.AudioTrack
import com.example.ui.components.formatDuration
import com.example.ui.theme.TabularMetaStyle
import kotlin.math.roundToInt

/**
 * Floating mini player card shown directly above the bottom navigation bar while a song is loaded.
 */
@Composable
fun AudioMiniPlayerBar(
    state: AudioPlaybackState,
    onOpenFullPlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = state.currentTrack ?: return
    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    val (tintA, tintB) = remember(track.title, track.artist) {
        paletteColorsForSeed("${track.artist}:${track.album}")
    }
    val progress = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpenFullPlayer)
            .testTag("audio_mini_player")
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                tintA.copy(alpha = 0.20f),
                                tintB.copy(alpha = 0.08f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 5.dp)
            ) {
                AudioArtwork(
                    artUri = track.albumArtUri,
                    seed = "${track.artist}:${track.album}",
                    contentDescription = track.album,
                    shape = RoundedCornerShape(12.dp),
                    iconSize = 20.dp,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { AudioPlayerController.togglePlayPause(context) },
                    modifier = Modifier.testTag("mini_player_play_pause")
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { AudioPlayerController.skipNext(context) },
                    modifier = Modifier.testTag("mini_player_next")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next song",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { AudioPlayerController.stopAndDismiss(context) },
                    modifier = Modifier.testTag("mini_player_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Stop playback",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress)
                        .background(Brush.horizontalGradient(listOf(tintA, primary)))
                )
            }
        }
    }
}

/**
 * Full-screen, edge-to-edge music player experience with ambient album-color aura,
 * swipe-down-to-minimize, live pulsing visualizer, speed & sleep timer, and Up Next queue.
 */
@Composable
fun NowPlayingModalSheet(
    state: AudioPlaybackState,
    onAddToPlaylist: (AudioTrack) -> Unit,
    onDismiss: () -> Unit
) {
    val track = state.currentTrack ?: return
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var showQueue by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showSleepMenu by remember { mutableStateOf(false) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    BackHandler(onBack = onDismiss)

    val (tintA, tintB) = remember(track.artist, track.album) {
        paletteColorsForSeed("${track.artist}:${track.album}")
    }
    val artScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.89f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "album_art_scale"
    )
    val duration = state.durationMs.coerceAtLeast(1L)
    val shownPos = if (isScrubbing) (scrubFraction * duration).toLong() else state.positionMs
    val sliderValue = if (isScrubbing) scrubFraction else (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, dragOffsetY.roundToInt().coerceAtLeast(0)) }
            .background(Color(0xFF090910))
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragOffsetY > 180f) {
                            onDismiss()
                        }
                        dragOffsetY = 0f
                    },
                    onDragCancel = { dragOffsetY = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        if (!showQueue) {
                            val next = dragOffsetY + dragAmount
                            if (next >= 0f) dragOffsetY = next
                        }
                    }
                )
            }
            .testTag("full_screen_audio_player")
    ) {
        // Atmospheric glowing backdrop
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to tintA.copy(alpha = 0.55f),
                            0.38f to tintB.copy(alpha = 0.28f),
                            0.72f to Color(0xFF0D0D17),
                            1f to Color(0xFF07070D)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 90.dp)
                .size(280.dp)
                .clip(CircleShape)
                .background(tintA.copy(alpha = 0.26f))
                .blur(72.dp)
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 10.dp)
        ) {
            // Drag indicator
            Box(
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.3f))
            )

            // Header bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("audio_player_minimize")
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Minimize player",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (showQueue) "UP NEXT" else "NOW PLAYING",
                        style = TabularMetaStyle,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    Text(
                        text = track.album.ifBlank { "Local Library" },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.56f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { showQueue = !showQueue },
                    modifier = Modifier.testTag("audio_player_queue_toggle")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = if (showQueue) "Show artwork" else "Show queue",
                        tint = if (showQueue) tintA else Color.White
                    )
                }
            }

            // Main center stage (Artwork or Up Next queue)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
            ) {
                if (showQueue) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(state.queue, key = { idx, t -> "${t.id}_$idx" }) { index, qTrack ->
                            val active = index == state.queueIndex
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (active) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.04f))
                                    .clickable { AudioPlayerController.jumpToQueueIndex(context, index) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                AudioArtwork(
                                    artUri = qTrack.albumArtUri,
                                    seed = "${qTrack.artist}:${qTrack.album}",
                                    contentDescription = null,
                                    shape = RoundedCornerShape(10.dp),
                                    iconSize = 20.dp,
                                    modifier = Modifier.size(46.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = qTrack.title,
                                        color = if (active) tintA else Color.White,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = qTrack.artist,
                                        color = Color.White.copy(alpha = 0.62f),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = formatDuration(qTrack.durationMs),
                                    style = TabularMetaStyle,
                                    color = Color.White.copy(alpha = 0.58f)
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        AudioArtwork(
                            artUri = track.albumArtUri,
                            seed = "${track.artist}:${track.album}",
                            contentDescription = track.album,
                            shape = RoundedCornerShape(32.dp),
                            iconSize = 96.dp,
                            modifier = Modifier
                                .widthIn(max = 330.dp)
                                .fillMaxWidth(0.86f)
                                .aspectRatio(1f)
                                .graphicsLayer {
                                    scaleX = artScale
                                    scaleY = artScale
                                }
                                .shadow(28.dp, RoundedCornerShape(32.dp), ambientColor = tintA, spotColor = tintA)
                        )
                        Spacer(Modifier.height(18.dp))
                        LiveWaveformBars(
                            isPlaying = state.isPlaying,
                            color = tintA
                        )
                    }
                }
            }

            // Title + Artist + Add to Playlist
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { onAddToPlaylist(track) }) {
                    Icon(
                        imageVector = Icons.Filled.PlaylistAdd,
                        contentDescription = "Add to playlist",
                        tint = Color.White
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Seek Slider
            Slider(
                value = sliderValue,
                onValueChange = {
                    isScrubbing = true
                    scrubFraction = it
                },
                onValueChangeFinished = {
                    val target = (scrubFraction * duration).toLong()
                    isScrubbing = false
                    AudioPlayerController.seekTo(target)
                },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(formatDuration(shownPos), style = TabularMetaStyle, color = Color.White.copy(alpha = 0.72f))
                Text(formatDuration(duration), style = TabularMetaStyle, color = Color.White.copy(alpha = 0.72f))
            }

            Spacer(Modifier.height(14.dp))

            // Main Transport Controls
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AudioPlayerController.toggleShuffle()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.shuffleEnabled) tintA else Color.White.copy(alpha = 0.6f)
                    )
                }
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AudioPlayerController.skipPrevious(context)
                    },
                    modifier = Modifier.size(58.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "Previous song",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
                FilledIconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AudioPlayerController.togglePlayPause(context)
                    },
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF0A0A12)
                    ),
                    modifier = Modifier
                        .size(76.dp)
                        .shadow(16.dp, CircleShape, ambientColor = tintA, spotColor = tintA)
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(40.dp)
                    )
                }
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AudioPlayerController.skipNext(context)
                    },
                    modifier = Modifier.size(58.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next song",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AudioPlayerController.cycleRepeatMode()
                    }
                ) {
                    Icon(
                        imageVector = if (state.repeatMode == AudioRepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = "Repeat mode",
                        tint = if (state.repeatMode != AudioRepeatMode.OFF) tintA else Color.White.copy(alpha = 0.6f)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Utility strip: Speed & Sleep timer
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.12f),
                        onClick = { showSpeedMenu = true }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Filled.Speed, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text(
                                text = "${if (state.playbackSpeed == 1.0f) "1.0" else state.playbackSpeed.toString()}×",
                                style = TabularMetaStyle,
                                color = Color.White
                            )
                        }
                    }
                    DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                            DropdownMenuItem(
                                text = { Text("${speed}×") },
                                onClick = {
                                    AudioPlayerController.setPlaybackSpeed(speed)
                                    showSpeedMenu = false
                                }
                            )
                        }
                    }
                }
                Box {
                    val timerActive = state.sleepTimerRemainingSec > 0
                    val timerLabel = if (timerActive) {
                        val m = state.sleepTimerRemainingSec / 60
                        val s = state.sleepTimerRemainingSec % 60
                        "%d:%02d".format(m, s)
                    } else {
                        "Sleep"
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (timerActive) tintA.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.12f),
                        onClick = { showSleepMenu = true }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Outlined.Bedtime, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text(text = timerLabel, style = TabularMetaStyle, color = Color.White)
                        }
                    }
                    DropdownMenu(expanded = showSleepMenu, onDismissRequest = { showSleepMenu = false }) {
                        listOf(0 to "Off", 15 to "15 min", 30 to "30 min", 45 to "45 min", 60 to "60 min").forEach { (mins, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    AudioPlayerController.setSleepTimerMinutes(mins)
                                    showSleepMenu = false
                                }
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = state.errorMessage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Text(
                    text = state.errorMessage.orEmpty(),
                    color = Color(0xFFFF8A80),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun LiveWaveformBars(
    isPlaying: Boolean,
    color: Color
) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val barScales = listOf(0.35f, 0.7f, 1.0f, 0.6f, 0.85f).mapIndexed { index, base ->
        val animated by transition.animateFloat(
            initialValue = 0.25f,
            targetValue = base,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 420 + index * 95, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar_$index"
        )
        if (isPlaying) animated else 0.22f
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(24.dp)
    ) {
        barScales.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((22f * frac).dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = if (isPlaying) 0.9f else 0.35f))
            )
        }
    }
}
