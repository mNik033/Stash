package com.stash.feature.listening

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import coil3.PlatformContext
import com.stash.feature.listening.history.HistoryViewModel
import com.stash.feature.listening.recap.ArtModel
import com.stash.feature.listening.recap.RecapViewModel
import com.stash.feature.listening.recap.lastfm.LastFmPastRecapsViewModel
import com.stash.feature.listening.stats.ListeningStatsViewModel
import com.stash.feature.listening.top.TopViewModel
import java.util.Locale

@Composable
expect fun yourListeningViewModel(): YourListeningViewModel

@Composable
expect fun historyViewModel(): HistoryViewModel

@Composable
expect fun listeningStatsViewModel(): ListeningStatsViewModel

@Composable
expect fun topViewModel(): TopViewModel

@Composable
expect fun recapViewModel(): RecapViewModel

@Composable
expect fun lastFmPastRecapsViewModel(): LastFmPastRecapsViewModel

@Composable
expect fun rememberListeningToaster(): (String) -> Unit

@Composable
expect fun is24HourFormat(): Boolean

@Composable
expect fun currentPlatformLocale(): Locale

@Composable
expect fun ListeningBackHandler(enabled: Boolean = true, onBack: () -> Unit)

@Composable
expect fun RecapStatusBarEffect()

@Composable
expect fun rememberRecapMotionPrefs(): Pair<Boolean, Boolean>

@Composable
expect fun RecapDisposeAudioEffect(key: Any, onDisposeStory: () -> Unit)

expect suspend fun loadRecapShareImages(
    context: PlatformContext,
    models: List<ArtModel>,
    hero: ArtModel?,
): Map<String, ImageBitmap>

/**
 * Shares (Android) or saves to disk (Desktop) the rendered recap [image].
 * Returns an optional user-facing toast message on completion.
 */
expect suspend fun shareRecapImage(
    context: PlatformContext,
    image: ImageBitmap,
    fileName: String,
    title: String,
): String?
