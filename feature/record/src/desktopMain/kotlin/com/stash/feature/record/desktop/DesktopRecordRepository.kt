package com.stash.feature.record.desktop

import com.stash.core.common.platform.AppPaths
import com.stash.core.data.db.SQLITE_BIND_LIMIT
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.db.dao.RecordLengthDao
import com.stash.core.data.db.dao.RecordPlayDao
import com.stash.core.data.lastfm.LastFmApiClient
import com.stash.core.data.lastfm.LastFmSessionPreference
import com.stash.core.data.lastfm.recap.LastFmHistoryPacer
import com.stash.core.data.repository.MusicRepository
import com.stash.core.media.PlayerRepository
import com.stash.core.model.MusicSource
import com.stash.core.model.PlaybackSource
import com.stash.core.model.Track
import com.stash.data.ytmusic.YTMusicApiClient
import com.stash.feature.record.archive.ArchivePlay
import com.stash.feature.record.archive.OwnArchive
import com.stash.feature.record.archive.RecordFlags
import com.stash.feature.record.archive.toArchivePlay
import com.stash.feature.record.archive.toEntity
import com.stash.feature.record.importer.ImportProgress
import com.stash.feature.record.importer.PickedFile
import com.stash.feature.record.importer.SpotifyImporter
import com.stash.feature.record.imports.DaoArchiveStore
import com.stash.feature.record.lastfm.ClientLastfmRemote
import com.stash.feature.record.lastfm.ImportScrobbles
import com.stash.feature.record.lastfm.LastfmAccount
import com.stash.feature.record.lastfm.LastfmMark
import com.stash.feature.record.lastfm.LastfmPages
import com.stash.feature.record.lastfm.PlaySpan
import com.stash.feature.record.lastfm.ScrobbleStore
import com.stash.feature.record.lastfm.Scrobbles
import com.stash.feature.record.mixes.EnglishMixWords
import com.stash.feature.record.mixes.HistoryMix
import com.stash.feature.record.mixes.HistoryMixes
import com.stash.feature.record.mixes.LibrarySong
import com.stash.feature.record.mixes.MixSong
import com.stash.feature.record.taste.OwnPlay
import com.stash.feature.record.taste.SongStat
import com.stash.feature.record.taste.Taste
import com.stash.feature.record.taste.TasteInput
import com.stash.feature.record.taste.TasteOptions
import com.stash.feature.record.taste.TasteRows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

enum class RecordSourceFilter(val label: String) {
    ALL("All"),
    SPOTIFY("Spotify"),
    LASTFM("Last.fm"),
    STASH("Stash"),
}

data class DesktopRecordSnapshot(
    val taste: Taste?,
    val spotifyCount: Int,
    val lastfmCount: Int,
    val stashCount: Int,
    val allMixes: List<HistoryMix>,
    val weekMix: HistoryMix?,
    val homeMixes: List<HistoryMix>,
    val topSongs: List<SongStat>,
    val coverByArtist: Map<String, String>,
    val coverByAlbumKey: Map<String, String>,
    val lastFmUsername: String?,
)

@Singleton
class DesktopRecordRepository @Inject constructor(
    private val database: StashDatabase,
    private val appPaths: AppPaths,
    private val musicRepository: MusicRepository,
    private val playerRepository: PlayerRepository,
    private val ytMusicApiClient: YTMusicApiClient,
    private val lastFmApiClient: LastFmApiClient,
    private val lastFmSessionPreference: LastFmSessionPreference,
    private val lastFmHistoryPacer: LastFmHistoryPacer,
) {
    private val writeMutex = Mutex()
    private var lastFmMark: LastfmMark? = null

    private val recordPlayDao get() = database.recordPlayDao()
    private val recordLengthDao get() = database.recordLengthDao()
    private val recordTasteDao get() = database.recordTasteDao()
    private val exportDao get() = database.webLibraryExportDao()

    suspend fun loadSnapshot(filter: RecordSourceFilter = RecordSourceFilter.ALL): DesktopRecordSnapshot = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val listens = recordPlayDao.listens()
        val ownPlays = readOwnPlays(now)
        val libraryTracks = musicRepository.getAllTracks().first()

        val coverByArtist = LinkedHashMap<String, String>()
        val coverByAlbumKey = LinkedHashMap<String, String>()
        val librarySongs = ArrayList<LibrarySong>(libraryTracks.size)
        for (t in libraryTracks) {
            val art = t.albumArtUrl ?: t.albumArtPath
            if (!art.isNullOrBlank()) {
                coverByArtist.putIfAbsent(t.artist.trim().lowercase(), art)
                if (t.album.isNotBlank()) {
                    coverByAlbumKey.putIfAbsent("${t.artist.trim().lowercase()}|${t.album.trim().lowercase()}", art)
                }
            }
            librarySongs += LibrarySong(
                trackId = t.id,
                title = t.title,
                artist = t.artist,
                album = t.album.takeIf { it.isNotBlank() },
                isrc = t.isrc,
                durationMs = t.durationMs,
                art = art,
                spotifyId = HistoryMixes.spotifyIdOf(t.spotifyUri),
            )
        }

        val taste = computeTasteFor(filter, ownPlays, now)
        if (filter == RecordSourceFilter.ALL && taste != null && taste.plays > 0) {
            runCatching { recordTasteDao.replace(TasteRows.row(taste), TasteRows.songs(taste)) }
        }

        val have = HistoryMixes.haveIndex(librarySongs)
        val allMixes = if (taste != null && taste.plays > 0) {
            HistoryMixes.historyMixes(taste, have, EnglishMixWords)
        } else {
            emptyList()
        }

        val weekMix = if (taste != null && taste.plays > 0) {
            val rowsByRange = mutableMapOf<Pair<Long, Long>, List<ArchivePlay>>()
            for ((_, from, to) in HistoryMixes.weekWindows(taste, now)) {
                val archiveRows = recordPlayDao.between(from, to)
                    .map { it.toArchivePlay() }
                    .filter { matchesFilter(it, filter) }
                val ownInRange = if (filter == RecordSourceFilter.ALL || filter == RecordSourceFilter.STASH) {
                    ownPlays.filter { it.s in from until to }.map {
                        ArchivePlay(
                            id = "own|${it.t}|${it.a}|${it.s}",
                            t = it.t,
                            a = it.a,
                            al = it.al,
                            s = it.s,
                            ms = maxOf(Taste.LISTEN_MS, it.d ?: 0L),
                            f = 0,
                        )
                    }
                } else {
                    emptyList()
                }
                rowsByRange[from to to] = (archiveRows + ownInRange).sortedWith(HistoryMixes.BY_START)
            }
            HistoryMixes.weekMix(
                between = { from, to -> rowsByRange[from to to].orEmpty() },
                t = taste,
                now = now,
                have = have,
                w = EnglishMixWords,
            )
        } else {
            null
        }

        val dayNumber = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val homeMixes = if (allMixes.isNotEmpty() || weekMix != null) {
            HistoryMixes.homePicks(allMixes, weekMix, dayNumber)
        } else {
            emptyList()
        }
        val topSongs = if (taste != null) HistoryMixes.topSongs(taste, 25) else emptyList()
        val lastFmSession = lastFmSessionPreference.session.first()

        DesktopRecordSnapshot(
            taste = taste?.takeIf { it.plays > 0 },
            spotifyCount = listens.spotify,
            lastfmCount = listens.lastfm,
            stashCount = ownPlays.size,
            allMixes = listOfNotNull(weekMix) + allMixes,
            weekMix = weekMix,
            homeMixes = homeMixes,
            topSongs = topSongs,
            coverByArtist = coverByArtist,
            coverByAlbumKey = coverByAlbumKey,
            lastFmUsername = lastFmSession?.username,
        )
    }

    suspend fun importSpotifyFiles(
        files: List<File>,
        onProgress: (String) -> Unit,
    ): Pair<Int, Int> = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val picked = files.map { PickedFile(it.name, it) }
            val scratch = File(appPaths.cacheDir, "record_import_scratch").apply { mkdirs() }
            val store = DaoArchiveStore(recordPlayDao, recordLengthDao)
            val importer = SpotifyImporter(store, scratch, ZoneId.systemDefault())
            onProgress("Reading ${files.size} file(s)…")
            val prepared = importer.prepare(picked, now = System.currentTimeMillis()) { p ->
                val label = when (p) {
                    ImportProgress.Open -> "Opening Spotify export…"
                    is ImportProgress.Read -> "Reading file ${p.done}/${p.total} (${(p.part * 100).toInt()}%)${p.year?.let { " · $it" } ?: ""}"
                    is ImportProgress.Write -> "Writing ${p.done}/${p.total} plays…"
                    is ImportProgress.Library -> "Matching library ${p.done}/${p.total}…"
                    ImportProgress.Taste -> "Computing listening taste…"
                }
                onProgress(label)
            }
            onProgress("Saving ${prepared.preview.plays} new listens…")
            val result = importer.commit(prepared) { p ->
                if (p is ImportProgress.Write) onProgress("Saving ${p.done}/${p.total} plays…")
            }
            result.listens to store.listens().total
        }
    }

    suspend fun importLastFmHistory(
        usernameOverride: String?,
        onProgress: (String) -> Unit,
    ): Int = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val session = lastFmSessionPreference.session.first()
            val username = usernameOverride?.trim()?.takeIf { it.isNotEmpty() }
                ?: session?.username?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Connect Last.fm in Settings or enter a Last.fm username first.")
            val sessionKey = if (session != null && username.equals(session.username, ignoreCase = true)) {
                session.sessionKey
            } else {
                null
            }
            val account = LastfmAccount(username, sessionKey)
            val nowS = { System.currentTimeMillis() / 1000L }
            val pages = LastfmPages(
                remote = ClientLastfmRemote(lastFmApiClient, lastFmHistoryPacer),
                user = username,
                account = { account },
                nowS = nowS,
            )
            val scrobbleStore = DesktopScrobbleStore(
                dao = recordPlayDao,
                lengths = recordLengthDao,
                getMark = { lastFmMark },
                saveMark = { lastFmMark = it },
                resetMark = { lastFmMark = null },
            )
            onProgress("Connecting to Last.fm for $username…")
            val before = recordPlayDao.scrobbleCount()
            ImportScrobbles.run(
                store = scrobbleStore,
                read = pages,
                user = username,
                nowS = nowS(),
                progress = { p ->
                    onProgress("Fetched ${p.added} scrobbles (page ${p.page}/${p.pages})…")
                },
            )
            (recordPlayDao.scrobbleCount() - before).coerceAtLeast(0)
        }
    }

    suspend fun clearImportedHistory() = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            recordPlayDao.clear()
            recordLengthDao.clear()
            recordTasteDao.clear()
            lastFmMark = null
        }
    }

    suspend fun playMix(mix: HistoryMix, shuffle: Boolean) {
        val items = if (shuffle) mix.items.shuffled() else mix.items
        val tracks = resolveTracks(items)
        if (tracks.isEmpty()) return
        playerRepository.setQueue(tracks, 0, PlaybackSource.Playlist(0L, mix.title))
    }

    suspend fun playSong(title: String, artist: String, album: String?, trackId: Long? = null) {
        val track = resolveSingleTrack(title, artist, album, trackId) ?: return
        playerRepository.setQueue(listOf(track), 0, PlaybackSource.Listening("Your record"))
    }

    suspend fun saveMixAsPlaylist(mix: HistoryMix): Long = withContext(Dispatchers.IO) {
        val tracks = resolveTracks(mix.items)
        val ids = tracks.map { musicRepository.ensureTrackPersisted(it) }.filter { it > 0L }.distinct()
        musicRepository.createPlaylistWithTracks(mix.title, ids)
    }

    private suspend fun resolveTracks(items: List<MixSong>): List<Track> = withContext(Dispatchers.IO) {
        val out = ArrayList<Track>(items.size)
        for (item in items) {
            resolveSingleTrack(item.title, item.artist, item.album, item.lib?.trackId)?.let { out += it }
        }
        out
    }

    private suspend fun resolveSingleTrack(
        title: String,
        artist: String,
        album: String?,
        knownTrackId: Long?,
    ): Track? = withContext(Dispatchers.IO) {
        if (knownTrackId != null && knownTrackId > 0L) {
            musicRepository.observeTrackById(knownTrackId).first()?.let { return@withContext it }
        }
        val ytId = runCatching { ytMusicApiClient.searchCanonicalVideoId(artist, title) }.getOrNull()
        val track = Track(
            id = 0L,
            title = title,
            artist = artist,
            album = album.orEmpty(),
            durationMs = 0L,
            source = MusicSource.YOUTUBE,
            youtubeId = ytId,
        )
        val persistedId = runCatching { musicRepository.ensureTrackPersisted(track) }.getOrDefault(0L)
        if (persistedId > 0L) {
            musicRepository.observeTrackById(persistedId).first() ?: track.copy(id = persistedId)
        } else if (ytId != null || title.isNotBlank()) {
            track
        } else {
            null
        }
    }

    private suspend fun computeTasteFor(
        filter: RecordSourceFilter,
        ownPlays: List<OwnPlay>,
        now: Long,
    ): Taste? {
        val input = TasteInput(if (filter == RecordSourceFilter.ALL || filter == RecordSourceFilter.STASH) ownPlays else emptyList())
        if (filter != RecordSourceFilter.STASH) {
            var after = ""
            while (true) {
                val page = recordPlayDao.pageAfter(after, PAGE_SIZE)
                if (page.isEmpty()) break
                val filtered = page.map { it.toArchivePlay() }.filter { matchesFilter(it, filter) }
                if (filtered.isNotEmpty()) input.add(filtered)
                if (page.size < PAGE_SIZE) break
                after = page.last().id
            }
        }
        val plays = input.plays()
        if (plays.isEmpty()) return null
        return Taste.compute(plays, TasteOptions(now = now))
    }

    private fun matchesFilter(play: ArchivePlay, filter: RecordSourceFilter): Boolean = when (filter) {
        RecordSourceFilter.ALL -> true
        RecordSourceFilter.SPOTIFY -> (play.f and RecordFlags.LASTFM) == 0 && (play.f and RecordFlags.STASH) == 0
        RecordSourceFilter.LASTFM -> (play.f and RecordFlags.LASTFM) != 0
        RecordSourceFilter.STASH -> (play.f and RecordFlags.STASH) != 0
    }

    private suspend fun readOwnPlays(now: Long): List<OwnPlay> {
        val out = ArrayList<OwnPlay>()
        OwnArchive(exportDao, now = { now }).stream(2_000) { rows, _ ->
            for (r in rows) {
                if ((r.f and RecordFlags.SKIPPED) != 0) continue
                out += OwnPlay(t = r.t, a = r.a, al = r.al, s = r.s, d = r.ms)
            }
        }
        return out
    }

    private class DesktopScrobbleStore(
        private val dao: RecordPlayDao,
        private val lengths: RecordLengthDao,
        private val getMark: () -> LastfmMark?,
        private val saveMark: (LastfmMark) -> Unit,
        private val resetMark: () -> Unit,
    ) : ScrobbleStore {
        private val titles = HashMap<String, List<PlaySpan>>()

        override suspend fun kept(ids: List<String>): Set<String> {
            val out = HashSet<String>()
            for (part in ids.chunked(SQLITE_BIND_LIMIT)) out += dao.keptIds(part)
            return out
        }

        override suspend fun playsOf(titleFold: String): List<PlaySpan> = titles.getOrPut(titleFold) {
            dao.playsIn("$titleFold|", "$titleFold}").map { PlaySpan(it.s, it.s + it.ms) }
        }

        override suspend fun mark(): LastfmMark? = getMark()
        override suspend fun setMark(mark: LastfmMark) = saveMark(mark)
        override suspend fun clearMark() = resetMark()
        override suspend fun knownLengths(): Map<String, Long> =
            Scrobbles.knownLengths(dao.doneLengths().map { Triple(it.t, it.a, it.ms) })
        override suspend fun held(): Int = dao.scrobbleCount()
        override suspend fun add(rows: List<ArchivePlay>) {
            if (rows.isNotEmpty()) dao.apply(rows.map { it.toEntity() }, emptyList())
        }
        override suspend fun deleteScrobbles(): Int {
            val removed = dao.deleteScrobbles()
            lengths.clear()
            return removed
        }
    }

    private companion object {
        const val PAGE_SIZE = 5_000
    }
}
