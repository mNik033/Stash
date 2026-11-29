package com.stash.core.auth.store

import com.stash.core.auth.model.ServiceToken
import com.stash.core.auth.model.UserInfo
import com.stash.core.auth.spotify.SpotifyProfile
import kotlinx.coroutines.flow.Flow

/** The stored Spotify sign-in and whose account it is, both from one read of the store. */
data class StoredSpotifySignIn(
    /** Null when signed out. */
    val token: ServiceToken?,
    /** Null when it isn't known: signed out, or signed in before Stash recorded it. */
    val account: SpotifyProfile?,
)

/**
 * Platform abstraction for storing encrypted service credentials.
 */
interface TokenStore {
    val spotifyToken: Flow<ServiceToken?>
    val spotifyUser: Flow<UserInfo?>
    suspend fun saveSpotifyToken(token: ServiceToken, user: UserInfo? = null)
    suspend fun saveRefreshedSpotifyToken(spDcCookie: String, refreshed: ServiceToken): Boolean = false
    suspend fun readSpotifySignIn(): StoredSpotifySignIn = StoredSpotifySignIn(token = null, account = null)
    suspend fun saveSpotifyConnection(token: ServiceToken, user: UserInfo, account: SpotifyProfile?) {
        saveSpotifyToken(token, user)
    }
    suspend fun saveSpotifyAccountFor(spDcCookie: String, account: SpotifyProfile): Boolean = false
    suspend fun clearSpotify()

    suspend fun readSpotifyExtraSignIn(rowId: Long): StoredSpotifySignIn = StoredSpotifySignIn(token = null, account = null)
    suspend fun saveSpotifyExtra(rowId: Long, token: ServiceToken, account: SpotifyProfile) {}
    suspend fun saveRefreshedSpotifyExtraToken(rowId: Long, spDcCookie: String, refreshed: ServiceToken): Boolean = false
    suspend fun clearSpotifyExtra(rowId: Long) {}
    suspend fun spotifyExtraRowIds(): Set<Long> = emptySet()

    val youTubeToken: Flow<ServiceToken?>
    val youTubeUser: Flow<UserInfo?>
    suspend fun saveYouTubeToken(token: ServiceToken, user: UserInfo? = null)
    suspend fun clearYouTube()

    val discordToken: Flow<ServiceToken?>
    val discordUser: Flow<UserInfo?>
    suspend fun saveDiscordToken(token: ServiceToken, user: UserInfo? = null)
    suspend fun clearDiscord()

    suspend fun getCloudToken(accountKey: String): ServiceToken?
    suspend fun saveCloudToken(accountKey: String, token: ServiceToken)
    suspend fun clearCloudToken(accountKey: String)

    val soundCloudSession: Flow<com.stash.core.auth.soundcloud.SoundCloudSession?>
    suspend fun saveSoundCloudSession(session: com.stash.core.auth.soundcloud.SoundCloudSession)
    suspend fun clearSoundCloud()
}
