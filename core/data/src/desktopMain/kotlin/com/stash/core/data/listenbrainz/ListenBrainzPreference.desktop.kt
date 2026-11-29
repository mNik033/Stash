package com.stash.core.data.listenbrainz

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.stash.core.auth.crypto.EncryptionManager
import com.stash.core.auth.crypto.decryptString
import com.stash.core.auth.crypto.encryptString
import com.stash.core.common.platform.AppPaths
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
actual class ListenBrainzPreference @Inject constructor(
    appPaths: AppPaths,
    private val encryption: EncryptionManager,
) {
    private val dataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = {
            File(appPaths.filesDir, "datastore/listenbrainz.preferences_pb").apply {
                parentFile?.mkdirs()
            }
        },
    )

    private val tokenKey = stringPreferencesKey("user_token")
    private val connectedAtKey = longPreferencesKey("connected_at_ms")
    private val nowPlayingKey = stringPreferencesKey("now_playing_enabled")

    actual val token: Flow<String?> = dataStore.data.map { prefs ->
        prefs[tokenKey]?.takeIf { it.isNotBlank() }?.let { encryption.decryptString(it) }
    }

    actual val connectedAtMs: Flow<Long?> = dataStore.data.map { prefs ->
        prefs[connectedAtKey]
    }

    actual val nowPlayingEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[nowPlayingKey] != "false"
    }

    actual suspend fun tokenNow(): String? = runCatching { token.first() }.getOrNull()

    actual suspend fun connectedAtNow(): Long? = runCatching { connectedAtMs.first() }.getOrNull()

    actual suspend fun nowPlayingEnabledNow(): Boolean =
        runCatching { nowPlayingEnabled.first() }.getOrDefault(true)

    actual suspend fun connect(token: String, nowMs: Long) {
        val trimmed = token.trim()
        val encrypted = encryption.encryptString(trimmed)
        dataStore.edit { prefs ->
            val existing = prefs[tokenKey]?.let { encryption.decryptString(it) }
            prefs[tokenKey] = encrypted
            if (existing != trimmed || prefs[connectedAtKey] == null) {
                prefs[connectedAtKey] = nowMs
            }
        }
    }

    actual suspend fun setNowPlayingEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[nowPlayingKey] = enabled.toString()
        }
    }

    actual suspend fun clear() {
        dataStore.edit { prefs ->
            prefs.remove(tokenKey)
            prefs.remove(connectedAtKey)
        }
    }
}
