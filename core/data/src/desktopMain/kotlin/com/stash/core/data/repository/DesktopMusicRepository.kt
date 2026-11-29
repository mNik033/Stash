package com.stash.core.data.repository

import com.stash.core.common.matchesArtistCredits
import com.stash.core.data.album.SavedAlbum
import com.stash.core.data.album.SavedAlbums
import com.stash.core.data.album.toSavedAlbum
import com.stash.core.data.blocklist.BlocklistGuard
import com.stash.core.data.db.dao.AlbumSummary
import com.stash.core.data.db.dao.ArtistSummary
import com.stash.core.data.db.dao.DiscoveryQueueDao
import com.stash.core.data.db.dao.DownloadQueueDao
import com.stash.core.data.db.dao.PlaylistDao
import com.stash.core.data.db.dao.SharedMixDao
import com.stash.core.data.db.dao.StashMixRecipeDao
import com.stash.core.data.db.dao.SyncHistoryDao
import com.stash.core.data.db.dao.TrackDao
import com.stash.core.data.db.dao.TrackLikeState
import com.stash.core.data.db.dao.UnmatchedTrackView
import com.stash.core.data.db.entity.PlaylistEntity
import com.stash.core.data.db.entity.PlaylistTrackCrossRef
import com.stash.core.data.db.entity.SyncHistoryEntity
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.data.library.canonicalWordsForSave
import com.stash.core.data.library.findLibraryCopy
import com.stash.core.data.library.findReusableByWords
import com.stash.core.data.mapper.toDomain
import com.stash.core.data.mapper.toEntity
import com.stash.core.data.prefs.LibraryScopePreference
import com.stash.core.data.prefs.StreamingPreference
import com.stash.core.model.DownloadStatus
import com.stash.core.model.DownloadWaitReason
import com.stash.core.model.MusicSource
import com.stash.core.model.Playlist
import com.stash.core.model.PlaylistType
import com.stash.core.model.Track
import com.stash.core.model.share.SharedTrack
import com.stash.core.model.share.toTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DesktopMusicRepository @Inject constructor(
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val syncHistoryDao: SyncHistoryDao,
    private val downloadQueueDao: DownloadQueueDao,
    private val discoveryQueueDao: DiscoveryQueueDao,
    private val blocklistGuard: BlocklistGuard,
    private val streamingPreference: StreamingPreference,
    private val libraryScopePreference: LibraryScopePreference,
    private val sharedMixDao: SharedMixDao,
    private val stashMixRecipeDao: StashMixRecipeDao,
    private val downloadQueueTrigger: com.stash.core.data.sync.DownloadQueueTrigger,
    private val localFileOps: com.stash.core.data.files.LocalFileOps,
    private val downloadJobs: com.stash.core.data.sync.DownloadJobRegistry,
) : MusicRepository {

    /**
     * Startup fixups mirroring Android's `MusicRepositoryImpl.runMigrations()`:
     * resets exhausted retries, clears interrupted sync records, cleans legacy seeder data,
     * reconciles missing/corrupt downloaded files on disk, and drops orphaned sync queue rows.
     */
    suspend fun runStartupMigrations() {
        downloadQueueDao.resetExhaustedRetries()

        val resetSyncs = syncHistoryDao.resetStaleSyncs()
        if (resetSyncs > 0) {
            com.stash.core.common.Log.i("DesktopStartup", "Reset $resetSyncs stale sync record(s)")
        }

        val deletedTracks = trackDao.deleteSeederTracks()
        val deletedPlaylists = playlistDao.deleteSeederPlaylists()
        if (deletedTracks > 0 || deletedPlaylists > 0) {
            com.stash.core.common.Log.i(
                "DesktopStartup",
                "Cleaned seeder data: $deletedTracks tracks, $deletedPlaylists playlists",
            )
        }

        reconcileMissingDownloadedFiles()

        val cancelledOrphans = downloadQueueDao.cancelDownloadsWithNoEnabledPlaylist()
        if (cancelledOrphans > 0) {
            com.stash.core.common.Log.i(
                "DesktopStartup",
                "Cancelled $cancelledOrphans orphan PENDING download(s)",
            )
        }
    }

    private suspend fun reconcileMissingDownloadedFiles() {
        val refs = trackDao.getDownloadedFileRefs()
        if (refs.isEmpty()) return

        val result = classifyDownloadedRefs(refs) {
            localFileOps.classify(it, com.stash.core.common.constants.StashConstants.MIN_PLAYABLE_LOCAL_BYTES)
        }
        if (result.resetIds.isEmpty()) return

        result.junkPaths.forEach { localFileOps.delete(it) }
        trackDao.resetMissingFiles(result.checkedPaths)
        trackDao.bulkResetPathlessDownloads(result.resetIds.filter { it !in result.checkedPaths })
        com.stash.core.common.Log.i(
            "DesktopStartup",
            "Download integrity: scanned ${refs.size} rows, reset ${result.resetIds.size} unusable " +
                "(junkDeleted=${result.junkPaths.size}, nullPath=${result.nullPath})",
        )
    }

    private val _trackDeletions = MutableSharedFlow<Long>(replay = 0, extraBufferCapacity = 64)
    override val trackDeletions: SharedFlow<Long> = _trackDeletions.asSharedFlow()

    override fun getAllTracks(): Flow<List<Track>> =
        trackDao.getLibraryByDateAdded()
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    override fun getLibraryTracksIncludingOnline(): Flow<List<Track>> =
        trackDao.getLibraryWithOnlineByDateAdded()
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> libraryScope(query: (includeNotDownloaded: Boolean, libraryOnly: Boolean) -> Flow<T>): Flow<T> =
        combine(streamingPreference.enabled, libraryScopePreference.inLibraryOnly) { streamOnly, inLibraryOnly ->
            streamOnly to (streamOnly && inLibraryOnly)
        }
            .distinctUntilChanged()
            .flatMapLatest { (streamOnly, libraryOnly) -> query(streamOnly, libraryOnly) }

    override fun getTracksByArtist(artist: String): Flow<List<Track>> =
        libraryScope { includeNotDownloaded, libraryOnly -> trackDao.getByArtist(artist, includeNotDownloaded, libraryOnly) }
            .map { entities ->
                entities
                    .filter { matchesArtistCredits(it.artist, it.albumArtist, artist) }
                    .map { it.toDomain() }
            }
            .flowOn(Dispatchers.Default)

    override fun getTracksByAlbum(album: String, artist: String): Flow<List<Track>> =
        libraryScope { includeNotDownloaded, libraryOnly -> trackDao.getByAlbum(album, includeNotDownloaded, libraryOnly) }
            .map { entities ->
                entities
                    .filter {
                        it.album.equals(album, ignoreCase = true) &&
                            matchesArtistCredits(it.artist, it.albumArtist, artist)
                    }
                    .map { it.toDomain() }
            }
            .flowOn(Dispatchers.Default)

    override fun getTracksByPlaylist(playlistId: Long): Flow<List<Track>> =
        trackDao.getByPlaylist(playlistId, includeStreamable = true)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    override fun getAllArtists(): Flow<List<ArtistSummary>> =
        libraryScope { includeNotDownloaded, libraryOnly -> trackDao.getAllArtists(includeNotDownloaded, libraryOnly) }
            .flowOn(Dispatchers.Default)

    override fun getAllAlbums(): Flow<List<AlbumSummary>> =
        libraryScope { includeNotDownloaded, libraryOnly -> trackDao.getAllAlbums(includeNotDownloaded, libraryOnly) }
            .flowOn(Dispatchers.Default)

    override fun observeSavedAlbums(): Flow<List<SavedAlbum>> =
        playlistDao.observeSavedAlbums()
            .distinctUntilChanged()
            .map { rows -> rows.map { it.toSavedAlbum() } }
            .flowOn(Dispatchers.Default)

    override fun getLibraryAlbums(): Flow<List<SavedAlbum>> =
        combine(observeSavedAlbums(), streamingPreference.enabled) { albums, streamOnly ->
            SavedAlbums.forLibrary(albums, streamOnly)
        }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    override fun getRecentlyAdded(limit: Int): Flow<List<Track>> =
        trackDao.getRecentlyAdded(limit)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    override fun getMostPlayed(limit: Int): Flow<List<Track>> =
        trackDao.getMostPlayed(limit)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    override fun search(query: String): Flow<List<Track>> {
        val sanitized = query.trim()
        if (sanitized.isEmpty()) return flowOf(emptyList())
        return trackDao.search(sanitized, includeStreamable = true)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)
    }

    override suspend fun findByYoutubeIds(videoIds: Collection<String>): List<Track> =
        videoIds.mapNotNull { trackDao.findByYoutubeId(it)?.toDomain() }

    override suspend fun backfillAlbumForTracks(
        videoIds: Collection<String>,
        album: String,
        albumArtist: String,
    ) {
        videoIds.forEach { videoId ->
            val existing = trackDao.findByYoutubeId(videoId) ?: return@forEach
            if (existing.album.isEmpty() && album.isNotEmpty()) {
                trackDao.updateAlbumIfEmpty(existing.id, album)
            }
            if (existing.albumArtist.isEmpty() && albumArtist.isNotEmpty()) {
                trackDao.updateAlbumArtistIfEmpty(existing.id, albumArtist)
            }
        }
    }

    override suspend fun applyStashMixesEnabled(enabled: Boolean) {}

    override suspend fun getAllDownloadedTracks(): List<Track> =
        trackDao.getAllDownloaded().map { it.toDomain() }

    override fun getTrackCount(): Flow<Int> = trackDao.getTotalCount(includeStreamable = true)
    override fun getTotalStorageBytes(): Flow<Long> = trackDao.getTotalStorageBytes()
    override fun getFlacTrackCount(): Flow<Int> = trackDao.getFlacCount()
    override fun getFlacStorageBytes(): Flow<Long> = trackDao.getFlacStorageBytes()
    override fun observeSongCountsBySource(inLibrary: Boolean): Flow<Map<MusicSource, Int>> =
        trackDao.observeSongCountsBySource(inLibrary)
            .map { rows -> rows.associate { it.source to it.songs } }
            .distinctUntilChanged()

    override fun getAllPlaylists(): Flow<List<Playlist>> =
        playlistDao.getAllVisible(includeStreamable = true)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    override suspend fun getPlaylistWithTracks(id: Long): Playlist? {
        val pw = playlistDao.getPlaylistWithTracks(id) ?: return null
        return pw.playlist.toDomain().copy(tracks = pw.tracks.map { it.toDomain() })
    }

    override fun observePlaylist(id: Long): Flow<Playlist?> =
        playlistDao.getByIdFlow(id).map { it?.toDomain() }

    override fun getPlaylistsByType(type: PlaylistType): Flow<List<Playlist>> =
        playlistDao.getByType(type).map { list -> list.map { it.toDomain() } }

    override fun observeLikeState(trackId: Long): Flow<TrackLikeState?> =
        trackDao.observeLikeState(trackId)

    override fun observeTrackById(trackId: Long): Flow<Track?> =
        trackDao.observeById(trackId).map { it?.toDomain() }

    override fun observeTrackByYoutubeId(youtubeId: String): Flow<Track?> =
        trackDao.observeByYoutubeId(youtubeId).map { it?.toDomain() }

    override fun observeDownloadStatus(trackId: Long): Flow<DownloadStatus?> =
        downloadQueueDao.observeStatusForTrack(trackId).distinctUntilChanged()

    override suspend fun recordPlay(trackId: Long) {
        trackDao.incrementPlayCount(trackId)
        trackDao.updateLastPlayed(trackId, System.currentTimeMillis())
    }

    override suspend fun insertTrack(track: Track): Long =
        trackDao.insert(track.toEntity())

    override suspend fun ensureTrackPersisted(track: Track): Long {
        val syntheticId = !track.youtubeId.isNullOrBlank() &&
            (track.id == track.youtubeId.hashCode().toLong() || track.id < 0L)
        if (track.id > 0L && !syntheticId) {
            val existing = trackDao.getById(track.id)
            if (existing != null) {
                backfillFrom(existing, track)
                return existing.id
            }
        }
        val ytId = track.youtubeId
        if (!ytId.isNullOrBlank()) {
            val byYt = trackDao.findByYoutubeId(ytId)
            if (byYt != null) {
                backfillFrom(byYt, track)
                return byYt.id
            }
        }
        val spUri = track.spotifyUri
        if (!spUri.isNullOrBlank()) {
            val bySp = trackDao.findBySpotifyUri(spUri)
            if (bySp != null) {
                backfillFrom(bySp, track)
                return bySp.id
            }
        }
        trackDao.findReusableByWords(
            title = track.title,
            artist = track.artist,
            youtubeId = track.youtubeId,
            spotifyUri = track.spotifyUri,
            forDownload = false,
        )?.let { existing ->
            backfillFrom(existing, track, trustIsrc = false)
            return existing.id
        }
        val (cTitle, cArtist) = blocklistGuard.canonicalWordsForSave(track.title, track.artist)
        return trackDao.insert(
            track.toEntity().copy(
                id = 0L,
                canonicalTitle = cTitle,
                canonicalArtist = cArtist,
                isStreamable = true,
            )
        )
    }

    private suspend fun backfillFrom(
        existing: TrackEntity,
        incoming: Track,
        trustIsrc: Boolean = true,
    ) {
        if (existing.durationMs <= 0L && incoming.durationMs > 0L) {
            trackDao.backfillDurationIfMissing(existing.id, incoming.durationMs)
        }
        if (trustIsrc) {
            incoming.isrc?.takeIf { it.isNotBlank() }?.let {
                trackDao.backfillIsrcIfMissing(existing.id, it)
            }
        }
        if (existing.album.isBlank() && incoming.album.isNotBlank() && incoming.albumArtist.isNotBlank()) {
            trackDao.updateAlbumIfEmpty(existing.id, incoming.album)
        }
        if (existing.albumArtist.isBlank() && incoming.albumArtist.isNotBlank()) {
            trackDao.updateAlbumArtistIfEmpty(existing.id, incoming.albumArtist)
        }
        if (existing.albumArtUrl.isNullOrBlank() && !incoming.albumArtUrl.isNullOrBlank()) {
            trackDao.fillMissingAlbumArtUrl(existing.id, incoming.albumArtUrl!!)
        }
    }

    override suspend fun ensureExactTrackPersisted(track: SharedTrack): Long {
        val yt = track.youtubeId?.takeIf { it.isNotBlank() }?.let { trackDao.findByYoutubeId(it) }
        if (yt != null) return yt.id
        val spUri = track.spotifyId?.takeIf { it.isNotBlank() }?.let { "spotify:track:$it" }
        if (spUri != null) {
            val sp = trackDao.findBySpotifyUri(spUri)
            if (sp != null) return sp.id
        }
        val isrcMatch = track.isrc?.takeIf { it.isNotBlank() }?.let { trackDao.findByIsrc(it) }
        if (isrcMatch != null) return isrcMatch.id

        val domainTrack = track.toTrack()
        val (cTitle, cArtist) = blocklistGuard.canonicalWordsForSave(domainTrack.title, domainTrack.artist)
        return trackDao.insert(
            domainTrack.toEntity().copy(
                id = 0L,
                canonicalTitle = cTitle,
                canonicalArtist = cArtist,
                isStreamable = true,
            )
        )
    }

    override suspend fun deleteTrack(track: Track): Boolean {
        track.filePath?.let { path ->
            runCatching { File(path).delete() }
        }
        trackDao.delete(track.toEntity())
        _trackDeletions.emit(track.id)
        return true
    }

    override suspend fun queueDownload(trackId: Long): Boolean =
        requestDownload(trackId) == DownloadRequestResult.QUEUED

    override suspend fun requestDownload(trackId: Long): DownloadRequestResult {
        val entity = trackDao.getById(trackId) ?: return DownloadRequestResult.NOT_QUEUED
        if (entity.soundCloudPreview) return DownloadRequestResult.NOT_QUEUED
        if (entity.isDownloaded) return DownloadRequestResult.NOT_QUEUED

        val copy = runCatching {
            trackDao.findLibraryCopy(
                title = entity.title,
                artist = entity.artist,
                durationMs = entity.durationMs,
                youtubeId = entity.youtubeId,
                soundCloudId = entity.soundCloudId,
                excludeTrackId = entity.id,
                explicit = entity.explicit,
            )
        }.getOrNull()
        if (copy != null) {
            return DownloadRequestResult.ALREADY_ON_PHONE
        }

        val existingId = downloadQueueDao.getByTrackId(trackId)?.id
        val reuse = existingId?.let { requeueTappedRow(it) }
        if (reuse == TapRequeue.DOWNLOADING) return DownloadRequestResult.QUEUED
        val queueId = existingId?.takeIf { reuse == TapRequeue.REQUEUED }
            ?: downloadQueueDao.insert(
                com.stash.core.data.db.entity.DownloadQueueEntity(
                    trackId = trackId,
                    syncId = null,
                    searchQuery = "${entity.artist} - ${entity.title}",
                    youtubeUrl = entity.youtubeId?.let { "https://music.youtube.com/watch?v=$it" },
                    userRequested = true,
                )
            )
        downloadQueueTrigger.enqueue(queueId)
        return DownloadRequestResult.QUEUED
    }

    private enum class TapRequeue { DOWNLOADING, REQUEUED, GONE }

    /**
     * Resets a tapped song's queue row to PENDING unless a live download job in this process is
     * actively downloading it (in which case we only mark `user_requested = 1` and let it finish).
     * Mirrors Android's `MusicRepositoryImpl.requeueTappedRow`.
     */
    private suspend fun requeueTappedRow(queueId: Long): TapRequeue = downloadJobs.withClaimsHeld {
        when {
            downloadJobs.isLive(queueId) &&
                downloadQueueDao.getStatusById(queueId) == DownloadStatus.IN_PROGRESS -> {
                downloadQueueDao.markUserRequested(queueId)
                TapRequeue.DOWNLOADING
            }
            downloadQueueDao.requeueForTap(queueId) == 1 -> TapRequeue.REQUEUED
            else -> TapRequeue.GONE
        }
    }
    override suspend fun downloadWaitReason(trackId: Long): DownloadWaitReason? =
        downloadQueueDao.getByTrackId(trackId)
            ?.takeIf { it.status == DownloadStatus.WAITING_FOR_LOSSLESS }
            ?.let { DownloadWaitReason.fromCode(it.errorMessage) }

    override suspend fun removeDownload(trackId: Long) {
        val entity = trackDao.getById(trackId) ?: return
        entity.filePath?.let { runCatching { File(it).delete() } }
        downloadQueueDao.deleteByTrackId(trackId)
        trackDao.clearDownloadState(trackId)
    }

    override suspend fun queueDownloadsForPlaylist(playlistId: Long, background: Boolean): Int {
        val moved = if (streamingPreference.current()) downloadQueueDao.moveSyncRowsToDiscovery(playlistId) else 0
        val tracks = trackDao.getByPlaylist(playlistId, includeStreamable = true).first()
        val candidates = tracks.filter { !it.isDownloaded && !it.matchDismissed && !it.soundCloudPreview }
        if (candidates.isEmpty()) {
            if (moved > 0) downloadQueueTrigger.triggerDrain()
            return moved
        }

        val entries = candidates.mapNotNull { entity ->
            if (downloadQueueDao.hasRowToLeaveAlone(entity.id)) return@mapNotNull null
            com.stash.core.data.db.entity.DownloadQueueEntity(
                trackId = entity.id,
                syncId = null,
                searchQuery = "${entity.artist} - ${entity.title}",
                youtubeUrl = entity.youtubeId?.let { "https://music.youtube.com/watch?v=$it" },
                userRequested = false,
            )
        }
        if (entries.isNotEmpty()) {
            downloadQueueDao.insertAll(entries)
        }
        if (moved > 0 || entries.isNotEmpty()) {
            downloadQueueTrigger.triggerDrain()
        }
        return moved + entries.size
    }
    override suspend fun queueKeptPlaylists(manualSync: Boolean, runningSync: Long?): Int {
        runCatching { downloadQueueDao.cancelLeftoverDiscoveryDownloads() }
        val playlistIds = playlistDao.getKeepOfflinePlaylistIds()
        var total = 0
        for (id in playlistIds) {
            total += queueDownloadsForPlaylist(id, background = false)
        }
        if (total > 0 || downloadQueueDao.hasPendingDiscoveryDownload()) {
            downloadQueueTrigger.triggerDrain()
        }
        return total
    }

    override suspend fun countSongsToQueue(playlistId: Long): Int {
        val tracks = trackDao.getByPlaylist(playlistId, includeStreamable = true).first()
        return tracks.count { entity ->
            !entity.isDownloaded && !entity.matchDismissed && !entity.soundCloudPreview &&
                !downloadQueueDao.hasRowToLeaveAlone(entity.id)
        }
    }

    override suspend fun keepUnlistedInYourDownloads(trackIds: List<Long>): Int {
        val unlisted = trackIds.distinct().chunked(500).flatMap { trackDao.idsInNoPlaylistRaw(it) }
        if (unlisted.isNotEmpty()) {
            val mixId = ensureDownloadsMixSeeded()
            for (id in unlisted) {
                runCatching {
                    playlistDao.insertCrossRef(
                        com.stash.core.data.db.entity.PlaylistTrackCrossRef(
                            playlistId = mixId,
                            trackId = id,
                            position = 0,
                        ),
                    )
                }
            }
            playlistDao.updateTrackCount(mixId, trackDao.countByPlaylist(mixId, includeStreamable = true))
        }
        return unlisted.size
    }
    override suspend fun resumeWaitingDownloads(tap: Boolean) {
        runCatching {
            val dropped = downloadQueueDao.cancelLeftoverDiscoveryDownloads()
            if (dropped > 0) {
                com.stash.core.common.Log.i("DesktopMusicRepo", "Cancelled $dropped leftover download(s)")
            }
        }
        if (downloadQueueDao.hasPendingDiscoveryDownload() ||
            downloadQueueDao.pendingUserRequestedSyncDownloads().isNotEmpty()
        ) {
            downloadQueueTrigger.triggerDrain()
        }
    }

    override suspend fun setPlaylistDownload(playlistId: Long, on: Boolean): Int {
        playlistDao.setKeepOffline(playlistId, on)
        return if (on) {
            queueDownloadsForPlaylist(playlistId, background = false)
        } else {
            downloadQueueDao.cancelWaitingForPlaylist(playlistId)
            0
        }
    }

    override suspend fun removeDownloadsForPlaylist(playlistId: Long): Int {
        val tracks = trackDao.getByPlaylist(playlistId, includeStreamable = true).first()
        val downloaded = tracks.filter { it.isDownloaded }
        for (entity in downloaded) {
            entity.filePath?.let { runCatching { File(it).delete() } }
            downloadQueueDao.deleteByTrackId(entity.id)
            trackDao.clearDownloadState(entity.id)
        }
        return downloaded.size
    }

    override suspend fun removePlaylist(playlist: Playlist) {
        playlistDao.delete(playlist.toEntity())
    }

    override suspend fun ensureDownloadsMixSeeded(): Long =
        playlistDao.ensurePlaylist(
            PlaylistEntity(
                name = "Your Downloads",
                type = PlaylistType.DOWNLOADS_MIX,
                source = MusicSource.BOTH,
                sourceId = "stash_downloads_mix",
                isActive = true,
                syncEnabled = false,
                keepOffline = false,
            )
        )

    override suspend fun linkTrackToDownloadsMix(trackId: Long) {
        if (trackId <= 0L || trackDao.getById(trackId) == null) return
        val playlistId = ensureDownloadsMixSeeded()
        val pos = playlistDao.getNextPosition(playlistId)
        try {
            playlistDao.insertCrossRef(
                PlaylistTrackCrossRef(
                    playlistId = playlistId,
                    trackId = trackId,
                    position = pos,
                    addedAt = Instant.now(),
                )
            )
        } catch (e: Exception) {
            com.stash.core.common.Log.w("DesktopMusicRepo", "linkTrackToDownloadsMix failed for trackId=$trackId", e)
        }
    }

    override suspend fun updatePlaylistArtUrl(playlistId: Long, artUrl: String?) {
        playlistDao.updateArtUrl(playlistId, artUrl)
    }

    override suspend fun setPlaylistPinned(playlistId: Long, pinned: Boolean) {
        playlistDao.setPinned(playlistId, pinned)
    }

    override suspend fun setPlaylistPinnedToHome(playlistId: Long, pinnedAt: Long?) {
        playlistDao.setPinnedToHome(playlistId, pinnedAt)
    }

    override suspend fun setMixFavorite(playlistId: Long, favorite: Boolean) {
        playlistDao.setHomeVisibility(
            playlistId,
            hidden = false,
            pinnedAt = if (favorite) System.currentTimeMillis() else null,
        )
    }

    override suspend fun cleanOrphanedMixTracks(): Int = 0
    override suspend fun cancelPendingDownloadsForSource(source: String): Int =
        downloadQueueDao.cancelDownloadsForSource(source)

    override suspend fun createPlaylist(name: String): Long =
        playlistDao.insert(
            PlaylistEntity(
                name = name,
                sourceId = "custom_${java.util.UUID.randomUUID()}",
                type = PlaylistType.CUSTOM,
                source = MusicSource.BOTH,
                isActive = true,
                syncEnabled = true,
                keepOffline = false,
            )
        )

    override suspend fun ensureCustomPlaylist(name: String, sourceId: String, artUrl: String?): Long =
        playlistDao.ensurePlaylist(
            PlaylistEntity(
                name = name,
                sourceId = sourceId,
                artUrl = artUrl,
                type = PlaylistType.CUSTOM,
                source = MusicSource.BOTH,
                isActive = true,
                syncEnabled = true,
                keepOffline = false,
            )
        )

    private suspend fun recountPlaylistTracks(playlistId: Long) {
        playlistDao.updateTrackCount(
            playlistId,
            trackDao.countByPlaylist(playlistId, includeStreamable = true),
        )
    }

    override suspend fun addTrackToPlaylist(trackId: Long, playlistId: Long) {
        if (trackId <= 0L || trackDao.getById(trackId) == null || playlistDao.getById(playlistId) == null) return
        val pos = playlistDao.getNextPosition(playlistId)
        try {
            playlistDao.insertCrossRef(
                PlaylistTrackCrossRef(
                    playlistId = playlistId,
                    trackId = trackId,
                    position = pos,
                    addedAt = Instant.now(),
                    locallyAdded = true,
                )
            )
            recountPlaylistTracks(playlistId)
        } catch (e: Exception) {
            com.stash.core.common.Log.w("DesktopMusicRepo", "addTrackToPlaylist failed for trackId=$trackId", e)
        }
    }

    override suspend fun addTracksToPlaylist(trackIds: List<Long>, playlistId: Long) {
        withContext(NonCancellable) {
            if (playlistDao.getById(playlistId) == null) return@withContext
            val present = trackIds.filter { id ->
                id > 0L && runCatching { trackDao.getById(id) != null }.getOrDefault(false)
            }
            if (present.isNotEmpty()) {
                val start = playlistDao.getNextPosition(playlistId)
                val now = Instant.now()
                val refs = present.mapIndexed { i, trackId ->
                    PlaylistTrackCrossRef(
                        playlistId = playlistId,
                        trackId = trackId,
                        position = start + i,
                        addedAt = now,
                        locallyAdded = true,
                    )
                }
                try {
                    playlistDao.insertAllCrossRefs(refs)
                    recountPlaylistTracks(playlistId)
                } catch (e: Exception) {
                    com.stash.core.common.Log.w("DesktopMusicRepo", "addTracksToPlaylist batch failed", e)
                }
            }
        }
    }

    override suspend fun createPlaylistWithTracks(name: String, trackIds: List<Long>): Long {
        val playlistId = createPlaylist(name)
        addTracksToPlaylist(trackIds, playlistId)
        return playlistId
    }

    override suspend fun removeTrackFromPlaylist(trackId: Long, playlistId: Long) {
        playlistDao.softDeleteTrackFromPlaylist(playlistId, trackId)
        recountPlaylistTracks(playlistId)
    }

    override fun getUserCreatedPlaylists(): Flow<List<Playlist>> =
        playlistDao.getUserCreatedPlaylists().map { list -> list.map { it.toDomain() } }

    override fun getPickablePlaylists(): Flow<List<Playlist>> =
        playlistDao.getPickablePlaylists().map { list -> list.map { it.toDomain() } }

    override fun getUnmatchedTracks(): Flow<List<UnmatchedTrackView>> = downloadQueueDao.getUnmatchedTracks()
    override fun getUnmatchedCount(): Flow<Int> = downloadQueueDao.getUnmatchedCount()
    override suspend fun dismissMatch(trackId: Long) {
        trackDao.dismissMatch(trackId)
    }

    override suspend fun setMatchFlagged(trackId: Long, flagged: Boolean) {
        trackDao.updateMatchFlagged(trackId, flagged)
    }

    override fun getFlaggedTracks(): Flow<List<TrackEntity>> = trackDao.getFlaggedTracks()
    override fun getFlaggedCount(): Flow<Int> = trackDao.getFlaggedCount()

    override suspend fun removeTrackFromPlaylistAndMaybeDelete(
        trackId: Long,
        fromPlaylistId: Long,
        alsoBlacklist: Boolean,
    ): MusicRepository.CascadeRemovalSummary {
        playlistDao.softDeleteTrackFromPlaylist(fromPlaylistId, trackId)
        recountPlaylistTracks(fromPlaylistId)
        return MusicRepository.CascadeRemovalSummary(
            deleted = 0,
            keptProtected = 1,
            keptElsewhere = 0,
            blacklisted = 0,
        )
    }

    override suspend fun deletePlaylistWithCascade(
        playlistId: Long,
        alsoBlacklist: Boolean,
    ): MusicRepository.CascadeRemovalSummary {
        playlistDao.getById(playlistId)?.let { playlistDao.delete(it) }
        return MusicRepository.CascadeRemovalSummary(
            deleted = 0,
            keptProtected = 0,
            keptElsewhere = 0,
            blacklisted = 0,
        )
    }

    override suspend fun isTrackProtectedExcluding(trackId: Long, excludePlaylistId: Long): Boolean =
        trackDao.isTrackInProtectedPlaylistExcluding(trackId, excludePlaylistId)

    override suspend fun blacklistTrack(trackId: Long) {}
    override suspend fun unblacklistTrack(trackId: Long) {}

    override suspend fun getLatestSync(): SyncHistoryEntity? = syncHistoryDao.getLatest()
    override fun observeLatestSync(): Flow<SyncHistoryEntity?> = syncHistoryDao.observeLatest()
    override fun getAllSyncHistory(): Flow<List<SyncHistoryEntity>> = syncHistoryDao.observeAll()

    override suspend fun applyStreamingMode(enabled: Boolean) {
        streamingPreference.setEnabled(enabled)
    }
}
