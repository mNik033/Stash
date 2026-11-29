package com.stash.data.download.prefs

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.stash.core.common.platform.AppPaths
import com.stash.data.download.lossless.LosslessQualityTier
import com.stash.data.download.lossless.LosslessSourcePreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
actual class StreamingQualityPreferences @Inject constructor(
    appPaths: AppPaths,
    private val losslessPrefs: LosslessSourcePreferences,
) {
    private val dataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = {
            File(appPaths.filesDir, "datastore/streaming_quality_preferences.preferences_pb").apply {
                parentFile?.mkdirs()
            }
        },
    )

    private val wifiKey = stringPreferencesKey("streaming_wifi_tier")
    private val cellularKey = stringPreferencesKey("streaming_cellular_tier")
    private val saveDataKey = booleanPreferencesKey("streaming_save_data")
    private val preferTidalAacKey = booleanPreferencesKey("prefer_tidal_aac_streaming")
    private val preferCloudCopiesKey = booleanPreferencesKey("prefer_cloud_copies")

    actual val wifiTier: Flow<LosslessQualityTier> = dataStore.data.map { prefs ->
        prefs[wifiKey]?.let { runCatching { LosslessQualityTier.valueOf(it) }.getOrNull() }
            ?: LosslessQualityTier.HI_RES
    }

    actual val cellularTier: Flow<LosslessQualityTier> = dataStore.data.map { prefs ->
        prefs[cellularKey]?.let { runCatching { LosslessQualityTier.valueOf(it) }.getOrNull() }
            ?: LosslessQualityTier.CD
    }

    actual val saveData: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[saveDataKey] ?: false
    }

    actual val preferTidalAac: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[preferTidalAacKey] ?: false
    }

    actual val preferCloudCopies: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[preferCloudCopiesKey] ?: false
    }

    actual suspend fun wifiTierNow(): LosslessQualityTier = wifiTier.first()
    actual suspend fun cellularTierNow(): LosslessQualityTier = cellularTier.first()
    actual suspend fun saveDataNow(): Boolean = saveData.first()
    actual suspend fun preferTidalAacNow(): Boolean = preferTidalAac.first()
    actual suspend fun preferCloudCopiesNow(): Boolean = preferCloudCopies.first()

    actual suspend fun setWifiTier(tier: LosslessQualityTier) {
        dataStore.edit { it[wifiKey] = tier.name }
    }

    actual suspend fun setCellularTier(tier: LosslessQualityTier) {
        dataStore.edit { it[cellularKey] = tier.name }
    }

    actual suspend fun setSaveData(value: Boolean) {
        dataStore.edit { it[saveDataKey] = value }
    }

    actual suspend fun setPreferTidalAac(value: Boolean) {
        dataStore.edit { it[preferTidalAacKey] = value }
    }

    actual suspend fun setPreferCloudCopies(value: Boolean) {
        dataStore.edit { it[preferCloudCopiesKey] = value }
    }

    /**
     * One-shot migration mirroring Android: when no streaming Wi-Fi tier has been written yet,
     * seed it from the user's current download tier and leave cellular at its CD default.
     */
    suspend fun migrateIfNeeded() {
        val already = dataStore.data.first()[wifiKey] != null
        if (already) return
        val downloadTier = losslessPrefs.qualityTierNow()
        dataStore.edit { prefs ->
            prefs[wifiKey] = downloadTier.name
            if (prefs[cellularKey] == null) prefs[cellularKey] = LosslessQualityTier.CD.name
        }
    }
}
