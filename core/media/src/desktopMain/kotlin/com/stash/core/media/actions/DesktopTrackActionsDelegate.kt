package com.stash.core.media.actions

import com.stash.core.data.db.dao.TrackDao
import com.stash.core.data.prefs.StreamingPreference
import com.stash.core.data.radio.RadioSeed
import com.stash.core.data.repository.MusicRepository
import com.stash.core.media.PlayerRepository
import com.stash.core.media.StreamRoutingResult
import com.stash.core.media.preview.PreviewState
import com.stash.core.model.DownloadStatus
import com.stash.core.model.MusicSource
import com.stash.core.model.Playlist
import com.stash.core.model.RadioStartResult
import com.stash.core.model.Track
import com.stash.core.model.TrackItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

/**
 * Unscoped per-ViewModel track action delegate for Desktop.
 *
 * Manages per-owner coroutine scope binding safely without leaking status observers
 * or crashing if a previous owner's scope was cancelled.
 */
class DesktopTrackActionsDelegate @Inject constructor(
    private val playerRepository: PlayerRepository,
    private val musicRepository: MusicRepository,
    private val trackDao: TrackDao,
    private val streamingPreference: StreamingPreference,
) : TrackActionsDelegate {

    private val _previewState = MutableStateFlow<PreviewState>(PreviewState.Idle)
    override val previewState: StateFlow<PreviewState> = _previewState.asStateFlow()

    private val _userMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    override val userMessages: SharedFlow<String> = _userMessages.asSharedFlow()

    private val _downloadingIds = MutableStateFlow<Set<String>>(emptySet())
    override val downloadingIds: StateFlow<Set<String>> = _downloadingIds.asStateFlow()

    private val _downloadedIds = MutableStateFlow<Set<String>>(emptySet())
    override val downloadedIds: StateFlow<Set<String>> = _downloadedIds.asStateFlow()

    private val _previewLoadingId = MutableStateFlow<String?>(null)
    override val previewLoadingId: StateFlow<String?> = _previewLoadingId.asStateFlow()

    private val _waitingForLosslessIds = MutableStateFlow<Set<String>>(emptySet())
    override val waitingForLosslessIds: StateFlow<Set<String>> = _waitingForLosslessIds.asStateFlow()

    override val inListenTogether: Boolean = false

    override val userPlaylists: Flow<List<Playlist>> =
        musicRepository.getUserCreatedPlaylists()

    private val scopeLock = Any()
    @Volatile private var boundScope: CoroutineScope? = null
    @Volatile private var previewLoadJob: Job? = null
    private val downloadObserverJobs = ConcurrentHashMap<String, Job>()

    override fun bindToScope(scope: CoroutineScope) {
        synchronized(scopeLock) {
            if (boundScope === scope) return
            cancelTransientJobs()
            boundScope = scope
        }
    }

    private fun activeScope(): CoroutineScope = synchronized(scopeLock) {
        val current = boundScope
        if (current != null && current.isActive) {
            current
        } else {
            // Defensive fallback if an action fires after the previous screen disposed
            // or before bindToScope: never crash or silently drop onto a cancelled scope.
            CoroutineScope(SupervisorJob() + Dispatchers.Default).also { boundScope = it }
        }
    }

    private fun cancelTransientJobs() {
        previewLoadJob?.cancel()
        previewLoadJob = null
        _previewLoadingId.value = null
        downloadObserverJobs.values.forEach { it.cancel() }
        downloadObserverJobs.clear()
    }

    override fun previewTrack(track: TrackItem) {
        val videoId = track.videoId
        if (_previewLoadingId.value == videoId && previewLoadJob?.isActive == true) return
        previewLoadJob?.cancel()
        _previewLoadingId.value = videoId
        previewLoadJob = activeScope().launch {
            try {
                val result = playerRepository.playFromStream(track)
                when (result) {
                    is StreamRoutingResult.Item -> Unit
                    StreamRoutingResult.Deduped -> Unit
                    StreamRoutingResult.NotAvailable ->
                        _userMessages.emit("Couldn't find this track.")
                    StreamRoutingResult.CellularRefused ->
                        _userMessages.emit("Streaming on cellular is off in Settings.")
                    StreamRoutingResult.NoConnectivity ->
                        _userMessages.emit("You're offline — can't stream this track.")
                    StreamRoutingResult.DownloadMode ->
                        _userMessages.emit("You're in Download mode. Switch to Stream only to play this.")
                }
            } finally {
                if (_previewLoadingId.value == videoId) {
                    _previewLoadingId.value = null
                }
            }
        }
    }

    override fun stopPreview() {
        previewLoadJob?.cancel()
        previewLoadJob = null
        _previewLoadingId.value = null
    }

    override fun downloadTrack(item: TrackItem) {
        val key = item.videoId
        if (key.isNotBlank() && (key in _downloadingIds.value || key in _downloadedIds.value)) return
        if (key.isNotBlank()) {
            _downloadingIds.update { it + key }
        }

        val job = activeScope().launch {
            try {
                val trackId = ensureTrackPersisted(item)
                if (trackId == null) {
                    if (key.isNotBlank()) _downloadingIds.update { it - key }
                    _userMessages.tryEmit("Couldn't save track to download")
                    return@launch
                }
                val queued = musicRepository.queueDownload(trackId)
                if (queued) {
                    _userMessages.tryEmit("Queued download: ${item.title}")
                    var terminal = false
                    musicRepository.observeDownloadStatus(trackId)
                        .takeWhile { !terminal }
                        .collect { status ->
                            when (status) {
                                DownloadStatus.IN_PROGRESS,
                                DownloadStatus.PENDING -> {
                                    if (key.isNotBlank()) _downloadingIds.update { it + key }
                                }
                                DownloadStatus.COMPLETED -> {
                                    if (key.isNotBlank()) {
                                        _downloadingIds.update { it - key }
                                        _downloadedIds.update { it + key }
                                        _waitingForLosslessIds.update { it - key }
                                    }
                                    terminal = true
                                }
                                DownloadStatus.FAILED -> {
                                    if (key.isNotBlank()) _downloadingIds.update { it - key }
                                    _userMessages.tryEmit("Download failed: ${item.title}")
                                    terminal = true
                                }
                                DownloadStatus.SKIPPED -> {
                                    if (key.isNotBlank()) {
                                        _downloadingIds.update { it - key }
                                        _waitingForLosslessIds.update { it - key }
                                    }
                                    terminal = true
                                }
                                DownloadStatus.WAITING_FOR_LOSSLESS -> {
                                    if (key.isNotBlank()) {
                                        _downloadingIds.update { it - key }
                                        _waitingForLosslessIds.update { it + key }
                                    }
                                    _userMessages.tryEmit("Waiting for lossless source…")
                                }
                                null -> Unit
                            }
                        }
                } else {
                    if (key.isNotBlank()) {
                        _downloadingIds.update { it - key }
                        _downloadedIds.update { it + key }
                    }
                    _userMessages.tryEmit("Track already downloaded or in queue")
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (key.isNotBlank()) _downloadingIds.update { it - key }
                _userMessages.tryEmit("Couldn't queue download")
            } finally {
                if (key.isNotBlank()) {
                    downloadObserverJobs.remove(key)
                }
            }
        }
        if (key.isNotBlank()) {
            downloadObserverJobs.put(key, job)?.cancel()
        }
    }

    override suspend fun refreshDownloadedIds(videoIds: Collection<String>) {
        if (videoIds.isEmpty()) return
        val downloaded = videoIds.filter { id ->
            trackDao.findByYoutubeId(id)?.isDownloaded == true
        }.toSet()
        _downloadedIds.update { it + downloaded }
    }

    override fun playNext(item: TrackItem) {
        activeScope().launch {
            try {
                val added = playerRepository.addNext(item.toDomainTrack())
                _userMessages.tryEmit(if (added) "Playing next" else "Couldn't add to queue")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _userMessages.tryEmit("Couldn't add to queue")
            }
        }
    }

    override fun startRadio(item: TrackItem) {
        activeScope().launch {
            val started = playerRepository.startRadio(
                RadioSeed.Song(
                    title = item.title,
                    artist = item.artist,
                    ytVideoId = item.videoId,
                ),
            ) is RadioStartResult.Started
            if (!started) _userMessages.tryEmit("Couldn't start a radio from this — try again in a moment.")
        }
    }

    override fun addToQueue(item: TrackItem) {
        activeScope().launch {
            try {
                val added = playerRepository.addToQueue(item.toDomainTrack())
                _userMessages.tryEmit(if (added) "Added to queue" else "Couldn't add to queue")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _userMessages.tryEmit("Couldn't add to queue")
            }
        }
    }

    private suspend fun ensureTrackPersisted(item: TrackItem): Long? =
        runCatching { musicRepository.ensureTrackPersisted(item.toDomainTrack()) }
            .getOrNull()
            ?.takeIf { it > 0L }

    override fun addToPlaylist(item: TrackItem, playlistId: Long) {
        activeScope().launch {
            try {
                val trackId = ensureTrackPersisted(item) ?: run {
                    _userMessages.tryEmit("Couldn't add to playlist")
                    return@launch
                }
                musicRepository.addTrackToPlaylist(trackId, playlistId)
                _userMessages.tryEmit("Added to playlist")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _userMessages.tryEmit("Couldn't add to playlist")
            }
        }
    }

    override fun createPlaylistAndAdd(item: TrackItem, name: String) {
        activeScope().launch {
            try {
                val trackId = ensureTrackPersisted(item) ?: run {
                    _userMessages.tryEmit("Couldn't add to playlist")
                    return@launch
                }
                val playlistId = musicRepository.createPlaylist(name)
                musicRepository.addTrackToPlaylist(trackId, playlistId)
                _userMessages.tryEmit("Added to playlist")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _userMessages.tryEmit("Couldn't add to playlist")
            }
        }
    }

    override fun onOwnerCleared() {
        synchronized(scopeLock) {
            cancelTransientJobs()
            boundScope = null
        }
    }

    private fun TrackItem.toDomainTrack(): Track =
        Track(
            id = if (videoId.isBlank()) 0L else -kotlin.math.abs(videoId.hashCode().toLong()).coerceAtLeast(1L),
            title = title,
            artist = artist,
            album = album.orEmpty(),
            durationMs = (durationSeconds * 1000).toLong(),
            albumArtUrl = thumbnailUrl,
            youtubeId = videoId,
            source = MusicSource.YOUTUBE,
            isStreamable = true,
        )
}
