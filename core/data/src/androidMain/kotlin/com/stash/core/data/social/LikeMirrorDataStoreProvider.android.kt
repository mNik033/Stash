package com.stash.core.data.social

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

internal val Context.likeMirrorDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "like_mirror",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

@Singleton
actual class LikeMirrorDataStoreProvider @Inject constructor(
    @ApplicationContext context: Context,
) {
    actual val dataStore: DataStore<Preferences> = context.likeMirrorDataStore
}
