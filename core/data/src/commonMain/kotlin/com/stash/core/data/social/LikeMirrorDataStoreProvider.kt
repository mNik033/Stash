package com.stash.core.data.social

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences

/** Provides the single process-wide DataStore backing `LikeOutbox`, `LikeOwnership`, and `SpotifyLikedSongsFetch`. */
expect class LikeMirrorDataStoreProvider {
    val dataStore: DataStore<Preferences>
}
