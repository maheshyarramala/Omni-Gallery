package com.example.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.concurrent.Executors

enum class SubtitleColorOption(val label: String, val argb: Int) {
    WHITE("White", 0xFFFFFFFF.toInt()),
    YELLOW("Yellow", 0xFFFFEB3B.toInt()),
    CYAN("Cyan", 0xFF80DEEA.toInt()),
    GREEN("Green", 0xFFA5D6A7.toInt())
}

enum class SubtitleBgStyle(val label: String) {
    BOX("Box"),
    SHADOW("Shadow"),
    CLEAR("Clear")
}

data class VideoPlayerPrefs(
    val autoPlayNext: Boolean = true,
    val backgroundAudio: Boolean = false,
    val subtitleScale: Float = 1.0f,
    val subtitleColor: SubtitleColorOption = SubtitleColorOption.WHITE,
    val subtitleBgStyle: SubtitleBgStyle = SubtitleBgStyle.BOX
)

/**
 * Lightweight local store for video playback preferences and per-video resume positions.
 * Uses an in-memory LRU map synced to SharedPreferences asynchronously on a background thread
 * so pause/switch/PiP operations never block the UI thread with JSON serialization.
 */
class VideoPlaybackStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val positionsVersion: StateFlow<Int> get() = _positionsVersion.asStateFlow()

    init {
        ensureLoaded()
    }

    private fun ensureLoaded() {
        synchronized(cacheLock) {
            if (isLoaded) return
            val map = LinkedHashMap<Long, Long>()
            val raw = prefs.getString(KEY_POSITIONS, null)
            if (!raw.isNullOrBlank()) {
                runCatching {
                    val json = JSONObject(raw)
                    val keys = json.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val id = k.toLongOrNull() ?: continue
                        val pos = json.optLong(k, 0L)
                        if (pos > 0L) map[id] = pos
                    }
                }
            }
            cachedPositions = map
            isLoaded = true
        }
    }

    private fun persistSnapshotAsync() {
        val snapshotJson = synchronized(cacheLock) {
            val json = JSONObject()
            for ((k, v) in cachedPositions) {
                json.put(k.toString(), v)
            }
            json.toString()
        }
        ioExecutor.execute {
            runCatching {
                prefs.edit().putString(KEY_POSITIONS, snapshotJson).apply()
            }
        }
        _positionsVersion.value = _positionsVersion.value + 1
    }

    fun loadPrefs(): VideoPlayerPrefs {
        val color = runCatching {
            SubtitleColorOption.valueOf(prefs.getString(KEY_SUB_COLOR, "") ?: "")
        }.getOrDefault(SubtitleColorOption.WHITE)
        val bg = runCatching {
            SubtitleBgStyle.valueOf(prefs.getString(KEY_SUB_BG, "") ?: "")
        }.getOrDefault(SubtitleBgStyle.BOX)
        return VideoPlayerPrefs(
            autoPlayNext = prefs.getBoolean(KEY_AUTO_PLAY_NEXT, true),
            backgroundAudio = prefs.getBoolean(KEY_BG_AUDIO, false),
            subtitleScale = prefs.getFloat(KEY_SUB_SCALE, 1.0f).coerceIn(0.6f, 1.8f),
            subtitleColor = color,
            subtitleBgStyle = bg
        )
    }

    fun savePrefs(value: VideoPlayerPrefs) {
        prefs.edit()
            .putBoolean(KEY_AUTO_PLAY_NEXT, value.autoPlayNext)
            .putBoolean(KEY_BG_AUDIO, value.backgroundAudio)
            .putFloat(KEY_SUB_SCALE, value.subtitleScale.coerceIn(0.6f, 1.8f))
            .putString(KEY_SUB_COLOR, value.subtitleColor.name)
            .putString(KEY_SUB_BG, value.subtitleBgStyle.name)
            .apply()
    }

    fun getResumePosition(mediaId: Long): Long {
        ensureLoaded()
        return synchronized(cacheLock) {
            cachedPositions[mediaId]?.coerceAtLeast(0L) ?: 0L
        }
    }

    fun getResumePositionsSnapshot(): Map<Long, Long> {
        ensureLoaded()
        return synchronized(cacheLock) {
            HashMap(cachedPositions)
        }
    }

    fun saveResumePosition(mediaId: Long, positionMs: Long, durationMs: Long) {
        // Only persist resume positions for videos longer than 30s, and clear near the end.
        if (durationMs < MIN_DURATION_FOR_RESUME_MS) return
        ensureLoaded()
        val shouldClear = positionMs < MIN_SAVE_POSITION_MS || positionMs > durationMs - END_CLEAR_THRESHOLD_MS
        val changed = synchronized(cacheLock) {
            if (shouldClear) {
                cachedPositions.remove(mediaId) != null
            } else {
                // Re-insert to keep recency ordering.
                cachedPositions.remove(mediaId)
                cachedPositions[mediaId] = positionMs
                while (cachedPositions.size > MAX_SAVED_POSITIONS) {
                    val oldestKey = cachedPositions.keys.firstOrNull() ?: break
                    cachedPositions.remove(oldestKey)
                }
                true
            }
        }
        if (changed) {
            persistSnapshotAsync()
        }
    }

    fun clearResumePosition(mediaId: Long) {
        ensureLoaded()
        val removed = synchronized(cacheLock) {
            cachedPositions.remove(mediaId) != null
        }
        if (removed) {
            persistSnapshotAsync()
        }
    }

    fun removeResumePositions(mediaIds: Collection<Long>) {
        if (mediaIds.isEmpty()) return
        ensureLoaded()
        val changed = synchronized(cacheLock) {
            var anyRemoved = false
            for (id in mediaIds) {
                if (cachedPositions.remove(id) != null) anyRemoved = true
            }
            anyRemoved
        }
        if (changed) {
            persistSnapshotAsync()
        }
    }

    fun pruneMissingIds(validIds: Set<Long>) {
        if (validIds.isEmpty()) return
        ensureLoaded()
        val changed = synchronized(cacheLock) {
            val iter = cachedPositions.keys.iterator()
            var anyRemoved = false
            while (iter.hasNext()) {
                if (iter.next() !in validIds) {
                    iter.remove()
                    anyRemoved = true
                }
            }
            anyRemoved
        }
        if (changed) {
            persistSnapshotAsync()
        }
    }

    companion object {
        private const val PREFS_NAME = "omni_video_playback"
        private const val KEY_AUTO_PLAY_NEXT = "auto_play_next"
        private const val KEY_BG_AUDIO = "background_audio"
        private const val KEY_SUB_SCALE = "subtitle_scale"
        private const val KEY_SUB_COLOR = "subtitle_color"
        private const val KEY_SUB_BG = "subtitle_bg_style"
        private const val KEY_POSITIONS = "resume_positions_json"

        const val MIN_DURATION_FOR_RESUME_MS = 30_000L
        const val MIN_SAVE_POSITION_MS = 5_000L
        const val END_CLEAR_THRESHOLD_MS = 10_000L
        private const val MAX_SAVED_POSITIONS = 250

        private val cacheLock = Any()
        private var isLoaded = false
        private var cachedPositions: LinkedHashMap<Long, Long> = LinkedHashMap()
        private val _positionsVersion = MutableStateFlow(0)
        private val ioExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "omni-playback-store").apply { isDaemon = true }
        }
    }
}
