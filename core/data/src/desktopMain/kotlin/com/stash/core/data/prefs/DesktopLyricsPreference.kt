package com.stash.core.data.prefs

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.stash.core.common.platform.AppPaths
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DesktopLyricsPreference @Inject constructor(
    appPaths: AppPaths,
) : LyricsPreference {

    private val dataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = {
            File(appPaths.filesDir, "datastore/lyrics_preference.preferences_pb").apply {
                parentFile?.mkdirs()
            }
        },
    )

    private val liveBarKey = booleanPreferencesKey("live_bar_enabled")
    private val sourceKey = stringPreferencesKey("lyrics_source_preference")
    private val bulkFetchCursorKey = longPreferencesKey("bulk_fetch_cursor")
    private val ttmlUpgradeCursorKey = longPreferencesKey("ttml_upgrade_cursor")
    private val recheckCursorKey = longPreferencesKey("library_recheck_cursor")
    private val recheckFinishedAtKey = longPreferencesKey("library_recheck_finished_at")

    override val liveBarEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[liveBarKey] ?: false
    }

    override suspend fun setLiveBarEnabled(value: Boolean) {
        dataStore.edit { it[liveBarKey] = value }
    }

    override val sourcePreference: Flow<LyricsSourcePreference> = dataStore.data.map { prefs ->
        prefs[sourceKey]?.let { stored ->
            runCatching { LyricsSourcePreference.valueOf(stored) }.getOrNull()
        } ?: LyricsSourcePreference.APPLE_MUSIC
    }

    override suspend fun setSourcePreference(value: LyricsSourcePreference) {
        dataStore.edit { it[sourceKey] = value.name }
    }

    override fun outputOffsetMs(outputKey: String): Flow<Long> {
        val key = outputOffsetKey(outputKey)
        return dataStore.data.map { it[key] ?: 0L }.distinctUntilChanged()
    }

    override suspend fun setOutputOffsetMs(outputKey: String, offsetMs: Long) {
        val key = outputOffsetKey(outputKey)
        dataStore.edit { prefs ->
            if (offsetMs == 0L) {
                prefs.remove(key)
            } else {
                prefs[key] = offsetMs
            }
        }
    }

    private fun outputOffsetKey(outputKey: String) = longPreferencesKey("output_offset_ms:$outputKey")

    override val bulkFetchCursor: Flow<Long> = dataStore.data.map { it[bulkFetchCursorKey] ?: 0L }

    override suspend fun setBulkFetchCursor(trackId: Long) {
        dataStore.edit { it[bulkFetchCursorKey] = trackId }
    }

    override val ttmlUpgradeCursor: Flow<Long> = dataStore.data.map { it[ttmlUpgradeCursorKey] ?: 0L }

    override suspend fun setTtmlUpgradeCursor(trackId: Long) {
        dataStore.edit { it[ttmlUpgradeCursorKey] = trackId }
    }

    override val recheckCursor: Flow<Long> = dataStore.data.map { it[recheckCursorKey] ?: 0L }

    override suspend fun setRecheckCursor(trackId: Long) {
        dataStore.edit { it[recheckCursorKey] = trackId }
    }

    override val recheckFinishedAt: Flow<Long?> = dataStore.data.map { it[recheckFinishedAtKey] }

    override suspend fun finishRecheck(atMs: Long) {
        dataStore.edit {
            it.remove(recheckCursorKey)
            it[recheckFinishedAtKey] = atMs
        }
    }
}
