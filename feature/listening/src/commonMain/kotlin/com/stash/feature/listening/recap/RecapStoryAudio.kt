package com.stash.feature.listening.recap

import com.stash.core.model.Track

/**
 * The story's music as the Recap screen uses it: begin on open, a song per
 * card, hold-to-pause, end on close AND on dispose.
 */
interface RecapStoryAudio {
    fun begin()
    fun play(track: Track)
    fun pause()
    fun resume()

    /** Closes the story's audio; [restoreMain] plays the main player again if it was playing. Idempotent. */
    fun end(restoreMain: Boolean = true)

    /** [end], returning once it's done (before "Play your top songs" sets its own queue). */
    suspend fun endAndWait(restoreMain: Boolean)
}
