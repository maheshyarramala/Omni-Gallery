package com.example.ui.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * Local foreground service that keeps audio and background video audio alive
 * with persistent notification controls (Previous, Play/Pause, Next, Stop)
 * even when the app is minimized or closed. Strictly offline.
 */
class BackgroundAudioService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PREV -> {
                BackgroundAudioController.skipPrevious(this)
                startOrUpdateForeground()
            }
            ACTION_TOGGLE -> {
                BackgroundAudioController.togglePlayPause(this)
                startOrUpdateForeground()
            }
            ACTION_NEXT -> {
                BackgroundAudioController.skipNext(this)
                startOrUpdateForeground()
            }
            ACTION_STOP -> {
                BackgroundAudioController.stop(this)
                stopForegroundCompat()
                stopSelf()
            }
            else -> {
                if (!BackgroundAudioController.isSessionActive.value) {
                    stopForegroundCompat()
                    stopSelf()
                    return START_NOT_STICKY
                }
                startOrUpdateForeground()
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep music playing in the notification bar when the user swipes the app away.
        if (BackgroundAudioController.isSessionActive.value && BackgroundAudioController.isPlaying) {
            startOrUpdateForeground()
        } else {
            super.onTaskRemoved(rootIntent)
        }
    }

    private fun startOrUpdateForeground() {
        val notification = buildNotification(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    override fun onDestroy() {
        stopForegroundCompat()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "omni_background_audio"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START = "com.example.action.BG_AUDIO_START"
        const val ACTION_PREV = "com.example.action.BG_AUDIO_PREV"
        const val ACTION_TOGGLE = "com.example.action.BG_AUDIO_TOGGLE"
        const val ACTION_NEXT = "com.example.action.BG_AUDIO_NEXT"
        const val ACTION_STOP = "com.example.action.BG_AUDIO_STOP"
        const val EXTRA_OPEN_AUDIO_PLAYER = "com.example.extra.OPEN_AUDIO_PLAYER"

        @Volatile
        private var cachedArtUri: String? = null
        @Volatile
        private var cachedArtBitmap: Bitmap? = null

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Media Playback",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Playback controls for audio and background video playback"
                        setShowBadge(false)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }

        fun updateNotification(context: Context) {
            if (!BackgroundAudioController.isSessionActive.value) return
            ensureChannel(context)
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            runCatching {
                manager.notify(NOTIFICATION_ID, buildNotification(context))
            }
        }

        private fun loadArtBitmap(context: Context, artUri: String?): Bitmap? {
            if (artUri.isNullOrBlank()) {
                cachedArtUri = null
                cachedArtBitmap = null
                return null
            }
            if (artUri == cachedArtUri && cachedArtBitmap != null) {
                return cachedArtBitmap
            }
            val decoded = runCatching {
                context.contentResolver.openInputStream(Uri.parse(artUri))?.use { stream ->
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }.getOrNull()
            cachedArtUri = artUri
            cachedArtBitmap = decoded
            return decoded
        }

        private fun servicePending(context: Context, requestCode: Int, action: String): PendingIntent {
            val intent = Intent(context, BackgroundAudioService::class.java).apply {
                this.action = action
            }
            return PendingIntent.getService(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildNotification(context: Context): Notification {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_AUDIO_PLAYER, BackgroundAudioController.hasTrackNavigation)
            }
            val openPending = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val isPlaying = BackgroundAudioController.isPlaying
            val toggleIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            val toggleLabel = if (isPlaying) "Pause" else "Play"
            val subtitle = BackgroundAudioController.currentSubtitle.ifBlank {
                if (isPlaying) "Playing in background" else "Paused"
            }
            val artBitmap = loadArtBitmap(context, BackgroundAudioController.currentArtUri)

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(BackgroundAudioController.currentTitle)
                .setContentText(subtitle)
                .setSubText(if (isPlaying) "Playing" else "Paused")
                .setLargeIcon(artBitmap)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(isPlaying)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(openPending)

            if (BackgroundAudioController.hasTrackNavigation) {
                builder.addAction(
                    android.R.drawable.ic_media_previous,
                    "Previous",
                    servicePending(context, 10, ACTION_PREV)
                )
            }
            builder.addAction(
                toggleIcon,
                toggleLabel,
                servicePending(context, 11, ACTION_TOGGLE)
            )
            if (BackgroundAudioController.hasTrackNavigation) {
                builder.addAction(
                    android.R.drawable.ic_media_next,
                    "Next",
                    servicePending(context, 12, ACTION_NEXT)
                )
            }
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop",
                servicePending(context, 13, ACTION_STOP)
            )
            return builder.build()
        }
    }
}
