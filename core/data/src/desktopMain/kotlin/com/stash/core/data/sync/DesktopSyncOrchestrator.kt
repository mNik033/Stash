package com.stash.core.data.sync

import com.stash.core.auth.TokenManager
import com.stash.core.auth.model.AuthState
import com.stash.core.common.Log
import com.stash.core.data.album.SavedAlbums
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.db.entity.PlaylistEntity
import com.stash.core.data.db.entity.PlaylistTrackCrossRef
import com.stash.core.data.db.entity.SyncHistoryEntity
import com.stash.core.data.prefs.StreamingPreference
import com.stash.core.data.repository.MusicRepository
import com.stash.core.model.MusicSource
import com.stash.core.model.PlaylistType
import com.stash.core.model.SyncMode
import com.stash.core.model.SyncResult
import com.stash.core.model.SyncState
import com.stash.core.model.SyncTrigger
import com.stash.core.model.Track
import com.stash.data.soundcloud.SoundCloudClient
import com.stash.data.spotify.SpotifyApiClient
import com.stash.data.spotify.model.SpotifyTrackObject
import com.stash.data.ytmusic.YTMusicApiClient
import com.stash.data.ytmusic.model.MusicVideoType
import com.stash.data.ytmusic.model.YTMusicTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Centralized remote sync orchestrator for Desktop.
 *
 * Fetches playlists, liked songs, mixes, and saved albums from all connected accounts
 * (Spotify, YouTube Music, and SoundCloud), persists deduplicated tracks and playlist
 * memberships into [StashDatabase], logs live progress to [SyncLog] and [SyncStateManager],
 * and kicks [DownloadQueueTrigger] when in Download mode or when playlists are kept offline.
 */
@Singleton
class DesktopSyncOrchestrator @Inject constructor(
    private val tokenManager: TokenManager,
    private val spotifyAccounts: com.stash.core.auth.spotify.SpotifyAccounts,
    private val spotifyApi: SpotifyApiClient,
    private val ytMusicApi: YTMusicApiClient,
    private val soundCloudClient: SoundCloudClient,
    private val database: StashDatabase,
    private val musicRepository: MusicRepository,
    private val streamingPreference: StreamingPreference,
    private val syncPreferences: DesktopSyncPreferences,
    private val downloadQueueTrigger: DownloadQueueTrigger,
    private val syncStateManager: SyncStateManager,
    private val syncLog: SyncLog,
    private val spotifyLikedSongsFetch: com.stash.core.data.social.SpotifyLikedSongsFetch,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val runLock = Mutex()
    @Volatile private var activeJob: Job? = null

    fun startManualSync() {
        scope.launch {
            runLock.withLock {
                if (activeJob?.isActive == true) return@withLock
                activeJob = scope.launch { executeSync(SyncTrigger.MANUAL) }
            }
        }
    }

    fun cancel() {
        val job = activeJob
        if (job != null && job.isActive) {
            syncLog.warn("Sync cancelled by user")
            job.cancel()
        }
        syncStateManager.reset()
    }

    private suspend fun executeSync(trigger: SyncTrigger) {
        val streamOnly = streamingPreference.current()
        val settings = syncPreferences.current()
        val syncHistoryDao = database.syncHistoryDao()
        val syncId = syncHistoryDao.insert(
            SyncHistoryEntity(
                startedAt = Instant.now(),
                status = SyncState.FETCHING_PLAYLISTS,
                trigger = trigger,
                streamingMode = streamOnly,
            ),
        )

        var playlistsChecked = 0
        var newTracksFound = 0
        val warnings = mutableListOf<String>()

        syncLog.beginRun("Starting desktop sync (${if (streamOnly) "Stream only" else "Download mode"})")
        syncStateManager.onAuthenticating()

        try {
            val spotifyConnected = spotifyAccounts.spotifyAuthState.value is AuthState.Connected
            val youtubeConnected = tokenManager.youTubeAuthState.value is AuthState.Connected
            val scSession = runCatching { tokenManager.soundCloudSession.first() }.getOrNull()

            if (!spotifyConnected && !youtubeConnected && scSession == null) {
                syncLog.warn("No connected music accounts — nothing to fetch")
            }

            syncStateManager.onFetchingPlaylists(0)

            // 1. Spotify
            if (spotifyConnected) {
                val (checked, added) = syncSpotify(
                    settings = settings,
                    onPlaylistProgress = {
                        playlistsChecked++
                        syncStateManager.onFetchingPlaylists(playlistsChecked)
                    },
                    onWarning = { warnings += it },
                )
                newTracksFound += added
                Log.i(TAG, "Spotify sync finished: playlists=$checked, tracksAdded=$added")
            }

            // 2. YouTube Music
            if (youtubeConnected) {
                val (checked, added) = syncYouTube(
                    settings = settings,
                    onPlaylistProgress = {
                        playlistsChecked++
                        syncStateManager.onFetchingPlaylists(playlistsChecked)
                    },
                    onWarning = { warnings += it },
                )
                newTracksFound += added
                Log.i(TAG, "YouTube Music sync finished: playlists=$checked, tracksAdded=$added")
            }

            // 3. SoundCloud
            if (scSession != null) {
                val (checked, added) = syncSoundCloud(
                    session = scSession,
                    settings = settings,
                    onPlaylistProgress = {
                        playlistsChecked++
                        syncStateManager.onFetchingPlaylists(playlistsChecked)
                    },
                    onWarning = { warnings += it },
                )
                newTracksFound += added
                Log.i(TAG, "SoundCloud sync finished: playlists=$checked, tracksAdded=$added")
            }

            syncStateManager.onFinalizing()

            // Post-sync download queueing
            if (!streamOnly) {
                val queued = runCatching { musicRepository.queueKeptPlaylists(manualSync = true) }.getOrDefault(0)
                if (queued > 0) {
                    syncLog.info("Queued $queued track(s) for download")
                }
                downloadQueueTrigger.triggerDrain()
            } else {
                // Still queue kept-offline playlists in stream-only mode.
                val queued = runCatching { musicRepository.queueKeptPlaylists(manualSync = true) }.getOrDefault(0)
                if (queued > 0) {
                    syncLog.info("Queued $queued track(s) from offline playlists")
                    downloadQueueTrigger.triggerDrain()
                }
            }

            syncHistoryDao.updateSyncResult(
                id = syncId,
                status = SyncState.COMPLETED,
                completedAt = System.currentTimeMillis(),
                errorMessage = null,
                playlistsChecked = playlistsChecked,
                newTracksFound = newTracksFound,
            )
            if (warnings.isNotEmpty()) {
                syncHistoryDao.updateDiagnostics(syncId, warnings.joinToString("; "))
            }
            syncLog.success("Sync complete: $playlistsChecked playlists checked, $newTracksFound track links updated")
            syncStateManager.onCompleted()
        } catch (e: CancellationException) {
            syncHistoryDao.updateSyncResult(
                id = syncId,
                status = SyncState.CANCELLED,
                completedAt = System.currentTimeMillis(),
                errorMessage = "Cancelled by user",
                playlistsChecked = playlistsChecked,
                newTracksFound = newTracksFound,
            )
            syncStateManager.reset()
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Desktop sync failed", e)
            syncLog.error("Sync failed: ${e.message ?: "Unknown error"}")
            syncHistoryDao.updateSyncResult(
                id = syncId,
                status = SyncState.FAILED,
                completedAt = System.currentTimeMillis(),
                errorMessage = e.message ?: "Unknown error",
                playlistsChecked = playlistsChecked,
                newTracksFound = newTracksFound,
            )
            syncStateManager.onError(e.message ?: "Sync failed", e)
        } finally {
            syncStateManager.reset()
        }
    }

    private suspend fun syncSpotify(
        settings: DesktopSyncSettings,
        onPlaylistProgress: () -> Unit,
        onWarning: (String) -> Unit,
    ): Pair<Int, Int> {
        var checked = 0
        var addedTotal = 0
        syncLog.info("Fetching Spotify library…")

        // 1. Liked Songs (paginated)
        val likedTracks = mutableListOf<Track>()
        var offset = 0
        var likedPartial = false
        while (offset < MAX_SPOTIFY_LIKED_OFFSET) {
            when (val res = spotifyApi.getLikedSongs(limit = 50, offset = offset)) {
                is SyncResult.Success -> {
                    val page = res.data
                    likedTracks += page.tracks.mapNotNull { it.track?.toDomainTrack() }
                    if (page.rawItemCount < 50) break
                    offset += page.rawItemCount
                }
                is SyncResult.Empty -> break
                is SyncResult.Error -> {
                    if (res.httpCode == 401 || res.httpCode == 403) {
                        syncStateManager.onAuthExpiryProbed(
                            syncStateManager.authExpiry.value.copy(spotifyExpired = true),
                        )
                        val msg = "Spotify session expired — reconnect in Settings"
                        syncLog.error(msg)
                        onWarning(msg)
                        return checked to addedTotal
                    }
                    likedPartial = true
                    val msg = "Spotify Liked Songs stopped at $offset: ${res.message}"
                    syncLog.warn(msg)
                    onWarning(msg)
                    break
                }
            }
        }
        if (likedTracks.isNotEmpty()) {
            addedTotal += upsertPlaylistWithTracks(
                sourceId = "spotify_liked_songs",
                name = "Liked Songs",
                type = PlaylistType.LIKED_SONGS,
                source = MusicSource.SPOTIFY,
                artUrl = likedTracks.firstNotNullOfOrNull { it.albumArtUrl },
                tracks = likedTracks,
                syncMode = settings.spotifySyncMode,
                partial = likedPartial,
            )
            spotifyLikedSongsFetch.fetched(complete = !likedPartial, at = System.currentTimeMillis())
            checked++
            onPlaylistProgress()
            syncLog.success("Spotify Liked Songs — ${likedTracks.size} tracks")
        }

        // 2. User Playlists (including folders)
        val discoveredPlaylists = mutableListOf<com.stash.data.spotify.model.SpotifyPlaylistItem>()
        val seenIds = HashSet<String>()
        val foldersToVisit = ArrayDeque<String?>().apply { add(null) }
        val visitedFolders = HashSet<String?>()
        while (foldersToVisit.isNotEmpty()) {
            val folder = foldersToVisit.removeFirst()
            if (!visitedFolders.add(folder)) continue
            var plOffset = 0
            while (plOffset < 1000) {
                val page = spotifyApi.getUserPlaylists(limit = 50, offset = plOffset, folderUri = folder)
                if (!page.isComplete && page.rawItemCount == 0) break
                for (item in page.playlists) {
                    if (seenIds.add(item.id)) discoveredPlaylists += item
                }
                page.folderUris.forEach { f -> if (f !in visitedFolders) foldersToVisit.add(f) }
                if (page.rawItemCount < 50) break
                plOffset += page.rawItemCount
            }
        }

        for (pl in discoveredPlaylists) {
            when (val res = spotifyApi.getPlaylistTracks(pl.id)) {
                is SyncResult.Success -> {
                    val tracks = res.data.tracks.mapNotNull { it.track?.toDomainTrack() }
                    addedTotal += upsertPlaylistWithTracks(
                        sourceId = pl.id,
                        name = pl.name,
                        type = PlaylistType.CUSTOM,
                        source = MusicSource.SPOTIFY,
                        artUrl = pl.images?.firstOrNull()?.url ?: tracks.firstNotNullOfOrNull { it.albumArtUrl },
                        tracks = tracks,
                        syncMode = settings.spotifySyncMode,
                        partial = res.data.partial,
                    )
                    checked++
                    onPlaylistProgress()
                    syncLog.info("Spotify · ${pl.name} — ${tracks.size} tracks")
                }
                is SyncResult.Empty -> {
                    checked++
                    onPlaylistProgress()
                }
                is SyncResult.Error -> {
                    if (res.httpCode == 401 || res.httpCode == 403) {
                        syncStateManager.onAuthExpiryProbed(
                            syncStateManager.authExpiry.value.copy(spotifyExpired = true),
                        )
                        onWarning("Spotify session expired while reading ${pl.name}")
                        break
                    }
                    syncLog.warn("Skipped Spotify playlist '${pl.name}': ${res.message}")
                    onWarning("Spotify '${pl.name}': ${res.message}")
                }
            }
        }

        // 3. Daily Mixes
        if (settings.discoverAutoMixes) {
            when (val res = spotifyApi.getDailyMixes()) {
                is SyncResult.Success -> {
                    for (mix in res.data) {
                        val tracksRes = spotifyApi.getPlaylistTracks(mix.id)
                        if (tracksRes is SyncResult.Success) {
                            val tracks = tracksRes.data.tracks.mapNotNull { it.track?.toDomainTrack() }
                            addedTotal += upsertPlaylistWithTracks(
                                sourceId = mix.id,
                                name = mix.name,
                                type = PlaylistType.DAILY_MIX,
                                source = MusicSource.SPOTIFY,
                                artUrl = mix.images?.firstOrNull()?.url ?: tracks.firstNotNullOfOrNull { it.albumArtUrl },
                                tracks = tracks,
                                syncMode = SyncMode.REFRESH,
                                partial = tracksRes.data.partial,
                                defaultSyncEnabled = false,
                            )
                            checked++
                            onPlaylistProgress()
                            syncLog.info("Spotify Mix · ${mix.name} — ${tracks.size} tracks")
                        }
                    }
                }
                else -> Unit
            }
        }

        // 4. Saved Albums (first 100 newest saved albums)
        if (settings.syncSpotifySavedAlbums) {
            val albumsPage = spotifyApi.getSavedAlbumsPage(limit = 50, offset = 0)
            for (album in albumsPage.albums.take(30)) {
                val tracklist = spotifyApi.getAlbumTracks(album.id) ?: continue
                val tracks = tracklist.tracks.map { t ->
                    Track(
                        id = 0L,
                        title = t.name,
                        artist = t.artists.joinToString(", "),
                        album = album.name,
                        albumArtist = album.artists.joinToString(", "),
                        durationMs = t.durationMs,
                        spotifyUri = "spotify:track:${t.id}",
                        explicit = t.explicit,
                        albumArtUrl = album.coverUrl,
                        source = MusicSource.SPOTIFY,
                        isStreamable = true,
                    )
                }
                if (tracks.isNotEmpty()) {
                    addedTotal += upsertPlaylistWithTracks(
                        sourceId = SavedAlbums.sourceId("spotify", album.id),
                        name = album.name,
                        type = PlaylistType.CUSTOM,
                        source = MusicSource.SPOTIFY,
                        artUrl = album.coverUrl,
                        tracks = tracks,
                        syncMode = settings.spotifySyncMode,
                        partial = false,
                        defaultSyncEnabled = false,
                    )
                    checked++
                    onPlaylistProgress()
                }
            }
        }

        return checked to addedTotal
    }

    private suspend fun syncYouTube(
        settings: DesktopSyncSettings,
        onPlaylistProgress: () -> Unit,
        onWarning: (String) -> Unit,
    ): Pair<Int, Int> {
        var checked = 0
        var addedTotal = 0
        syncLog.info("Fetching YouTube Music library…")

        // 1. Liked Songs
        when (val res = ytMusicApi.getLikedSongs()) {
            is SyncResult.Success -> {
                val filtered = if (settings.youtubeLikedStudioOnly) {
                    res.data.tracks.filter {
                        it.musicVideoType == null || it.musicVideoType == MusicVideoType.ATV
                    }
                } else {
                    res.data.tracks
                }
                val tracks = filtered.map { it.toDomainTrack() }
                addedTotal += upsertPlaylistWithTracks(
                    sourceId = "LM",
                    name = "YouTube Liked Songs",
                    type = PlaylistType.LIKED_SONGS,
                    source = MusicSource.YOUTUBE,
                    artUrl = tracks.firstNotNullOfOrNull { it.albumArtUrl },
                    tracks = tracks,
                    syncMode = settings.youtubeSyncMode,
                    partial = res.data.partial,
                )
                checked++
                onPlaylistProgress()
                syncLog.success("YouTube Liked Songs — ${tracks.size} tracks")
            }
            is SyncResult.Empty -> Unit
            is SyncResult.Error -> {
                if (res.httpCode == 401 || res.httpCode == 403) {
                    syncStateManager.onAuthExpiryProbed(
                        syncStateManager.authExpiry.value.copy(youtubeExpired = true),
                    )
                    val msg = "YouTube Music session expired — reconnect in Settings"
                    syncLog.error(msg)
                    onWarning(msg)
                    return checked to addedTotal
                }
                syncLog.warn("YouTube Liked Songs failed: ${res.message}")
                onWarning("YouTube Liked Songs: ${res.message}")
            }
        }

        // 2. User Playlists
        when (val res = ytMusicApi.getUserPlaylists()) {
            is SyncResult.Success -> {
                for (pl in res.data.playlists) {
                    when (val tracksRes = ytMusicApi.getPlaylistTracks(pl.playlistId)) {
                        is SyncResult.Success -> {
                            val tracks = tracksRes.data.tracks.map { it.toDomainTrack() }
                            addedTotal += upsertPlaylistWithTracks(
                                sourceId = pl.playlistId,
                                name = pl.title,
                                type = PlaylistType.CUSTOM,
                                source = MusicSource.YOUTUBE,
                                artUrl = pl.thumbnailUrl ?: tracks.firstNotNullOfOrNull { it.albumArtUrl },
                                tracks = tracks,
                                syncMode = settings.youtubeSyncMode,
                                partial = tracksRes.data.partial,
                            )
                            checked++
                            onPlaylistProgress()
                            syncLog.info("YouTube · ${pl.title} — ${tracks.size} tracks")
                        }
                        is SyncResult.Empty -> {
                            checked++
                            onPlaylistProgress()
                        }
                        is SyncResult.Error -> {
                            if (tracksRes.httpCode == 401 || tracksRes.httpCode == 403) {
                                syncStateManager.onAuthExpiryProbed(
                                    syncStateManager.authExpiry.value.copy(youtubeExpired = true),
                                )
                                break
                            }
                            syncLog.warn("Skipped YouTube playlist '${pl.title}': ${tracksRes.message}")
                            onWarning("YouTube '${pl.title}': ${tracksRes.message}")
                        }
                    }
                }
            }
            is SyncResult.Empty -> Unit
            is SyncResult.Error -> {
                if (res.httpCode == 401 || res.httpCode == 403) {
                    syncStateManager.onAuthExpiryProbed(
                        syncStateManager.authExpiry.value.copy(youtubeExpired = true),
                    )
                } else {
                    onWarning("YouTube playlists: ${res.message}")
                }
            }
        }

        // 3. Home Mixes
        if (settings.discoverAutoMixes) {
            val mixes = ytMusicApi.getHomeMixes()
            if (mixes is SyncResult.Success) {
                for (mix in mixes.data) {
                    val tracksRes = ytMusicApi.getPlaylistTracks(mix.playlistId)
                    if (tracksRes is SyncResult.Success) {
                        val tracks = tracksRes.data.tracks.map { it.toDomainTrack() }
                        addedTotal += upsertPlaylistWithTracks(
                            sourceId = mix.playlistId,
                            name = mix.title,
                            type = PlaylistType.DAILY_MIX,
                            source = MusicSource.YOUTUBE,
                            artUrl = mix.thumbnailUrl ?: tracks.firstNotNullOfOrNull { it.albumArtUrl },
                            tracks = tracks,
                            syncMode = SyncMode.REFRESH,
                            partial = tracksRes.data.partial,
                            defaultSyncEnabled = false,
                        )
                        checked++
                        onPlaylistProgress()
                        syncLog.info("YouTube Mix · ${mix.title} — ${tracks.size} tracks")
                    }
                }
            }
        }

        return checked to addedTotal
    }

    private suspend fun syncSoundCloud(
        session: com.stash.core.auth.soundcloud.SoundCloudSession,
        settings: DesktopSyncSettings,
        onPlaylistProgress: () -> Unit,
        onWarning: (String) -> Unit,
    ): Pair<Int, Int> {
        var checked = 0
        var addedTotal = 0
        syncLog.info("Fetching SoundCloud library…")

        runCatching {
            val likes = soundCloudClient.likes(session.userId, session.oauthToken)
            val tracks = likes.map { it.toDomainTrack() }
            if (tracks.isNotEmpty()) {
                addedTotal += upsertPlaylistWithTracks(
                    sourceId = "soundcloud_liked_${session.userId}",
                    name = "SoundCloud Liked",
                    type = PlaylistType.LIKED_SONGS,
                    source = MusicSource.SOUNDCLOUD,
                    artUrl = tracks.firstNotNullOfOrNull { it.albumArtUrl },
                    tracks = tracks,
                    syncMode = SyncMode.ACCUMULATE,
                    partial = false,
                )
                checked++
                onPlaylistProgress()
                syncLog.success("SoundCloud Liked — ${tracks.size} tracks")
            }
        }.onFailure {
            syncLog.warn("SoundCloud likes failed: ${it.message}")
            onWarning("SoundCloud likes: ${it.message}")
        }

        runCatching {
            val playlists = soundCloudClient.ownPlaylists(session.userId, session.oauthToken)
            for (pl in playlists) {
                runCatching {
                    val raw = soundCloudClient.playlist(pl.id, session.oauthToken)
                    val tracks = soundCloudClient.playlistTracks(raw, session.oauthToken).map { it.toDomainTrack() }
                    addedTotal += upsertPlaylistWithTracks(
                        sourceId = SoundCloudPlaylistIds.playlist(session.userId, pl.id),
                        name = pl.title,
                        type = PlaylistType.CUSTOM,
                        source = MusicSource.SOUNDCLOUD,
                        artUrl = pl.artworkUrl ?: tracks.firstNotNullOfOrNull { it.albumArtUrl },
                        tracks = tracks,
                        syncMode = SyncMode.ACCUMULATE,
                        partial = false,
                    )
                    checked++
                    onPlaylistProgress()
                    syncLog.info("SoundCloud · ${pl.title} — ${tracks.size} tracks")
                }
            }
        }.onFailure {
            syncLog.warn("SoundCloud playlists failed: ${it.message}")
            onWarning("SoundCloud playlists: ${it.message}")
        }

        if (settings.discoverAutoMixes && session.oauthToken != null) {
            runCatching {
                val mixes = soundCloudClient.personalMixes(session.userId, session.oauthToken!!)
                for (mix in mixes) {
                    runCatching {
                        val raw = soundCloudClient.playlist(mix.id, session.oauthToken)
                        val tracks = soundCloudClient.playlistTracks(raw, session.oauthToken).map { it.toDomainTrack() }
                        addedTotal += upsertPlaylistWithTracks(
                            sourceId = SoundCloudPlaylistIds.mix(session.userId, mix.id),
                            name = mix.title,
                            type = PlaylistType.DAILY_MIX,
                            source = MusicSource.SOUNDCLOUD,
                            artUrl = mix.artworkUrl ?: tracks.firstNotNullOfOrNull { it.albumArtUrl },
                            tracks = tracks,
                            syncMode = SyncMode.REFRESH,
                            partial = false,
                            defaultSyncEnabled = false,
                        )
                        checked++
                        onPlaylistProgress()
                    }
                }
            }
        }

        return checked to addedTotal
    }

    private suspend fun upsertPlaylistWithTracks(
        sourceId: String,
        name: String,
        type: PlaylistType,
        source: MusicSource,
        artUrl: String?,
        tracks: List<Track>,
        syncMode: SyncMode,
        partial: Boolean,
        defaultSyncEnabled: Boolean = true,
    ): Int {
        val playlistDao = database.playlistDao()
        val trackDao = database.trackDao()

        val playlistId = playlistDao.ensurePlaylist(
            PlaylistEntity(
                name = name,
                sourceId = sourceId,
                type = type,
                source = source,
                artUrl = artUrl,
                isActive = true,
                syncEnabled = defaultSyncEnabled,
                keepOffline = false,
            ),
        )
        if (!artUrl.isNullOrBlank()) {
            playlistDao.updateArtUrl(playlistId, artUrl)
        }

        val existingRefs = playlistDao.getCrossRefsForPlaylist(playlistId).associateBy { it.trackId }
        val now = Instant.now()
        val remoteIds = LinkedHashSet<Long>(tracks.size)
        val toInsert = ArrayList<PlaylistTrackCrossRef>()
        var addedCount = 0

        tracks.forEachIndexed { position, track ->
            val trackId = runCatching { musicRepository.ensureTrackPersisted(track) }.getOrNull() ?: return@forEachIndexed
            if (!remoteIds.add(trackId)) return@forEachIndexed
            val existing = existingRefs[trackId]
            if (existing == null || existing.removedAt != null) {
                addedCount++
            }
            toInsert += PlaylistTrackCrossRef(
                playlistId = playlistId,
                trackId = trackId,
                position = position,
                addedAt = existing?.addedAt ?: now,
                removedAt = null,
                locallyAdded = existing?.locallyAdded ?: false,
            )
        }

        if (toInsert.isNotEmpty()) {
            playlistDao.insertAllCrossRefs(toInsert)
        }

        // In REFRESH mode on a complete fetch, soft-remove remote tracks that left the playlist
        // while always preserving locallyAdded tracks.
        if (syncMode == SyncMode.REFRESH && !partial) {
            for (ref in existingRefs.values) {
                if (ref.removedAt == null && !ref.locallyAdded && ref.trackId !in remoteIds) {
                    playlistDao.softDeleteTrackFromPlaylist(playlistId, ref.trackId)
                }
            }
        }

        val finalCount = trackDao.countByPlaylist(playlistId, includeStreamable = true)
        playlistDao.updateTrackCount(playlistId, finalCount)
        playlistDao.updateLastSynced(playlistId, System.currentTimeMillis())
        return addedCount
    }

    private fun SpotifyTrackObject.toDomainTrack(): Track = Track(
        id = 0L,
        title = name,
        artist = artists.joinToString(", ") { it.name },
        album = album?.name.orEmpty(),
        durationMs = duration_ms,
        spotifyUri = uri.ifBlank { "spotify:track:$id" },
        isrc = isrc,
        explicit = explicit,
        albumArtUrl = album?.images?.firstOrNull()?.url,
        source = MusicSource.SPOTIFY,
        isStreamable = true,
    )

    private fun YTMusicTrack.toDomainTrack(): Track = Track(
        id = 0L,
        title = title,
        artist = artists,
        album = album.orEmpty(),
        durationMs = durationMs ?: 0L,
        youtubeId = videoId,
        explicit = explicit,
        albumArtUrl = thumbnailUrl,
        source = MusicSource.YOUTUBE,
        isStreamable = true,
    )

    private fun com.stash.data.soundcloud.SoundCloudTrack.toDomainTrack(): Track = Track(
        id = 0L,
        title = title,
        artist = artist,
        album = "",
        durationMs = durationMs,
        soundCloudId = id,
        soundCloudPermalink = permalink,
        soundCloudPreview = preview,
        isrc = isrc,
        albumArtUrl = artworkUrl,
        source = MusicSource.SOUNDCLOUD,
        isStreamable = true,
    )

    companion object {
        private const val TAG = "DesktopSyncOrchestrator"
        private const val MAX_SPOTIFY_LIKED_OFFSET = 10_000
    }
}
