package com.stash.feature.sync

import androidx.lifecycle.ViewModel
import com.stash.core.data.mix.LastFmRecommendationState
import com.stash.core.data.sync.AuthExpiryState
import com.stash.core.data.sync.SyncLog
import com.stash.core.model.SyncMode
import kotlinx.coroutines.flow.StateFlow

/** What holds the queue back, as the Downloads row says it. */
enum class DownloadsHold { PAUSED, STORAGE_FULL, WAITING_FOR_WIFI, WAITING_FOR_CONNECTION }

data class DownloadsSummary(
    val downloading: Int = 0,
    val waiting: Int = 0,
    val failed: Int = 0,
    val progress: Float? = null,
    val hold: DownloadsHold? = null,
)

expect open class SyncViewModel : ViewModel {
    val downloadsSummary: StateFlow<DownloadsSummary>
    val uiState: StateFlow<SyncUiState>
    val blockedCount: StateFlow<Int>
    val failedDownloadsCount: StateFlow<Int>
    val undoCard: StateFlow<UndoCard?>
    val syncLogLines: StateFlow<List<SyncLog.Line>>
    val undoInProgress: StateFlow<Boolean>
    val undoResult: StateFlow<String?>
    val authExpiry: StateFlow<AuthExpiryState>
    val streamingEnabled: StateFlow<Boolean>
    val lastFmState: StateFlow<LastFmRecommendationState>

    fun syncLogAsText(): String
    fun onUndoLastSync()
    fun onUndoResultShown()
    fun setStreamingEnabled(enabled: Boolean)
    fun onSyncNow()
    fun onStopSync()
    fun onSetSyncTime(hour: Int, minute: Int)
    fun onToggleAutoSync()
    fun onToggleWifiOnly()
    fun onSpotifySyncModeChanged(mode: SyncMode)
    fun onYoutubeSyncModeChanged(mode: SyncMode)
    fun onRequestSpotifyRefresh()
    fun onRequestYoutubeRefresh()
    fun confirmRefreshMode()
    fun cancelRefreshMode()
    fun onYoutubeLikedStudioOnlyChanged(enabled: Boolean)
    fun onDiscoverAutoMixesChanged(enabled: Boolean)
    fun onSyncSpotifySavedAlbumsChanged(enabled: Boolean)
    fun onSyncOtherAccountAlbumsChanged(accountId: Long, enabled: Boolean)
    fun onSyncOtherAccountMixesChanged(accountId: Long, enabled: Boolean)
    fun onSyncDaysChanged(bitmask: Int)
    fun onLastFmRecommendationsToggled(enabled: Boolean)
    fun onManageOpened()
    fun onPlayPlaylist(playlistId: Long, name: String)
    fun onArrivalChosen(streamEverything: Boolean)
    fun onArrivalDismissed()
    fun onSaveAll(playlistIds: List<Long>)
    fun onSavePlaylist(playlistId: Long, save: Boolean)
    fun onSetStack(playlistId: Long, on: Boolean)
    fun onSetInLibrary(playlistId: Long, inLibrary: Boolean)
}
