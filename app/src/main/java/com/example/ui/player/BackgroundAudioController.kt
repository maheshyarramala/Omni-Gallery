package com.example.ui.player

import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates the active audio or background video ExoPlayer with [BackgroundAudioService]
 * so persistent notification controls (Previous, Play/Pause, Next, Stop) stay alive
 * even when the user closes or backgrounds the app.
 */
object BackgroundAudioController {
    private val _isSessionActive = MutableStateFlow(false)
    val isSessionActive: StateFlow<Boolean> = _isSessionActive.asStateFlow()

    private val _openPlayerRequests = MutableStateFlow(0)
    val openPlayerRequests: StateFlow<Int> = _openPlayerRequests.asStateFlow()

    fun requestOpenPlayer() {
        _openPlayerRequests.value += 1
    }

    @Volatile
    var currentTitle: String = "Omni Gallery"
        private set

    @Volatile
    var currentSubtitle: String = ""
        private set

    @Volatile
    var currentArtUri: String? = null
        private set

    @Volatile
    var isPlaying: Boolean = false
        private set

    private var onTogglePlayPause: (() -> Unit)? = null
    private var onStopPlayback: (() -> Unit)? = null
    private var onSkipPrevious: (() -> Unit)? = null
    private var onSkipNext: (() -> Unit)? = null

    val hasTrackNavigation: Boolean
        get() = onSkipPrevious != null && onSkipNext != null

    fun attach(
        title: String,
        subtitle: String = "",
        artUri: String? = null,
        playing: Boolean,
        togglePlayPause: () -> Unit,
        stopPlayback: () -> Unit,
        skipPrevious: (() -> Unit)? = null,
        skipNext: (() -> Unit)? = null
    ) {
        currentTitle = title
        currentSubtitle = subtitle
        currentArtUri = artUri
        isPlaying = playing
        onTogglePlayPause = togglePlayPause
        onStopPlayback = stopPlayback
        onSkipPrevious = skipPrevious
        onSkipNext = skipNext
    }

    fun updateState(title: String, playing: Boolean, subtitle: String = currentSubtitle, artUri: String? = currentArtUri) {
        currentTitle = title
        currentSubtitle = subtitle
        currentArtUri = artUri
        isPlaying = playing
    }

    fun detach() {
        onTogglePlayPause = null
        onStopPlayback = null
        onSkipPrevious = null
        onSkipNext = null
        currentSubtitle = ""
        currentArtUri = null
        isPlaying = false
        _isSessionActive.value = false
    }

    fun togglePlayPause(context: Context) {
        onTogglePlayPause?.invoke()
        if (_isSessionActive.value) {
            BackgroundAudioService.updateNotification(context)
        }
    }

    fun skipPrevious(context: Context) {
        onSkipPrevious?.invoke()
        if (_isSessionActive.value) {
            BackgroundAudioService.updateNotification(context)
        }
    }

    fun skipNext(context: Context) {
        onSkipNext?.invoke()
        if (_isSessionActive.value) {
            BackgroundAudioService.updateNotification(context)
        }
    }

    fun stop(context: Context) {
        _isSessionActive.value = false
        isPlaying = false
        onStopPlayback?.invoke()
        stopService(context)
    }

    fun startServiceIfPossible(context: Context) {
        if (onTogglePlayPause == null) return
        _isSessionActive.value = true
        val intent = Intent(context.applicationContext, BackgroundAudioService::class.java).apply {
            action = BackgroundAudioService.ACTION_START
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.applicationContext.startForegroundService(intent)
            } else {
                context.applicationContext.startService(intent)
            }
        }.onFailure {
            _isSessionActive.value = false
        }
    }

    fun stopService(context: Context) {
        _isSessionActive.value = false
        runCatching {
            context.applicationContext.stopService(
                Intent(context.applicationContext, BackgroundAudioService::class.java)
            )
        }
    }
}
