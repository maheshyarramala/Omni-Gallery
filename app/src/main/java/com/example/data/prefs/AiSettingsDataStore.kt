package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aiDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "omni_ai_preferences"
)

data class AiSettings(
    val smartSearchEnabled: Boolean = true,
    val ocrEnabled: Boolean = true,
    val objectDetectionEnabled: Boolean = true,
    val autoApplyObjectTags: Boolean = false,
    val faceRecognitionOptIn: Boolean = false,
    val cleanerEnabled: Boolean = true,
    val requireChargingOrGoodBattery: Boolean = true,
    val isProcessingPaused: Boolean = false,
    val lastAiScanTimestamp: Long = 0L,
    val lastAiStatusMessage: String = "Idle"
)

class AiSettingsDataStore(private val context: Context) {

    private object Keys {
        val SMART_SEARCH = booleanPreferencesKey("ai_smart_search_enabled")
        val OCR = booleanPreferencesKey("ai_ocr_enabled")
        val OBJECT_DETECTION = booleanPreferencesKey("ai_object_detection_enabled")
        val AUTO_APPLY_TAGS = booleanPreferencesKey("ai_auto_apply_object_tags")
        val FACE_OPT_IN = booleanPreferencesKey("ai_face_recognition_opt_in")
        val CLEANER = booleanPreferencesKey("ai_cleaner_enabled")
        val BATTERY_AWARE = booleanPreferencesKey("ai_battery_aware")
        val PAUSED = booleanPreferencesKey("ai_processing_paused")
        val LAST_SCAN = longPreferencesKey("ai_last_scan_ts")
        val LAST_STATUS = stringPreferencesKey("ai_last_status")
    }

    val settingsFlow: Flow<AiSettings> = context.aiDataStore.data.map { p ->
        AiSettings(
            smartSearchEnabled = p[Keys.SMART_SEARCH] ?: true,
            ocrEnabled = p[Keys.OCR] ?: true,
            objectDetectionEnabled = p[Keys.OBJECT_DETECTION] ?: true,
            autoApplyObjectTags = p[Keys.AUTO_APPLY_TAGS] ?: false,
            // Explicit opt-in required before any face recognition or grouping runs.
            faceRecognitionOptIn = p[Keys.FACE_OPT_IN] ?: false,
            cleanerEnabled = p[Keys.CLEANER] ?: true,
            requireChargingOrGoodBattery = p[Keys.BATTERY_AWARE] ?: true,
            isProcessingPaused = p[Keys.PAUSED] ?: false,
            lastAiScanTimestamp = p[Keys.LAST_SCAN] ?: 0L,
            lastAiStatusMessage = p[Keys.LAST_STATUS] ?: "Idle"
        )
    }

    suspend fun setSmartSearchEnabled(v: Boolean) = edit { it[Keys.SMART_SEARCH] = v }
    suspend fun setOcrEnabled(v: Boolean) = edit { it[Keys.OCR] = v }
    suspend fun setObjectDetectionEnabled(v: Boolean) = edit { it[Keys.OBJECT_DETECTION] = v }
    suspend fun setAutoApplyObjectTags(v: Boolean) = edit { it[Keys.AUTO_APPLY_TAGS] = v }
    suspend fun setFaceRecognitionOptIn(v: Boolean) = edit { it[Keys.FACE_OPT_IN] = v }
    suspend fun setCleanerEnabled(v: Boolean) = edit { it[Keys.CLEANER] = v }
    suspend fun setBatteryAware(v: Boolean) = edit { it[Keys.BATTERY_AWARE] = v }
    suspend fun setPaused(v: Boolean) = edit { it[Keys.PAUSED] = v }
    suspend fun setLastScanInfo(ts: Long, message: String) = edit {
        it[Keys.LAST_SCAN] = ts
        it[Keys.LAST_STATUS] = message
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.aiDataStore.edit(block)
    }
}
