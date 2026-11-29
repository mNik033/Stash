package com.stash.core.data.share

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.stash.core.common.platform.AppPaths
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
