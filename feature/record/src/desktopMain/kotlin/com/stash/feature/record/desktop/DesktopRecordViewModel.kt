package com.stash.feature.record.desktop

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stash.core.common.Log
import com.stash.feature.record.mixes.HistoryMix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class DesktopRecordUiState(
    val loading: Boolean = true,
    val filter: RecordSourceFilter = RecordSourceFilter.ALL,
    val snapshot: DesktopRecordSnapshot? = null,
    val importing: Boolean = false,
    val importStatus: String? = null,
    val message: String? = null,
    val busyAction: Boolean = false,
)

val LocalDesktopRecordViewModel = staticCompositionLocalOf<DesktopRecordViewModel> {
    error("LocalDesktopRecordViewModel not provided")
}

@Singleton
class DesktopRecordViewModel @Inject constructor(
    private val repository: DesktopRecordRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(DesktopRecordUiState())
    val state: StateFlow<DesktopRecordUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh(filter: RecordSourceFilter = _state.value.filter) {
        viewModelScope.launch {
            _state.update { it.copy(loading = it.snapshot == null, filter = filter) }
            try {
                val snap = repository.loadSnapshot(filter)
                _state.update { it.copy(loading = false, snapshot = snap, filter = filter) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("DesktopRecordVM", "loadSnapshot failed", e)
                _state.update { it.copy(loading = false, message = "Couldn't load your record: ${e.message ?: "unknown error"}") }
            }
        }
    }

    fun setFilter(filter: RecordSourceFilter) {
        if (filter == _state.value.filter) return
        refresh(filter)
    }

    fun pickAndImportSpotifyZip() {
        if (_state.value.importing) return
        viewModelScope.launch {
            val files = withContext(Dispatchers.IO) {
                try {
                    val dialog = FileDialog(null as Frame?, "Select Spotify Extended Streaming History (.zip or .json)", FileDialog.LOAD)
                    dialog.isMultipleMode = true
                    dialog.setFilenameFilter { _, name ->
                        val lower = name.lowercase()
                        lower.endsWith(".zip") || lower.endsWith(".json")
                    }
                    dialog.isVisible = true
                    dialog.files?.toList().orEmpty()
                } catch (e: Exception) {
                    Log.w("DesktopRecordVM", "FileDialog failed", e)
                    emptyList()
                }
            }
            if (files.isNotEmpty()) importSpotifyFiles(files)
        }
    }

    fun importSpotifyFiles(files: List<File>) {
        if (files.isEmpty() || _state.value.importing) return
        viewModelScope.launch {
            _state.update { it.copy(importing = true, importStatus = "Starting import…", message = null) }
            try {
                val (added, total) = repository.importSpotifyFiles(files) { status ->
                    _state.update { it.copy(importStatus = status) }
                }
                _state.update {
                    it.copy(
                        importing = false,
                        importStatus = null,
                        message = "Imported $added new listens ($total total in your record).",
                    )
                }
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("DesktopRecordVM", "Spotify import failed", e)
                _state.update {
                    it.copy(
                        importing = false,
                        importStatus = null,
                        message = "Spotify import failed: ${e.message ?: e.javaClass.simpleName}",
                    )
                }
            }
        }
    }

    fun importLastFm(username: String? = null) {
        if (_state.value.importing) return
        viewModelScope.launch {
            _state.update { it.copy(importing = true, importStatus = "Syncing Last.fm history…", message = null) }
            try {
                val added = repository.importLastFmHistory(username) { status ->
                    _state.update { it.copy(importStatus = status) }
                }
                _state.update {
                    it.copy(
                        importing = false,
                        importStatus = null,
                        message = "Imported $added scrobbles from Last.fm.",
                    )
                }
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("DesktopRecordVM", "Last.fm import failed", e)
                _state.update {
                    it.copy(
                        importing = false,
                        importStatus = null,
                        message = e.message ?: "Last.fm history sync failed.",
                    )
                }
            }
        }
    }

    fun clearImportedHistory() {
        viewModelScope.launch {
            _state.update { it.copy(busyAction = true) }
            try {
                repository.clearImportedHistory()
                _state.update { it.copy(busyAction = false, message = "Imported history cleared.") }
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busyAction = false, message = "Couldn't clear history.") }
            }
        }
    }

    fun findMix(mixId: String): HistoryMix? = _state.value.snapshot?.allMixes?.firstOrNull { it.id == mixId }

    fun playMix(mix: HistoryMix, shuffle: Boolean = false) {
        viewModelScope.launch {
            _state.update { it.copy(busyAction = true) }
            try {
                repository.playMix(mix, shuffle)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(message = "Couldn't play ${mix.title}.") }
            } finally {
                _state.update { it.copy(busyAction = false) }
            }
        }
    }

    fun playSong(title: String, artist: String, album: String?, trackId: Long? = null) {
        viewModelScope.launch {
            _state.update { it.copy(busyAction = true) }
            try {
                repository.playSong(title, artist, album, trackId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(message = "Couldn't play $title.") }
            } finally {
                _state.update { it.copy(busyAction = false) }
            }
        }
    }

    fun saveMixAsPlaylist(mix: HistoryMix, onSaved: (Long) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busyAction = true) }
            try {
                val id = repository.saveMixAsPlaylist(mix)
                _state.update { it.copy(message = "Saved \"${mix.title}\" as a playlist.") }
                onSaved(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(message = "Couldn't save playlist.") }
            } finally {
                _state.update { it.copy(busyAction = false) }
            }
        }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }
}
