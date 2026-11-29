package com.stash.core.data.sync

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.stash.core.common.platform.AppPaths
import com.stash.core.model.SyncMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class DesktopSyncSettings(
    val autoSyncEnabled: Boolean = false,
    val wifiOnly: Boolean = false,
    val syncHour: Int = 3,
    val syncMinute: Int = 0,
    val syncDays: Int = DayOfWeekSet.EVERY_DAY.bitmask,
    val spotifySyncMode: SyncMode = SyncMode.ACCUMULATE,
    val youtubeSyncMode: SyncMode = SyncMode.ACCUMULATE,
    val youtubeLikedStudioOnly: Boolean = false,
    val discoverAutoMixes: Boolean = true,
    val syncSpotifySavedAlbums: Boolean = true,
)

@Singleton
class DesktopSyncPreferences @Inject constructor(
    appPaths: AppPaths,
) : SpotifySyncModeProvider {
    private val dataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = {
            File(appPaths.filesDir, "datastore/desktop_sync_preferences.preferences_pb").apply {
                parentFile?.mkdirs()
            }
        },
    )

    private val autoSyncKey = booleanPreferencesKey("auto_sync_enabled")
    private val wifiOnlyKey = booleanPreferencesKey("wifi_only")
    private val syncHourKey = intPreferencesKey("sync_hour")
    private val syncMinuteKey = intPreferencesKey("sync_minute")
    private val syncDaysKey = intPreferencesKey("sync_days")
    private val spotifyModeKey = stringPreferencesKey("spotify_sync_mode")
    private val youtubeModeKey = stringPreferencesKey("youtube_sync_mode")
    private val ytStudioOnlyKey = booleanPreferencesKey("yt_liked_studio_only")
    private val discoverMixesKey = booleanPreferencesKey("discover_auto_mixes")
    private val spotifySavedAlbumsKey = booleanPreferencesKey("sync_spotify_saved_albums")

    val settings: Flow<DesktopSyncSettings> = dataStore.data.map { prefs ->
        DesktopSyncSettings(
            autoSyncEnabled = prefs[autoSyncKey] ?: false,
            wifiOnly = prefs[wifiOnlyKey] ?: false,
            syncHour = prefs[syncHourKey] ?: 3,
            syncMinute = prefs[syncMinuteKey] ?: 0,
            syncDays = prefs[syncDaysKey] ?: DayOfWeekSet.EVERY_DAY.bitmask,
            spotifySyncMode = prefs[spotifyModeKey]?.let { runCatching { SyncMode.valueOf(it) }.getOrNull() }
                ?: SyncMode.ACCUMULATE,
            youtubeSyncMode = prefs[youtubeModeKey]?.let { runCatching { SyncMode.valueOf(it) }.getOrNull() }
                ?: SyncMode.ACCUMULATE,
            youtubeLikedStudioOnly = prefs[ytStudioOnlyKey] ?: false,
            discoverAutoMixes = prefs[discoverMixesKey] ?: true,
            syncSpotifySavedAlbums = prefs[spotifySavedAlbumsKey] ?: true,
        )
    }

    override val spotifySyncMode: Flow<SyncMode> = settings.map { it.spotifySyncMode }

    suspend fun current(): DesktopSyncSettings = settings.first()

    suspend fun setAutoSyncEnabled(enabled: Boolean) {
        dataStore.edit { it[autoSyncKey] = enabled }
    }

    suspend fun setWifiOnly(enabled: Boolean) {
        dataStore.edit { it[wifiOnlyKey] = enabled }
    }

    suspend fun setSyncTime(hour: Int, minute: Int) {
        dataStore.edit {
            it[syncHourKey] = hour.coerceIn(0, 23)
            it[syncMinuteKey] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setSyncDays(bitmask: Int) {
        dataStore.edit { it[syncDaysKey] = bitmask }
    }

    suspend fun setSpotifySyncMode(mode: SyncMode) {
        dataStore.edit { it[spotifyModeKey] = mode.name }
    }

    suspend fun setYoutubeSyncMode(mode: SyncMode) {
        dataStore.edit { it[youtubeModeKey] = mode.name }
    }

    suspend fun setYoutubeLikedStudioOnly(enabled: Boolean) {
        dataStore.edit { it[ytStudioOnlyKey] = enabled }
    }

    suspend fun setDiscoverAutoMixes(enabled: Boolean) {
        dataStore.edit { it[discoverMixesKey] = enabled }
    }

    suspend fun setSyncSpotifySavedAlbums(enabled: Boolean) {
        dataStore.edit { it[spotifySavedAlbumsKey] = enabled }
    }
}
