package com.example.ui.player

import android.app.PictureInPictureParams
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Rational
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.example.data.prefs.SubtitleBgStyle
import com.example.data.prefs.VideoPlayerPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

internal val VideoSpeedOptions = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
internal const val DoubleTapSeekMs = 10_000L
internal const val MaxZoomScale = 4.0f

internal enum class GestureHudType { NONE, BRIGHTNESS, VOLUME }

@OptIn(UnstableApi::class)
internal enum class VideoResizeMode(
    val shortLabel: String,
    val menuLabel: String,
    val resizeMode: Int
) {
    FIT("Fit", "Fit (Original)", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    CROP("Fill", "Fill Screen (Crop)", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    STRETCH("Stretch", "Stretch to Screen", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    FIT_WIDTH("Width", "Fit Width", AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH),
    FIT_HEIGHT("Height", "Fit Height", AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT)
}

/**
 * Lets MainActivity.onUserLeaveHint() trigger Picture-in-Picture on Android 8–11 when a video
 * is actively playing (Android 12+ also uses setAutoEnterEnabled(true)).
 */
object ActivePipController {
    private var enterPipCallback: (() -> Unit)? = null

    fun register(callback: () -> Unit) {
        enterPipCallback = callback
    }

    fun unregister() {
        enterPipCallback = null
    }

    fun requestEnterPipOnUserLeave() {
        enterPipCallback?.invoke()
    }
}

/**
 * Defers ExoPlayer teardown briefly so the back-navigation animation finishes without
 * a main-thread MediaCodec release hitch, while immediately flushing the previous player
 * if another video opens first.
 */
internal object PendingVideoRelease {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pendingRunnable: Runnable? = null

    fun flushNow() {
        val runnable = pendingRunnable ?: return
        pendingRunnable = null
        mainHandler.removeCallbacks(runnable)
        runnable.run()
    }

    fun deleteTempFileAsync(file: File?) {
        if (file == null) return
        ioScope.launch {
            runCatching { if (file.exists()) file.delete() }
        }
    }

    fun schedule(
        player: ExoPlayer,
        tempFile: File?,
        releasedFlag: AtomicBoolean,
        delayMs: Long
    ) {
        val task = Runnable {
            pendingRunnable = null
            if (releasedFlag.compareAndSet(false, true)) {
                runCatching { player.stop() }
                runCatching { player.release() }
                deleteTempFileAsync(tempFile)
            }
        }
        if (delayMs <= 0L) {
            flushNow()
            task.run()
        } else {
            flushNow()
            pendingRunnable = task
            mainHandler.postDelayed(task, delayMs)
        }
    }
}

@OptIn(UnstableApi::class)
internal fun applySubtitleStyleToView(playerView: PlayerView?, prefs: VideoPlayerPrefs) {
    val subView = playerView?.subtitleView ?: return
    subView.setFractionalTextSize(0.048f * prefs.subtitleScale.coerceIn(0.6f, 1.8f))
    val bgColor = when (prefs.subtitleBgStyle) {
        SubtitleBgStyle.BOX -> AndroidColor.argb(165, 0, 0, 0)
        SubtitleBgStyle.SHADOW, SubtitleBgStyle.CLEAR -> AndroidColor.TRANSPARENT
    }
    val edgeType = when (prefs.subtitleBgStyle) {
        SubtitleBgStyle.BOX -> CaptionStyleCompat.EDGE_TYPE_NONE
        SubtitleBgStyle.SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        SubtitleBgStyle.CLEAR -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
    }
    subView.setStyle(
        CaptionStyleCompat(
            prefs.subtitleColor.argb,
            bgColor,
            AndroidColor.TRANSPARENT,
            edgeType,
            AndroidColor.BLACK,
            null
        )
    )
}

@RequiresApi(Build.VERSION_CODES.O)
internal fun buildPipParams(
    exoPlayer: ExoPlayer,
    autoEnterEnabled: Boolean
): PictureInPictureParams {
    val videoSize = exoPlayer.videoSize
    val ratio = if (videoSize.width > 0 && videoSize.height > 0) {
        val raw = videoSize.width.toFloat() / videoSize.height.toFloat()
        val clamped = raw.coerceIn(0.45f, 2.35f)
        Rational((clamped * 1000).roundToInt(), 1000)
    } else {
        Rational(16, 9)
    }
    val builder = PictureInPictureParams.Builder()
        .setAspectRatio(ratio)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setAutoEnterEnabled(autoEnterEnabled)
    }
    return builder.build()
}
