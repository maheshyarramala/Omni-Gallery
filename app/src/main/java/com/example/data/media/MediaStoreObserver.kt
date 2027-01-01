package com.example.data.media

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pure debounce helper so rapid bursts of MediaStore change notifications
 * coalesce into a single rescan call.
 */
class DebouncedActionTrigger(
    private val scope: CoroutineScope,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
    private val action: () -> Unit
) {
    private var pendingJob: Job? = null

    fun trigger() {
        pendingJob?.cancel()
        pendingJob = scope.launch {
            delay(debounceMs)
            action()
        }
    }

    fun cancel() {
        pendingJob?.cancel()
        pendingJob = null
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MS = 1500L
    }
}

/**
 * Watches Android MediaStore image and video collections and triggers a
 * debounced rescan when new photos or videos are added, modified, or deleted.
 */
class MediaStoreObserver(
    private val context: Context,
    scope: CoroutineScope,
    debounceMs: Long = DebouncedActionTrigger.DEFAULT_DEBOUNCE_MS,
    private val onMediaChanged: () -> Unit
) {
    private val trigger = DebouncedActionTrigger(scope, debounceMs, onMediaChanged)
    private var isRegistered = false

    private val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            onChange(selfChange, null)
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            trigger.trigger()
        }
    }

    fun register() {
        if (isRegistered) return
        val resolver = context.contentResolver
        runCatching {
            resolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                contentObserver
            )
            resolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                true,
                contentObserver
            )
            isRegistered = true
        }
    }

    fun unregister() {
        if (!isRegistered) return
        trigger.cancel()
        runCatching {
            context.contentResolver.unregisterContentObserver(contentObserver)
        }
        isRegistered = false
    }
}
