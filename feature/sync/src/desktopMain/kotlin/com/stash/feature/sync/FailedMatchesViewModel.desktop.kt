package com.stash.feature.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stash.core.common.Log
import com.stash.core.data.audio.AudioDurationExtractor
import com.stash.core.data.audio.AudioMetadata
import com.stash.core.data.blocklist.BlocklistGuard
import com.stash.core.data.db.dao.DownloadQueueDao
import com.stash.core.data.db.dao.TrackDao
import com.stash.core.data.files.LocalFileOps
import com.stash.core.data.mapper.toDomain
import com.stash.core.data.repository.MusicRepository
import com.stash.core.data.sync.TrackIdentityEvents
import com.stash.core.media.PlayerRepository
import com.stash.core.media.StreamRoutingResult
import com.stash.core.media.preview.PreviewState
import com.stash.core.model.DownloadFailureType
import com.stash.core.model.DownloadStatus
import com.stash.core.model.MusicSource
import com.stash.core.model.TrackItem
import com.stash.core.model.YouTubeVideoId
import com.stash.data.download.DownloadExecutor
import com.stash.data.download.DownloadResult
import com.stash.data.download.files.AlbumArtCache
import com.stash.data.download.files.FileOrganizer
import com.stash.data.download.files.MetadataEmbedder
import com.stash.data.download.matching.AlbumMatchExecutor
import com.stash.data.download.matching.HybridSearchExecutor
import com.stash.data.download.prefs.QualityPreferencesManager
import com.stash.data.download.prefs.toYtDlpArgs
import com.stash.data.download.ytdlp.YtDlpSearchResult
import com.stash.data.ytmusic.YTMusicApiClient
import com.stash.data.ytmusic.model.SearchResultSection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

actual open class FailedMatchesViewModel(
    private val musicRepository: MusicRepository,
    private val trackDao: TrackDao,
    private val downloadQueueDao: DownloadQueueDao,
    private val searchExecutor: HybridSearchExecutor,
    private val albumMatchExecutor: AlbumMatchExecutor,
    private val downloadExecutor: DownloadExecutor,
    private val fileOrganizer: FileOrganizer,
    private val qualityPrefs: QualityPreferencesManager,
    private val blocklistGuard: BlocklistGuard,
    private val localFileOps: LocalFileOps,
    private val trackIdentityEvents: TrackIdentityEvents,
    private val audioExtractor: AudioDurationExtractor,
    private val metadataEmbedder: MetadataEmbedder,
    private val albumArtCache: AlbumArtCache,
    private val ytMusicApi: YTMusicApiClient,
    private val playerRepository: PlayerRepository,
) : ViewModel() {

    companion object {
        private const val TAG = "DesktopFailedMatchesVM"
        private const val RESYNC_CONCURRENCY = 4
        private const val MANUAL_YOUTUBE_RESULTS = 10
        private const val FOCUS_WAIT_MS = 5_000L
        private const val FOCUS_NOT_FOUND_MESSAGE = "Couldn't find that song in Failed matches"
        private const val PREVIEW_FAILURE_MESSAGE =
            "Couldn't load that preview. Try again, or approve to hear the full track."
        private const val DURATION_DRIFT_TOLERANCE = 0.10
        private const val APPROVED_DOWNLOAD_CONCURRENCY = 2

        private val BRACKETED = Regex("""[\(\[][^)\]]*[\)\]]""")
        private val NOT_A_WORD = Regex("""[^\p{L}\p{N}]+""")
        private val SPACES = Regex("""\s+""")

        private val approvedDownloadSlots = Semaphore(APPROVED_DOWNLOAD_CONCURRENCY)
        private val backgroundProcessScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val approvedDownloadsState = MutableStateFlow(ApprovedDownloads())
        private val activeSwapsState = MutableStateFlow<Set<Long>>(emptySet())
    }

    private val _previewLoading = MutableStateFlow<String?>(null)
    private val _previewState = MutableStateFlow<PreviewState>(PreviewState.Idle)
    actual val previewState: StateFlow<PreviewState> = _previewState.asStateFlow()

    actual val approvedDownloads: StateFlow<ApprovedDownloads> = approvedDownloadsState.asStateFlow()

    private val _resyncCandidates = MutableStateFlow<Map<Long, ResyncCandidate>>(emptyMap())
    private val _isResyncing = MutableStateFlow(false)
    private val _resyncProgress = MutableStateFlow("")
    private val _manualSearch = MutableStateFlow<ManualSearch?>(null)
    actual val manualSearch: StateFlow<ManualSearch?> = _manualSearch.asStateFlow()

    private val _userMessages = Channel<String>(Channel.UNLIMITED)
    actual val userMessages: Flow<String> = _userMessages.receiveAsFlow()

    private var resyncJob: Job? = null
    private var focusJob: Job? = null
    private var manualSearchJob: Job? = null
    private var manualSearchGeneration = 0L
    private var previewJob: Job? = null
    private var activePreviewVideoId: String? = null

    init {
        viewModelScope.launch {
            playerRepository.playerState.collect { state ->
                val current = activePreviewVideoId ?: return@collect
                val playingThis = state.isPlaying && state.currentTrack?.youtubeId == current
                if (playingThis) {
                    _previewState.value = PreviewState.Playing(current)
                } else if (_previewLoading.value != current && _previewState.value is PreviewState.Playing) {
                    activePreviewVideoId = null
                    _previewState.value = PreviewState.Idle
                }
            }
        }
    }

    private val flaggedRows: Flow<List<FlaggedTrackRow>> =
        musicRepository.getFlaggedTracks().map { entities ->
            entities.map { t ->
                FlaggedTrackRow(
                    trackId = t.id,
                    title = t.title,
                    artist = t.artist,
                    albumArtUrl = t.albumArtUrl,
                    currentYoutubeId = t.youtubeId,
                    currentFilePath = t.filePath,
                    searchQuery = "${t.artist} - ${t.title}",
                    album = t.album,
                    durationMs = t.durationMs,
                )
            }
        }

    actual val uiState: StateFlow<FailedMatchesUiState> =
        combine(
            musicRepository.getUnmatchedTracks(),
            flaggedRows,
            _previewLoading,
            _resyncCandidates,
            combine(_isResyncing, _resyncProgress, activeSwapsState) { r, p, swapping ->
                Triple(r, p, swapping)
            },
        ) { tracks, flagged, loading, candidates, progress ->
            FailedMatchesUiState(
                tracks = tracks,
                flaggedTracks = flagged,
                isLoading = false,
                previewLoading = loading,
                resyncCandidates = candidates,
                isResyncing = progress.first,
                resyncProgress = progress.second,
                swappingTrackIds = progress.third,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = FailedMatchesUiState(),
        )

    // -- Resync --------------------------------------------------------------

    actual fun resync() {
        resyncJob?.cancel()
        resyncJob = viewModelScope.launch {
            _resyncCandidates.value = emptyMap()
            _isResyncing.value = true
            _resyncProgress.value = ""

            val flaggedRowsSnapshot = uiState.value.flaggedTracks
            val flaggedTrackIds = flaggedRowsSnapshot.mapTo(mutableSetOf()) { it.trackId }
            val unmatched = uiState.value.tracks
                .filterNot { it.trackId in flaggedTrackIds }
                .map {
                    val query = it.searchQuery.ifBlank { "${it.artist} - ${it.title}" }
                    ResyncSearch(
                        trackId = it.trackId,
                        queries = listOf(query),
                        excludeVideoId = it.rejectedVideoId,
                        allowExcludedFallback = true,
                    )
                }
            val flagged = flaggedRowsSnapshot.map { row ->
                val album = row.album.takeIf { it.isNotBlank() }
                ResyncSearch(
                    trackId = row.trackId,
                    queries = listOf(row.searchQuery),
                    albumQuery = album?.let { "${row.searchQuery} $it" },
                    excludeVideoId = row.currentYoutubeId,
                    allowExcludedFallback = false,
                    albumTarget = album?.let {
                        AlbumTarget(
                            title = row.title,
                            artist = row.artist,
                            album = it,
                            durationMs = row.durationMs,
                        )
                    },
                    skipVideosOwnedByOtherTracks = true,
                )
            }
            val jobs = unmatched + flagged
            val semaphore = Semaphore(RESYNC_CONCURRENCY)
            val total = jobs.size
            val completed = AtomicInteger(0)

            jobs.map { request ->
                launch {
                    semaphore.withPermit {
                        try {
                            val best = findReplacement(request)
                            if (best != null) {
                                _resyncCandidates.update { current ->
                                    current + (request.trackId to ResyncCandidate(
                                        videoId = best.id,
                                        title = best.title,
                                        artist = best.uploader,
                                        thumbnailUrl = best.thumbnail,
                                        durationSeconds = best.duration,
                                    ))
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Resync search failed for ${request.queries}: ${e.message}")
                        } finally {
                            val done = completed.incrementAndGet()
                            _resyncProgress.value = "$done of $total"
                        }
                    }
                }
            }.joinAll()

            _isResyncing.value = false
            val found = _resyncCandidates.value.size
            _userMessages.trySend(
                when (found) {
                    0 -> "No new matches found."
                    1 -> "Found 1 replacement."
                    else -> "Found $found replacements."
                },
            )
        }
    }

    private suspend fun findReplacement(request: ResyncSearch): YtDlpSearchResult? {
        request.albumTarget?.let { target ->
            val fromAlbum = albumMatchExecutor.findTrackInAlbum(
                targetTitle = target.title,
                targetArtist = target.artist,
                targetAlbum = target.album,
                targetDurationMs = target.durationMs,
            )
            if (fromAlbum != null) firstUsable(listOf(fromAlbum), request)?.let { return it }
        }

        request.albumQuery?.let { query ->
            val results = searchExecutor.search(query, maxResults = 5)
            firstUsable(thisSong(results, request), request)?.let { return it }
        }
        var topResults: List<YtDlpSearchResult> = emptyList()
        for ((index, query) in request.queries.withIndex()) {
            val results = searchExecutor.search(query, maxResults = 5)
            if (index == 0) topResults = results
            firstUsable(results, request)?.let { return it }
        }

        request.albumQuery?.let { query ->
            val direct = searchExecutor.searchYtDlpDirect(query, maxResults = 5)
            firstUsable(thisSong(direct, request), request)?.let { return it }
        }
        for (query in request.queries) {
            val direct = searchExecutor.searchYtDlpDirect(query, maxResults = 5)
            firstUsable(direct, request)?.let { return it }
        }

        return if (request.allowExcludedFallback) topResults.firstOrNull() else null
    }

    private fun thisSong(results: List<YtDlpSearchResult>, request: ResyncSearch): List<YtDlpSearchResult> {
        val target = request.albumTarget ?: return results
        val wanted = normalized(target.title.substringBefore(" - "))
        val album = normalized(target.album)
        val titled = results.filter { wanted.isEmpty() || " ${normalized(it.title)} ".contains(" $wanted ") }
        val (onAlbum, elsewhere) = titled.partition { normalized(it.album.orEmpty()) == album }
        return onAlbum + elsewhere
    }

    private fun normalized(text: String): String =
        text.lowercase()
            .replace(BRACKETED, " ")
            .replace(NOT_A_WORD, " ")
            .trim()
            .replace(SPACES, " ")

    private suspend fun firstUsable(
        results: List<YtDlpSearchResult>,
        request: ResyncSearch,
    ): YtDlpSearchResult? {
        val open = results.filter { request.excludeVideoId == null || it.id != request.excludeVideoId }
        if (!request.skipVideosOwnedByOtherTracks || open.isEmpty()) return open.firstOrNull()
        val ownedElsewhere = musicRepository.findByYoutubeIds(open.map { it.id }.distinct())
            .filter { it.id != request.trackId }
            .mapNotNullTo(HashSet()) { it.youtubeId }
        return open.firstOrNull { it.id !in ownedElsewhere }
    }

    // -- Approve match -------------------------------------------------------

    actual fun approveMatch(trackId: Long, queueEntryId: Long, candidate: ResyncCandidate, userPicked: Boolean) {
        viewModelScope.launch {
            val url = YouTubeVideoId.watchUrl(candidate.videoId) ?: run {
                _userMessages.trySend("Can't approve — this match isn't a valid YouTube video.")
                return@launch
            }
            if (blocklistGuard.isBlockedByTrackId(trackId)) {
                _userMessages.trySend("Can't approve — this track is on your blocklist.")
                return@launch
            }
            val existing = trackDao.findByYoutubeId(candidate.videoId)
            if (existing != null && existing.id != trackId) {
                _userMessages.trySend(
                    "Can't approve — '${candidate.title}' is already linked to " +
                        "${existing.artist} — ${existing.title}. Try Dismiss instead.",
                )
                return@launch
            }

            try {
                trackDao.updateYoutubeId(trackId, candidate.videoId)
                if (userPicked) trackDao.markMatchPicked(trackId, System.currentTimeMillis())
                downloadQueueDao.updateStatus(
                    id = queueEntryId,
                    status = DownloadStatus.COMPLETED,
                )
                trackIdentityEvents.emitIdentityChanged(trackId)
                _resyncCandidates.update { it - trackId }
            } catch (e: Exception) {
                Log.e(TAG, "Approve failed for trackId=$trackId", e)
                _userMessages.trySend("Couldn't approve this match. Please try again.")
                return@launch
            }

            approvedDownloadsState.update { it.started() }
            backgroundProcessScope.launch {
                var downloaded = false
                try {
                    try {
                        approvedDownloadSlots.withPermit {
                            downloaded = downloadApproved(trackId, url, candidate)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Background download error for ${candidate.title}", e)
                    }
                    if (!downloaded) {
                        runCatching {
                            downloadQueueDao.updateStatus(
                                id = queueEntryId,
                                status = DownloadStatus.FAILED,
                                errorMessage = "Approved match didn't download",
                                failureType = DownloadFailureType.NO_MATCH,
                            )
                        }
                        _userMessages.trySend("Couldn't download '${candidate.title}'. It's back in the list to try again.")
                    }
                } finally {
                    val after = approvedDownloadsState.updateAndGet { it.finished(downloaded) }
                    approvedDownloadsFinishedMessage(after)?.let { _userMessages.trySend(it) }
                }
            }
        }
    }

    private suspend fun downloadApproved(trackId: Long, url: String, candidate: ResyncCandidate): Boolean {
        val qualityArgs = qualityPrefs.qualityTier.first().toYtDlpArgs()
        val tempDir = fileOrganizer.getTempDir()
        val result = downloadExecutor.download(
            url = url,
            outputDir = tempDir,
            filename = "approve_${trackId}_${candidate.videoId}",
            qualityArgs = qualityArgs,
        )
        if (result !is DownloadResult.Success) return false
        if (!localFileOps.acceptDownloadOrDelete(result.file.absolutePath)) return false

        val track = trackDao.getById(trackId)
        val artist = track?.artist ?: candidate.artist
        val title = track?.title ?: candidate.title
        val album = track?.album?.takeIf { it.isNotBlank() }

        if (track != null) {
            runCatching {
                val domain = track.toDomain()
                val art = runCatching { albumArtCache.resolveArt(domain) }.getOrNull()
                metadataEmbedder.embedMetadata(result.file, domain, art)
            }
        }
        val meta = runCatching { audioExtractor.extract(result.file.absolutePath) }.getOrNull()
        val committed = fileOrganizer.commitDownload(
            tempFile = result.file,
            artist = artist,
            album = album,
            title = title,
            format = result.file.extension,
            trackId = trackId,
        )
        trackDao.markAsDownloaded(
            trackId = trackId,
            filePath = committed.filePath,
            fileSizeBytes = committed.sizeBytes,
            sampleRateHz = meta?.sampleRateHz,
            bitsPerSample = meta?.bitsPerSample,
        )
        return true
    }

    actual fun approveAll() {
        val tracks = uiState.value.tracks
        val candidates = _resyncCandidates.value
        tracks.forEach { track ->
            val candidate = candidates[track.trackId]
            if (candidate != null) {
                approveMatch(track.trackId, track.id, candidate)
            }
        }
    }

    // -- Approve swap for flagged tracks -------------------------------------

    actual fun approveSwap(row: FlaggedTrackRow, candidate: ResyncCandidate) {
        if (row.trackId in activeSwapsState.value) return
        if (candidate.videoId == row.currentYoutubeId) {
            _userMessages.trySend("Choose a different replacement for this track.")
            return
        }
        activeSwapsState.update { it + row.trackId }

        backgroundProcessScope.launch {
            var keepOnFailure = false
            try {
                val url = YouTubeVideoId.watchUrl(candidate.videoId) ?: run {
                    _userMessages.trySend("Can't swap — '${candidate.title}' isn't a valid YouTube video.")
                    return@launch
                }
                val track = trackDao.getById(row.trackId) ?: run {
                    _userMessages.trySend("Track no longer exists in your library.")
                    return@launch
                }
                if (track.source == MusicSource.CLOUD) {
                    _userMessages.trySend("Can't swap a cloud audio track.")
                    return@launch
                }
                if (blocklistGuard.isBlocked(track.artist, track.title, null, candidate.videoId)) {
                    _resyncCandidates.update { it - row.trackId }
                    _userMessages.trySend("Can't swap — this song is on your blocklist.")
                    return@launch
                }
                val existing = trackDao.findByYoutubeId(candidate.videoId)
                if (existing != null && existing.id != row.trackId) {
                    _resyncCandidates.update { it - row.trackId }
                    _userMessages.trySend(
                        alreadyLinkedMessage(candidate.title, existing.artist, existing.title, existing.album),
                    )
                    return@launch
                }

                val qualityArgs = qualityPrefs.qualityTier.first().toYtDlpArgs()
                val dl = downloadExecutor.download(
                    url = url,
                    outputDir = fileOrganizer.getTempDir(),
                    filename = "swap_${row.trackId}_${candidate.videoId}",
                    qualityArgs = qualityArgs,
                )
                if (dl !is DownloadResult.Success || !localFileOps.acceptDownloadOrDelete(dl.file.absolutePath)) {
                    keepOnFailure = true
                    _userMessages.trySend("Couldn't download the replacement for '${track.title}' — try again.")
                    return@launch
                }

                val before = trackDao.getById(row.trackId) ?: run {
                    runCatching { dl.file.delete() }
                    return@launch
                }
                val oldPath = before.filePath
                val oldShared = oldPath != null && trackDao.countOtherTracksWithFilePath(oldPath, row.trackId) > 0

                val tagged = runCatching {
                    val domain = before.toDomain()
                    val art = runCatching { albumArtCache.resolveArt(domain) }.getOrNull()
                    metadataEmbedder.embedMetadata(dl.file, domain, art)
                    true
                }.getOrDefault(false)

                val meta = runCatching { audioExtractor.extract(dl.file.absolutePath) }.getOrNull()
                val ext = dl.file.extension
                val album = before.album.takeIf { it.isNotBlank() }

                val committed = fileOrganizer.commitDownload(
                    tempFile = dl.file,
                    artist = before.artist,
                    album = album,
                    title = before.title,
                    format = ext,
                    trackId = before.id,
                    asNewFile = oldShared,
                )

                val now = System.currentTimeMillis()
                val recorded = trackDao.completeSwap(
                    trackId = before.id,
                    youtubeId = candidate.videoId,
                    filePath = committed.filePath,
                    fileSizeBytes = committed.sizeBytes,
                    fileFormat = meta?.format?.takeIf { it != "unknown" } ?: formatOf(ext),
                    qualityKbps = meta?.bitrateKbps ?: 0,
                    sampleRateHz = meta?.sampleRateHz,
                    bitsPerSample = meta?.bitsPerSample,
                    durationMs = newLength(meta, before.durationMs),
                    metadataEmbeddedAt = if (tagged) now else null,
                    pickedAt = now,
                    downloadedAt = now,
                ) == 1

                if (!recorded) {
                    runCatching { File(committed.filePath).delete() }
                    val owner = trackDao.findByYoutubeId(candidate.videoId)?.takeIf { it.id != before.id }
                    if (owner != null) {
                        _resyncCandidates.update { it - row.trackId }
                        _userMessages.trySend(
                            alreadyLinkedMessage(candidate.title, owner.artist, owner.title, owner.album),
                        )
                    } else {
                        keepOnFailure = true
                        _userMessages.trySend("Couldn't save the replacement for '${before.title}' — try again.")
                    }
                    return@launch
                }

                if (oldPath != null && !oldShared && !localFileOps.isSameFile(oldPath, committed.filePath)) {
                    localFileOps.delete(oldPath)
                }
                trackIdentityEvents.emitIdentityChanged(before.id)
                _resyncCandidates.update { it - row.trackId }
                _userMessages.trySend("Swapped — '${before.title}' now plays the version you picked.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                keepOnFailure = true
                Log.w(TAG, "Swap failed for trackId=${row.trackId}: ${e.message}", e)
                _userMessages.trySend("Couldn't swap '${row.title}' — try again.")
            } finally {
                activeSwapsState.update { it - row.trackId }
                if (keepOnFailure) {
                    _resyncCandidates.update { current ->
                        if (row.trackId in current) current else current + (row.trackId to candidate)
                    }
                }
            }
        }
    }

    private fun alreadyLinkedMessage(
        candidateTitle: String,
        ownerArtist: String,
        ownerTitle: String,
        ownerAlbum: String,
    ): String {
        val owner = if (ownerAlbum.isBlank()) {
            "$ownerArtist — $ownerTitle"
        } else {
            "$ownerArtist — $ownerTitle ($ownerAlbum)"
        }
        return "Can't swap — '$candidateTitle' is already linked to $owner."
    }

    private fun newLength(meta: AudioMetadata?, rowDurationMs: Long): Long? {
        val fileMs = meta?.durationMs?.takeIf { it > 0 } ?: return null
        if (rowDurationMs <= 0) return fileMs
        val drift = abs(fileMs - rowDurationMs).toDouble() / fileMs.toDouble()
        return fileMs.takeIf { drift > DURATION_DRIFT_TOLERANCE }
    }

    private fun formatOf(extension: String): String = when (val ext = extension.lowercase()) {
        "m4a", "mp4", "aac" -> "aac"
        "opus", "webm" -> "opus"
        "ogg" -> "vorbis"
        else -> ext
    }

    // -- Unflag & Dismiss ----------------------------------------------------

    actual fun unflagTrack(trackId: Long) {
        if (trackId in activeSwapsState.value) return
        viewModelScope.launch {
            musicRepository.setMatchFlagged(trackId, false)
            _resyncCandidates.update { it - trackId }
        }
    }

    actual fun dismissTrack(trackId: Long) {
        viewModelScope.launch {
            musicRepository.dismissMatch(trackId)
        }
    }

    actual fun dismissAll() {
        viewModelScope.launch {
            uiState.value.tracks.forEach { track ->
                musicRepository.dismissMatch(track.trackId)
            }
        }
    }

    // -- Find it yourself (manual search) ------------------------------------

    actual fun openFinderFor(trackId: Long) {
        focusJob?.cancel()
        focusJob = viewModelScope.launch {
            val state = withTimeoutOrNull(FOCUS_WAIT_MS) {
                uiState.first { s ->
                    !s.isLoading &&
                        (s.flaggedTracks.any { it.trackId == trackId } || s.tracks.any { it.trackId == trackId })
                }
            } ?: run {
                _userMessages.trySend(FOCUS_NOT_FOUND_MESSAGE)
                return@launch
            }
            if (_manualSearch.value != null) return@launch
            val flagged = state.flaggedTracks.firstOrNull { it.trackId == trackId }
            val (artist, title) = if (flagged != null) {
                flagged.artist to flagged.title
            } else {
                state.tracks.first { it.trackId == trackId }.let { it.artist to it.title }
            }
            startManualSearch(trackId, manualSearchQuery(artist, title))
        }
    }

    actual fun toggleManualSearch(trackId: Long, artist: String, title: String) {
        val wasOpenHere = _manualSearch.value?.trackId == trackId
        closeManualSearch()
        if (!wasOpenHere) startManualSearch(trackId, manualSearchQuery(artist, title))
    }

    actual fun searchManually(query: String) {
        val trackId = _manualSearch.value?.trackId ?: return
        startManualSearch(trackId, query)
    }

    actual fun pickManualMatch(candidate: ResyncCandidate) {
        val trackId = _manualSearch.value?.trackId ?: return
        val state = uiState.value
        val flagged = state.flaggedTracks.firstOrNull { it.trackId == trackId }
        val unmatched = state.tracks.firstOrNull { it.trackId == trackId }
        when {
            flagged != null -> approveSwap(flagged, candidate)
            unmatched != null -> approveMatch(unmatched.trackId, unmatched.id, candidate, userPicked = true)
            else -> Log.w(TAG, "find it yourself: trackId=$trackId left the list before the pick")
        }
        closeManualSearch()
    }

    actual fun closeManualSearch() {
        val open = _manualSearch.value ?: return
        manualSearchJob?.cancel()
        manualSearchJob = null
        ++manualSearchGeneration
        _manualSearch.value = null
        stopPreviewIfAmong(open.results)
    }

    private fun stopPreviewIfAmong(results: List<ManualMatch>) {
        val previewing = activePreviewVideoId
            ?: (previewState.value as? PreviewState.Playing)?.videoId
            ?: return
        if (_resyncCandidates.value.values.any { it.videoId == previewing }) return
        if (results.any { it.candidate.videoId == previewing }) stopPreview()
    }

    private fun startManualSearch(trackId: Long, query: String) {
        manualSearchJob?.cancel()
        _manualSearch.value?.let { stopPreviewIfAmong(it.results) }
        val generation = ++manualSearchGeneration
        val words = query.trim()
        if (words.isEmpty()) {
            _manualSearch.value = ManualSearch(trackId = trackId, query = query)
            return
        }
        val exclude = uiState.value.flaggedTracks.firstOrNull { it.trackId == trackId }?.currentYoutubeId
        _manualSearch.value = ManualSearch(
            trackId = trackId,
            query = query,
            searchingMusic = true,
            searchingYouTube = true,
        )
        manualSearchJob = viewModelScope.launch {
            val youTube = async { searchAllOfYouTube(words) }
            val music = searchYouTubeMusic(words)
            val musicRows = manualSearchMatches(music.orEmpty(), emptyList(), exclude)
            val musicOwned = ownedByOtherTracks(trackId, musicRows)
            updateManualSearch(generation) {
                it.copy(
                    results = musicRows.filterNot { row -> row.candidate.videoId in musicOwned },
                    searchingMusic = false,
                )
            }
            val videos = youTube.await()
            val allRows = manualSearchMatches(music.orEmpty(), videos, exclude)
            val owned = musicOwned + ownedByOtherTracks(trackId, allRows.drop(musicRows.size))
            updateManualSearch(generation) {
                it.copy(
                    results = allRows.filterNot { row -> row.candidate.videoId in owned },
                    searchingYouTube = false,
                    failed = music == null && videos.isEmpty(),
                )
            }
        }
    }

    private suspend fun ownedByOtherTracks(trackId: Long, rows: List<ManualMatch>): Set<String> {
        if (rows.isEmpty()) return emptySet()
        return try {
            musicRepository.findByYoutubeIds(rows.map { it.candidate.videoId })
                .filter { it.id != trackId }
                .mapNotNullTo(HashSet()) { it.youtubeId }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "couldn't check video ownership: ${e.message}")
            emptySet()
        }
    }

    private suspend fun searchYouTubeMusic(query: String): List<SearchResultSection>? = try {
        ytMusicApi.searchAll(query).sections
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "YouTube Music search failed for '$query': ${e.message}")
        null
    }

    private suspend fun searchAllOfYouTube(query: String): List<YtDlpSearchResult> = try {
        searchExecutor.searchYtDlpDirect(query, maxResults = MANUAL_YOUTUBE_RESULTS)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "YouTube direct search failed for '$query': ${e.message}")
        emptyList()
    }

    private inline fun updateManualSearch(generation: Long, change: (ManualSearch) -> ManualSearch) {
        if (generation != manualSearchGeneration) return
        _manualSearch.update { open -> open?.let(change) }
    }

    // -- Audio preview -------------------------------------------------------

    actual fun previewRejectedMatch(videoId: String) {
        if (!YouTubeVideoId.isValid(videoId)) return
        if (activePreviewVideoId == videoId &&
            (_previewLoading.value == videoId || (_previewState.value as? PreviewState.Playing)?.videoId == videoId)
        ) {
            return
        }

        previewJob?.cancel()
        activePreviewVideoId = videoId
        _previewLoading.value = videoId

        val candidate = findCandidateMeta(videoId)
        previewJob = viewModelScope.launch {
            try {
                val item = TrackItem(
                    videoId = videoId,
                    title = candidate?.title ?: "Preview",
                    artist = candidate?.artist ?: "",
                    durationSeconds = candidate?.durationSeconds ?: 0.0,
                    thumbnailUrl = candidate?.thumbnailUrl,
                )
                val result = playerRepository.playFromStream(item)
                if (activePreviewVideoId != videoId) return@launch
                if (result is StreamRoutingResult.Item) {
                    _previewState.value = PreviewState.Playing(videoId)
                } else {
                    activePreviewVideoId = null
                    _previewState.value = PreviewState.Idle
                    _userMessages.trySend(PREVIEW_FAILURE_MESSAGE)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Preview failed for $videoId: ${e.message}")
                if (activePreviewVideoId == videoId) {
                    activePreviewVideoId = null
                    _previewState.value = PreviewState.Idle
                    _userMessages.trySend(PREVIEW_FAILURE_MESSAGE)
                }
            } finally {
                if (_previewLoading.value == videoId) {
                    _previewLoading.value = null
                }
            }
        }
    }

    private fun findCandidateMeta(videoId: String): ResyncCandidate? {
        _resyncCandidates.value.values.firstOrNull { it.videoId == videoId }?.let { return it }
        _manualSearch.value?.results?.firstOrNull { it.candidate.videoId == videoId }?.candidate?.let { return it }
        return null
    }

    actual fun stopPreview() {
        val wasPreviewing = activePreviewVideoId != null || _previewState.value is PreviewState.Playing
        previewJob?.cancel()
        previewJob = null
        activePreviewVideoId = null
        _previewLoading.value = null
        _previewState.value = PreviewState.Idle
        if (wasPreviewing) {
            viewModelScope.launch {
                runCatching { playerRepository.pause() }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopPreview()
        resyncJob?.cancel()
        focusJob?.cancel()
        manualSearchJob?.cancel()
    }

    private data class ResyncSearch(
        val trackId: Long,
        val queries: List<String>,
        val albumQuery: String? = null,
        val excludeVideoId: String?,
        val allowExcludedFallback: Boolean,
        val albumTarget: AlbumTarget? = null,
        val skipVideosOwnedByOtherTracks: Boolean = false,
    )

    private data class AlbumTarget(
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Long,
    )
}
