package com.stash.feature.listening

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.provider.Settings
import android.text.format.DateFormat
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size as CoilSize
import coil3.toBitmap
import com.stash.core.data.db.dao.ArtistImageDao
import com.stash.core.data.genre.ArtistGenreRepository
import com.stash.core.data.lastfm.recap.LastFmRecapAccount
import com.stash.core.data.lastfm.recap.LastFmRecapRepository
import com.stash.core.data.listening.ListeningHistoryPreference
import com.stash.core.data.listening.ListeningHistoryRepository
import com.stash.core.data.listening.RecapPreference
import com.stash.core.data.repository.MusicRepository
import com.stash.core.media.PlayerRepository
import com.stash.core.media.RadioStarter
import com.stash.core.media.streaming.ConnectivityMonitor
import com.stash.core.ui.share.ShareImage
import com.stash.feature.listening.history.HistoryViewModel
import com.stash.feature.listening.recap.ArtModel
import com.stash.feature.listening.recap.RecapStoryAudio
import com.stash.feature.listening.recap.RecapViewModel
import com.stash.feature.listening.recap.artData
import com.stash.feature.listening.recap.lastfm.LastFmPastRecapsViewModel
import com.stash.feature.listening.recap.lastfm.LastFmRecapSource
import com.stash.feature.listening.stats.ListeningStatsViewModel
import com.stash.feature.listening.top.TopViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class AndroidYourListeningViewModel @Inject constructor(
    history: ListeningHistoryRepository,
    historyPreference: ListeningHistoryPreference,
    playerRepository: PlayerRepository,
    connectivityMonitor: ConnectivityMonitor,
    genres: ArtistGenreRepository,
) : YourListeningViewModel(history, historyPreference, playerRepository, connectivityMonitor, genres)

@HiltViewModel
class AndroidHistoryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    history: ListeningHistoryRepository,
    historyPreference: ListeningHistoryPreference,
    playerRepository: PlayerRepository,
    musicRepository: MusicRepository,
    connectivityMonitor: ConnectivityMonitor,
    radioStarter: RadioStarter,
) : HistoryViewModel(
    savedStateHandle,
    history,
    historyPreference,
    playerRepository,
    musicRepository,
    connectivityMonitor,
    radioStarter,
)

@HiltViewModel
class AndroidListeningStatsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    history: ListeningHistoryRepository,
    artistImages: ArtistImageDao,
    playerRepository: PlayerRepository,
    connectivityMonitor: ConnectivityMonitor,
    genres: ArtistGenreRepository,
) : ListeningStatsViewModel(
    savedStateHandle,
    history,
    artistImages,
    playerRepository,
    connectivityMonitor,
    genres,
)

@HiltViewModel
class AndroidTopViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    history: ListeningHistoryRepository,
    artistImages: ArtistImageDao,
    playerRepository: PlayerRepository,
    connectivityMonitor: ConnectivityMonitor,
    genres: ArtistGenreRepository,
) : TopViewModel(
    savedStateHandle,
    history,
    artistImages,
    playerRepository,
    connectivityMonitor,
    genres,
)

@HiltViewModel
class AndroidRecapViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    history: ListeningHistoryRepository,
    artistImages: ArtistImageDao,
    genres: ArtistGenreRepository,
    audio: RecapStoryAudio,
    recapPreference: RecapPreference,
    playerRepository: PlayerRepository,
    musicRepository: MusicRepository,
    connectivityMonitor: ConnectivityMonitor,
    lastFm: LastFmRecapSource,
) : RecapViewModel(
    savedStateHandle,
    history,
    artistImages,
    genres,
    audio,
    recapPreference,
    playerRepository,
    musicRepository,
    connectivityMonitor,
    lastFm,
)

@HiltViewModel
class AndroidLastFmPastRecapsViewModel @Inject constructor(
    account: LastFmRecapAccount,
    repository: LastFmRecapRepository,
) : LastFmPastRecapsViewModel(account, repository)

@Composable
actual fun yourListeningViewModel(): YourListeningViewModel = hiltViewModel<AndroidYourListeningViewModel>()

@Composable
actual fun historyViewModel(): HistoryViewModel = hiltViewModel<AndroidHistoryViewModel>()

@Composable
actual fun listeningStatsViewModel(): ListeningStatsViewModel = hiltViewModel<AndroidListeningStatsViewModel>()

@Composable
actual fun topViewModel(): TopViewModel = hiltViewModel<AndroidTopViewModel>()

@Composable
actual fun recapViewModel(): RecapViewModel = hiltViewModel<AndroidRecapViewModel>()

@Composable
actual fun lastFmPastRecapsViewModel(): LastFmPastRecapsViewModel = hiltViewModel<AndroidLastFmPastRecapsViewModel>()

@Composable
actual fun rememberListeningToaster(): (String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
    }
}

@Composable
actual fun is24HourFormat(): Boolean {
    val context = LocalContext.current
    return remember(context) { DateFormat.is24HourFormat(context) }
}

@Composable
actual fun currentPlatformLocale(): Locale = LocalConfiguration.current.locales[0]

@Composable
actual fun ListeningBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun RecapStatusBarEffect() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { if (before != null) controller.isAppearanceLightStatusBars = before }
    }
}

@Composable
actual fun rememberRecapMotionPrefs(): Pair<Boolean, Boolean> {
    val context = LocalContext.current
    return remember(context) {
        val talkBack = context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
        val animationsOff = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
        val on = !talkBack && !animationsOff
        on to on
    }
}

@Composable
actual fun RecapDisposeAudioEffect(key: Any, onDisposeStory: () -> Unit) {
    val activity = LocalContext.current.findActivity()
    DisposableEffect(key) {
        onDispose { if (activity?.isChangingConfigurations != true) onDisposeStory() }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private const val SHARE_HERO_PX = 640
private const val SHARE_ART_PX = 200

actual suspend fun loadRecapShareImages(
    context: PlatformContext,
    models: List<ArtModel>,
    hero: ArtModel?,
): Map<String, ImageBitmap> = coroutineScope {
    (models + listOfNotNull(hero)).distinct().map { model ->
        async {
            try {
                val px = if (model == hero) SHARE_HERO_PX else SHARE_ART_PX
                val request = ImageRequest.Builder(context)
                    .data(artData(model))
                    .size(CoilSize(px, px))
                    .allowHardware(false)
                    .build()
                val result = SingletonImageLoader.get(context).execute(request)
                (result as? SuccessResult)?.let { model.key to it.image.toBitmap().asImageBitmap() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }.awaitAll().filterNotNull().toMap()
}

actual suspend fun shareRecapImage(
    context: PlatformContext,
    image: ImageBitmap,
    fileName: String,
    title: String,
): String? {
    val raw = image.asAndroidBitmap()
    val software = if (raw.config == Bitmap.Config.HARDWARE) {
        raw.copy(Bitmap.Config.ARGB_8888, false).also { raw.recycle() }
    } else {
        raw
    }
    return try {
        ShareImage.share(context, software, fileName, title)
        null
    } finally {
        software.recycle()
    }
}
