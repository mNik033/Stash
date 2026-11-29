package com.stash.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stash.core.common.Log
import com.stash.core.data.home.MoodsRepository
import com.stash.core.data.prefs.HomeSectionsPreference
import com.stash.core.data.prefs.StreamingPreference
import com.stash.core.media.streaming.ConnectivityMonitor
import com.stash.data.ytmusic.model.MoodTile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

open class DefaultMoodBrowseViewModel @Inject constructor(
    private val moods: MoodsRepository,
    streamingPreference: StreamingPreference,
    private val connectivity: ConnectivityMonitor,
    homeSections: HomeSectionsPreference,
) : ViewModel(), MoodBrowseViewModel {

    private val _state = MutableStateFlow(MoodBrowseState())
    override val state: StateFlow<MoodBrowseState> = _state.asStateFlow()

    private var loading: Job? = null
    private val coverReads = HashMap<String, Job>()
    private val answered = HashSet<String>()
    private val held = HashSet<String>()

    @Volatile private var onScreen: Set<String> = emptySet()
    private var lastVisible: List<MoodTile> = emptyList()

    init {
        viewModelScope.launch {
            combine(streamingPreference.enabled, homeSections.searchBrowseOn, ::Pair)
                .distinctUntilChanged()
                .collect { (online, on) ->
                    if (online && on) {
                        _state.update { it.copy(online = true, switchedOff = false) }
                        refresh()
                        onTilesVisible(lastVisible)
                    } else {
                        stop()
                        _state.value = MoodBrowseState(online = online, switchedOff = !on)
                    }
                }
        }
    }

    private val active: Boolean get() = _state.value.online == true && !_state.value.switchedOff

    override fun onResume() {
        if (!active) return
        answered.clear()
        held.clear()
        refresh()
        onTilesVisible(lastVisible)
    }

    override fun onTilesVisible(tiles: List<MoodTile>) {
        lastVisible = tiles
        onScreen = tiles.mapTo(HashSet()) { it.params }
        if (!active) return
        for (tile in tiles) {
            val params = tile.params
            if (params in answered || params in held || coverReads[params]?.isActive == true) continue
            coverReads[params] = viewModelScope.launch {
                val urls = try {
                    if (connectivity.isConnected()) moods.covers(params, tile.title) { params in onScreen } else null
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    Log.w(TAG, "covers of '${tile.title}' failed: ${e.message}")
                    null
                }
                when {
                    urls != null -> {
                        answered += params
                        if (_state.value.covers[params] != urls) _state.update { it.copy(covers = it.covers + (params to urls)) }
                    }
                    params in onScreen -> held += params
                }
            }
        }
    }

    private fun refresh() {
        if (loading?.isActive == true) return
        loading = viewModelScope.launch {
            try {
                if (!_state.value.loaded) {
                    val saved = moods.cached()
                    val covers = moods.savedCovers()
                    _state.update {
                        it.copy(loaded = !saved.isEmpty(), moods = saved.moods, genres = saved.genres, covers = covers)
                    }
                }
                if (!connectivity.isConnected()) {
                    _state.update { it.copy(loaded = true) }
                    return@launch
                }
                val grids = moods.grids()
                _state.update { it.copy(loaded = true, moods = grids.moods, genres = grids.genres) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(TAG, "moods and genres failed: ${e.message}")
                _state.update { it.copy(loaded = true) }
            }
        }
    }

    private fun stop() {
        loading?.cancel()
        loading = null
        coverReads.values.forEach { it.cancel() }
        coverReads.clear()
        answered.clear()
        held.clear()
    }

    private companion object {
        const val TAG = "MoodBrowse"
    }
}
