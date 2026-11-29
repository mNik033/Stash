package com.stash.core.data.community

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences

expect class CommunityDataStoreProvider {
    val dataStore: DataStore<Preferences>
}
