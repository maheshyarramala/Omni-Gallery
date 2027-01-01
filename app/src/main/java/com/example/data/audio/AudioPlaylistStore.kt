package com.example.data.audio

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Local offline playlist storage persisted asynchronously in SharedPreferences.
 */
class AudioPlaylistStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val playlists: StateFlow<List<AudioPlaylist>> get() = _playlists.asStateFlow()

    init {
        ensureLoaded()
    }

    private fun ensureLoaded() {
        synchronized(lock) {
            if (loaded) return
            val list = mutableListOf<AudioPlaylist>()
            val raw = prefs.getString(KEY_PLAYLISTS, null)
            if (!raw.isNullOrBlank()) {
                runCatching {
                    val arr = JSONArray(raw)
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                        val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                        val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        val idsArr = obj.optJSONArray("trackIds") ?: JSONArray()
                        val ids = ArrayList<Long>(idsArr.length())
                        for (j in 0 until idsArr.length()) {
                            ids.add(idsArr.optLong(j))
                        }
                        list.add(AudioPlaylist(id = id, name = name, trackIds = ids, createdAt = createdAt))
                    }
                }
            }
            _playlists.value = list
            loaded = true
        }
    }

    private fun commitAsync(next: List<AudioPlaylist>) {
        _playlists.value = next
        val jsonArr = JSONArray()
        for (p in next) {
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("name", p.name)
            obj.put("createdAt", p.createdAt)
            val ids = JSONArray()
            p.trackIds.forEach { ids.put(it) }
            obj.put("trackIds", ids)
            jsonArr.put(obj)
        }
        val payload = jsonArr.toString()
        ioExecutor.execute {
            runCatching { prefs.edit().putString(KEY_PLAYLISTS, payload).apply() }
        }
    }

    fun createPlaylist(name: String, initialTrackId: Long? = null): AudioPlaylist {
        ensureLoaded()
        val trimmed = name.trim().ifBlank { "New Playlist" }
        val created = AudioPlaylist(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            trackIds = if (initialTrackId != null) listOf(initialTrackId) else emptyList(),
            createdAt = System.currentTimeMillis()
        )
        synchronized(lock) {
            commitAsync(_playlists.value + created)
        }
        return created
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        ensureLoaded()
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        synchronized(lock) {
            commitAsync(_playlists.value.map {
                if (it.id == playlistId) it.copy(name = trimmed) else it
            })
        }
    }

    fun deletePlaylist(playlistId: String) {
        ensureLoaded()
        synchronized(lock) {
            commitAsync(_playlists.value.filterNot { it.id == playlistId })
        }
    }

    fun addTrackToPlaylist(playlistId: String, trackId: Long): Boolean {
        ensureLoaded()
        var added = false
        synchronized(lock) {
            val next = _playlists.value.map { p ->
                if (p.id == playlistId && trackId !in p.trackIds) {
                    added = true
                    p.copy(trackIds = p.trackIds + trackId)
                } else p
            }
            if (added) commitAsync(next)
        }
        return added
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: Long) {
        ensureLoaded()
        synchronized(lock) {
            commitAsync(_playlists.value.map { p ->
                if (p.id == playlistId) p.copy(trackIds = p.trackIds.filterNot { it == trackId }) else p
            })
        }
    }

    companion object {
        private const val PREFS_NAME = "omni_audio_playlists"
        private const val KEY_PLAYLISTS = "playlists_json"
        private val lock = Any()
        private var loaded = false
        private val _playlists = MutableStateFlow<List<AudioPlaylist>>(emptyList())
        private val ioExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "omni-audio-playlists").apply { isDaemon = true }
        }
    }
}
