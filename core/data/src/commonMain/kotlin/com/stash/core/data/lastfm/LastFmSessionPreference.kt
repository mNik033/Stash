package com.stash.core.data.lastfm

import kotlinx.coroutines.flow.Flow

/** Persistent (username, sessionKey) pair from a successful Last.fm auth. */
data class LastFmSession(
    val username: String,
    val sessionKey: String,
)

expect class LastFmSessionPreference {
    val session: Flow<LastFmSession?>
    val bannerDismissed: Flow<Boolean>
    val firstArtistOnly: Flow<Boolean>

    suspend fun save(session: LastFmSession)
    suspend fun clear()
    suspend fun setBannerDismissed(dismissed: Boolean)
    suspend fun setFirstArtistOnly(enabled: Boolean)
}
