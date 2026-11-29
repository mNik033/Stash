package com.stash.desktop.ui

import coil3.PlatformContext
import com.stash.core.common.Log
import com.stash.core.data.prefs.ThemePreference
import com.stash.core.media.PlayerRepository
import com.stash.core.model.AlbumColourMode
import com.stash.core.ui.ambient.AlbumColors
import com.stash.core.ui.ambient.AmbientPalette
import com.stash.core.ui.ambient.PaletteCache
import com.stash.core.ui.ambient.coverPalettes
import com.stash.core.ui.ambient.retryingLoad
import com.stash.core.ui.ambient.tintedWhilePlaying
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Desktop counterpart to Android's `AlbumColorSource`: computes the current track's
 * [AmbientPalette] via Coil + [PaletteCache] and pairs it with [tintedWhilePlaying],
 * so Desktop's wordmark, navigation rail, player bar, Home glow, and Material theme
 * wear the exact same dynamic album colours as Android.
 */
@Singleton
class DesktopAlbumColorSource @Inject constructor(
    private val playerRepository: PlayerRepository,
    themePreference: ThemePreference,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val palette: Flow<AmbientPalette> = coverPalettes(
        models = playerRepository.playerState.map { state ->
            state.currentTrack?.let { it.albumArtPath ?: it.albumArtUrl }
        },
        seed = null,
        load = { model, fallback ->
            retryingLoad(
                load = { PaletteCache.load(PlatformContext.INSTANCE, model) },
                fallback = fallback,
                signals = retrySignals(),
                backoffMs = RETRY_BACKOFF_MS,
            )
        },
    )
        .map { it.second }
        .distinctUntilChanged()

    val colors: StateFlow<AlbumColors> = combine(
        palette,
        playerRepository.playerState.tintedWhilePlaying(),
    ) { p, tinted -> AlbumColors(palette = p, tinted = tinted) }
        .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AlbumColors.Idle)

    val followSong: StateFlow<Boolean> = themePreference.albumColours
        .catch { e ->
            Log.w(TAG, "Album colours preference unreadable; following song", e)
            emit(AlbumColourMode.FOLLOW_SONG)
        }
        .map { it == AlbumColourMode.FOLLOW_SONG }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), true)

    private fun retrySignals(): Flow<Unit> =
        playerRepository.playerState.map { it.isPlaying }.distinctUntilChanged().drop(1).map { }

    private companion object {
        const val TAG = "DesktopAlbumColorSource"
        const val STOP_TIMEOUT_MS = 5_000L
        val RETRY_BACKOFF_MS = listOf(3_000L, 10_000L, 30_000L)
    }
}
