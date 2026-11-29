package com.stash.core.data.genre

/**
 * Platform hook that schedules or runs a background fetch of missing Last.fm artist genres.
 */
fun interface ArtistGenreRefreshTrigger {
    fun requestRefresh(unmeteredOnly: Boolean)
}
