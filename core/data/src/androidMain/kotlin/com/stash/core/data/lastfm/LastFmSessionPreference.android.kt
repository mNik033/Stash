package com.stash.core.data.lastfm

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.stash.core.auth.crypto.EncryptionManager
import com.stash.core.auth.crypto.NoOpEncryptionManager
import com.stash.core.auth.crypto.decryptString
import com.stash.core.auth.crypto.encryptString
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.lastFmDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lastfm_session",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

@Singleton
actual class LastFmSessionPreference @Inject constructor(
    @ApplicationContext private val context: Context,
    private val encryption: EncryptionManager,
) {
    /** Secondary constructor for testing */
    constructor(context: Context) : this(context, NoOpEncryptionManager)

    private val usernameKey = stringPreferencesKey("username")
    private val sessionKeyKey = stringPreferencesKey("session_key")
    private val bannerDismissedKey = booleanPreferencesKey("home_banner_dismissed")
    private val firstArtistOnlyKey = booleanPreferencesKey("scrobble_first_artist_only")

    actual val session: Flow<LastFmSession?> = context.lastFmDataStore.data.map { prefs ->
        val u = prefs[usernameKey]
        val rawKey = prefs[sessionKeyKey]
        val k = rawKey?.let { encryption.decryptString(it) }
        if (u.isNullOrBlank() || k.isNullOrBlank()) null else LastFmSession(u, k)
    }

    actual val bannerDismissed: Flow<Boolean> = context.lastFmDataStore.data.map { prefs ->
        prefs[bannerDismissedKey] ?: false
    }

    actual suspend fun save(session: LastFmSession) {
        val encryptedKey = encryption.encryptString(session.sessionKey)
        context.lastFmDataStore.edit {
            it[usernameKey] = session.username
            it[sessionKeyKey] = encryptedKey
        }
    }

    actual suspend fun clear() {
        runCatching { com.stash.core.data.lastfm.recap.LastFmRecapStore.clearUsers(context.filesDir) }
        context.lastFmDataStore.edit {
            it.remove(usernameKey)
            it.remove(sessionKeyKey)
            it.remove(bannerDismissedKey)
        }
    }

    actual suspend fun setBannerDismissed(dismissed: Boolean) {
        context.lastFmDataStore.edit { it[bannerDismissedKey] = dismissed }
    }

    actual val firstArtistOnly: Flow<Boolean> = context.lastFmDataStore.data.map { prefs ->
        prefs[firstArtistOnlyKey] ?: false
    }

    actual suspend fun setFirstArtistOnly(enabled: Boolean) {
        context.lastFmDataStore.edit { it[firstArtistOnlyKey] = enabled }
    }
}
