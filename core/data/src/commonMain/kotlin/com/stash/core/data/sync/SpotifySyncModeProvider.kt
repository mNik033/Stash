package com.stash.core.data.sync

import com.stash.core.model.SyncMode
import kotlinx.coroutines.flow.Flow

/**
 * Exposes Spotify's configured sync mode (`ACCUMULATE` vs `REFRESH`) across platforms.
 */
interface SpotifySyncModeProvider {
    val spotifySyncMode: Flow<SyncMode>
}
