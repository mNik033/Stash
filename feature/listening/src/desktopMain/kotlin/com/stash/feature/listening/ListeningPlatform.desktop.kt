package com.stash.feature.listening

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.toAwtImage
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Size as CoilSize
import coil3.toBitmap
import com.stash.core.common.Log
import com.stash.feature.listening.history.HistoryViewModel
import com.stash.feature.listening.recap.ArtModel
import com.stash.feature.listening.recap.RecapViewModel
import com.stash.feature.listening.recap.artData
import com.stash.feature.listening.recap.lastfm.LastFmPastRecapsViewModel
import com.stash.feature.listening.stats.ListeningStatsViewModel
import com.stash.feature.listening.top.TopViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Locale
import javax.imageio.ImageIO

val LocalYourListeningViewModel = staticCompositionLocalOf<YourListeningViewModel?> { null }
val LocalHistoryViewModel = staticCompositionLocalOf<HistoryViewModel?> { null }
val LocalListeningStatsViewModel = staticCompositionLocalOf<ListeningStatsViewModel?> { null }
val LocalTopViewModel = staticCompositionLocalOf<TopViewModel?> { null }
val LocalRecapViewModel = staticCompositionLocalOf<RecapViewModel?> { null }
val LocalLastFmPastRecapsViewModel = staticCompositionLocalOf<LastFmPastRecapsViewModel?> { null }
val LocalListeningToastHandler = staticCompositionLocalOf<((String) -> Unit)?> { null }

@Composable
actual fun yourListeningViewModel(): YourListeningViewModel =
    LocalYourListeningViewModel.current ?: error("LocalYourListeningViewModel not provided")

@Composable
actual fun historyViewModel(): HistoryViewModel =
    LocalHistoryViewModel.current ?: error("LocalHistoryViewModel not provided")

@Composable
actual fun listeningStatsViewModel(): ListeningStatsViewModel =
    LocalListeningStatsViewModel.current ?: error("LocalListeningStatsViewModel not provided")

@Composable
actual fun topViewModel(): TopViewModel =
    LocalTopViewModel.current ?: error("LocalTopViewModel not provided")

@Composable
actual fun recapViewModel(): RecapViewModel =
    LocalRecapViewModel.current ?: error("LocalRecapViewModel not provided")

@Composable
actual fun lastFmPastRecapsViewModel(): LastFmPastRecapsViewModel =
    LocalLastFmPastRecapsViewModel.current ?: error("LocalLastFmPastRecapsViewModel not provided")

@Composable
actual fun rememberListeningToaster(): (String) -> Unit {
    val handler = LocalListeningToastHandler.current
    return remember(handler) {
        { msg ->
            if (handler != null) {
                handler(msg)
            } else {
                Log.i("ListeningToast", msg)
            }
        }
    }
}

@Composable
actual fun is24HourFormat(): Boolean = remember {
    val fmt = DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault())
    if (fmt is SimpleDateFormat) {
        fmt.toPattern().contains('H') || fmt.toPattern().contains('k')
    } else {
        false
    }
}

@Composable
actual fun currentPlatformLocale(): Locale = Locale.getDefault()

@Composable
actual fun ListeningBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Desktop handles Escape/back navigation at the window/scaffold level.
}

@Composable
actual fun RecapStatusBarEffect() {
    // No mobile status bar on desktop.
}

@Composable
actual fun rememberRecapMotionPrefs(): Pair<Boolean, Boolean> = true to true

@Composable
actual fun RecapDisposeAudioEffect(key: Any, onDisposeStory: () -> Unit) {
    DisposableEffect(key) {
        onDispose { onDisposeStory() }
    }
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
                    .build()
                val result = SingletonImageLoader.get(context).execute(request)
                (result as? SuccessResult)?.let { model.key to it.image.toBitmap().asComposeImageBitmap() }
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
): String? = withContext(Dispatchers.IO) {
    val picturesDir = File(System.getProperty("user.home"), "Pictures/Stash Recaps").apply { mkdirs() }
    val safeName = fileName.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().ifBlank { "stash-recap" }
    val outFile = File(picturesDir, "$safeName.png")
    ImageIO.write(image.toAwtImage(), "png", outFile)
    "Saved recap card to ${outFile.absolutePath}"
}
