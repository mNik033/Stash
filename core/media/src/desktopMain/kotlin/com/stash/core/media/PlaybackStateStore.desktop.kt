package com.stash.core.media

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.stash.core.common.platform.AppPaths
import com.stash.core.model.PlaybackSource
import com.stash.core.model.RepeatMode
import kotlinx.coroutines.flow.first
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
actual class PlaybackStateStore @Inject constructor(
    appPaths: AppPaths,
) {
    private val dataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = {
            File(appPaths.filesDir, "datastore/playback_state.preferences_pb").apply {
                parentFile?.mkdirs()
            }
        },
    )

    private object Keys {
        val TRACK_ID = longPreferencesKey("last_track_id")
        val POSITION_MS = longPreferencesKey("last_position_ms")
        val QUEUE_INDEX = intPreferencesKey("last_queue_index")
        val QUEUE_IDS = stringPreferencesKey("last_queue_ids")
        val IS_SHUFFLED = booleanPreferencesKey("last_is_shuffled")
        val REPEAT_MODE = stringPreferencesKey("last_repeat_mode")
        val SOURCE = stringPreferencesKey("last_source")
    }

    actual suspend fun savePosition(trackId: Long, positionMs: Long, queueIndex: Int) {
        dataStore.edit { prefs ->
            prefs[Keys.TRACK_ID] = trackId
            prefs[Keys.POSITION_MS] = positionMs
            prefs[Keys.QUEUE_INDEX] = queueIndex
        }
    }

    actual suspend fun saveQueue(
        trackIds: List<Long>,
        isShuffled: Boolean,
        repeatMode: RepeatMode,
        source: PlaybackSource,
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.QUEUE_IDS] = trackIds.joinToString(",")
            prefs[Keys.IS_SHUFFLED] = isShuffled
            prefs[Keys.REPEAT_MODE] = repeatMode.name
            prefs[Keys.SOURCE] = source.serialize()
        }
    }

    actual suspend fun getLastPlaybackState(): SavedPlaybackState? {
        val prefs = dataStore.data.first()
        val trackId = prefs[Keys.TRACK_ID] ?: return null
        val queueTrackIds = prefs[Keys.QUEUE_IDS]
            ?.split(",")
            ?.mapNotNull { it.toLongOrNull() }
            ?: emptyList()
        val repeatMode = prefs[Keys.REPEAT_MODE]
            ?.let { runCatching { RepeatMode.valueOf(it) }.getOrNull() }
            ?: RepeatMode.OFF
        val source = PlaybackSource.deserialize(prefs[Keys.SOURCE])
        return SavedPlaybackState(
            trackId = trackId,
            positionMs = prefs[Keys.POSITION_MS] ?: 0L,
            queueIndex = prefs[Keys.QUEUE_INDEX] ?: 0,
            queueTrackIds = queueTrackIds,
            isShuffled = prefs[Keys.IS_SHUFFLED] ?: false,
            repeatMode = repeatMode,
            source = source,
        )
    }

    actual suspend fun clear() {
        dataStore.edit { it.clear() }
    }
}
