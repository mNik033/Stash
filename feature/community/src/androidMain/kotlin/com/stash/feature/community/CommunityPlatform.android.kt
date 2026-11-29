package com.stash.feature.community

import android.content.res.Resources
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import com.stash.core.data.community.CommunityRepository
import com.stash.core.data.prefs.HomeSectionsPreference
import com.stash.core.data.repository.MusicRepository
import com.stash.core.data.share.SharedMixRepository
import com.stash.core.data.social.LikeCoordinator
import com.stash.core.media.PlayerRepository
import com.stash.core.model.community.CommunityPost
import com.stash.data.ytmusic.YTMusicApiClient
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
