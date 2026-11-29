package com.stash.feature.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stash.core.auth.spotify.SpotifyAccounts
import com.stash.core.auth.TokenManager
import com.stash.core.auth.model.AuthState
import com.stash.core.data.blocklist.BlocklistGuard
import com.stash.core.data.db.dao.DownloadQueueDao
import com.stash.core.data.db.dao.PlaylistDao
import com.stash.core.data.db.dao.SyncHistoryDao
import com.stash.core.data.db.dao.SyncUndoDao
import com.stash.core.data.db.entity.SyncHistoryEntity
import com.stash.core.data.mix.LastFmRecommendationState
import com.stash.core.data.prefs.StreamingPreference
import com.stash.core.data.repository.MusicRepository
import com.stash.core.data.sync.AuthExpiryState
import com.stash.core.data.sync.DesktopSyncOrchestrator
import com.stash.core.data.sync.DesktopSyncPreferences
import com.stash.core.data.sync.DownloadQueueTrigger
import com.stash.core.data.sync.SyncLog
import com.stash.core.data.sync.SyncStateManager
import com.stash.core.data.sync.toDisplayStatus
import com.stash.core.media.PlayerRepository
import com.stash.core.model.DownloadStatus
import com.stash.core.model.MusicSource
import com.stash.core.model.PlaybackSource
import com.stash.core.model.SyncDisplayStatus
import kotlinx.coroutines.flow.distinctUntilChanged
import com.stash.core.model.SyncMode
import com.stash.data.download.files.LibrarySizeHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

actual open class SyncViewModel(
    private val tokenManager: TokenManager? = null,
    private val streamingPreference: StreamingPreference? = null,
    private val playlistDao: PlaylistDao? = null,
    private val downloadQueueDao: DownloadQueueDao? = null,
    private val syncHistoryDao: SyncHistoryDao? = null,
    private val syncUndoDao: SyncUndoDao? = null,
    private val musicRepository: MusicRepository? = null,
    private val librarySizeHolder: LibrarySizeHolder? = null,
    private val downloadQueueTrigger: DownloadQueueTrigger? = null,
    private val blocklistGuard: BlocklistGuard? = null,
    private val syncStateManager: SyncStateManager? = null,
    private val syncOrchestrator: DesktopSyncOrchestrator? = null,
    private val syncPreferences: DesktopSyncPreferences? = null,
    private val syncLog: SyncLog? = null,
    private val playerRepository: PlayerRepository? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SyncUiState())
    actual val uiState: StateFlow<SyncUiState> = _uiState.asStateFlow()

    actual val downloadsSummary: StateFlow<DownloadsSummary> =
        downloadQueueDao?.observeActiveDownloadRows()?.map { rows ->
            DownloadsSummary(
                downloading = rows.count { it.status == DownloadStatus.IN_PROGRESS },
                waiting = rows.count { it.status == DownloadStatus.PENDING || it.status == DownloadStatus.WAITING_FOR_LOSSLESS },
            )
        }?.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DownloadsSummary(),
        ) ?: MutableStateFlow(DownloadsSummary())

    actual val blockedCount: StateFlow<Int> =
        blocklistGuard?.observeCount()?.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0,
        ) ?: MutableStateFlow(0)

    actual val failedDownloadsCount: StateFlow<Int> =
        downloadQueueDao?.getFailedDownloads()?.map { it.size }?.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0,
        ) ?: MutableStateFlow(0)

    actual val undoCard: StateFlow<UndoCard?> =
        syncUndoDao?.latestPoint()?.map { point ->
            point?.let {
                UndoCard(
                    syncId = it.syncId,
                    createdAtEpochMs = it.createdAtEpochMs,
                    changedPlaylists = it.playlistCount,
                )
            }
        }?.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        ) ?: MutableStateFlow(null)

    actual val syncLogLines: StateFlow<List<SyncLog.Line>> =
        syncLog?.lines ?: MutableStateFlow(emptyList())

    private val _undoInProgress = MutableStateFlow(false)
    actual val undoInProgress: StateFlow<Boolean> = _undoInProgress.asStateFlow()

    private val _undoResult = MutableStateFlow<String?>(null)
    actual val undoResult: StateFlow<String?> = _undoResult.asStateFlow()

    actual val authExpiry: StateFlow<AuthExpiryState> =
        syncStateManager?.authExpiry ?: MutableStateFlow(AuthExpiryState(false, false))

    actual val streamingEnabled: StateFlow<Boolean> =
        streamingPreference?.enabled?.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        ) ?: MutableStateFlow(true)

    actual val lastFmState: StateFlow<LastFmRecommendationState> = MutableStateFlow(LastFmRecommendationState())

    init {
        observeAuth()
        observeSyncSettings()
        observeHistory()
        observeLastSync()
        observePlaylists()
        observeCounts()
        observeSyncStatusCard()
    }

    private fun observeSyncSettings() {
        val prefs = syncPreferences ?: return
        viewModelScope.launch {
            prefs.settings.collect { s ->
                _uiState.update {
                    it.copy(
                        syncPreferences = it.syncPreferences.copy(
                            autoSyncEnabled = s.autoSyncEnabled,
                            wifiOnly = s.wifiOnly,
                            syncHour = s.syncHour,
                            syncMinute = s.syncMinute,
                        ),
                        syncDays = s.syncDays,
                        spotifySyncMode = s.spotifySyncMode,
                        youtubeSyncMode = s.youtubeSyncMode,
                        youtubeLikedStudioOnly = s.youtubeLikedStudioOnly,
                        discoverAutoMixes = s.discoverAutoMixes,
                        syncSpotifySavedAlbums = s.syncSpotifySavedAlbums,
                    )
                }
            }
        }
    }

    private fun observeAuth() {
        if (tokenManager == null) return
        val spotifyFlow = (tokenManager as? SpotifyAccounts)?.spotifyAuthState
            ?: kotlinx.coroutines.flow.flowOf(AuthState.NotConnected)
        viewModelScope.launch {
            combine(
                spotifyFlow,
                tokenManager.youTubeAuthState,
            ) { sp, yt ->
                Pair(sp is AuthState.Connected, yt is AuthState.Connected)
            }.collect { (spotifyConnected, youTubeConnected) ->
                _uiState.update {
                    it.copy(
                        spotifyConnected = spotifyConnected,
                        youTubeConnected = youTubeConnected,
                    )
                }
            }
        }
    }

    private fun observeHistory() {
        if (syncHistoryDao == null) return
        viewModelScope.launch {
            syncHistoryDao.getRecentSyncs(limit = 10).collect { list ->
                _uiState.update { state ->
                    state.copy(recentSyncs = list.map { it.toInfo() })
                }
            }
        }
    }

    private fun observeLastSync() {
        if (syncHistoryDao == null) return
        viewModelScope.launch {
            syncHistoryDao.getRecentSyncs(limit = 1).collect { list ->
                val latest = list.firstOrNull()?.toInfo()
                val relativeTime = latest?.let { formatRelativeTime(it.startedAt) } ?: ""
                val healthLabel = when (latest?.displayStatus) {
                    null -> ""
                    SyncDisplayStatus.Success -> "✓"
                    is SyncDisplayStatus.PartialSuccess,
                    is SyncDisplayStatus.Interrupted -> "!"
                    SyncDisplayStatus.Cancelled -> "⊘"
                    is SyncDisplayStatus.Failed -> "×"
                    else -> ""
                }
                val healthColor = when (latest?.displayStatus) {
                    SyncDisplayStatus.Success -> androidx.compose.ui.graphics.Color(0xFF10B981)
                    is SyncDisplayStatus.PartialSuccess,
                    is SyncDisplayStatus.Interrupted -> androidx.compose.ui.graphics.Color(0xFFF59E0B)
                    SyncDisplayStatus.Cancelled -> androidx.compose.ui.graphics.Color(0xFF9CA3AF)
                    is SyncDisplayStatus.Failed -> androidx.compose.ui.graphics.Color(0xFFEF4444)
                    else -> androidx.compose.ui.graphics.Color.Transparent
                }
                _uiState.update { state ->
                    state.copy(
                        lastSyncRelativeTime = relativeTime,
                        lastSyncTrackCount = latest?.newTracksFound,
                        lastSyncHealthLabel = healthLabel,
                        lastSyncHealthColor = healthColor,
                    )
                }
            }
        }
    }

    private fun observePlaylists() {
        if (playlistDao == null) return
        viewModelScope.launch {
            playlistDao.getSpotifyPlaylistsForPreferences().collect { entities ->
                _uiState.update { state ->
                    state.copy(
                        spotifyPlaylists = entities.map { e ->
                            SpotifySyncPlaylist(
                                id = e.id,
                                name = e.name,
                                trackCount = e.trackCount,
                                type = e.type,
                                syncEnabled = e.syncEnabled,
                                artUrl = e.artUrl,
                                hideFromHome = e.hideFromHome,
                                pinnedToHomeAt = e.pinnedToHomeAt,
                            )
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            playlistDao.getYouTubePlaylistsForPreferences().collect { entities ->
                _uiState.update { state ->
                    state.copy(
                        youTubePlaylists = entities.map { e ->
                            YouTubeSyncPlaylist(
                                id = e.id,
                                name = e.name,
                                trackCount = e.trackCount,
                                type = e.type,
                                syncEnabled = e.syncEnabled,
                                artUrl = e.artUrl,
                                hideFromHome = e.hideFromHome,
                                pinnedToHomeAt = e.pinnedToHomeAt,
                            )
                        }
                    )
                }
            }
        }
    }

    private fun observeCounts() {
        if (musicRepository == null) return
        viewModelScope.launch {
            musicRepository.getUnmatchedCount().collect { count ->
                _uiState.update { it.copy(unmatchedCount = count) }
            }
        }
        viewModelScope.launch {
            musicRepository.getFlaggedCount().collect { count ->
                _uiState.update { it.copy(flaggedCount = count) }
            }
        }
    }

    private fun observeSyncStatusCard() {
        val repo = musicRepository ?: return
        val sizeHolder = librarySizeHolder ?: return
        val syncStatusFlow = repo.observeLatestSync().map { latestSync ->
            if (latestSync != null) {
                SyncStatusInfo(
                    lastSyncTime = latestSync.startedAt.toEpochMilli(),
                    nextSyncTime = latestSync.completedAt?.toEpochMilli()?.plus(6 * 3_600_000L),
                    state = latestSync.status,
                    displayStatus = latestSync.toDisplayStatus(),
                )
            } else {
                SyncStatusInfo(displayStatus = SyncDisplayStatus.Idle)
            }
        }

        viewModelScope.launch {
            val songCountsFlow = repo.observeSongCountsBySource(inLibrary = false)
            combine(
                syncStatusFlow,
                songCountsFlow,
                sizeHolder.size,
            ) { base, counts, librarySize ->
                val spotify = counts[MusicSource.SPOTIFY] ?: 0
                val youTube = counts[MusicSource.YOUTUBE] ?: 0
                val soundCloud = counts[MusicSource.SOUNDCLOUD] ?: 0
                val total = counts.values.sum()
                base.copy(
                    totalTracks = total,
                    spotifyTracks = spotify,
                    youTubeTracks = youTube,
                    soundCloudTracks = soundCloud,
                    otherTracks = total - spotify - youTube - soundCloud,
                    countsInLibrary = false,
                    songCountsKnown = true,
                    storageUsedBytes = librarySize.totalBytes,
                    flacTracks = librarySize.losslessFileCount,
                    flacStorageBytes = librarySize.losslessBytes,
                )
            }.collect { status ->
                _uiState.update { it.copy(syncStatus = status) }
            }
        }

        viewModelScope.launch {
            repo.observeLatestSync()
                .map { latestSync -> latestSync != null }
                .distinctUntilChanged()
                .collect { synced -> _uiState.update { it.copy(hasEverSynced = synced) } }
        }
    }

    actual fun syncLogAsText(): String = syncLog?.asPlainText().orEmpty()

    actual fun onUndoLastSync() {
        if (syncUndoDao == null) return
        viewModelScope.launch {
            val point = syncUndoDao.latestPointNow() ?: return@launch
            _undoInProgress.value = true
            try {
                val count = syncUndoDao.restore(point.syncId)
                _undoResult.value = "Restored $count playlists."
            } catch (e: Exception) {
                _undoResult.value = "Undo failed: ${e.message}"
            } finally {
                _undoInProgress.value = false
            }
        }
    }

    actual fun onUndoResultShown() {
        _undoResult.value = null
    }

    actual fun setStreamingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            streamingPreference?.setEnabled(enabled)
            if (!enabled) {
                musicRepository?.queueKeptPlaylists()
                downloadQueueTrigger?.triggerDrain()
            }
        }
    }

    actual fun onSyncNow() {
        if (syncOrchestrator != null) {
            syncOrchestrator.startManualSync()
        } else {
            viewModelScope.launch {
                downloadQueueTrigger?.triggerDrain()
                val streamOnly = streamingPreference?.enabled?.first() ?: true
                if (!streamOnly) {
                    musicRepository?.queueKeptPlaylists()
                    downloadQueueTrigger?.triggerDrain()
                }
            }
        }
    }

    actual fun onStopSync() {
        syncOrchestrator?.cancel()
    }

    actual fun onSetSyncTime(hour: Int, minute: Int) {
        viewModelScope.launch { syncPreferences?.setSyncTime(hour, minute) }
    }
    actual fun onToggleAutoSync() {
        viewModelScope.launch {
            val next = !_uiState.value.syncPreferences.autoSyncEnabled
            syncPreferences?.setAutoSyncEnabled(next)
        }
    }
    actual fun onToggleWifiOnly() {
        viewModelScope.launch {
            val next = !_uiState.value.syncPreferences.wifiOnly
            syncPreferences?.setWifiOnly(next)
        }
    }
    actual fun onSpotifySyncModeChanged(mode: SyncMode) {
        viewModelScope.launch { syncPreferences?.setSpotifySyncMode(mode) }
    }
    actual fun onYoutubeSyncModeChanged(mode: SyncMode) {
        viewModelScope.launch { syncPreferences?.setYoutubeSyncMode(mode) }
    }
    actual fun onRequestSpotifyRefresh() {
        _uiState.update { it.copy(pendingRefreshSource = MusicSource.SPOTIFY) }
    }
    actual fun onRequestYoutubeRefresh() {
        _uiState.update { it.copy(pendingRefreshSource = MusicSource.YOUTUBE) }
    }
    actual fun confirmRefreshMode() {
        val target = _uiState.value.pendingRefreshSource
        _uiState.update { it.copy(pendingRefreshSource = null) }
        viewModelScope.launch {
            when (target) {
                MusicSource.SPOTIFY -> syncPreferences?.setSpotifySyncMode(SyncMode.REFRESH)
                MusicSource.YOUTUBE -> syncPreferences?.setYoutubeSyncMode(SyncMode.REFRESH)
                else -> Unit
            }
        }
    }
    actual fun cancelRefreshMode() {
        _uiState.update { it.copy(pendingRefreshSource = null) }
    }
    actual fun onYoutubeLikedStudioOnlyChanged(enabled: Boolean) {
        viewModelScope.launch { syncPreferences?.setYoutubeLikedStudioOnly(enabled) }
    }
    actual fun onDiscoverAutoMixesChanged(enabled: Boolean) {
        viewModelScope.launch { syncPreferences?.setDiscoverAutoMixes(enabled) }
    }
    actual fun onSyncSpotifySavedAlbumsChanged(enabled: Boolean) {
        viewModelScope.launch { syncPreferences?.setSyncSpotifySavedAlbums(enabled) }
    }
    actual fun onSyncDaysChanged(bitmask: Int) {
        viewModelScope.launch { syncPreferences?.setSyncDays(bitmask) }
    }
    actual fun onLastFmRecommendationsToggled(enabled: Boolean) {}

    private fun SyncHistoryEntity.toInfo() = SyncHistoryInfo(
        id = id,
        startedAt = startedAt.toEpochMilli(),
        completedAt = completedAt?.toEpochMilli(),
        status = status.name,
        tracksDownloaded = tracksDownloaded,
        tracksFailed = tracksFailed,
        newTracksFound = newTracksFound,
        playlistsChecked = playlistsChecked,
        bytesDownloaded = bytesDownloaded,
        trigger = trigger,
        streamingMode = streamingMode,
        errorMessage = errorMessage,
        diagnostics = diagnostics,
        displayStatus = toDisplayStatus(),
    )

    private fun formatRelativeTime(epochMs: Long): String {
        val diffSec = (System.currentTimeMillis() - epochMs) / 1000
        return when {
            diffSec < 60 -> "Just now"
            diffSec < 3600 -> "${diffSec / 60}m ago"
            diffSec < 86400 -> "${diffSec / 3600}h ago"
            diffSec < 604800 -> "${diffSec / 86400}d ago"
            else -> "${diffSec / 604800}w ago"
        }
    }

    actual fun onArrivalChosen(streamEverything: Boolean) {
        _uiState.update { it.copy(showArrivalSheet = false) }
        viewModelScope.launch {
            streamingPreference?.setEnabled(streamEverything)
            onSyncNow()
        }
    }

    actual fun onArrivalDismissed() {
        _uiState.update { it.copy(showArrivalSheet = false) }
    }

    actual fun onManageOpened() {
        _uiState.update { it.copy(openManageFor = null) }
    }

    actual fun onPlayPlaylist(playlistId: Long, name: String) {
        val repo = musicRepository ?: return
        val player = playerRepository ?: return
        viewModelScope.launch {
            val tracks = repo.getShownTracksByPlaylist(playlistId).first()
            if (tracks.isNotEmpty()) {
                player.setQueue(tracks, 0, PlaybackSource.Playlist(playlistId, name))
            }
        }
    }

    actual fun onSaveAll(playlistIds: List<Long>) {
        if (playlistIds.isEmpty()) return
        viewModelScope.launch {
            for (id in playlistIds) {
                playlistDao?.setUserHidden(id, false)
                musicRepository?.setPlaylistDownload(id, true)
            }
        }
    }

    actual fun onSavePlaylist(playlistId: Long, save: Boolean) {
        viewModelScope.launch {
            if (save) playlistDao?.setUserHidden(playlistId, false)
            musicRepository?.setPlaylistDownload(playlistId, save)
        }
    }

    actual fun onSetStack(playlistId: Long, on: Boolean) {
        viewModelScope.launch { playlistDao?.setStackSongs(playlistId, on) }
    }

    actual fun onSetInLibrary(playlistId: Long, inLibrary: Boolean) {
        viewModelScope.launch {
            if (!inLibrary) {
                musicRepository?.setPlaylistDownload(playlistId, false)
            }
            playlistDao?.setUserHidden(playlistId, !inLibrary)
        }
    }

    actual fun onSyncOtherAccountAlbumsChanged(accountId: Long, enabled: Boolean) {}

    actual fun onSyncOtherAccountMixesChanged(accountId: Long, enabled: Boolean) {}
}
