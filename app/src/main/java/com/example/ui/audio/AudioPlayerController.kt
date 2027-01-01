package com.example.ui.audio

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.audio.AudioRepeatMode
import com.example.data.audio.AudioTrack
import com.example.ui.player.BackgroundAudioController
import com.example.ui.player.BackgroundAudioService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.random.Random

data class AudioPlaybackState(
    val currentTrack: AudioTrack? = null,
    val queue: List<AudioTrack> = emptyList(),
    val queueIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: AudioRepeatMode = AudioRepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingSec: Int = 0,
    val errorMessage: String? = null
)

/**
 * Shared singleton ExoPlayer controller for local audio playback.
 * Keeps music playing smoothly across Gallery tabs and in the background notification bar
 * via [BackgroundAudioService], even after the app is minimized or closed.
 */
@OptIn(UnstableApi::class)
object AudioPlayerController {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var appContext: Context? = null
    private var player: ExoPlayer? = null

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    private val positionTicker = object : Runnable {
        override fun run() {
            val p = player ?: return
            if (_state.value.currentTrack != null) {
                val dur = if (p.duration > 0L) p.duration else _state.value.currentTrack?.durationMs ?: 0L
                val pos = p.currentPosition.coerceAtLeast(0L)
                _state.update { it.copy(positionMs = pos, durationMs = dur.coerceAtLeast(1L)) }
                if (p.isPlaying) {
                    mainHandler.postDelayed(this, 300L)
                }
            }
        }
    }

    private val sleepTicker = object : Runnable {
        override fun run() {
            val rem = _state.value.sleepTimerRemainingSec
            if (rem <= 0) return
            val next = rem - 1
            _state.update { it.copy(sleepTimerRemainingSec = next) }
            if (next <= 0) {
                player?.pause()
                appContext?.let { ctx ->
                    val track = _state.value.currentTrack
                    BackgroundAudioController.updateState(
                        title = track?.title ?: "Audio",
                        playing = false,
                        subtitle = track?.artist.orEmpty(),
                        artUri = track?.albumArtUri?.toString()
                    )
                    BackgroundAudioService.updateNotification(ctx)
                }
            } else {
                mainHandler.postDelayed(this, 1_000L)
            }
        }
    }

    private fun ensurePlayer(context: Context): ExoPlayer {
        val ctx = context.applicationContext
        appContext = ctx
        player?.let { return it }

        val renderersFactory = DefaultRenderersFactory(ctx)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
        val audioAttrs = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()
        val created = ExoPlayer.Builder(ctx, renderersFactory)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        created.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
                val track = _state.value.currentTrack
                BackgroundAudioController.updateState(
                    title = track?.title ?: "Audio",
                    playing = isPlaying,
                    subtitle = track?.artist.orEmpty(),
                    artUri = track?.albumArtUri?.toString()
                )
                appContext?.let { BackgroundAudioService.updateNotification(it) }
                mainHandler.removeCallbacks(positionTicker)
                if (isPlaying) {
                    mainHandler.post(positionTicker)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && created.duration > 0L) {
                    _state.update { it.copy(durationMs = created.duration) }
                } else if (playbackState == Player.STATE_ENDED) {
                    handleTrackEnded()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                _state.update { it.copy(errorMessage = "Playback error: ${error.errorCodeName}", isPlaying = false) }
            }
        })
        player = created
        return created
    }

    private fun attachBackgroundControls(track: AudioTrack) {
        val ctx = appContext ?: return
        BackgroundAudioController.attach(
            title = track.title,
            subtitle = track.artist.ifBlank { track.album },
            artUri = track.albumArtUri?.toString(),
            playing = true,
            togglePlayPause = { togglePlayPause(ctx) },
            stopPlayback = { stopAndDismiss(ctx) },
            skipPrevious = { skipPrevious(ctx) },
            skipNext = { skipNext(ctx) }
        )
        BackgroundAudioController.startServiceIfPossible(ctx)
        BackgroundAudioService.updateNotification(ctx)
    }

    fun playQueue(context: Context, tracks: List<AudioTrack>, startIndex: Int, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        val safeQueue = if (shuffle) tracks.shuffled(Random(System.currentTimeMillis())) else tracks
        val safeIdx = if (shuffle) 0 else startIndex.coerceIn(0, safeQueue.lastIndex)
        val p = ensurePlayer(context)
        val target = safeQueue[safeIdx]
        _state.update {
            it.copy(
                currentTrack = target,
                queue = safeQueue,
                queueIndex = safeIdx,
                positionMs = 0L,
                durationMs = target.durationMs.coerceAtLeast(1L),
                shuffleEnabled = shuffle || it.shuffleEnabled,
                errorMessage = null
            )
        }
        loadAndPlay(p, target)
    }

    fun playNextInQueue(context: Context, track: AudioTrack) {
        val current = _state.value
        if (current.currentTrack == null || current.queue.isEmpty()) {
            playQueue(context, listOf(track), 0)
            return
        }
        val insertAt = (current.queueIndex + 1).coerceIn(0, current.queue.size)
        val updatedQueue = current.queue.toMutableList().apply { add(insertAt, track) }
        _state.update { it.copy(queue = updatedQueue) }
    }

    fun jumpToQueueIndex(context: Context, index: Int) {
        val current = _state.value
        if (index !in current.queue.indices) return
        val target = current.queue[index]
        val p = ensurePlayer(context)
        _state.update {
            it.copy(
                currentTrack = target,
                queueIndex = index,
                positionMs = 0L,
                durationMs = target.durationMs.coerceAtLeast(1L),
                errorMessage = null
            )
        }
        loadAndPlay(p, target)
    }

    private fun loadAndPlay(p: ExoPlayer, track: AudioTrack) {
        p.setMediaItem(MediaItem.fromUri(track.contentUri))
        p.playbackParameters = PlaybackParameters(_state.value.playbackSpeed)
        p.prepare()
        p.playWhenReady = true
        attachBackgroundControls(track)
    }

    fun togglePlayPause(context: Context) {
        val p = ensurePlayer(context)
        if (_state.value.currentTrack == null) return
        if (p.isPlaying) {
            p.pause()
        } else {
            if (p.playbackState == Player.STATE_ENDED) {
                p.seekTo(0L)
            }
            p.play()
        }
    }

    fun pauseOnly() {
        player?.pause()
    }

    fun seekTo(positionMs: Long) {
        val p = player ?: return
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(1L))
        p.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        player?.playbackParameters = PlaybackParameters(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        mainHandler.removeCallbacks(sleepTicker)
        if (minutes <= 0) {
            _state.update { it.copy(sleepTimerRemainingSec = 0) }
            return
        }
        _state.update { it.copy(sleepTimerRemainingSec = minutes * 60) }
        mainHandler.postDelayed(sleepTicker, 1_000L)
    }

    fun skipNext(context: Context) {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val nextIdx = when {
            s.shuffleEnabled && s.queue.size > 1 -> {
                var candidate = Random.nextInt(s.queue.size)
                if (candidate == s.queueIndex) candidate = (candidate + 1) % s.queue.size
                candidate
            }
            s.queueIndex < s.queue.lastIndex -> s.queueIndex + 1
            s.repeatMode == AudioRepeatMode.ALL -> 0
            else -> return
        }
        jumpToQueueIndex(context, nextIdx)
    }

    fun skipPrevious(context: Context) {
        val s = _state.value
        val p = player
        if (p != null && p.currentPosition > 3_500L) {
            seekTo(0L)
            return
        }
        if (s.queue.isEmpty()) return
        val prevIdx = when {
            s.queueIndex > 0 -> s.queueIndex - 1
            s.repeatMode == AudioRepeatMode.ALL -> s.queue.lastIndex
            else -> 0
        }
        jumpToQueueIndex(context, prevIdx)
    }

    fun toggleShuffle() {
        _state.update { it.copy(shuffleEnabled = !it.shuffleEnabled) }
    }

    fun cycleRepeatMode() {
        _state.update {
            val next = when (it.repeatMode) {
                AudioRepeatMode.OFF -> AudioRepeatMode.ALL
                AudioRepeatMode.ALL -> AudioRepeatMode.ONE
                AudioRepeatMode.ONE -> AudioRepeatMode.OFF
            }
            it.copy(repeatMode = next)
        }
    }

    private fun handleTrackEnded() {
        val s = _state.value
        val ctx = appContext ?: return
        when {
            s.repeatMode == AudioRepeatMode.ONE -> {
                player?.seekTo(0L)
                player?.playWhenReady = true
            }
            s.shuffleEnabled && s.queue.size > 1 -> skipNext(ctx)
            s.queueIndex < s.queue.lastIndex -> jumpToQueueIndex(ctx, s.queueIndex + 1)
            s.repeatMode == AudioRepeatMode.ALL && s.queue.isNotEmpty() -> jumpToQueueIndex(ctx, 0)
            else -> {
                val track = s.currentTrack
                _state.update { it.copy(isPlaying = false, positionMs = it.durationMs) }
                BackgroundAudioController.updateState(
                    title = track?.title ?: "Audio",
                    playing = false,
                    subtitle = track?.artist.orEmpty(),
                    artUri = track?.albumArtUri?.toString()
                )
                BackgroundAudioService.updateNotification(ctx)
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun stopAndDismiss(context: Context) {
        mainHandler.removeCallbacks(positionTicker)
        mainHandler.removeCallbacks(sleepTicker)
        player?.let {
            runCatching {
                it.playWhenReady = false
                it.stop()
                it.clearMediaItems()
            }
        }
        _state.value = AudioPlaybackState()
        BackgroundAudioController.stopService(context)
        BackgroundAudioController.detach()
    }
}
