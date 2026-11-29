package com.stash.feature.listening.recap

import com.stash.core.media.PlayerRepository
import com.stash.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Desktop implementation of [RecapStoryAudio].
 * Pauses main playback when a Recap story opens and restores it on close when requested,
 * keeping listening stats clean (story audio never replaces the user's queue).
 */
@Singleton
class DesktopRecapStoryAudio @Inject constructor(
    private val playerRepository: PlayerRepository,
) : RecapStoryAudio {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val order = Mutex()
    private var active = false
    private var mainWasPlaying = false

    private fun inOrder(block: suspend () -> Unit) {
        scope.launch { order.withLock { block() } }
    }

    override fun begin() = inOrder {
        if (active) return@inOrder
        active = true
        mainWasPlaying = playerRepository.playerState.value.isPlaying
        if (mainWasPlaying) {
            runCatching { playerRepository.pause() }
        }
    }

    override fun play(track: Track) {
        // Desktop does not maintain a second hidden mpv instance for story previews yet;
        // keeping main playback paused avoids polluting listening history or queue state.
    }

    override fun pause() = Unit
    override fun resume() = Unit

    override fun end(restoreMain: Boolean) = inOrder {
        finish(restoreMain)
    }

    override suspend fun endAndWait(restoreMain: Boolean) {
        order.withLock { finish(restoreMain) }
    }

    private suspend fun finish(restoreMain: Boolean) {
        if (!active) return
        val shouldRestore = restoreMain && mainWasPlaying
        active = false
        mainWasPlaying = false
        if (shouldRestore) {
            runCatching { playerRepository.play() }
        }
    }
}
