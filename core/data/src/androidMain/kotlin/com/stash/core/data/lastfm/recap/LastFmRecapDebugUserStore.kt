package com.stash.core.data.lastfm.recap

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.lastFmRecapDebugStore: DataStore<Preferences> by preferencesDataStore(
    name = "lastfm_recap_debug",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * The debug override's storage: its own small DataStore, written only by the debug-only adb
 * receiver (app/src/debug DebugLastFmRecapUser). Holds a public username, never a session key.
 */
@Singleton
class LastFmRecapDebugUserStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : LastFmRecapDebugUser {
    private val key = stringPreferencesKey("username")

    override val username: Flow<String?> =
        context.lastFmRecapDebugStore.data.map { prefs -> prefs[key]?.trim()?.takeIf { it.isNotEmpty() } }

    /** Sets (or, with blank, clears) the test username. */
    suspend fun set(username: String?) {
        context.lastFmRecapDebugStore.edit { prefs ->
            val clean = username?.trim().orEmpty()
            if (clean.isEmpty()) prefs.remove(key) else prefs[key] = clean
        }
    }
}
