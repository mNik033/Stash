package com.stash.feature.nowplaying

import androidx.compose.runtime.Composable
import com.stash.feature.nowplaying.cast.CastViewModel
import com.stash.feature.nowplaying.listen.ListenTogetherViewModel
import com.stash.feature.nowplaying.ui.SignalPathViewModel

@Composable
expect fun nowPlayingViewModel(): NowPlayingViewModel

@Composable
expect fun listenTogetherViewModel(): ListenTogetherViewModel

@Composable
expect fun castViewModel(): CastViewModel

@Composable
expect fun signalPathViewModel(): SignalPathViewModel

@Composable
expect fun streamingQualityViewModel(): StreamingQualityViewModel

@Composable
expect fun rememberTouchExplorationEnabled(): Boolean

@Composable
expect fun platformShowToast(): (String) -> Unit

@Composable
expect fun platformShareInvite(): (String) -> Unit

@Composable
expect fun platformCopyInvite(): (String) -> Unit

@Composable
expect fun BackHandler(enabled: Boolean = true, onBack: () -> Unit)

@Composable
expect fun KeepScreenOn(enabled: Boolean)

@Composable
expect fun rememberScreenWidthDp(): Float

@Composable
expect fun platformAnnounce(): (String) -> Unit

internal data class MiniSessionUi(
    val stationName: String? = null,
    val onLeave: () -> Unit = {},
)

@Composable
internal expect fun rememberMiniSessionUi(): MiniSessionUi

internal data class GoLiveHandle(
    val available: Boolean = false,
    val busy: Boolean = false,
    val begin: () -> Unit = {},
)

@Composable
internal expect fun rememberGoLiveHandle(): GoLiveHandle

internal data class NowPlayingTuningUi(
    val available: Boolean = false,
    val referenceHz: Float = com.stash.core.model.TuningMath.STANDARD_HZ,
    val songLine: SongTuningLine = SongTuningLine.None,
    val canMeasure: Boolean = false,
    val measuring: Boolean = false,
    val outputLine: OutputTuningLine? = null,
    val onSet: (Float) -> Unit = {},
    val onMeasureAgain: () -> Unit = {},
)

@Composable
internal expect fun rememberNowPlayingTuningUi(): NowPlayingTuningUi

@Composable
internal expect fun tuningLocale(): java.util.Locale

@Composable
internal expect fun rememberSessionEventText(e: com.stash.core.media.listen.SessionEvent, myId: String?): String

internal data class SessionRoomSong(
    val title: String,
    val artist: String,
    val art: Any?,
    val durationMs: Long,
    val playing: Boolean,
    val progress: () -> Float,
    val elapsedMs: () -> Long,
    val liked: Boolean?,
    val album: String?,
)

@Composable
internal expect fun PlatformSessionRoom(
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
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
)
