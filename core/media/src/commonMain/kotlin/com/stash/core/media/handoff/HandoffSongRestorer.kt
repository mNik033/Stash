package com.stash.core.media.handoff

import com.stash.core.data.weblink.handoff.WireSong
import com.stash.core.model.RepeatMode

/** KMP contract for restoring another device's songs into the local player. */
interface HandoffSongRestorer {
    suspend fun restoreSongs(
        songs: List<WireSong>,
        positionMs: Long,
        from: String,
        repeat: RepeatMode,
        onNote: (String) -> Unit,
    ): Any
}
