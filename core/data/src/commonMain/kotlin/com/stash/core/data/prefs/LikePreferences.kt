package com.stash.core.data.prefs

import kotlinx.coroutines.flow.Flow

expect class LikePreferences {
    val heartDefaultStash: Flow<Boolean>
    val heartDefaultSpotify: Flow<Boolean>
    val heartDefaultYtMusic: Flow<Boolean>
    val mirrorLikesSpotify: Flow<Boolean>
    val mirrorLikesYtMusic: Flow<Boolean>
    val mirrorLikesLastFm: Flow<Boolean>

    suspend fun heartDefaultStashNow(): Boolean
    suspend fun heartDefaultSpotifyNow(): Boolean
    suspend fun heartDefaultYtMusicNow(): Boolean
    suspend fun mirrorLikesSpotifyNow(): Boolean
    suspend fun mirrorLikesYtMusicNow(): Boolean
    suspend fun mirrorLikesLastFmNow(): Boolean

    suspend fun setHeartDefaultStash(value: Boolean)
    suspend fun setHeartDefaultSpotify(value: Boolean)
    suspend fun setHeartDefaultYtMusic(value: Boolean)
    suspend fun setMirrorLikesSpotify(value: Boolean)
    suspend fun setMirrorLikesYtMusic(value: Boolean)
    suspend fun setMirrorLikesLastFm(value: Boolean)
}
