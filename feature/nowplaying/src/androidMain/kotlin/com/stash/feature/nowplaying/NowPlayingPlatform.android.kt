package com.stash.feature.nowplaying

import android.content.Context
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stash.feature.nowplaying.cast.AndroidCastViewModel
import com.stash.feature.nowplaying.cast.CastViewModel
import com.stash.feature.nowplaying.listen.AndroidListenTogetherViewModel
import com.stash.feature.nowplaying.listen.ListenTogetherViewModel
import com.stash.feature.nowplaying.listen.copyInvite
import com.stash.feature.nowplaying.listen.shareInvite
import com.stash.feature.nowplaying.ui.AndroidSignalPathViewModel
import com.stash.feature.nowplaying.ui.SignalPathViewModel

@Composable
actual fun nowPlayingViewModel(): NowPlayingViewModel = hiltViewModel<AndroidNowPlayingViewModel>()

@Composable
actual fun listenTogetherViewModel(): ListenTogetherViewModel = hiltViewModel<AndroidListenTogetherViewModel>()

@Composable
actual fun castViewModel(): CastViewModel = hiltViewModel<AndroidCastViewModel>()

@Composable
actual fun signalPathViewModel(): SignalPathViewModel = hiltViewModel<AndroidSignalPathViewModel>()

@Composable
actual fun streamingQualityViewModel(): StreamingQualityViewModel = hiltViewModel<AndroidStreamingQualityViewModel>()

@Composable
actual fun rememberTouchExplorationEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        am?.isTouchExplorationEnabled == true
    }
}

@Composable
actual fun platformShowToast(): (String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { msg: String -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
    }
}

@Composable
actual fun platformShareInvite(): (String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { url: String -> shareInvite(context, url) }
    }
}

@Composable
actual fun platformCopyInvite(): (String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { url: String -> copyInvite(context, url) }
    }
}

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun KeepScreenOn(enabled: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view, enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val wasKeeping = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = wasKeeping }
    }
}

@Composable
actual fun rememberScreenWidthDp(): Float =
    androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.toFloat()

@Composable
actual fun platformAnnounce(): (String) -> Unit {
    val view = androidx.compose.ui.platform.LocalView.current
    return remember(view) {
        { msg: String ->
            @Suppress("DEPRECATION")
            view.announceForAccessibility(msg)
        }
    }
}

@Composable
internal actual fun rememberMiniSessionUi(): MiniSessionUi {
    val vm: com.stash.feature.nowplaying.session.SessionRoomViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    return MiniSessionUi(
        stationName = state.station?.name,
        onLeave = vm::leave,
    )
}

@Composable
internal actual fun rememberGoLiveHandle(): GoLiveHandle {
    val goLive = com.stash.feature.nowplaying.session.LocalGoLive.current ?: return GoLiveHandle()
    return GoLiveHandle(
        available = goLive.available,
        busy = goLive.busy,
        begin = goLive.begin,
    )
}

@Composable
internal actual fun rememberNowPlayingTuningUi(): NowPlayingTuningUi {
    val vm: NowPlayingTuningViewModel = hiltViewModel()
    val referenceHz by vm.referenceHz.collectAsStateWithLifecycle()
    val songLine by vm.songLine.collectAsStateWithLifecycle()
    val canMeasure by vm.canMeasure.collectAsStateWithLifecycle()
    val measuring by vm.measuring.collectAsStateWithLifecycle()
    val outputLine by vm.outputLine.collectAsStateWithLifecycle()
    return NowPlayingTuningUi(
        available = vm.available,
        referenceHz = referenceHz,
        songLine = songLine,
        canMeasure = canMeasure,
        measuring = measuring,
        outputLine = outputLine,
        onSet = vm::set,
        onMeasureAgain = vm::measureAgain,
    )
}

@Composable
internal actual fun tuningLocale(): java.util.Locale =
    androidx.compose.ui.platform.LocalConfiguration.current.locales[0] ?: java.util.Locale.getDefault()

@Composable
internal actual fun rememberSessionEventText(e: com.stash.core.media.listen.SessionEvent, myId: String?): String =
    com.stash.feature.nowplaying.listen.eventText(e, myId, LocalContext.current.resources)

@Composable
internal actual fun PlatformSessionRoom(
    room: com.stash.core.media.listen.ListenTogetherState.InRoom,
    song: SessionRoomSong,
    reactions: kotlinx.coroutines.flow.SharedFlow<com.stash.core.model.listen.ServerMessage.Reaction>,
    animate: Boolean,
    onCollapse: () -> Unit,
    onReact: (String) -> Unit,
    onRejoin: () -> Unit,
    onLike: () -> Unit,
    onSeek: (Long) -> Unit,
    onEnd: () -> Unit,
    onGoToArtist: () -> Unit,
    hostControls: @Composable (openTray: () -> Unit) -> Unit,
    modifier: androidx.compose.ui.Modifier,
) {
    com.stash.feature.nowplaying.session.SessionRoom(
        room = room,
        song = com.stash.feature.nowplaying.session.RoomSong(
            title = song.title,
            artist = song.artist,
            art = song.art,
            durationMs = song.durationMs,
            playing = song.playing,
            progress = song.progress,
            elapsedMs = song.elapsedMs,
            liked = song.liked,
            album = song.album,
        ),
        reactions = reactions,
        animate = animate,
        onCollapse = onCollapse,
        onReact = onReact,
        onRejoin = onRejoin,
        onLike = onLike,
        onSeek = onSeek,
        onEnd = onEnd,
        onGoToArtist = onGoToArtist,
        hostControls = hostControls,
        modifier = modifier,
    )
}
