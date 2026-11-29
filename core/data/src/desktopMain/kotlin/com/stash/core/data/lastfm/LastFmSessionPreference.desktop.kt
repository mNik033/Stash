package com.stash.core.data.lastfm

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.stash.core.auth.crypto.EncryptionManager
import com.stash.core.auth.crypto.decryptString
import com.stash.core.auth.crypto.encryptString
import com.stash.core.common.platform.AppPaths
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
actual class LastFmSessionPreference @Inject constructor(
    appPaths: AppPaths,
    private val encryption: EncryptionManager,
) {
    private val dataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = {
            File(appPaths.filesDir, "datastore/lastfm_session.preferences_pb").apply {
                parentFile?.mkdirs()
            }
        },
    )

    private val usernameKey = stringPreferencesKey("username")
    private val sessionKeyKey = stringPreferencesKey("session_key")
    private val bannerDismissedKey = booleanPreferencesKey("home_banner_dismissed")
    private val firstArtistOnlyKey = booleanPreferencesKey("scrobble_first_artist_only")

    actual val session: Flow<LastFmSession?> = dataStore.data.map { prefs ->
        val u = prefs[usernameKey]
        val rawKey = prefs[sessionKeyKey]
        val k = rawKey?.let { encryption.decryptString(it) }
        if (u.isNullOrBlank() || k.isNullOrBlank()) null else LastFmSession(u, k)
    }

    actual val bannerDismissed: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[bannerDismissedKey] ?: false
    }

    actual suspend fun save(session: LastFmSession) {
        val encryptedKey = encryption.encryptString(session.sessionKey)
        dataStore.edit {
            it[usernameKey] = session.username
            it[sessionKeyKey] = encryptedKey
        }
    }

    actual suspend fun clear() {
        dataStore.edit {
            it.remove(usernameKey)
            it.remove(sessionKeyKey)
            it.remove(bannerDismissedKey)
        }
    }

    actual suspend fun setBannerDismissed(dismissed: Boolean) {
        dataStore.edit { it[bannerDismissedKey] = dismissed }
    }

    actual val firstArtistOnly: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[firstArtistOnlyKey] ?: false
    }

    actual suspend fun setFirstArtistOnly(enabled: Boolean) {
        dataStore.edit { it[firstArtistOnlyKey] = enabled }
    }
}
