package com.stash.core.data.community

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.stash.core.common.platform.AppPaths
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
actual class CommunityDataStoreProvider @Inject constructor(
    appPaths: AppPaths,
) {
    actual val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = {
            File(appPaths.noBackupFilesDir, "datastore/community_preference.preferences_pb").apply {
                parentFile?.mkdirs()
            }
        },
    )
}
