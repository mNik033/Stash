package com.stash.core.media

import com.stash.core.common.Log
import com.stash.core.common.TrackCanonical
import com.stash.core.data.db.dao.TrackDao
import com.stash.core.data.discord.DiscordRpcCoordinator
import com.stash.core.data.mapper.toDomain
import com.stash.core.data.prefs.StreamingPreference
import com.stash.core.data.radio.RadioSeed
import com.stash.core.data.radio.RadioSession
import com.stash.core.data.radio.RadioStationGenerator
import com.stash.core.data.repository.MusicRepository
import com.stash.core.media.engine.PlaybackEngine
import com.stash.core.media.handoff.HandoffQueuePlan
import com.stash.core.model.MusicSource
import com.stash.core.model.PlayableItem
import com.stash.core.model.PlaybackSource
import com.stash.core.model.PlayerState
import com.stash.core.model.RadioStartResult
import com.stash.core.model.RepeatMode
import com.stash.core.model.Track
import com.stash.core.model.TrackItem
import com.stash.data.ytmusic.YTMusicApiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DesktopPlayerRepository @Inject constructor(
    private val engine: PlaybackEngine,
    private val streamResolver: DesktopStreamResolver,
    private val musicRepository: MusicRepository,
    private val trackDao: TrackDao,
    private val playbackStateStore: PlaybackStateStore,
    private val playbackResumer: PlaybackResumer,
    private val streamingPreference: StreamingPreference,
    private val radioGenerator: RadioStationGenerator,
    private val discordRpc: DiscordRpcCoordinator,
    private val ytMusicApiClient: YTMusicApiClient,
) : PlayerRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null
    private var prefetchJob: Job? = null
    private var unshuffledQueue: List<Track> = emptyList()

    private val restoreMutex = Mutex()
    private val radioGrowMutex = Mutex()

    @Volatile private var ghostSession: Boolean = false
    @Volatile private var pendingStartPositionMs: Long = 0L
    @Volatile private var radioActive: Boolean = false
    @Volatile private var radioSession: RadioSession? = null
    @Volatile private var currentSource: PlaybackSource = PlaybackSource.Unknown

    private val _playerState = MutableStateFlow(PlayerState())
    override val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

    override val currentPosition: Flow<Long> = flow {
        while (true) {
            val pos = if (ghostSession && engine.playbackState.value is PlaybackEngine.State.Idle) {
                pendingStartPositionMs
            } else {
                engine.currentPositionMs
            }
            val dur = engine.durationMs
            val state = _playerState.value

            val durationChanged = dur > 0L && state.durationMs != dur
            val positionChanged = state.positionMs != pos
            val trackNeedsDuration = dur > 0L && state.currentTrack?.let { it.durationMs <= 0L } == true

            if (durationChanged || positionChanged || trackNeedsDuration) {
                val updated = state.copy(
                    positionMs = pos,
                    durationMs = if (dur > 0L) dur else state.durationMs,
                    currentTrack = state.currentTrack?.let { track ->
                        if (dur > 0L && (track.durationMs != dur || track.durationMs <= 0L)) track.copy(durationMs = dur) else track
                    },
                )
                _playerState.value = updated
                if (durationChanged && updated.isPlaying) {
                    pushDiscordPresence(updated)
                }
            }
            emit(pos)
            delay(250)
        }
    }

    private val _streamingHaltedEvents = MutableSharedFlow<StreamingHaltedEvent>()
    override val streamingHaltedEvents: SharedFlow<StreamingHaltedEvent> = _streamingHaltedEvents.asSharedFlow()

    private val _userMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    override val userMessages: SharedFlow<String> = _userMessages.asSharedFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    override val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _radioSeedLabel = MutableStateFlow<String?>(null)
    override val radioSeedLabel: StateFlow<String?> = _radioSeedLabel.asStateFlow()

    init {
        scope.launch {
            engine.playbackState.collect { state ->
                when (state) {
                    is PlaybackEngine.State.Playing -> {
                        val updated = _playerState.value.copy(isPlaying = true, isBuffering = false)
                        _playerState.value = updated
                        pushDiscordPresence(updated)
                    }
                    is PlaybackEngine.State.Paused -> {
                        val updated = _playerState.value.copy(isPlaying = false, isBuffering = false)
                        _playerState.value = updated
                        pushDiscordPresence(updated)
                        savePositionAsync(updated)
                    }
                    is PlaybackEngine.State.Buffering -> {
                        _playerState.value = _playerState.value.copy(isBuffering = true)
                    }
                    is PlaybackEngine.State.Ended -> {
                        val current = _playerState.value.currentTrack
                        if (_playerState.value.repeatMode == RepeatMode.ONE && current != null) {
                            playTrackItem(current)
                        } else {
                            advanceOnTrackEnded()
                        }
                    }
                    is PlaybackEngine.State.Error -> {
                        val updated = _playerState.value.copy(isPlaying = false, isBuffering = false)
                        _playerState.value = updated
                        pushDiscordPresence(updated)
                        updated.currentTrack?.let { streamResolver.invalidate(it) }
                        _userMessages.emit(state.message)
                    }
                    else -> Unit
                }
            }
        }
        scope.launch {
            engine.audioFormat.collect { liveFormat ->
                if (liveFormat != null) {
                    val current = _playerState.value.currentTrack
                    if (current != null) {
                        val refined = current.copy(
                            fileFormat = if (liveFormat.codec.isNotBlank()) liveFormat.codec else current.fileFormat,
                            qualityKbps = if (liveFormat.bitrateKbps > 0) liveFormat.bitrateKbps else current.qualityKbps,
                            sampleRateHz = liveFormat.sampleRateHz ?: current.sampleRateHz,
                            bitsPerSample = current.bitsPerSample ?: liveFormat.bitsPerSample,
                        )
                        if (refined != current) {
                            _playerState.value = _playerState.value.copy(
                                currentTrack = refined,
                                queue = _playerState.value.queue.mapIndexed { idx, t ->
                                    if (idx == _playerState.value.currentIndex) refined else t
                                },
                            )
                        }
                    }
                }
            }
        }
        // Evict deleted tracks from the live queue automatically.
        scope.launch {
            musicRepository.trackDeletions.collect { deletedId ->
                evictFromQueue(setOf(deletedId))
            }
        }
        // Periodic position checkpoint every 5 s while playing so an unexpected crash keeps progress.
        scope.launch {
            while (isActive) {
                delay(POSITION_SAVE_INTERVAL_MS)
                val s = _playerState.value
                val track = s.currentTrack
                if (s.isPlaying && track != null && !ghostSession) {
                    val pos = engine.currentPositionMs.coerceAtLeast(0L)
                    savePositionLocked(track.id, pos, s.currentIndex)
                }
            }
        }
    }

    private fun pushDiscordPresence(state: PlayerState) {
        val track = state.currentTrack
        if (track == null || !state.isPlaying) {
            discordRpc.updateNowPlaying(
                title = "",
                artist = "",
                album = "",
                albumArtUrl = null,
                positionMs = 0L,
                durationMs = 0L,
                isPlaying = false,
            )
            return
        }
        val pos = if (ghostSession) pendingStartPositionMs else engine.currentPositionMs.coerceAtLeast(0L)
        val dur = engine.durationMs.takeIf { it > 0L } ?: state.durationMs.takeIf { it > 0L } ?: track.durationMs
        discordRpc.updateNowPlaying(
            title = track.title,
            artist = track.artist,
            album = track.album,
            albumArtUrl = track.albumArtUrl,
            positionMs = pos,
            durationMs = dur,
            isPlaying = true,
        )
    }

    private suspend fun savePositionLocked(trackId: Long, positionMs: Long, queueIndex: Int) {
        if (trackId <= 0L) return
        runCatching {
            playbackStateStore.savePosition(
                trackId = trackId,
                positionMs = positionMs.coerceAtLeast(0L),
                queueIndex = queueIndex.coerceAtLeast(0),
            )
        }.onFailure { Log.w(TAG, "Failed to persist playback position", it) }
    }

    private fun savePositionAsync(state: PlayerState) {
        val track = state.currentTrack ?: return
        if (track.id <= 0L) return
        val pos = if (ghostSession) pendingStartPositionMs else engine.currentPositionMs.coerceAtLeast(state.positionMs)
        scope.launch(Dispatchers.IO) {
            savePositionLocked(track.id, pos, state.currentIndex)
        }
    }

    private fun saveQueueAsync(state: PlayerState = _playerState.value) {
        val queue = state.queue
        val track = state.currentTrack
        val source = currentSource
        val pos = if (ghostSession) pendingStartPositionMs else engine.currentPositionMs.coerceAtLeast(state.positionMs)
        scope.launch(Dispatchers.IO) {
            val logicalQueue = if (state.isShuffleEnabled && unshuffledQueue.isNotEmpty()) {
                unshuffledQueue
            } else {
                queue
            }
            val ids = logicalQueue.mapNotNull { it.id.takeIf { id -> id > 0L } }
            if (ids.isEmpty()) return@launch
            val savedIndex = if (track != null) {
                ids.indexOf(track.id).takeIf { it >= 0 } ?: state.currentIndex.coerceIn(0, ids.lastIndex)
            } else {
                0
            }
            runCatching {
                playbackStateStore.saveQueue(
                    trackIds = ids,
                    isShuffled = state.isShuffleEnabled,
                    repeatMode = state.repeatMode,
                    source = source,
                )
                if (track != null && track.id > 0L) {
                    playbackStateStore.savePosition(
                        trackId = track.id,
                        positionMs = pos.coerceAtLeast(0L),
                        queueIndex = savedIndex,
                    )
                }
            }.onFailure { Log.w(TAG, "Failed to persist playback queue", it) }
        }
    }

    /**
     * Synchronously flushes the current queue & playback position to DataStore.
     * Called from `Main.kt` on window close before shutting down mpv.
     */
    suspend fun persistPlaybackStateNow() {
        val state = _playerState.value
        val track = state.currentTrack ?: return
        val logicalQueue = if (state.isShuffleEnabled && unshuffledQueue.isNotEmpty()) {
            unshuffledQueue
        } else {
            state.queue
        }
        val ids = logicalQueue.mapNotNull { it.id.takeIf { id -> id > 0L } }
        val pos = if (ghostSession && engine.playbackState.value is PlaybackEngine.State.Idle) {
            pendingStartPositionMs
        } else {
            engine.currentPositionMs.coerceAtLeast(0L)
        }
        runCatching {
            if (ids.isNotEmpty()) {
                playbackStateStore.saveQueue(
                    trackIds = ids,
                    isShuffled = state.isShuffleEnabled,
                    repeatMode = state.repeatMode,
                    source = currentSource,
                )
            }
            if (track.id > 0L) {
                val savedIndex = ids.indexOf(track.id).takeIf { it >= 0 } ?: state.currentIndex.coerceAtLeast(0)
                playbackStateStore.savePosition(
                    trackId = track.id,
                    positionMs = pos,
                    queueIndex = savedIndex,
                )
            }
        }.onFailure { Log.w(TAG, "Failed to flush playback state on close", it) }
    }

    private suspend fun advanceOnTrackEnded() {
        val s = _playerState.value
        val nextIndex = s.currentIndex + 1
        if (nextIndex < s.queue.size) {
            skipToQueueIndex(nextIndex)
        } else if (s.repeatMode == RepeatMode.ALL && s.queue.isNotEmpty()) {
            skipToQueueIndex(0)
        } else {
            playJob?.cancel()
            engine.stop()
            val updated = s.copy(isPlaying = false, isBuffering = false)
            _playerState.value = updated
            pushDiscordPresence(updated)
            savePositionAsync(updated)
        }
    }

    override suspend fun play() {
        val s = _playerState.value
        val state = engine.playbackState.value
        val track = s.currentTrack
        if ((state is PlaybackEngine.State.Idle || state is PlaybackEngine.State.Ended) && track != null) {
            val startAt = if (ghostSession) pendingStartPositionMs else 0L
            ghostSession = false
            pendingStartPositionMs = 0L
            _playerState.value = s.copy(isPlaying = true, isBuffering = true)
            playTrackItem(track, startPositionMs = startAt)
        } else {
            engine.resume()
            val updated = s.copy(isPlaying = true)
            _playerState.value = updated
            pushDiscordPresence(updated)
        }
    }

    override suspend fun pause() {
        engine.pause()
        val updated = _playerState.value.copy(isPlaying = false)
        _playerState.value = updated
        pushDiscordPresence(updated)
        savePositionAsync(updated)
    }

    override fun setVolume(volume: Float) {
        engine.setVolume(volume)
    }

    override fun setPlaybackSpeed(speed: Float) {
        _playbackSpeed.value = speed
        engine.setPlaybackSpeed(speed)
    }

    override suspend fun skipNext() {
        val s = _playerState.value
        if (s.queue.isEmpty()) {
            playJob?.cancel()
            engine.stop()
            val updated = s.copy(isPlaying = false, isBuffering = false)
            _playerState.value = updated
            pushDiscordPresence(updated)
            return
        }

        val nextIndex = s.currentIndex + 1
        if (nextIndex < s.queue.size) {
            skipToQueueIndex(nextIndex)
        } else if (s.repeatMode == RepeatMode.ALL && s.queue.isNotEmpty()) {
            skipToQueueIndex(0)
        } else {
            playJob?.cancel()
            engine.stop()
            val updated = s.copy(isPlaying = false, isBuffering = false)
            _playerState.value = updated
            pushDiscordPresence(updated)
        }
    }

    override suspend fun skipPrevious() {
        val currentPos = if (ghostSession) pendingStartPositionMs else engine.currentPositionMs
        if (currentPos > 3000L) {
            seekTo(0L)
            return
        }
        val s = _playerState.value
        val prevIndex = s.currentIndex - 1
        if (prevIndex >= 0 && prevIndex < s.queue.size) {
            skipToQueueIndex(prevIndex)
        } else {
            seekTo(0L)
        }
    }

    override suspend fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        if (ghostSession && engine.playbackState.value is PlaybackEngine.State.Idle) {
            pendingStartPositionMs = clamped
            val updated = _playerState.value.copy(positionMs = clamped)
            _playerState.value = updated
            savePositionAsync(updated)
            return
        }
        engine.seekTo(clamped)
        val updated = _playerState.value.copy(positionMs = clamped)
        _playerState.value = updated
        pushDiscordPresence(updated)
        savePositionAsync(updated)
    }

    override suspend fun setQueue(tracks: List<Track>, startIndex: Int, source: PlaybackSource) {
        // Explicit new queue replaces any active radio station unless this is a radio source.
        if (source !is PlaybackSource.Radio) {
            radioActive = false
            radioSession = null
            _radioSeedLabel.value = null
        }
        currentSource = source
        ghostSession = false
        pendingStartPositionMs = 0L
        unshuffledQueue = emptyList()

        val safeIndex = startIndex.coerceIn(0, (tracks.size - 1).coerceAtLeast(0))
        val current = tracks.getOrNull(safeIndex)

        playJob?.cancel()
        engine.stop()

        val updated = _playerState.value.copy(
            queue = tracks,
            currentIndex = safeIndex,
            currentTrack = current,
            positionMs = 0L,
            durationMs = current?.durationMs ?: 0L,
            isPlaying = current != null,
            isBuffering = current != null,
            isShuffleEnabled = false,
            source = source,
        )
        _playerState.value = updated
        saveQueueAsync(updated)
        if (current != null) {
            playTrackItem(current)
        } else {
            pushDiscordPresence(updated)
        }
    }

    private fun playTrackItem(track: Track, startPositionMs: Long = 0L) {
        playJob?.cancel()
        prefetchJob?.cancel()
        playJob = scope.launch {
            try {
                val resolved = streamResolver.resolveForTrack(track)
                if (!isActive) return@launch
                if (resolved == null || resolved.uri.isBlank()) {
                    _userMessages.emit("Unable to play '${track.title}'. Stream not available.")
                    _playerState.value = _playerState.value.copy(isPlaying = false, isBuffering = false)
                    return@launch
                }
                val updatedTrack = track.copy(
                    fileFormat = resolved.fileFormat,
                    qualityKbps = resolved.qualityKbps,
                    sampleRateHz = resolved.sampleRateHz ?: track.sampleRateHz,
                    bitsPerSample = resolved.bitsPerSample ?: track.bitsPerSample,
                    streamOrigin = resolved.streamOrigin,
                )
                _playerState.value = _playerState.value.copy(
                    currentTrack = updatedTrack,
                    queue = _playerState.value.queue.mapIndexed { idx, t ->
                        if (idx == _playerState.value.currentIndex) updatedTrack else t
                    },
                )
                val item = PlayableItem(
                    mediaId = track.id.toString(),
                    uri = resolved.uri,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationMs = track.durationMs,
                    isLocal = track.isDownloaded || resolved.streamOrigin == "local",
                    artworkUri = track.albumArtUrl ?: track.albumArtPath,
                )
                if (!isActive) return@launch
                val shouldPlay = _playerState.value.isPlaying
                engine.play(item, playWhenReady = shouldPlay, startPositionMs = startPositionMs)
                val engineState = engine.playbackState.value
                if (engineState is PlaybackEngine.State.Error) {
                    _playerState.value = _playerState.value.copy(
                        isPlaying = false,
                        isBuffering = false,
                    )
                    return@launch
                }
                val latestState = _playerState.value.copy(
                    isPlaying = shouldPlay,
                    isBuffering = false,
                    positionMs = startPositionMs.coerceAtLeast(0L),
                )
                _playerState.value = latestState
                pushDiscordPresence(latestState)
                savePositionAsync(latestState)
                prefetchNextTrack(latestState.queue, latestState.currentIndex)
                maybeGrowRadio(latestState)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _playerState.value = _playerState.value.copy(isPlaying = false, isBuffering = false)
                _userMessages.emit("Error playing '${track.title}': ${e.message}")
            }
        }
    }

    private fun prefetchNextTrack(queue: List<Track>, currentIndex: Int) {
        val nextIndex = currentIndex + 1
        if (nextIndex in queue.indices) {
            val nextTrack = queue[nextIndex]
            prefetchJob?.cancel()
            prefetchJob = scope.launch(Dispatchers.IO) {
                // speculative: a Tidal-only next-up is left to the real play (the user may skip
                // it); the shared Tidal relay pool is small and paces requests per seat.
                runCatching { streamResolver.resolveForTrack(nextTrack, speculative = true) }
            }
        }
    }

    override fun resumeLastQueue() {
        scope.launch {
            restoreQueue(autoPlay = true)
        }
    }

    override suspend fun loadRestoredQueue(): Boolean = restoreQueue(autoPlay = false)

    private suspend fun restoreQueue(autoPlay: Boolean): Boolean = restoreMutex.withLock {
        val existing = _playerState.value
        if (!autoPlay && existing.queue.isNotEmpty()) return@withLock false
        if (autoPlay && existing.queue.isNotEmpty() && existing.currentTrack != null) {
            play()
            return@withLock true
        }

        val plan = runCatching { playbackResumer.buildResumePlan() }.getOrNull()
        if (plan != null && plan.tracks.isNotEmpty()) {
            val logicalTracks = plan.tracks.map { it.toDomain() }
            val startIdx = plan.startIndex.coerceIn(0, logicalTracks.lastIndex)
            val startTrack = logicalTracks[startIdx]
            val activeQueue: List<Track>
            val activeIndex: Int
            if (plan.isShuffled) {
                unshuffledQueue = logicalTracks
                activeQueue = listOf(startTrack) + logicalTracks.filterIndexed { i, _ -> i != startIdx }.shuffled()
                activeIndex = 0
            } else {
                unshuffledQueue = emptyList()
                activeQueue = logicalTracks
                activeIndex = startIdx
            }
            currentSource = plan.source
            if (plan.source is PlaybackSource.Radio) {
                _radioSeedLabel.value = plan.source.label
            }

            if (autoPlay) {
                ghostSession = false
                pendingStartPositionMs = 0L
                _playerState.value = _playerState.value.copy(
                    queue = activeQueue,
                    currentIndex = activeIndex,
                    currentTrack = startTrack,
                    positionMs = plan.positionMs,
                    durationMs = startTrack.durationMs,
                    isPlaying = true,
                    isBuffering = true,
                    isShuffleEnabled = plan.isShuffled,
                    repeatMode = plan.repeatMode,
                    source = plan.source,
                )
                playTrackItem(startTrack, startPositionMs = plan.positionMs)
            } else {
                ghostSession = true
                pendingStartPositionMs = plan.positionMs
                _playerState.value = _playerState.value.copy(
                    queue = activeQueue,
                    currentIndex = activeIndex,
                    currentTrack = startTrack,
                    positionMs = plan.positionMs,
                    durationMs = startTrack.durationMs,
                    isPlaying = false,
                    isBuffering = false,
                    isShuffleEnabled = plan.isShuffled,
                    repeatMode = plan.repeatMode,
                    source = plan.source,
                )
                Log.i(TAG, "Cold start: restored last session paused (${activeQueue.size} tracks, index=$activeIndex, pos=${plan.positionMs}ms)")
            }
            return@withLock true
        }

        if (!autoPlay) return@withLock false

        // No persisted queue yet — fall back to last-played or most recently added track.
        val fallback = runCatching {
            trackDao.getLastPlayedTrack() ?: trackDao.getRecentlyAdded(1).first().firstOrNull()
        }.getOrNull()
        if (fallback != null) {
            setQueue(listOf(fallback.toDomain()), startIndex = 0, source = PlaybackSource.Library)
            return@withLock true
        }
        false
    }

    override suspend fun restoreHandoff(plan: HandoffQueuePlan): Boolean = false

    override suspend fun shuffleLibrary(): Boolean {
        val downloaded = musicRepository.getAllDownloadedTracks()
        val pool = when {
            downloaded.isNotEmpty() -> downloaded
            streamingPreference.current() -> musicRepository.getLibraryTracksIncludingOnline().first()
            else -> emptyList()
        }
        if (pool.isEmpty()) return false

        val shuffled = pool.shuffled()
        stopRadio()
        setQueue(shuffled, startIndex = 0, source = PlaybackSource.Library)
        return true
    }

    override suspend fun addNext(track: Track): Boolean {
        val s = _playerState.value
        val newQueue = s.queue.toMutableList()
        val insertIndex = (s.currentIndex + 1).coerceAtMost(newQueue.size)
        newQueue.add(insertIndex, track)
        if (s.isShuffleEnabled && unshuffledQueue.isNotEmpty()) {
            unshuffledQueue = unshuffledQueue + track
        }
        val updated = s.copy(queue = newQueue)
        _playerState.value = updated
        saveQueueAsync(updated)
        return true
    }

    override suspend fun addToQueue(track: Track): Boolean {
        val s = _playerState.value
        if (s.isShuffleEnabled && unshuffledQueue.isNotEmpty()) {
            unshuffledQueue = unshuffledQueue + track
        }
        val updated = s.copy(queue = s.queue + track)
        _playerState.value = updated
        saveQueueAsync(updated)
        return true
    }

    override suspend fun addToQueue(tracks: List<Track>): Boolean {
        if (tracks.isEmpty()) return false
        val s = _playerState.value
        if (s.isShuffleEnabled && unshuffledQueue.isNotEmpty()) {
            unshuffledQueue = unshuffledQueue + tracks
        }
        val updated = s.copy(queue = s.queue + tracks)
        _playerState.value = updated
        saveQueueAsync(updated)
        return true
    }

    private suspend fun Track.withQueueIdentity(): Track {
        if (id > 0L) return this
        val persistedId = runCatching {
            youtubeId?.takeIf { it.isNotBlank() }?.let { trackDao.findByYoutubeId(it)?.id }
                ?: musicRepository.ensureTrackPersisted(this)
        }.getOrNull()
        return if (persistedId != null && persistedId > 0L) copy(id = persistedId) else this
    }

    override suspend fun startRadio(seed: RadioSeed, keepCurrent: Boolean): RadioStartResult {
        if (!streamingPreference.current()) return RadioStartResult.DownloadMode

        val (session, initialBatch) = runCatching { radioGenerator.start(seed) }
            .onFailure { Log.w(TAG, "RadioStationGenerator.start failed for $seed", it) }
            .getOrNull() ?: return RadioStartResult.NoStation

        // If Last.fm credentials are unconfigured on a local build, Song radio may yield only
        // the seed track — supplement from YouTube Music's artist popular tracks as a fallback.
        val generated = if (initialBatch.size <= 1 && seed is RadioSeed.Song) {
            val fallback = buildYoutubeArtistFallback(seed, existing = initialBatch)
            if (fallback.isNotEmpty()) initialBatch + fallback else initialBatch
        } else {
            initialBatch
        }
        if (generated.isEmpty()) return RadioStartResult.NoStation

        val firstBatch = generated.map { it.withQueueIdentity() }
        val seedLabel = when (seed) {
            is RadioSeed.Artist -> seed.name
            is RadioSeed.Song -> seed.title
        }
        radioSession = session
        radioActive = true
        _radioSeedLabel.value = seedLabel
        currentSource = PlaybackSource.Radio(seedLabel)

        val currentState = _playerState.value
        val currentTrack = currentState.currentTrack
        val songSeed = seed as? RadioSeed.Song
        if (keepCurrent && songSeed != null && currentTrack != null) {
            val seedKey = trackIdentityKey(songSeed.title, songSeed.artist)
            val discoveries = firstBatch.filterNot {
                trackIdentityKey(it.title, it.artist) == seedKey ||
                    (!songSeed.ytVideoId.isNullOrBlank() && it.youtubeId == songSeed.ytVideoId)
            }
            val splicedQueue = listOf(currentTrack) + discoveries
            unshuffledQueue = emptyList()
            val updated = currentState.copy(
                queue = splicedQueue,
                currentIndex = 0,
                isShuffleEnabled = false,
                source = PlaybackSource.Radio(seedLabel),
            )
            _playerState.value = updated
            saveQueueAsync(updated)
            prefetchNextTrack(splicedQueue, 0)
        } else {
            setQueue(firstBatch, startIndex = 0, source = PlaybackSource.Radio(seedLabel))
        }
        return RadioStartResult.Started
    }

    private suspend fun buildYoutubeArtistFallback(seed: RadioSeed.Song, existing: List<Track>): List<Track> =
        runCatching {
            val artistId = ytMusicApiClient.resolveArtist(seed.artist)?.id ?: return@runCatching emptyList()
            val popular = ytMusicApiClient.getArtist(artistId).popular
            val seenIds = existing.mapNotNull { it.youtubeId }.toMutableSet()
            seed.ytVideoId?.let { seenIds.add(it) }
            popular.mapNotNull { item ->
                val vid = item.videoId.takeIf { it.isNotBlank() && seenIds.add(it) } ?: return@mapNotNull null
                Track(
                    id = -kotlin.math.abs(vid.hashCode().toLong()).coerceAtLeast(1L),
                    title = item.title,
                    artist = item.artist.ifBlank { seed.artist },
                    durationMs = 0L,
                    albumArtUrl = item.thumbnailUrl,
                    youtubeId = vid,
                    source = MusicSource.YOUTUBE,
                    isStreamable = true,
                )
            }.take(10)
        }.getOrDefault(emptyList())

    private fun trackIdentityKey(title: String, artist: String): String =
        "${TrackCanonical.title(title)}|${TrackCanonical.artist(artist)}"

    private fun maybeGrowRadio(state: PlayerState) {
        if (!radioActive) return
        val remaining = state.queue.size - 1 - state.currentIndex
        if (remaining > RADIO_GROW_THRESHOLD) return
        scope.launch(Dispatchers.IO) {
            growRadio()
        }
    }

    private suspend fun growRadio() {
        radioGrowMutex.withLock {
            if (!radioActive) return
            if (!streamingPreference.current()) {
                stopRadio()
                return
            }
            val session = radioSession ?: return
            val batch = runCatching { radioGenerator.nextBatch(session) }.getOrDefault(emptyList())
            if (batch.isEmpty()) return
            if (!radioActive) return
            val resolved = batch.map { it.withQueueIdentity() }
            val current = _playerState.value
            val updated = current.copy(queue = current.queue + resolved)
            _playerState.value = updated
            saveQueueAsync(updated)
        }
    }

    override fun stopRadio() {
        radioActive = false
        radioSession = null
        _radioSeedLabel.value = null
        if (currentSource is PlaybackSource.Radio) {
            currentSource = PlaybackSource.Unknown
        }
    }

    override suspend fun toggleShuffle() {
        val s = _playerState.value
        val newShuffle = !s.isShuffleEnabled
        val updated = if (newShuffle) {
            unshuffledQueue = s.queue
            val current = s.currentTrack
            val shuffled = if (current != null) {
                listOf(current) + s.queue.filterIndexed { i, _ -> i != s.currentIndex }.shuffled()
            } else {
                s.queue.shuffled()
            }
            s.copy(
                isShuffleEnabled = true,
                queue = shuffled,
                currentIndex = 0,
            )
        } else {
            val restored = if (unshuffledQueue.isNotEmpty()) unshuffledQueue else s.queue
            val newIdx = restored.indexOfFirst { it.id == s.currentTrack?.id }.coerceAtLeast(0)
            unshuffledQueue = emptyList()
            s.copy(
                isShuffleEnabled = false,
                queue = restored,
                currentIndex = newIdx,
            )
        }
        _playerState.value = updated
        saveQueueAsync(updated)
    }

    override suspend fun cycleRepeatMode() {
        val s = _playerState.value
        val nextMode = when (s.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        val updated = s.copy(repeatMode = nextMode)
        _playerState.value = updated
        saveQueueAsync(updated)
    }

    override suspend fun removeFromQueue(index: Int) {
        val s = _playerState.value
        if (index !in s.queue.indices) return
        val removed = s.queue[index]
        val newQueue = s.queue.toMutableList()
        newQueue.removeAt(index)
        if (s.isShuffleEnabled && unshuffledQueue.isNotEmpty()) {
            unshuffledQueue = unshuffledQueue.filterNot { it.id == removed.id }
        }
        if (newQueue.isEmpty()) {
            playJob?.cancel()
            engine.stop()
            val updated = s.copy(
                queue = emptyList(),
                currentIndex = 0,
                currentTrack = null,
                isPlaying = false,
                isBuffering = false,
            )
            _playerState.value = updated
            pushDiscordPresence(updated)
            scope.launch(Dispatchers.IO) { runCatching { playbackStateStore.clear() } }
            return
        }
        val newIndex = when {
            index < s.currentIndex -> s.currentIndex - 1
            index == s.currentIndex -> s.currentIndex.coerceAtMost(newQueue.size - 1)
            else -> s.currentIndex
        }
        val newTrack = newQueue[newIndex]
        val updated = s.copy(
            queue = newQueue,
            currentIndex = newIndex,
            currentTrack = newTrack,
        )
        _playerState.value = updated
        saveQueueAsync(updated)
        if (index == s.currentIndex) {
            playTrackItem(newTrack)
        }
    }

    override suspend fun insertInQueue(index: Int, track: Track): Boolean {
        val s = _playerState.value
        val newQueue = s.queue.toMutableList()
        val clampedIndex = index.coerceIn(0, newQueue.size)
        newQueue.add(clampedIndex, track)
        if (s.isShuffleEnabled && unshuffledQueue.isNotEmpty()) {
            unshuffledQueue = unshuffledQueue + track
        }
        val newCurrentIndex = newQueue.indexOfFirst { it.id == s.currentTrack?.id }.coerceAtLeast(0)
        val updated = s.copy(queue = newQueue, currentIndex = newCurrentIndex)
        _playerState.value = updated
        saveQueueAsync(updated)
        return true
    }

    override fun evictFromQueue(trackIds: Set<Long>) {
        val s = _playerState.value
        if (s.queue.none { it.id in trackIds }) return
        val newQueue = s.queue.filterNot { it.id in trackIds }
        if (s.isShuffleEnabled && unshuffledQueue.isNotEmpty()) {
            unshuffledQueue = unshuffledQueue.filterNot { it.id in trackIds }
        }
        if (newQueue.isEmpty()) {
            playJob?.cancel()
            engine.stop()
            val updated = s.copy(
                queue = emptyList(),
                currentIndex = 0,
                currentTrack = null,
                isPlaying = false,
                isBuffering = false,
            )
            _playerState.value = updated
            pushDiscordPresence(updated)
            scope.launch(Dispatchers.IO) { runCatching { playbackStateStore.clear() } }
            return
        }
        val currentTrack = s.currentTrack
        val currentEvicted = currentTrack != null && currentTrack.id in trackIds
        val newIndex = if (currentEvicted) {
            s.currentIndex.coerceAtMost(newQueue.size - 1)
        } else {
            newQueue.indexOfFirst { it.id == currentTrack?.id }.coerceAtLeast(0)
        }
        val nextTrack = newQueue[newIndex]
        val updated = s.copy(
            queue = newQueue,
            currentIndex = newIndex,
            currentTrack = nextTrack,
        )
        _playerState.value = updated
        saveQueueAsync(updated)
        if (currentEvicted) {
            playTrackItem(nextTrack)
        }
    }

    override suspend fun moveInQueue(from: Int, to: Int) {
        val s = _playerState.value
        if (from !in s.queue.indices || to !in s.queue.indices) return
        val newQueue = s.queue.toMutableList()
        val item = newQueue.removeAt(from)
        newQueue.add(to, item)
        val newIdx = newQueue.indexOfFirst { it.id == s.currentTrack?.id }.coerceAtLeast(0)
        val updated = s.copy(queue = newQueue, currentIndex = newIdx)
        _playerState.value = updated
        saveQueueAsync(updated)
    }

    override suspend fun skipToQueueIndex(index: Int) {
        val s = _playerState.value
        if (index !in s.queue.indices) return
        val track = s.queue[index]

        ghostSession = false
        pendingStartPositionMs = 0L
        playJob?.cancel()
        engine.stop()

        val updated = s.copy(
            currentIndex = index,
            currentTrack = track,
            positionMs = 0L,
            durationMs = track.durationMs,
            isPlaying = true,
            isBuffering = true,
        )
        _playerState.value = updated
        savePositionAsync(updated)
        playTrackItem(track)
    }

    override suspend fun playTrack(track: Track): StreamRoutingResult {
        stopRadio()
        ghostSession = false
        pendingStartPositionMs = 0L
        unshuffledQueue = emptyList()
        currentSource = PlaybackSource.Unknown
        playJob?.cancel()
        prefetchJob?.cancel()
        engine.stop()

        val initial = _playerState.value.copy(
            queue = listOf(track),
            currentIndex = 0,
            currentTrack = track,
            positionMs = 0L,
            durationMs = track.durationMs,
            isPlaying = true,
            isBuffering = true,
            isShuffleEnabled = false,
            source = currentSource,
        )
        _playerState.value = initial
        saveQueueAsync(initial)

        val resolved = streamResolver.resolveForTrack(track)
        if (resolved == null || resolved.uri.isBlank()) {
            _playerState.value = _playerState.value.copy(isPlaying = false, isBuffering = false)
            return StreamRoutingResult.NotAvailable
        }

        val updatedTrack = track.copy(
            fileFormat = resolved.fileFormat,
            qualityKbps = resolved.qualityKbps,
            sampleRateHz = resolved.sampleRateHz ?: track.sampleRateHz,
            bitsPerSample = resolved.bitsPerSample ?: track.bitsPerSample,
            streamOrigin = resolved.streamOrigin,
        )
        _playerState.value = _playerState.value.copy(
            queue = listOf(updatedTrack),
            currentTrack = updatedTrack,
        )

        val playable = PlayableItem(
            mediaId = track.id.toString(),
            uri = resolved.uri,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs,
            isLocal = track.isDownloaded || resolved.streamOrigin == "local",
            artworkUri = track.albumArtUrl ?: track.albumArtPath,
        )

        engine.play(playable, playWhenReady = true)
        if (engine.playbackState.value is PlaybackEngine.State.Error) {
            _playerState.value = _playerState.value.copy(isPlaying = false, isBuffering = false)
            return StreamRoutingResult.NotAvailable
        }
        val playingState = _playerState.value.copy(isPlaying = true, isBuffering = false)
        _playerState.value = playingState
        pushDiscordPresence(playingState)
        return StreamRoutingResult.Item(playable)
    }

    override suspend fun playFromStream(item: TrackItem): StreamRoutingResult {
        stopRadio()
        ghostSession = false
        pendingStartPositionMs = 0L
        unshuffledQueue = emptyList()
        currentSource = PlaybackSource.Unknown
        playJob?.cancel()
        engine.stop()

        val durationMs = (item.durationSeconds * 1000).toLong()
        val rawTrack = Track(
            id = -kotlin.math.abs(item.videoId.hashCode().toLong()).coerceAtLeast(1L),
            title = item.title,
            artist = item.artist,
            album = item.album.orEmpty(),
            durationMs = durationMs,
            albumArtUrl = item.thumbnailUrl,
            youtubeId = item.videoId,
            isStreamable = true,
        )
        val track = rawTrack.withQueueIdentity()
        val initial = _playerState.value.copy(
            queue = listOf(track),
            currentIndex = 0,
            currentTrack = track,
            positionMs = 0L,
            durationMs = durationMs,
            isPlaying = true,
            isBuffering = true,
            isShuffleEnabled = false,
            source = currentSource,
        )
        _playerState.value = initial
        saveQueueAsync(initial)

        val resolved = streamResolver.resolveForTrack(track)
            ?: streamResolver.resolveYouTubeStream(item.videoId)
        if (resolved == null || resolved.uri.isBlank()) {
            _playerState.value = _playerState.value.copy(isPlaying = false, isBuffering = false)
            return StreamRoutingResult.NotAvailable
        }

        val updatedTrack = track.copy(
            fileFormat = resolved.fileFormat,
            qualityKbps = resolved.qualityKbps,
            sampleRateHz = resolved.sampleRateHz ?: track.sampleRateHz,
            bitsPerSample = resolved.bitsPerSample ?: track.bitsPerSample,
            streamOrigin = resolved.streamOrigin,
        )
        _playerState.value = _playerState.value.copy(
            queue = listOf(updatedTrack),
            currentTrack = updatedTrack,
        )

        val playable = PlayableItem(
            mediaId = item.videoId,
            uri = resolved.uri,
            title = item.title,
            artist = item.artist,
            album = item.album.orEmpty(),
            durationMs = durationMs,
            isLocal = track.isDownloaded || resolved.streamOrigin == "local",
            artworkUri = item.thumbnailUrl,
        )
        engine.play(playable, playWhenReady = true)
        if (engine.playbackState.value is PlaybackEngine.State.Error) {
            _playerState.value = _playerState.value.copy(isPlaying = false, isBuffering = false)
            return StreamRoutingResult.NotAvailable
        }
        val playingState = _playerState.value.copy(isPlaying = true, isBuffering = false)
        _playerState.value = playingState
        pushDiscordPresence(playingState)
        return StreamRoutingResult.Item(playable)
    }

    override fun updateCurrentTrack(track: Track) {
        val state = _playerState.value
        if (state.currentTrack?.id == track.id) {
            val updatedQueue = state.queue.map { if (it.id == track.id) track else it }
            _playerState.value = state.copy(currentTrack = track, queue = updatedQueue)
        }
    }

    companion object {
        private const val TAG = "DesktopPlayerRepo"
        private const val POSITION_SAVE_INTERVAL_MS = 5_000L
        private const val RADIO_GROW_THRESHOLD = 3
    }
}
