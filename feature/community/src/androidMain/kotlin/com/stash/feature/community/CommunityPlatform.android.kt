package com.stash.feature.community

import android.content.res.Resources
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stash.core.data.community.CommunityRepository
import com.stash.core.data.prefs.HomeSectionsPreference
import com.stash.core.data.repository.MusicRepository
import com.stash.core.data.share.SharedMixRepository
import com.stash.core.data.social.LikeCoordinator
import com.stash.core.media.PlayerRepository
import com.stash.core.model.community.CommunityPost
import com.stash.data.ytmusic.YTMusicApiClient
import com.stash.feature.community.sessions.FirstTuneIn
import com.stash.feature.community.sessions.RowLabel
import com.stash.feature.community.sessions.SessionsRows
import com.stash.feature.community.sessions.SessionsViewModel
import com.stash.feature.community.sessions.sessionsRows
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
internal class AndroidCommunityViewModel @Inject constructor(
    repository: CommunityRepository,
    chartPlayer: CommunityChartPlayer,
) : CommunityViewModel(repository, chartPlayer)

@HiltViewModel
internal class AndroidCommunityPostViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    repository: CommunityRepository,
    sharedMixRepository: SharedMixRepository,
    musicRepository: MusicRepository,
    playerRepository: PlayerRepository,
    likeCoordinator: LikeCoordinator,
    ytMusicApiClient: YTMusicApiClient,
    listenTracker: CommunityListenTracker,
) : CommunityPostViewModel(
    savedStateHandle = savedStateHandle,
    repository = repository,
    sharedMixRepository = sharedMixRepository,
    musicRepository = musicRepository,
    playerRepository = playerRepository,
    likeCoordinator = likeCoordinator,
    ytMusicApiClient = ytMusicApiClient,
    listenTracker = listenTracker,
)

@HiltViewModel
internal class AndroidCommunityHostViewModel @Inject constructor(
    homeSections: HomeSectionsPreference,
) : CommunityHostViewModel(homeSections)

@HiltViewModel
internal class AndroidCommunityPickerViewModel @Inject constructor(
    musicRepository: MusicRepository,
    repository: CommunityRepository,
) : CommunityPickerViewModel(musicRepository, repository)

@HiltViewModel
internal class AndroidPostComposerViewModel @Inject constructor(
    repository: CommunityRepository,
) : PostComposerViewModel(repository)

@Composable
internal actual fun communityViewModel(): CommunityViewModel = hiltViewModel<AndroidCommunityViewModel>()

@Composable
internal actual fun communityPostViewModel(): CommunityPostViewModel = hiltViewModel<AndroidCommunityPostViewModel>()

@Composable
internal actual fun communityHostViewModel(): CommunityHostViewModel = hiltViewModel<AndroidCommunityHostViewModel>()

@Composable
internal actual fun communityPickerViewModel(): CommunityPickerViewModel = hiltViewModel<AndroidCommunityPickerViewModel>()

@Composable
internal actual fun postComposerViewModel(): PostComposerViewModel = hiltViewModel<AndroidPostComposerViewModel>()

@Composable
internal actual fun rememberPlatformToast(): (String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
    }
}

@Composable
internal actual fun CommunitySessionsHeader(
    now: Long,
    showAllPostsLabel: Boolean,
    onOpenPlayer: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenStation: (String) -> Unit,
) {
    val sessions: SessionsViewModel = hiltViewModel()
    val sessionsState by sessions.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        sessions.onShown()
        onPauseOrDispose {}
    }
    CommunitySnackbar(sessionsState.message, sessions::messageShown)
    CommunitySnackbar(sessionsNoteText(sessionsState.note), sessions::noteShown)
    FirstTuneIn(sessionsState.naming, onTuneIn = sessions::confirmName, onDismiss = sessions::cancelName)
    sessionsRows(sessionsState, SessionsViewModel.HOME_LIVE)?.let { rows ->
        SessionsRows(
            rows = rows,
            tuningIn = sessionsState.tuningIn,
            now = now,
            onTuneIn = { sessions.tuneIn(it, onOpenPlayer) },
            // One on the air is the join; one that isn't opens its page (when it's next on, Unfollow).
            onStation = { station -> if (station.live != null) sessions.tuneIn(station, onOpenPlayer) else onOpenStation(station.id) },
            onAll = onOpenSessions,
        )
        // The posts under the rooms say what they are: until now the section's own header did.
        RowLabel(
            stringResource(if (showAllPostsLabel) R.string.sessions_posts_label_all else R.string.sessions_posts_label),
            Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp),
        )
    }
}

/** What a Sessions note says. */
@Composable
internal fun sessionsNoteText(note: SessionsViewModel.Note?): String? = when (note) {
    SessionsViewModel.Note.END_YOURS_FIRST -> stringResource(R.string.sessions_end_yours_first)
    null -> null
}

// Preserved for Android Robolectric unit tests (CommunityRowsTest, CommunityTextTest).
@StringRes
internal fun kindLabel(kind: String): Int = when (kind) {
    "mix" -> R.string.community_kind_mix
    "song" -> R.string.community_kind_song
    else -> R.string.community_kind_playlist
}

internal fun Resources.ageText(age: Age, long: Boolean = false): String = when (age) {
    Age.JustNow -> getString(R.string.community_age_just_now)
    is Age.Minutes ->
        if (long) getQuantityString(R.plurals.community_age_minutes, age.n, age.n) else getString(R.string.community_age_minutes_short, age.n)
    is Age.Hours ->
        if (long) getQuantityString(R.plurals.community_age_hours, age.n, age.n) else getString(R.string.community_age_hours_short, age.n)
    is Age.Days ->
        if (long) getQuantityString(R.plurals.community_age_days, age.n, age.n) else getString(R.string.community_age_days_short, age.n)
}

internal fun Resources.postFacts(post: CommunityPost): String {
    val what = if (post.kind == "song") post.artist.orEmpty() else getQuantityString(R.plurals.community_songs, post.count, post.count)
    return listOf(getString(kindLabel(post.kind)), what).filter { it.isNotBlank() }.joinToString(SEP)
}

internal fun Resources.postLength(minutes: Long): String? = when {
    minutes <= 0 -> null
    minutes < 60 -> getString(R.string.community_length_minutes, minutes.toInt())
    minutes % 60 == 0L -> getString(R.string.community_length_hours, (minutes / 60).toInt())
    else -> getString(R.string.community_length_hours_minutes, (minutes / 60).toInt(), (minutes % 60).toInt())
}

internal fun Resources.postHeadline(post: CommunityPost): String {
    if (post.kind == "song") return post.track?.artist ?: post.artist.orEmpty()
    return listOfNotNull(postFacts(post), postLength(post.lengthMinutes())).joinToString(SEP)
}

internal fun Resources.posterLine(post: CommunityPost, now: Long, ownList: Boolean = false, long: Boolean = false): String {
    val left = daysLeft(post.expiresAt, now)
    val leaves = when {
        !ownList || left == null -> null
        left == 0 -> getString(R.string.community_leaves_today)
        else -> getQuantityString(R.plurals.community_leaves_in, left, left)
    }
    return listOfNotNull(post.name.takeUnless { post.mine }, ageText(ageOf(post.createdAt, now), long), leaves).joinToString(SEP)
}
