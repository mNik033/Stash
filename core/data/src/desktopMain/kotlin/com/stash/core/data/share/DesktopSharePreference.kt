package com.stash.core.data.share

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.stash.core.common.platform.AppPaths
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DesktopSharePreference @Inject constructor(
    appPaths: AppPaths,
) : SharePreference {

    private val dataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = {
            File(appPaths.filesDir, "datastore/share_preference.preferences_pb").apply {
                parentFile?.mkdirs()
            }
        },
    )

    private val nameKey = stringPreferencesKey("display_name")
    private val guestsAddKey = booleanPreferencesKey("listen_guests_add")
    private val tuneInNameSeenKey = booleanPreferencesKey("session_name_seen")
    private val autoAcceptKey = booleanPreferencesKey("station_auto_accept")

    override val guestsAdd: Flow<Boolean> = dataStore.data.map { it[guestsAddKey] ?: true }.catch { emit(true) }
    override suspend fun guestsAddNow(): Boolean = runCatching { guestsAdd.first() }.getOrDefault(true)
    override suspend fun setGuestsAdd(on: Boolean) {
        dataStore.edit { it[guestsAddKey] = on }
    }

    override val autoAccept: Flow<Boolean> = dataStore.data.map { it[autoAcceptKey] ?: false }.catch { emit(false) }
    override suspend fun autoAcceptNow(): Boolean = runCatching { autoAccept.first() }.getOrDefault(false)
    override suspend fun setAutoAccept(on: Boolean) {
        dataStore.edit { it[autoAcceptKey] = on }
    }

    override suspend fun tuneInNameSeen(): Boolean =
        runCatching { dataStore.data.map { it[tuneInNameSeenKey] ?: false }.first() }.getOrDefault(true)

    override suspend fun setTuneInNameSeen() {
        dataStore.edit { it[tuneInNameSeenKey] = true }
    }

    override suspend fun displayName(): String? =
        runCatching { dataStore.data.map { it[nameKey] }.first() }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }

    override suspend fun setDisplayName(name: String?) {
        dataStore.edit {
            if (name.isNullOrBlank()) {
                it.remove(nameKey)
            } else {
                it[nameKey] = name.trim().take(40)
            }
        }
    }
}
