package com.stash.core.data.listenbrainz

import kotlinx.coroutines.flow.Flow

expect class ListenBrainzPreference {
    val token: Flow<String?>
    val connectedAtMs: Flow<Long?>
    val nowPlayingEnabled: Flow<Boolean>

    suspend fun tokenNow(): String?
    suspend fun connectedAtNow(): Long?
    suspend fun nowPlayingEnabledNow(): Boolean

    suspend fun connect(token: String, nowMs: Long)
    suspend fun setNowPlayingEnabled(enabled: Boolean)
    suspend fun clear()
}
