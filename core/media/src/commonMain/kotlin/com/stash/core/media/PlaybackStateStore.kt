package com.stash.core.media

import com.stash.core.model.PlaybackSource
import com.stash.core.model.RepeatMode

data class SavedPlaybackState(
    val trackId: Long,
    val positionMs: Long,
    val queueIndex: Int,
    /**
     * The full playback queue as an ordered list of track ids, in the
     * player's window order (the order `getMediaItemAt` returns, which is
     * the original insertion order regardless of shuffle). Empty when no
     * queue has been persisted yet — callers fall back to a single-track
     * resume in that case.
     */
    val queueTrackIds: List<Long>,
    val isShuffled: Boolean,
    val repeatMode: RepeatMode,
    val source: PlaybackSource,
)

expect class PlaybackStateStore {
    suspend fun savePosition(trackId: Long, positionMs: Long, queueIndex: Int)

    suspend fun saveQueue(
        trackIds: List<Long>,
        isShuffled: Boolean,
        repeatMode: RepeatMode,
        source: PlaybackSource,
    )

    suspend fun getLastPlaybackState(): SavedPlaybackState?

    suspend fun clear()
}
