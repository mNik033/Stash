package com.stash.feature.sync.components

import androidx.compose.runtime.Composable
import com.stash.core.data.sync.SyncPhase

/** Human-readable label for the current sync phase. */
@Composable
internal fun syncPhaseText(phase: SyncPhase): String = phaseLabel(phase)

/** Human-readable label for the current sync phase. */
internal fun phaseLabel(phase: SyncPhase): String = when (phase) {
    is SyncPhase.ContinuingShortly -> "Continuing shortly..."
    is SyncPhase.WaitingForNetwork -> "Waiting for network..."
    is SyncPhase.Authenticating -> "Authenticating..."
    is SyncPhase.FetchingPlaylists -> {
        if (phase.playlistsFetched > 0) {
            "Fetched ${phase.playlistsFetched} playlist${if (phase.playlistsFetched != 1) "s" else ""}..."
        } else {
            "Fetching playlists..."
        }
    }
    is SyncPhase.Diffing -> {
        if (phase.totalPlaylists > 0) {
            "Comparing changes (${phase.playlistsDiffed}/${phase.totalPlaylists})..."
        } else {
            "Comparing changes..."
        }
    }
    is SyncPhase.VerifyingLibrary -> "Checking your library (${phase.step}/${phase.total})..."
    is SyncPhase.Downloading ->
        if (phase.deferred > 0) {
            "Downloading ${phase.downloaded}/${phase.total} · ${phase.deferred} waiting..."
        } else {
            "Downloading ${phase.downloaded}/${phase.total}..."
        }
    is SyncPhase.Finalizing -> "Finalizing..."
    is SyncPhase.Completed -> "Complete"
    is SyncPhase.Error -> "Error"
    else -> "Syncing..."
}
