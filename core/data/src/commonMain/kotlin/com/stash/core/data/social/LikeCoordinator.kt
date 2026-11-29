package com.stash.core.data.social

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.flowOf

/**
 * Single entry point for the heart button.
 */
interface LikeCoordinator {
    /** A service no longer takes this phone's sign-in (once per service per session). The app says so in a toast. */
    val mirrorFailures: SharedFlow<Destination>

    /**
     * Toggle the heart for [trackId]. [trackId] must be a real Room PK.
     */
    suspend fun setLiked(trackId: Long, liked: Boolean)

    /** Mirror only without toggling local state. */
    suspend fun mirrorOnly(trackId: Long, liked: Boolean)

    /** Current mirroring state for [destination]. */
    fun status(destination: Destination): Flow<LikeMirrorStatus> = flowOf(LikeMirrorStatus.UP_TO_DATE)

    /** Retry any pending or held-back mirror writes for [destination]. */
    suspend fun retry(destination: Destination) = Unit

    companion object {
        const val SAFETY_NET_DELAY_MS = 10 * 60 * 1_000L
        const val IN_PROCESS_MAX_GROUPS = 20
        const val MAX_BACKOFF_MS = 5 * 60 * 1_000L
    }
}
