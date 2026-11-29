package com.stash.core.media.computer

import com.stash.core.data.weblink.handoff.WireSong
import com.stash.core.model.PlaybackSource
import com.stash.core.model.PlayerState
import com.stash.core.model.RepeatMode
import com.stash.core.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/** What a computer was playing when this phone took the music back: [songs] from the playing one on, [positionMs] into it. */
data class ComputerQueue(val songs: List<WireSong>, val positionMs: Long, val repeat: RepeatMode, val from: String)

/** A linked computer as "Play on" lists it. [playing]: what it plays now, or null; [live] false: Stash isn't open there. */
data class ComputerOutput(val device: String, val name: String, val live: Boolean, val playing: String?)

/** KMP summary of an attached linked computer. */
data class AttachedComputer(val device: String, val name: String, val volume: Double?)

/** KMP contract for controlling Stash on a linked computer from Now Playing / CastViewModel. */
interface ComputerRemoteController {
    val attachedComputer: StateFlow<AttachedComputer?>
    val view: StateFlow<PlayerState?>
    val outputs: StateFlow<List<ComputerOutput>>
    val position: Flow<Long>

    fun pick(
        device: String,
        queue: List<Track>,
        index: Int,
        positionMs: Long,
        playing: Boolean,
        source: PlaybackSource,
    ): Boolean

    fun setVolume(volume: Float): Boolean
    fun isAttached(): Boolean
    fun leave(): ComputerQueue?

    object Unlinked : ComputerRemoteController {
        override val attachedComputer: StateFlow<AttachedComputer?> = MutableStateFlow(null)
        override val view: StateFlow<PlayerState?> = MutableStateFlow(null)
        override val outputs: StateFlow<List<ComputerOutput>> = MutableStateFlow(emptyList())
        override val position: Flow<Long> = emptyFlow()
        override fun pick(
            device: String,
            queue: List<Track>,
            index: Int,
            positionMs: Long,
            playing: Boolean,
            source: PlaybackSource,
        ): Boolean = false

        override fun setVolume(volume: Float): Boolean = false
        override fun isAttached(): Boolean = false
        override fun leave(): ComputerQueue? = null
    }
}
