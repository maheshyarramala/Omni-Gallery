package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.media.ExifMetadata
import com.example.data.prefs.SubtitleBgStyle
import com.example.data.prefs.VideoPlaybackStore
import com.example.data.prefs.VideoPlayerPrefs
import com.example.ui.GalleryViewModel
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.HorizontalSeekPreviewCard
import com.example.ui.components.LoopStatusPill
import com.example.ui.components.MediaDetailsBottomSheet
import com.example.ui.components.ResumePlaybackBanner
import com.example.ui.components.SleepTimerOption
import com.example.ui.components.SleepTimerPill
import com.example.ui.components.TagAssignBottomSheet
import com.example.ui.components.UnlockScreenPill
import com.example.ui.components.VerticalGestureHudPill
import com.example.ui.components.VideoPlayerOptionsSheet
import com.example.ui.components.VideoTrackOption
import com.example.ui.components.VideoTrackPickerSheet
import com.example.ui.components.ZoomResetPill
import com.example.ui.components.extractTrackOptions
import com.example.ui.components.formatDuration
import com.example.ui.audio.AudioPlayerController
import com.example.ui.player.ActivePipController
import com.example.ui.player.BackgroundAudioController
import com.example.ui.player.BackgroundAudioService
import com.example.ui.player.DoubleTapSeekMs
import com.example.ui.player.ExternalSubtitleFile
import com.example.ui.player.GestureHudType
import com.example.ui.player.MaxZoomScale
import com.example.ui.player.PendingVideoRelease
import com.example.ui.player.SubtitleTimingHelper
import com.example.ui.player.VideoResizeMode
import com.example.ui.player.VideoSpeedOptions
import com.example.ui.player.applySubtitleStyleToView
import com.example.ui.player.buildPipParams
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    mediaId: Long,
    orderedMediaIds: List<Long> = emptyList(),
    viewModel: GalleryViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val activity = context as? Activity
    val componentActivity = activity as? ComponentActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiScope = rememberCoroutineScope()

    val liveGallery by viewModel.allEnrichedMedia.collectAsStateWithLifecycle()
    val allTags by viewModel.sortedTags.collectAsStateWithLifecycle()
    val recentTags by viewModel.recentTags.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val playbackStore = viewModel.playbackStore
    var playerPrefs by remember { mutableStateOf(playbackStore.loadPrefs()) }

    var isClosing by remember { mutableStateOf(false) }
    var currentMediaId by remember(mediaId) { mutableLongStateOf(mediaId) }
    val initialVideo = remember(liveGallery, currentMediaId) {
        liveGallery.find { it.id == currentMediaId } ?: viewModel.getMediaItemById(currentMediaId)
    }

    if (initialVideo == null) {
        LaunchedEffect(Unit) {
            if (!isClosing) {
                isClosing = true
                onBack()
            }
        }
        return
    }
    val video = initialVideo

    // Build video playlist queue from the navigation order, falling back to same-album videos.
    val videoQueue = remember(liveGallery, orderedMediaIds, video.bucketId, video.isPrivate) {
        val byId = liveGallery.associateBy { it.id }
        val fromOrder = orderedMediaIds
            .asSequence()
            .mapNotNull { byId[it] }
            .filter { it.isVideo && it.isPrivate == video.isPrivate }
            .toList()
        when {
            fromOrder.size > 1 -> fromOrder
            else -> {
                val sameBucket = liveGallery.filter {
                    it.isVideo && it.bucketId == video.bucketId && it.isPrivate == video.isPrivate
                }
                if (sameBucket.isNotEmpty()) sameBucket else listOf(video)
            }
        }
    }
    val currentQueueIndex = remember(videoQueue, currentMediaId) {
        videoQueue.indexOfFirst { it.id == currentMediaId }
    }
    val hasPrevVideo = currentQueueIndex > 0
    val hasNextVideo = currentQueueIndex >= 0 && currentQueueIndex < videoQueue.lastIndex

    // Core playback state
    var isPlaying by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    val configuration = LocalConfiguration.current
    val isCurrentlyLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var orientationOverridden by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember(currentMediaId) { mutableLongStateOf(video.durationMs.coerceAtLeast(1L)) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    // Screen lock & PiP state
    var isScreenLocked by remember { mutableStateOf(false) }
    var unlockButtonVisible by remember { mutableStateOf(false) }
    var unlockHideToken by remember { mutableIntStateOf(0) }
    var inPipMode by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity?.isInPictureInPictureMode == true
        )
    }
    val supportsPip = remember(context) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    // Playback speed state (normal speed + temporary long-press 2× boost)
    var baseSpeed by remember { mutableFloatStateOf(1.0f) }
    var isSpeedBoostActive by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }

    // Double-tap seek feedback state
    var seekOverlaySide by remember { mutableIntStateOf(0) }
    var seekOverlaySeconds by remember { mutableIntStateOf(0) }
    var seekFeedbackToken by remember { mutableIntStateOf(0) }

    // Horizontal swipe-to-seek preview state
    var isHorizontalSeeking by remember { mutableStateOf(false) }
    var horizSeekTargetMs by remember { mutableLongStateOf(0L) }
    var horizSeekDeltaMs by remember { mutableLongStateOf(0L) }

    // Pinch-to-zoom & pan state
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var zoomOffset by remember { mutableStateOf(Offset.Zero) }

    // Resume playback banner
    var resumedBannerMs by remember { mutableStateOf<Long?>(null) }
    var resumedBannerToken by remember { mutableIntStateOf(0) }

    // Sleep timer & A-B loop state
    var sleepTimerDeadlineMs by remember { mutableStateOf<Long?>(null) }
    var sleepTimerRemainingMs by remember { mutableStateOf<Long?>(null) }
    var sleepTimerAtEndOfVideo by remember { mutableStateOf(false) }
    var loopStartMs by remember(currentMediaId) { mutableStateOf<Long?>(null) }
    var loopEndMs by remember(currentMediaId) { mutableStateOf<Long?>(null) }

    // Audio & subtitle track state
    var audioTracks by remember(currentMediaId) { mutableStateOf<List<VideoTrackOption>>(emptyList()) }
    var subtitleTracks by remember(currentMediaId) { mutableStateOf<List<VideoTrackOption>>(emptyList()) }
    var subtitlesDisabled by remember(currentMediaId) { mutableStateOf(false) }
    var externalSubtitle by remember(currentMediaId) { mutableStateOf<ExternalSubtitleFile?>(null) }
    var externalSubtitleUri by remember(currentMediaId) { mutableStateOf<Uri?>(null) }
    var subtitleDelayMs by remember(currentMediaId) { mutableLongStateOf(0L) }
    var delayedEmbeddedCueText by remember { mutableStateOf("") }
    var lastAppliedSubtitleKey by remember(currentMediaId) { mutableStateOf("") }

    // UI sheets & dialogs
    var showTrackSheet by remember { mutableStateOf(false) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showTagSheet by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var controlsTouchToken by remember { mutableIntStateOf(0) }

    // Video scaling / resize mode state
    var videoResizeMode by remember { mutableStateOf(VideoResizeMode.FIT) }
    var showResizeMenu by remember { mutableStateOf(false) }
    var resizeBadgeText by remember { mutableStateOf<String?>(null) }
    var resizeBadgeToken by remember { mutableIntStateOf(0) }

    // Vertical swipe gesture state (left = brightness, right = volume)
    val audioManager = remember(context) { context.getSystemService(AudioManager::class.java) }
    val maxStreamVolume = remember(audioManager) {
        audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
    }
    var activeGestureHud by remember { mutableStateOf(GestureHudType.NONE) }
    var isVerticalDragging by remember { mutableStateOf(false) }
    var gestureHudFraction by remember { mutableFloatStateOf(0f) }
    var gestureHudHideToken by remember { mutableIntStateOf(0) }
    var windowBrightnessOverride by remember { mutableFloatStateOf(-1f) }
    val edgeGuardPx = with(LocalDensity.current) { 48.dp.toPx() }
    val sideBackGuardPx = with(LocalDensity.current) { 28.dp.toPx() }

    var decryptedTempFile by remember { mutableStateOf<File?>(null) }
    var resolvedPlaybackUri by remember(currentMediaId) {
        mutableStateOf(if (video.isVaultEncrypted) null else Uri.parse(video.contentUri))
    }
    var videoMetadata by remember(currentMediaId) { mutableStateOf(ExifMetadata()) }
    var decryptGeneration by remember(currentMediaId) { mutableIntStateOf(0) }
    val isDisposedRef = remember { AtomicBoolean(false) }
    val isReleasedRef = remember { AtomicBoolean(false) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }

    val topBarGradient = remember {
        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent))
    }
    val bottomBarGradient = remember {
        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f)))
    }

    val rawPrimary = MaterialTheme.colorScheme.primary
    val accent = remember(rawPrimary) {
        if (rawPrimary.luminance() < 0.42f) lerp(rawPrimary, Color.White, 0.36f) else rawPrimary
    }

    val anyModalOpen = showTrackSheet || showOptionsSheet || showTagSheet || showDetails ||
        showSpeedMenu || showResizeMenu || showDeleteConfirm

    // One persistent ExoPlayer reused seamlessly across Prev/Next/Auto-play transitions.
    val appContext = remember(context) { context.applicationContext }
    val exoPlayer = remember {
        AudioPlayerController.pauseOnly()
        PendingVideoRelease.flushNow()
        val renderersFactory = DefaultRenderersFactory(appContext)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(10_000, 30_000, 500, 1_500)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()
        ExoPlayer.Builder(appContext, renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    fun updatePrefs(transform: (VideoPlayerPrefs) -> VideoPlayerPrefs) {
        val next = transform(playerPrefs)
        playerPrefs = next
        playbackStore.savePrefs(next)
        applySubtitleStyleToView(playerViewRef, next)
    }

    fun saveCurrentResumePosition() {
        if (isReleasedRef.get()) return
        val dur = if (exoPlayer.duration > 0L) exoPlayer.duration else durationMs
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        playbackStore.saveResumePosition(currentMediaId, pos, dur)
    }

    fun switchToVideo(targetId: Long, showToast: Boolean = false) {
        if (targetId == currentMediaId || isClosing) return
        saveCurrentResumePosition()
        zoomScale = 1f
        zoomOffset = Offset.Zero
        delayedEmbeddedCueText = ""
        resumedBannerMs = null
        // Immediately clean up old vault decrypted temp file when switching videos.
        decryptedTempFile?.let { prev ->
            PendingVideoRelease.deleteTempFileAsync(prev)
            decryptedTempFile = null
        }
        currentMediaId = targetId
        if (showToast) {
            liveGallery.find { it.id == targetId }?.let {
                viewModel.emitMessage("Playing: ${it.displayName}")
            }
        }
    }

    fun closeVideo() {
        if (isClosing) return
        saveCurrentResumePosition()
        isClosing = true
        controlsVisible = false
        isSpeedBoostActive = false
        BackgroundAudioController.stopService(context)
        if (!isReleasedRef.get()) {
            runCatching {
                exoPlayer.playWhenReady = false
                exoPlayer.pause()
                exoPlayer.volume = 0f
                exoPlayer.clearVideoSurface()
            }
        }
        playerViewRef?.let { pv ->
            pv.keepScreenOn = false
            pv.player = null
        }
        if (orientationOverridden) {
            orientationOverridden = false
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onBack()
    }

    fun enterPictureInPicture() {
        if (!supportsPip || activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        saveCurrentResumePosition()
        controlsVisible = false
        val params = buildPipParams(
            exoPlayer = exoPlayer,
            autoEnterEnabled = isPlaying && !isClosing && !playerPrefs.backgroundAudio
        )
        runCatching {
            activity.enterPictureInPictureMode(params)
        }.onFailure {
            viewModel.emitMessage("Picture-in-Picture is not available right now")
        }
    }

    fun performSkip(direction: Int) {
        if (isClosing || isReleasedRef.get()) return
        val target = (exoPlayer.currentPosition + direction * DoubleTapSeekMs).coerceIn(0L, durationMs)
        exoPlayer.seekTo(target)
        positionMs = target
        seekOverlaySeconds = if (seekOverlaySide == direction) seekOverlaySeconds + 10 else 10
        seekOverlaySide = direction
        seekFeedbackToken++
    }

    // Optional notification permission launcher when enabling Background Audio on Android 13+.
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Playback works either way; notification controls appear if granted. */ }

    // External subtitle document picker (zero storage permission needed).
    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            uiScope.launch {
                val loaded = SubtitleTimingHelper.loadExternalSubtitle(context, uri)
                if (loaded != null) {
                    externalSubtitle = loaded
                    externalSubtitleUri = uri
                    subtitleDelayMs = 0L
                    subtitlesDisabled = false
                    delayedEmbeddedCueText = ""
                    viewModel.emitMessage("Loaded subtitle: ${loaded.displayName}")
                } else {
                    viewModel.emitMessage("Could not read subtitle file (max 5 MB)")
                }
            }
        }
    }

    // Latest refs for gesture lambdas & listeners
    val currentDurationMs by rememberUpdatedState(durationMs)
    val currentBaseSpeed by rememberUpdatedState(baseSpeed)
    val currentIsClosing by rememberUpdatedState(isClosing)
    val currentIsSpeedBoostActive by rememberUpdatedState(isSpeedBoostActive)
    val currentIsScreenLocked by rememberUpdatedState(isScreenLocked)
    val currentInPipMode by rememberUpdatedState(inPipMode)
    val currentZoomScale by rememberUpdatedState(zoomScale)
    val currentPlayerPrefs by rememberUpdatedState(playerPrefs)
    val currentSubtitleDelayMs by rememberUpdatedState(subtitleDelayMs)
    val currentExternalSubtitle by rememberUpdatedState(externalSubtitle)
    val currentLoopStartMs by rememberUpdatedState(loopStartMs)
    val currentLoopEndMs by rememberUpdatedState(loopEndMs)
    val currentSleepAtEnd by rememberUpdatedState(sleepTimerAtEndOfVideo)
    val currentVideoQueue by rememberUpdatedState(videoQueue)
    val currentQueueIdxState by rememberUpdatedState(currentQueueIndex)

    // Latest refs for gesture lambdas & listeners
    val currentVideoTitle by rememberUpdatedState(video.displayName)
    val currentIsVaultEncrypted by rememberUpdatedState(video.isVaultEncrypted)

    // Decrypt vault video if needed, and clean up old temp files when switching to a public video.
    LaunchedEffect(video.id, video.contentUri, decryptGeneration) {
        if (video.isVaultEncrypted) {
            val ext = video.displayName.substringAfterLast('.', "mp4")
            val tempFile = viewModel.repository.vaultStorage.decryptToStreamFile(video.id, ext)
            if (tempFile != null) {
                if (!isActive || isDisposedRef.get()) {
                    PendingVideoRelease.deleteTempFileAsync(tempFile)
                    return@LaunchedEffect
                }
                decryptedTempFile?.let { prev ->
                    if (prev.absolutePath != tempFile.absolutePath) {
                        PendingVideoRelease.deleteTempFileAsync(prev)
                    }
                }
                decryptedTempFile = tempFile
                resolvedPlaybackUri = Uri.fromFile(tempFile)
            } else if (!isDisposedRef.get() && isActive) {
                viewModel.emitMessage("Could not decrypt vault video")
                closeVideo()
            }
        } else {
            decryptedTempFile?.let { prev ->
                PendingVideoRelease.deleteTempFileAsync(prev)
                decryptedTempFile = null
            }
        }
    }

    // Debounce external SRT/VTT timestamp shifting so rapid ±0.25s taps don't stutter playback.
    LaunchedEffect(externalSubtitle, subtitleDelayMs) {
        val ext = externalSubtitle ?: return@LaunchedEffect
        if (subtitleDelayMs != 0L) {
            delay(220L)
        }
        externalSubtitleUri = SubtitleTimingHelper.writeShiftedSubtitleUri(
            context = context,
            subtitle = ext,
            offsetMs = subtitleDelayMs
        )
    }

    // Load or reload MediaItem cleanly with resume position or external subtitle track.
    LaunchedEffect(exoPlayer, resolvedPlaybackUri, externalSubtitleUri, currentMediaId) {
        val uri = resolvedPlaybackUri ?: return@LaunchedEffect
        if (isClosing || isReleasedRef.get()) return@LaunchedEffect
        val extSub = externalSubtitle
        val extSubUri = externalSubtitleUri
        val reloadKey = "${currentMediaId}|${uri}|${extSubUri ?: "none"}"
        if (reloadKey == lastAppliedSubtitleKey) return@LaunchedEffect

        val isSubtitleReload = lastAppliedSubtitleKey.startsWith("${currentMediaId}|${uri}|")
        lastAppliedSubtitleKey = reloadKey

        val builder = MediaItem.Builder().setUri(uri)
        if (extSub != null && extSubUri != null) {
            val subConfig = MediaItem.SubtitleConfiguration.Builder(extSubUri)
                .setMimeType(extSub.mimeType)
                .setLabel(extSub.displayName)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            builder.setSubtitleConfigurations(listOf(subConfig))
        }

        val startPosMs = if (isSubtitleReload) {
            exoPlayer.currentPosition.coerceAtLeast(0L)
        } else {
            val saved = playbackStore.getResumePosition(currentMediaId)
            val estDuration = video.durationMs
            if (saved >= VideoPlaybackStore.MIN_SAVE_POSITION_MS &&
                (estDuration <= 0L || saved < estDuration - VideoPlaybackStore.END_CLEAR_THRESHOLD_MS)
            ) {
                resumedBannerMs = saved
                resumedBannerToken++
                saved
            } else {
                resumedBannerMs = null
                0L
            }
        }

        val keepPlaying = if (isSubtitleReload) exoPlayer.playWhenReady else true
        exoPlayer.setMediaItem(builder.build(), startPosMs)
        exoPlayer.setPlaybackSpeed(currentBaseSpeed)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = keepPlaying
        positionMs = startPosMs
        if (extSub != null) {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
        }
    }

    // Track metadata for Info sheet
    LaunchedEffect(showDetails, resolvedPlaybackUri) {
        if (showDetails) {
            val uri = resolvedPlaybackUri ?: return@LaunchedEffect
            videoMetadata = viewModel.repository.fileOps.readVideoMetadata(uri, video.entity)
        }
    }

    // Timers for transient HUD overlays
    LaunchedEffect(seekFeedbackToken) {
        if (seekFeedbackToken == 0) return@LaunchedEffect
        delay(650L)
        seekOverlaySide = 0
        seekOverlaySeconds = 0
    }
    LaunchedEffect(resizeBadgeToken) {
        if (resizeBadgeToken == 0) return@LaunchedEffect
        delay(950L)
        resizeBadgeText = null
    }
    LaunchedEffect(resumedBannerToken) {
        if (resumedBannerToken == 0) return@LaunchedEffect
        delay(4_500L)
        resumedBannerMs = null
    }
    LaunchedEffect(gestureHudHideToken, isVerticalDragging) {
        if (isVerticalDragging || activeGestureHud == GestureHudType.NONE) return@LaunchedEffect
        delay(700L)
        activeGestureHud = GestureHudType.NONE
    }
    LaunchedEffect(unlockHideToken, isScreenLocked) {
        if (!isScreenLocked || !unlockButtonVisible) return@LaunchedEffect
        delay(3_000L)
        unlockButtonVisible = false
    }

    // Sleep timer countdown loop
    LaunchedEffect(sleepTimerDeadlineMs) {
        val deadline = sleepTimerDeadlineMs
        if (deadline == null) {
            sleepTimerRemainingMs = null
            return@LaunchedEffect
        }
        while (isActive) {
            val remaining = deadline - SystemClock.elapsedRealtime()
            if (remaining <= 0L) {
                sleepTimerDeadlineMs = null
                sleepTimerRemainingMs = null
                if (!isReleasedRef.get()) {
                    exoPlayer.playWhenReady = false
                    exoPlayer.pause()
                    saveCurrentResumePosition()
                }
                viewModel.emitMessage("Sleep timer paused playback")
                break
            }
            sleepTimerRemainingMs = remaining
            delay(1_000L)
        }
    }

    // Auto-hide controls cleanly while playing
    LaunchedEffect(controlsVisible, isPlaying, controlsTouchToken, anyModalOpen, isScrubbing, isScreenLocked, inPipMode) {
        if (controlsVisible && isPlaying && !anyModalOpen && !isScrubbing && !isScreenLocked && !inPipMode) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    // Observe Picture-in-Picture mode changes and wire Android 8–11 onUserLeaveHint / Android 12+ auto-PiP.
    LaunchedEffect(exoPlayer, supportsPip, isPlaying, isClosing, playerPrefs.backgroundAudio) {
        if (!supportsPip || activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S || isClosing || isReleasedRef.get()) {
            return@LaunchedEffect
        }
        runCatching {
            activity.setPictureInPictureParams(
                buildPipParams(
                    exoPlayer = exoPlayer,
                    autoEnterEnabled = isPlaying && !playerPrefs.backgroundAudio
                )
            )
        }
    }
    DisposableEffect(componentActivity, supportsPip) {
        if (componentActivity == null || !supportsPip || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return@DisposableEffect onDispose { }
        }
        ActivePipController.register {
            if (isPlaying && !isClosing && !currentPlayerPrefs.backgroundAudio && !currentInPipMode) {
                enterPictureInPicture()
            }
        }
        val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
            inPipMode = info.isInPictureInPictureMode
            if (info.isInPictureInPictureMode) {
                controlsVisible = false
            }
        }
        componentActivity.addOnPictureInPictureModeChangedListener(listener)
        onDispose {
            ActivePipController.unregister()
            componentActivity.removeOnPictureInPictureModeChangedListener(listener)
        }
    }

    // Keep full-screen video free of white bars or notches in landscape; restore bars and brightness when leaving.
    DisposableEffect(activity, view) {
        val window = activity?.window
        val originalBrightness = window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (window != null) {
                val attrs = window.attributes
                attrs.screenBrightness = originalBrightness
                window.attributes = attrs
                WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler {
        if (isScreenLocked) {
            unlockButtonVisible = true
            unlockHideToken++
            viewModel.emitMessage("Screen locked — tap Unlock")
        } else {
            closeVideo()
        }
    }

    // Player listener & lifecycle
    val delayedCueHandler = remember { Handler(Looper.getMainLooper()) }
    fun clearDelayedCues() {
        delayedCueHandler.removeCallbacksAndMessages(null)
        if (delayedEmbeddedCueText.isNotEmpty()) delayedEmbeddedCueText = ""
    }
    LaunchedEffect(subtitleDelayMs, subtitlesDisabled, currentMediaId, externalSubtitle) {
        clearDelayedCues()
    }
    LaunchedEffect(video.displayName, isPlaying) {
        BackgroundAudioController.updateState(video.displayName, isPlaying)
        if (BackgroundAudioController.isSessionActive.value) {
            BackgroundAudioService.updateNotification(context)
        }
    }
    DisposableEffect(exoPlayer, lifecycleOwner) {
        BackgroundAudioController.attach(
            title = currentVideoTitle,
            playing = exoPlayer.isPlaying,
            togglePlayPause = {
                if (!isReleasedRef.get()) {
                    if (exoPlayer.isPlaying) {
                        exoPlayer.pause()
                    } else {
                        exoPlayer.play()
                    }
                    BackgroundAudioController.updateState(currentVideoTitle, exoPlayer.playWhenReady)
                }
            },
            stopPlayback = {
                if (!isReleasedRef.get()) {
                    exoPlayer.playWhenReady = false
                    exoPlayer.pause()
                    saveCurrentResumePosition()
                }
            }
        )
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                if (!isClosing) {
                    isPlaying = playing
                    BackgroundAudioController.updateState(currentVideoTitle, playing)
                    if (BackgroundAudioController.isSessionActive.value) {
                        BackgroundAudioService.updateNotification(context)
                    }
                    if (!playing) {
                        clearDelayedCues()
                        saveCurrentResumePosition()
                    }
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (!isClosing && supportsPip && activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching {
                        activity.setPictureInPictureParams(
                            buildPipParams(
                                exoPlayer = exoPlayer,
                                autoEnterEnabled = exoPlayer.isPlaying && !currentPlayerPrefs.backgroundAudio
                            )
                        )
                    }
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK ||
                    reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT
                ) {
                    clearDelayedCues()
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (isClosing) return
                if (exoPlayer.duration > 0L) {
                    durationMs = exoPlayer.duration
                }
                if (state == Player.STATE_ENDED) {
                    val loopA = currentLoopStartMs
                    val loopB = currentLoopEndMs
                    if (loopA != null && loopB != null) {
                        exoPlayer.seekTo(loopA)
                        exoPlayer.playWhenReady = true
                        return
                    }
                    playbackStore.clearResumePosition(currentMediaId)
                    if (currentSleepAtEnd) {
                        sleepTimerAtEndOfVideo = false
                        viewModel.emitMessage("Sleep timer paused playback")
                        return
                    }
                    if (currentPlayerPrefs.autoPlayNext && currentQueueIdxState >= 0 && currentQueueIdxState < currentVideoQueue.lastIndex) {
                        val nextVideo = currentVideoQueue[currentQueueIdxState + 1]
                        switchToVideo(nextVideo.id, showToast = true)
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (isClosing) return
                audioTracks = extractTrackOptions(tracks, C.TRACK_TYPE_AUDIO)
                subtitleTracks = extractTrackOptions(tracks, C.TRACK_TYPE_TEXT)
                subtitlesDisabled = exoPlayer.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
                if (subtitlesDisabled) clearDelayedCues()
            }

            override fun onCues(cueGroup: CueGroup) {
                val delay = currentSubtitleDelayMs
                if (currentExternalSubtitle != null || delay <= 0L || subtitlesDisabled || !exoPlayer.isPlaying) {
                    if (delayedEmbeddedCueText.isNotEmpty()) delayedEmbeddedCueText = ""
                    return
                }
                val text = cueGroup.cues.mapNotNull { it.text?.toString() }.joinToString("\n")
                delayedCueHandler.postDelayed({
                    if (!isDisposedRef.get() && currentExternalSubtitle == null &&
                        currentSubtitleDelayMs > 0L && !subtitlesDisabled && exoPlayer.isPlaying
                    ) {
                        delayedEmbeddedCueText = text
                    }
                }, delay)
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!isClosing) {
                    viewModel.emitMessage("Playback error: ${error.errorCodeName}")
                }
            }
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    saveCurrentResumePosition()
                    val pipNow = currentInPipMode ||
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity?.isInPictureInPictureMode == true)
                    if (!pipNow && currentPlayerPrefs.backgroundAudio && exoPlayer.isPlaying && !isClosing && !isReleasedRef.get()) {
                        BackgroundAudioController.updateState(currentVideoTitle, true)
                        BackgroundAudioController.startServiceIfPossible(context)
                    } else if (!pipNow && !currentPlayerPrefs.backgroundAudio && !isReleasedRef.get()) {
                        exoPlayer.playWhenReady = false
                        exoPlayer.pause()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    BackgroundAudioController.stopService(context)
                    if (!isClosing && currentIsVaultEncrypted && decryptedTempFile?.exists() == false) {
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
            delayedCueHandler.removeCallbacksAndMessages(null)
            BackgroundAudioController.stopService(context)
            BackgroundAudioController.detach()
            saveCurrentResumePosition()
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            playerViewRef?.let { pv ->
                pv.keepScreenOn = false
                pv.player = null
            }
            playerViewRef = null
            if (!isReleasedRef.get()) {
                runCatching {
                    exoPlayer.playWhenReady = false
                    exoPlayer.pause()
                    exoPlayer.volume = 0f
                    exoPlayer.clearVideoSurface()
                }
            }
            if (orientationOverridden) {
                orientationOverridden = false
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            val immediate = activity == null || activity.isFinishing || activity.isDestroyed
            PendingVideoRelease.schedule(
                player = exoPlayer,
                tempFile = decryptedTempFile,
                releasedFlag = isReleasedRef,
                delayMs = if (immediate) 0L else 180L
            )
        }
    }

    // Position polling + crisp A-B loop enforcement (40ms while looping, 180ms otherwise)
    LaunchedEffect(exoPlayer, isPlaying, isClosing, isScrubbing, isHorizontalSeeking, loopStartMs, loopEndMs) {
        if (isClosing || isReleasedRef.get()) return@LaunchedEffect
        if (!isScrubbing && !isHorizontalSeeking) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        }
        if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
        val loopActive = loopStartMs != null && loopEndMs != null
        val pollMs = if (loopActive) 40L else 180L
        while (isPlaying && !isClosing && !isReleasedRef.get()) {
            delay(pollMs)
            if (isClosing || isReleasedRef.get()) break
            val cur = exoPlayer.currentPosition.coerceAtLeast(0L)
            val lA = loopStartMs
            val lB = loopEndMs
            if (lA != null && lB != null && cur >= lB) {
                exoPlayer.seekTo(lA)
                positionMs = lA
            } else if (!isScrubbing && !isHorizontalSeeking) {
                positionMs = cur
            }
            if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
        }
    }

    val useDelayedEmbeddedOverlay = externalSubtitle == null && subtitleDelayMs > 0L && !subtitlesDisabled
    val hasMultipleOrSubTracks = audioTracks.size > 1 || subtitleTracks.isNotEmpty() || externalSubtitle != null

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val viewportWidthPx = with(LocalDensity.current) { maxWidth.toPx() }.coerceAtLeast(1f)
        val viewportHeightPx = with(LocalDensity.current) { maxHeight.toPx() }.coerceAtLeast(1f)

        // Video surface with pinch-to-zoom & pan transform
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = videoResizeMode.resizeMode
                    keepScreenOn = isPlaying
                    applySubtitleStyleToView(this, playerPrefs)
                    subtitleView?.visibility = if (useDelayedEmbeddedOverlay) View.INVISIBLE else View.VISIBLE
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    playerViewRef = this
                }
            },
            update = { playerView ->
                playerViewRef = playerView
                playerView.resizeMode = videoResizeMode.resizeMode
                playerView.keepScreenOn = isPlaying && !isClosing
                playerView.subtitleView?.visibility = if (useDelayedEmbeddedOverlay) View.INVISIBLE else View.VISIBLE
                applySubtitleStyleToView(playerView, playerPrefs)
                if (isClosing && playerView.player != null) {
                    playerView.player = null
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = zoomOffset.x
                    translationY = zoomOffset.y
                }
        )

        // Custom delayed cue overlay for positive delay on embedded subtitle tracks
        if (useDelayedEmbeddedOverlay && delayedEmbeddedCueText.isNotBlank() && !inPipMode) {
            val bgColor = when (playerPrefs.subtitleBgStyle) {
                SubtitleBgStyle.BOX -> Color.Black.copy(alpha = 0.65f)
                SubtitleBgStyle.SHADOW, SubtitleBgStyle.CLEAR -> Color.Transparent
            }
            Text(
                text = delayedEmbeddedCueText,
                color = Color(playerPrefs.subtitleColor.argb),
                fontSize = (18f * playerPrefs.subtitleScale).sp,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge.copy(
                    shadow = if (playerPrefs.subtitleBgStyle != SubtitleBgStyle.BOX) {
                        Shadow(Color.Black, Offset(2f, 2f), 4f)
                    } else null
                ),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = 24.dp, vertical = if (controlsVisible) 104.dp else 28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(bgColor)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        // Full-screen gesture layer:
        // - Locked: tap only shows Unlock button
        // - 2 fingers: pinch-to-zoom (1×–4×) around pinch midpoint; 1 finger when zoomed: pan (respecting touch slop)
        // - 1 finger vertical swipe (not zoomed): left = brightness, right = volume
        // - 1 finger horizontal swipe (not zoomed): seek with timestamp preview
        // - Tap = controls, double tap = ±10s, long press = 2× speed
        if (!inPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // Pinch-to-zoom & pan when zoomed (respects touchSlop so taps/double-taps still fire while zoomed)
                    .pointerInput(viewportWidthPx, viewportHeightPx) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var totalPanSq = 0f
                            val touchSlop = viewConfiguration.touchSlop
                            val slopSq = touchSlop * touchSlop
                            var hasConsumedPanOrZoom = false
                            do {
                                val event = awaitPointerEvent()
                                if (currentIsClosing || currentIsScreenLocked || currentInPipMode) break
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2 || currentZoomScale > 1.01f) {
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    totalPanSq += panChange.getDistanceSquared()
                                    val shouldTransform = pressedCount >= 2 || hasConsumedPanOrZoom || totalPanSq > slopSq
                                    if (shouldTransform) {
                                        hasConsumedPanOrZoom = true
                                        val prevScale = currentZoomScale
                                        val nextScale = (prevScale * zoomChange).coerceIn(1f, MaxZoomScale)
                                        val centroidOffset = if (pressedCount >= 2) {
                                            val centroid = event.calculateCentroid(useCurrent = true)
                                            val center = Offset(viewportWidthPx / 2f, viewportHeightPx / 2f)
                                            val rel = centroid - center
                                            val scaleRatio = if (prevScale > 0f) nextScale / prevScale else 1f
                                            (rel - zoomOffset) * (1f - scaleRatio)
                                        } else Offset.Zero
                                        zoomScale = nextScale
                                        val maxPanX = (nextScale - 1f) * viewportWidthPx / 2f
                                        val maxPanY = (nextScale - 1f) * viewportHeightPx / 2f
                                        zoomOffset = if (nextScale <= 1.01f) {
                                            Offset.Zero
                                        } else {
                                            Offset(
                                                x = (zoomOffset.x + panChange.x + centroidOffset.x).coerceIn(-maxPanX, maxPanX),
                                                y = (zoomOffset.y + panChange.y + centroidOffset.y).coerceIn(-maxPanY, maxPanY)
                                            )
                                        }
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    // Vertical swipe: left = brightness, right = volume
                    .pointerInput(exoPlayer, activity, audioManager, maxStreamVolume, edgeGuardPx) {
                        var activeMode = GestureHudType.NONE
                        var dragBrightness = 0.5f
                        var dragVolume = 0f
                        var lastAppliedVol = -1

                        detectVerticalDragGestures(
                            onDragStart = { startOffset ->
                                if (currentIsClosing || currentIsSpeedBoostActive || currentIsScreenLocked || currentZoomScale > 1.01f) {
                                    activeMode = GestureHudType.NONE
                                    return@detectVerticalDragGestures
                                }
                                if (startOffset.y < edgeGuardPx || startOffset.y > size.height - edgeGuardPx) {
                                    activeMode = GestureHudType.NONE
                                    return@detectVerticalDragGestures
                                }
                                if (startOffset.x < size.width / 2f) {
                                    activeMode = GestureHudType.BRIGHTNESS
                                    dragBrightness = if (windowBrightnessOverride >= 0f) {
                                        windowBrightnessOverride
                                    } else {
                                        val winBrightness = activity?.window?.attributes?.screenBrightness ?: -1f
                                        if (winBrightness in 0f..1f) {
                                            winBrightness.coerceIn(0.02f, 1f)
                                        } else {
                                            val isAuto = runCatching {
                                                Settings.System.getInt(
                                                    context.contentResolver,
                                                    Settings.System.SCREEN_BRIGHTNESS_MODE
                                                ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                                            }.getOrDefault(false)
                                            if (isAuto) {
                                                0.5f
                                            } else {
                                                val systemRaw = runCatching {
                                                    Settings.System.getInt(
                                                        context.contentResolver,
                                                        Settings.System.SCREEN_BRIGHTNESS
                                                    )
                                                }.getOrDefault(128)
                                                (systemRaw / 255f).coerceIn(0.02f, 1f)
                                            }
                                        }
                                    }
                                    gestureHudFraction = dragBrightness.coerceIn(0.01f, 1f)
                                    activeGestureHud = GestureHudType.BRIGHTNESS
                                    isVerticalDragging = true
                                } else {
                                    activeMode = GestureHudType.VOLUME
                                    val currentVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                                    dragVolume = currentVol.toFloat()
                                    lastAppliedVol = currentVol
                                    gestureHudFraction = (dragVolume / maxStreamVolume.toFloat()).coerceIn(0f, 1f)
                                    activeGestureHud = GestureHudType.VOLUME
                                    isVerticalDragging = true
                                }
                            },
                            onDragEnd = {
                                if (activeMode != GestureHudType.NONE) {
                                    activeMode = GestureHudType.NONE
                                    isVerticalDragging = false
                                    gestureHudHideToken++
                                }
                            },
                            onDragCancel = {
                                if (activeMode != GestureHudType.NONE) {
                                    activeMode = GestureHudType.NONE
                                    isVerticalDragging = false
                                    gestureHudHideToken++
                                }
                            },
                            onVerticalDrag = { change, dragAmount ->
                                if (activeMode == GestureHudType.NONE || currentIsClosing || currentIsSpeedBoostActive || currentIsScreenLocked) {
                                    return@detectVerticalDragGestures
                                }
                                change.consume()
                                val rangePx = (size.height * 0.65f).coerceAtLeast(180f)
                                val deltaFraction = -dragAmount / rangePx

                                when (activeMode) {
                                    GestureHudType.BRIGHTNESS -> {
                                        dragBrightness = (dragBrightness + deltaFraction).coerceIn(0.01f, 1f)
                                        windowBrightnessOverride = dragBrightness
                                        gestureHudFraction = dragBrightness
                                        activity?.window?.let { win ->
                                            val lp = win.attributes
                                            lp.screenBrightness = dragBrightness
                                            win.attributes = lp
                                        }
                                    }
                                    GestureHudType.VOLUME -> {
                                        dragVolume = (dragVolume + deltaFraction * maxStreamVolume)
                                            .coerceIn(0f, maxStreamVolume.toFloat())
                                        val targetInt = dragVolume.roundToInt().coerceIn(0, maxStreamVolume)
                                        gestureHudFraction = (dragVolume / maxStreamVolume.toFloat()).coerceIn(0f, 1f)
                                        if (targetInt != lastAppliedVol) {
                                            lastAppliedVol = targetInt
                                            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetInt, 0)
                                            if (targetInt > 0 && isMuted && !isReleasedRef.get()) {
                                                isMuted = false
                                                exoPlayer.volume = 1f
                                            } else if (targetInt == 0 && !isMuted) {
                                                isMuted = true
                                            }
                                        }
                                    }
                                    GestureHudType.NONE -> Unit
                                }
                            }
                        )
                    }
                    // Horizontal swipe to seek with live timestamp preview
                    .pointerInput(exoPlayer, edgeGuardPx, sideBackGuardPx) {
                        var seekActive = false
                        var startPosMs = 0L
                        var accumulatedPx = 0f

                        detectHorizontalDragGestures(
                            onDragStart = { startOffset ->
                                if (currentIsClosing || currentIsSpeedBoostActive || currentIsScreenLocked ||
                                    currentZoomScale > 1.01f || isReleasedRef.get()
                                ) {
                                    seekActive = false
                                    return@detectHorizontalDragGestures
                                }
                                if (startOffset.y < edgeGuardPx || startOffset.y > size.height - edgeGuardPx ||
                                    startOffset.x < sideBackGuardPx || startOffset.x > size.width - sideBackGuardPx
                                ) {
                                    seekActive = false
                                    return@detectHorizontalDragGestures
                                }
                                seekActive = true
                                startPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                accumulatedPx = 0f
                                horizSeekTargetMs = startPosMs
                                horizSeekDeltaMs = 0L
                                isHorizontalSeeking = true
                            },
                            onDragEnd = {
                                if (seekActive) {
                                    seekActive = false
                                    val target = horizSeekTargetMs
                                    isHorizontalSeeking = false
                                    positionMs = target
                                    if (!isReleasedRef.get()) {
                                        exoPlayer.seekTo(target)
                                    }
                                }
                            },
                            onDragCancel = {
                                seekActive = false
                                isHorizontalSeeking = false
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                if (!seekActive || currentIsClosing || currentIsScreenLocked) return@detectHorizontalDragGestures
                                change.consume()
                                accumulatedPx += dragAmount
                                val fullWidthSeekMs = (currentDurationMs * 0.35f).coerceIn(30_000f, 180_000f)
                                val deltaMs = ((accumulatedPx / size.width.coerceAtLeast(1)) * fullWidthSeekMs).toLong()
                                val target = (startPosMs + deltaMs).coerceIn(0L, currentDurationMs)
                                horizSeekTargetMs = target
                                horizSeekDeltaMs = target - startPosMs
                                positionMs = target
                            }
                        )
                    }
                    // Single tap = controls/unlock, double tap = ±10s, long press = 2× speed
                    .pointerInput(exoPlayer) {
                        var holdingBoost = false
                        detectTapGestures(
                            onTap = {
                                if (currentIsClosing) return@detectTapGestures
                                if (currentIsScreenLocked) {
                                    unlockButtonVisible = !unlockButtonVisible
                                    unlockHideToken++
                                } else {
                                    controlsVisible = !controlsVisible
                                    controlsTouchToken++
                                }
                            },
                            onDoubleTap = { offset ->
                                if (!currentIsClosing && !currentIsScreenLocked && !isReleasedRef.get()) {
                                    val direction = if (offset.x < size.width / 2f) -1 else 1
                                    performSkip(direction)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onLongPress = {
                                if (!currentIsClosing && !currentIsScreenLocked && !isReleasedRef.get() && exoPlayer.isPlaying) {
                                    holdingBoost = true
                                    isSpeedBoostActive = true
                                    exoPlayer.setPlaybackSpeed(2.0f)
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            },
                            onPress = {
                                try {
                                    awaitRelease()
                                } finally {
                                    if (holdingBoost) {
                                        holdingBoost = false
                                        isSpeedBoostActive = false
                                        if (!isReleasedRef.get()) {
                                            exoPlayer.setPlaybackSpeed(currentBaseSpeed)
                                        }
                                    }
                                }
                            }
                        )
                    }
            )
        }

        // Hide all HUDs and controls cleanly when in Picture-in-Picture mode.
        if (!inPipMode) {
            // Floating Unlock pill when Screen Lock is enabled
            AnimatedVisibility(
                visible = isScreenLocked && unlockButtonVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
                    .padding(start = 24.dp)
            ) {
                UnlockScreenPill(
                    accent = accent,
                    onUnlock = {
                        isScreenLocked = false
                        unlockButtonVisible = false
                        controlsVisible = true
                        controlsTouchToken++
                    }
                )
            }

            // Floating 2× Speed Pill when holding screen
            AnimatedVisibility(
                visible = isSpeedBoostActive && !isScreenLocked,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .padding(top = 60.dp)
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(50)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "2× Speed",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = Icons.Filled.FastForward,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Brief confirmation pill when changing video scaling mode
            AnimatedVisibility(
                visible = resizeBadgeText != null && !isSpeedBoostActive && !isScreenLocked,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .padding(top = 60.dp)
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(50)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AspectRatio,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = resizeBadgeText.orEmpty(),
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Persistent small status pills (Sleep timer, A–B loop, Zoom reset)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .padding(top = if (controlsVisible && !isScreenLocked) 62.dp else 14.dp, end = 14.dp)
            ) {
                if (zoomScale > 1.02f && !isScreenLocked) {
                    ZoomResetPill(
                        zoomScale = zoomScale,
                        accent = accent,
                        onReset = {
                            zoomScale = 1f
                            zoomOffset = Offset.Zero
                        }
                    )
                }
                if (loopStartMs != null && !isScreenLocked) {
                    LoopStatusPill(
                        startMs = loopStartMs!!,
                        endMs = loopEndMs,
                        accent = accent,
                        onClick = { showOptionsSheet = true }
                    )
                }
                if ((sleepTimerAtEndOfVideo || (sleepTimerRemainingMs != null && sleepTimerRemainingMs!! > 0L)) && !isScreenLocked) {
                    SleepTimerPill(
                        remainingMs = sleepTimerRemainingMs,
                        endOfVideo = sleepTimerAtEndOfVideo,
                        accent = accent,
                        onClick = { showOptionsSheet = true }
                    )
                }
            }

            // Horizontal swipe-to-seek preview card
            AnimatedVisibility(
                visible = isHorizontalSeeking && !isScreenLocked,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                HorizontalSeekPreviewCard(
                    targetMs = horizSeekTargetMs,
                    deltaMs = horizSeekDeltaMs,
                    durationMs = currentDurationMs,
                    accent = accent
                )
            }

            // Double-tap seek feedback pills (left -10s / right +10s)
            AnimatedVisibility(
                visible = seekOverlaySide == -1 && !isScreenLocked,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
                    .padding(start = 36.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Icon(Icons.Filled.Replay10, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                    Text("-${seekOverlaySeconds}s", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
            }
            AnimatedVisibility(
                visible = seekOverlaySide == 1 && !isScreenLocked,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                    .padding(end = 36.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Icon(Icons.Filled.Forward10, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                    Text("+${seekOverlaySeconds}s", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
            }

            // Floating vertical HUD for Brightness (swiped on left, shown on right)
            AnimatedVisibility(
                visible = activeGestureHud == GestureHudType.BRIGHTNESS && !isScreenLocked,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                    .padding(end = 36.dp)
            ) {
                VerticalGestureHudPill(
                    icon = when {
                        gestureHudFraction < 0.3f -> Icons.Filled.BrightnessLow
                        gestureHudFraction < 0.7f -> Icons.Filled.BrightnessMedium
                        else -> Icons.Filled.BrightnessHigh
                    },
                    fraction = gestureHudFraction,
                    label = "${(gestureHudFraction * 100f).roundToInt().coerceIn(1, 100)}%",
                    accent = accent
                )
            }

            // Floating vertical HUD for Volume (swiped on right, shown on left)
            AnimatedVisibility(
                visible = activeGestureHud == GestureHudType.VOLUME && !isScreenLocked,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
                    .padding(start = 36.dp)
            ) {
                VerticalGestureHudPill(
                    icon = when {
                        gestureHudFraction <= 0.001f -> Icons.AutoMirrored.Filled.VolumeOff
                        gestureHudFraction < 0.5f -> Icons.AutoMirrored.Filled.VolumeDown
                        else -> Icons.AutoMirrored.Filled.VolumeUp
                    },
                    fraction = gestureHudFraction,
                    label = "${(gestureHudFraction * 100f).roundToInt().coerceIn(0, 100)}%",
                    accent = accent
                )
            }

            // Resume playback confirmation banner
            AnimatedVisibility(
                visible = resumedBannerMs != null && !isScreenLocked && !isHorizontalSeeking,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (controlsVisible) 118.dp else 32.dp)
            ) {
                ResumePlaybackBanner(
                    resumedAtMs = resumedBannerMs ?: 0L,
                    accent = accent,
                    onStartOver = {
                        playbackStore.clearResumePosition(currentMediaId)
                        resumedBannerMs = null
                        if (!isReleasedRef.get()) {
                            exoPlayer.seekTo(0L)
                            positionMs = 0L
                        }
                    }
                )
            }

            // Top Bar
            AnimatedVisibility(
                visible = controlsVisible && !isSpeedBoostActive && !isScreenLocked,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(topBarGradient)
                        .statusBarsPadding()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    IconButton(onClick = ::closeVideo, modifier = Modifier.testTag("video_back_button")) {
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
                    IconButton(
                        onClick = {
                            controlsTouchToken++
                            showTrackSheet = true
                        },
                        modifier = Modifier.testTag("video_tracks_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (hasMultipleOrSubTracks) {
                                    Badge(containerColor = accent) {}
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Subtitles,
                                contentDescription = "Audio and subtitles",
                                tint = Color.White
                            )
                        }
                    }
                    if (supportsPip) {
                        IconButton(
                            onClick = ::enterPictureInPicture,
                            modifier = Modifier.testTag("video_pip_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PictureInPictureAlt,
                                contentDescription = "Picture-in-Picture",
                                tint = Color.White
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            controlsTouchToken++
                            isScreenLocked = true
                            controlsVisible = false
                            unlockButtonVisible = true
                            unlockHideToken++
                        },
                        modifier = Modifier.testTag("video_lock_button")
                    ) {
                        Icon(Icons.Filled.LockOpen, contentDescription = "Lock screen", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            controlsTouchToken++
                            showOptionsSheet = true
                        },
                        modifier = Modifier.testTag("video_options_button")
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = "Playback options", tint = Color.White)
                    }
                }
            }

            // Center playback controls (Prev / -10s / Play-Pause / +10s / Next)
            AnimatedVisibility(
                visible = controlsVisible && !isSpeedBoostActive && !isScreenLocked && !isHorizontalSeeking,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconButton(
                        onClick = {
                            controlsTouchToken++
                            if (hasPrevVideo) switchToVideo(videoQueue[currentQueueIndex - 1].id, showToast = true)
                        },
                        enabled = hasPrevVideo,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("video_prev_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = "Previous video",
                            tint = if (hasPrevVideo) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            controlsTouchToken++
                            performSkip(-1)
                        },
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(Icons.Filled.Replay10, contentDescription = "Back 10 seconds", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                    IconButton(
                        onClick = {
                            controlsTouchToken++
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        },
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.36f))
                            .testTag("video_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            controlsTouchToken++
                            performSkip(1)
                        },
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(Icons.Filled.Forward10, contentDescription = "Forward 10 seconds", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                    IconButton(
                        onClick = {
                            controlsTouchToken++
                            if (hasNextVideo) switchToVideo(videoQueue[currentQueueIndex + 1].id, showToast = true)
                        },
                        enabled = hasNextVideo,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("video_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Next video",
                            tint = if (hasNextVideo) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }

            // Bottom seekbar & utility row
            AnimatedVisibility(
                visible = controlsVisible && !isSpeedBoostActive && !isScreenLocked,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                val shownPosMs = if (isScrubbing) (scrubFraction * currentDurationMs).toLong() else positionMs
                val sliderVal = if (isScrubbing) scrubFraction else (positionMs.toFloat() / currentDurationMs.toFloat()).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bottomBarGradient)
                        .navigationBarsPadding()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(formatDuration(shownPosMs), color = Color.White, style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = sliderVal,
                            onValueChange = { fraction ->
                                isScrubbing = true
                                scrubFraction = fraction
                                controlsTouchToken++
                            },
                            onValueChangeFinished = {
                                val target = (scrubFraction * currentDurationMs).toLong()
                                positionMs = target
                                isScrubbing = false
                                if (!isReleasedRef.get()) {
                                    exoPlayer.seekTo(target)
                                }
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = accent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp)
                        )
                        Text(formatDuration(currentDurationMs), color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                controlsTouchToken++
                                isMuted = !isMuted
                                exoPlayer.volume = if (isMuted) 0f else 1f
                            }) {
                                Icon(
                                    imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (isMuted) "Unmute" else "Mute",
                                    tint = Color.White
                                )
                            }
                            Box {
                                Surface(
                                    color = Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(50),
                                    onClick = {
                                        controlsTouchToken++
                                        showSpeedMenu = true
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        text = if (baseSpeed == 1.0f) "1×" else "${baseSpeed}×",
                                        color = if (baseSpeed != 1.0f) accent else Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showSpeedMenu,
                                    onDismissRequest = { showSpeedMenu = false }
                                ) {
                                    VideoSpeedOptions.forEach { spd ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (spd == 1.0f) "1× (Normal)" else "${spd}×",
                                                    fontWeight = if (spd == baseSpeed) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            onClick = {
                                                baseSpeed = spd
                                                if (!isSpeedBoostActive && !isReleasedRef.get()) {
                                                    exoPlayer.setPlaybackSpeed(spd)
                                                }
                                                showSpeedMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Box {
                                Surface(
                                    color = Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(50),
                                    onClick = {
                                        controlsTouchToken++
                                        showResizeMenu = true
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("video_resize_mode_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AspectRatio,
                                            contentDescription = "Screen aspect ratio",
                                            tint = if (videoResizeMode != VideoResizeMode.FIT) accent else Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = videoResizeMode.shortLabel,
                                            color = if (videoResizeMode != VideoResizeMode.FIT) accent else Color.White,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = showResizeMenu,
                                    onDismissRequest = { showResizeMenu = false }
                                ) {
                                    VideoResizeMode.entries.forEach { mode ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = mode.menuLabel,
                                                    fontWeight = if (mode == videoResizeMode) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            trailingIcon = if (mode == videoResizeMode) {
                                                {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = "Selected",
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            } else null,
                                            onClick = {
                                                videoResizeMode = mode
                                                resizeBadgeText = mode.menuLabel
                                                resizeBadgeToken++
                                                showResizeMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        Row {
                            IconButton(onClick = {
                                controlsTouchToken++
                                val targetLandscape = !isCurrentlyLandscape
                                orientationOverridden = targetLandscape
                                activity?.requestedOrientation = if (targetLandscape) {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                }
                            }) {
                                Icon(Icons.Filled.ScreenRotation, contentDescription = "Rotate orientation", tint = Color.White)
                            }
                            IconButton(onClick = {
                                controlsTouchToken++
                                viewModel.shareMedia(listOf(video.entity), stripExif = false) {
                                    context.startActivity(it)
                                }
                            }) {
                                Icon(Icons.Filled.Share, contentDescription = "Share video", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTrackSheet) {
        VideoTrackPickerSheet(
            audioTracks = audioTracks,
            subtitleTracks = subtitleTracks,
            subtitlesDisabled = subtitlesDisabled,
            externalSubtitleName = externalSubtitle?.displayName,
            subtitleScale = playerPrefs.subtitleScale,
            subtitleColor = playerPrefs.subtitleColor,
            subtitleBgStyle = playerPrefs.subtitleBgStyle,
            subtitleDelayMs = subtitleDelayMs,
            onSelectAudio = { option ->
                if (!isReleasedRef.get()) {
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setOverrideForType(TrackSelectionOverride(option.group.mediaTrackGroup, listOf(option.trackIndex)))
                        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                        .build()
                    viewModel.emitMessage("Audio: ${option.title}")
                }
            },
            onSelectSubtitle = { option ->
                if (!isReleasedRef.get()) {
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(TrackSelectionOverride(option.group.mediaTrackGroup, listOf(option.trackIndex)))
                        .build()
                    subtitlesDisabled = false
                    viewModel.emitMessage("Subtitles: ${option.title}")
                }
            },
            onDisableSubtitles = {
                if (!isReleasedRef.get()) {
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()
                    subtitlesDisabled = true
                    delayedEmbeddedCueText = ""
                    viewModel.emitMessage("Subtitles off")
                }
            },
            onLoadExternalSubtitle = {
                viewModel.suppressNextBackgroundLock()
                subtitlePickerLauncher.launch(arrayOf("*/*"))
            },
            onClearExternalSubtitle = {
                externalSubtitle = null
                externalSubtitleUri = null
                subtitleDelayMs = 0L
                clearDelayedCues()
                SubtitleTimingHelper.clearShiftedCache(context)
                viewModel.emitMessage("External subtitle removed")
            },
            onSubtitleScaleChange = { scale ->
                updatePrefs { it.copy(subtitleScale = scale) }
            },
            onSubtitleColorChange = { color ->
                updatePrefs { it.copy(subtitleColor = color) }
            },
            onSubtitleBgStyleChange = { style ->
                updatePrefs { it.copy(subtitleBgStyle = style) }
            },
            onSubtitleDelayChange = { nextDelay ->
                subtitleDelayMs = nextDelay
                if (nextDelay <= 0L && externalSubtitle == null) clearDelayedCues()
            },
            onDismiss = { showTrackSheet = false }
        )
    }

    if (showOptionsSheet) {
        VideoPlayerOptionsSheet(
            autoPlayNext = playerPrefs.autoPlayNext,
            backgroundAudio = playerPrefs.backgroundAudio,
            sleepTimerRemainingMs = sleepTimerRemainingMs,
            sleepTimerAtEndOfVideo = sleepTimerAtEndOfVideo,
            loopStartMs = loopStartMs,
            loopEndMs = loopEndMs,
            currentPositionMs = positionMs,
            onAutoPlayNextChange = { enabled -> updatePrefs { it.copy(autoPlayNext = enabled) } },
            onBackgroundAudioChange = { enabled ->
                updatePrefs { it.copy(backgroundAudio = enabled) }
                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        viewModel.suppressNextBackgroundLock()
                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                } else if (!enabled) {
                    BackgroundAudioController.stopService(context)
                }
            },
            onSelectSleepTimer = { option ->
                when (option) {
                    SleepTimerOption.OFF -> {
                        sleepTimerDeadlineMs = null
                        sleepTimerRemainingMs = null
                        sleepTimerAtEndOfVideo = false
                        viewModel.emitMessage("Sleep timer off")
                    }
                    SleepTimerOption.END_OF_VIDEO -> {
                        sleepTimerDeadlineMs = null
                        sleepTimerRemainingMs = null
                        sleepTimerAtEndOfVideo = true
                        viewModel.emitMessage("Will pause at end of video")
                    }
                    else -> {
                        val mins = option.minutes ?: return@VideoPlayerOptionsSheet
                        sleepTimerAtEndOfVideo = false
                        sleepTimerDeadlineMs = SystemClock.elapsedRealtime() + mins * 60_000L
                        viewModel.emitMessage("Sleep timer set for $mins min")
                    }
                }
            },
            onSetLoopA = {
                val cur = if (!isReleasedRef.get()) exoPlayer.currentPosition.coerceAtLeast(0L) else positionMs
                loopStartMs = cur
                if (loopEndMs != null && loopEndMs!! <= cur) {
                    loopEndMs = null
                }
                viewModel.emitMessage("Loop start A: ${formatDuration(cur)}")
            },
            onSetLoopB = {
                val cur = if (!isReleasedRef.get()) exoPlayer.currentPosition.coerceAtLeast(0L) else positionMs
                val startA = loopStartMs ?: 0L
                if (cur <= startA + 500L) {
                    viewModel.emitMessage("Set B after ${formatDuration(startA)}")
                } else {
                    loopEndMs = cur
                    viewModel.emitMessage("Looping ${formatDuration(startA)} → ${formatDuration(cur)}")
                }
            },
            onClearLoop = {
                loopStartMs = null
                loopEndMs = null
                viewModel.emitMessage("A–B loop cleared")
            },
            onRestartFromStart = {
                playbackStore.clearResumePosition(currentMediaId)
                resumedBannerMs = null
                if (!isReleasedRef.get()) {
                    exoPlayer.seekTo(0L)
                    positionMs = 0L
                }
            },
            onOpenTags = { showTagSheet = true },
            onOpenInfo = { showDetails = true },
            onDeleteVideo = { showDeleteConfirm = true },
            onDismiss = { showOptionsSheet = false }
        )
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
                closeVideo()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}
