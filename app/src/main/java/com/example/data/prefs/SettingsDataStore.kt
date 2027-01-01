package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.galleryDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tagvault_preferences"
)

enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED }
enum class ThumbnailSize { SMALL, MEDIUM, LARGE }
enum class MediaSortOrder { NEWEST, OLDEST, NAME_ASC, NAME_DESC, SIZE_DESC }
enum class LockMethod { NONE, PIN, PATTERN, BIOMETRIC }
enum class AccentPreset(val displayName: String, val primaryHex: String) {
    OCEAN("Cobalt", "#4259E6"),
    PLUM("Iris", "#7C5CFA"),
    CRIMSON("Rose", "#D9466A"),
    AMBER("Amber", "#C98A2E"),
    EMERALD("Sage", "#149674"),
    SLATE("Graphite", "#526071")
}

data class GallerySettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColors: Boolean = false,
    val accentPreset: AccentPreset = AccentPreset.OCEAN,
    val gridColumns: Int = 3,
    val thumbnailSize: ThumbnailSize = ThumbnailSize.MEDIUM,
    val sortOrder: MediaSortOrder = MediaSortOrder.NEWEST,
    val groupByDate: Boolean = true,
    val showHiddenFolders: Boolean = false,
    val showVideosInMainGrid: Boolean = true,
    val videosListMode: Boolean = false,
    val stripExifOnShare: Boolean = false,
    val recycleBinEnabled: Boolean = true,
    val editorQuality: Int = 92,
    val editorFormat: String = "JPEG",
    val smartTagSuggestions: Boolean = true,
    val appLockEnabled: Boolean = false,
    val lockMethod: LockMethod = LockMethod.NONE,
    val lockSecretHash: String = "",
    val lockSalt: String = "",
    val biometricEnabled: Boolean = false,
    val lastScanTimestamp: Long = 0L
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLORS = booleanPreferencesKey("dynamic_colors")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")
        val THUMBNAIL_SIZE = stringPreferencesKey("thumbnail_size")
        val SORT_ORDER = stringPreferencesKey("sort_order")
        val GROUP_BY_DATE = booleanPreferencesKey("group_by_date")
        val SHOW_HIDDEN_FOLDERS = booleanPreferencesKey("show_hidden_folders")
        val SHOW_VIDEOS_IN_MAIN = booleanPreferencesKey("show_videos_in_main")
        val VIDEOS_LIST_MODE = booleanPreferencesKey("videos_list_mode")
        val STRIP_EXIF_ON_SHARE = booleanPreferencesKey("strip_exif_on_share")
        val RECYCLE_BIN_ENABLED = booleanPreferencesKey("recycle_bin_enabled")
        val EDITOR_QUALITY = intPreferencesKey("editor_quality")
        val EDITOR_FORMAT = stringPreferencesKey("editor_format")
        val SMART_TAG_SUGGESTIONS = booleanPreferencesKey("smart_tag_suggestions")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val LOCK_METHOD = stringPreferencesKey("lock_method")
        val LOCK_SECRET_HASH = stringPreferencesKey("lock_secret_hash")
        val LOCK_SALT = stringPreferencesKey("lock_salt")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val LAST_SCAN_TIMESTAMP = longPreferencesKey("last_scan_timestamp")
        val LAST_MEDIA_SIGNATURE = stringPreferencesKey("last_media_signature")
    }

    val settingsFlow: Flow<GallerySettings> = context.galleryDataStore.data.map { prefs ->
        GallerySettings(
            themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: "") }.getOrDefault(ThemeMode.SYSTEM),
            dynamicColors = prefs[Keys.DYNAMIC_COLORS] ?: false,
            accentPreset = runCatching { AccentPreset.valueOf(prefs[Keys.ACCENT_PRESET] ?: "") }.getOrDefault(AccentPreset.OCEAN),
            gridColumns = (prefs[Keys.GRID_COLUMNS] ?: 3).coerceIn(2, 6),
            thumbnailSize = runCatching { ThumbnailSize.valueOf(prefs[Keys.THUMBNAIL_SIZE] ?: "") }.getOrDefault(ThumbnailSize.MEDIUM),
            sortOrder = runCatching { MediaSortOrder.valueOf(prefs[Keys.SORT_ORDER] ?: "") }.getOrDefault(MediaSortOrder.NEWEST),
            groupByDate = prefs[Keys.GROUP_BY_DATE] ?: true,
            showHiddenFolders = prefs[Keys.SHOW_HIDDEN_FOLDERS] ?: false,
            showVideosInMainGrid = prefs[Keys.SHOW_VIDEOS_IN_MAIN] ?: true,
            videosListMode = prefs[Keys.VIDEOS_LIST_MODE] ?: false,
            stripExifOnShare = prefs[Keys.STRIP_EXIF_ON_SHARE] ?: false,
            recycleBinEnabled = prefs[Keys.RECYCLE_BIN_ENABLED] ?: true,
            editorQuality = (prefs[Keys.EDITOR_QUALITY] ?: 92).coerceIn(50, 100),
            editorFormat = prefs[Keys.EDITOR_FORMAT] ?: "JPEG",
            smartTagSuggestions = prefs[Keys.SMART_TAG_SUGGESTIONS] ?: true,
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            lockMethod = runCatching { LockMethod.valueOf(prefs[Keys.LOCK_METHOD] ?: "") }.getOrDefault(LockMethod.NONE),
            lockSecretHash = prefs[Keys.LOCK_SECRET_HASH] ?: "",
            lockSalt = prefs[Keys.LOCK_SALT] ?: "",
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            lastScanTimestamp = prefs[Keys.LAST_SCAN_TIMESTAMP] ?: 0L
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setDynamicColors(enabled: Boolean) = edit { it[Keys.DYNAMIC_COLORS] = enabled }
    suspend fun setAccentPreset(preset: AccentPreset) = edit { it[Keys.ACCENT_PRESET] = preset.name }
    suspend fun setGridColumns(columns: Int) = edit { it[Keys.GRID_COLUMNS] = columns.coerceIn(2, 6) }
    suspend fun setThumbnailSize(size: ThumbnailSize) = edit { it[Keys.THUMBNAIL_SIZE] = size.name }
    suspend fun setSortOrder(order: MediaSortOrder) = edit { it[Keys.SORT_ORDER] = order.name }
    suspend fun setGroupByDate(enabled: Boolean) = edit { it[Keys.GROUP_BY_DATE] = enabled }
    suspend fun setShowHiddenFolders(show: Boolean) = edit { it[Keys.SHOW_HIDDEN_FOLDERS] = show }
    suspend fun setShowVideosInMainGrid(show: Boolean) = edit { it[Keys.SHOW_VIDEOS_IN_MAIN] = show }
    suspend fun setVideosListMode(enabled: Boolean) = edit { it[Keys.VIDEOS_LIST_MODE] = enabled }
    suspend fun setStripExifOnShare(strip: Boolean) = edit { it[Keys.STRIP_EXIF_ON_SHARE] = strip }
    suspend fun setRecycleBinEnabled(enabled: Boolean) = edit { it[Keys.RECYCLE_BIN_ENABLED] = enabled }
    suspend fun setEditorQuality(quality: Int) = edit { it[Keys.EDITOR_QUALITY] = quality.coerceIn(50, 100) }
    suspend fun setEditorFormat(format: String) = edit { it[Keys.EDITOR_FORMAT] = format }
    suspend fun setSmartTagSuggestions(enabled: Boolean) = edit { it[Keys.SMART_TAG_SUGGESTIONS] = enabled }
    suspend fun setLastScanTimestamp(ts: Long) = edit { it[Keys.LAST_SCAN_TIMESTAMP] = ts }

    suspend fun getLastMediaSignature(): String =
        context.galleryDataStore.data.first()[Keys.LAST_MEDIA_SIGNATURE] ?: ""

    suspend fun setLastScanInfo(ts: Long, signature: String?) = edit {
        it[Keys.LAST_SCAN_TIMESTAMP] = ts
        if (signature != null) {
            it[Keys.LAST_MEDIA_SIGNATURE] = signature
        }
    }

    suspend fun setSecurityConfig(
        appLockEnabled: Boolean,
        lockMethod: LockMethod,
        secretHash: String,
        salt: String,
        biometricEnabled: Boolean
    ) = edit {
        it[Keys.APP_LOCK_ENABLED] = appLockEnabled
        it[Keys.LOCK_METHOD] = lockMethod.name
        it[Keys.LOCK_SECRET_HASH] = secretHash
        it[Keys.LOCK_SALT] = salt
        it[Keys.BIOMETRIC_ENABLED] = biometricEnabled
    }

    suspend fun setBiometricEnabled(enabled: Boolean) = edit {
        it[Keys.BIOMETRIC_ENABLED] = enabled
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.galleryDataStore.edit(block)
    }
}
