package com.stash.feature.community

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

val LocalCommunityViewModel = staticCompositionLocalOf<CommunityViewModel> {
    error("LocalCommunityViewModel not provided")
}

val LocalCommunityPostViewModel = staticCompositionLocalOf<CommunityPostViewModel> {
    error("LocalCommunityPostViewModel not provided")
}

val LocalCommunityHostViewModel = staticCompositionLocalOf<CommunityHostViewModel> {
    error("LocalCommunityHostViewModel not provided")
}

val LocalCommunityPickerViewModel = staticCompositionLocalOf<CommunityPickerViewModel> {
    error("LocalCommunityPickerViewModel not provided")
}

val LocalPostComposerViewModel = staticCompositionLocalOf<PostComposerViewModel> {
    error("LocalPostComposerViewModel not provided")
}

@Composable
internal actual fun communityViewModel(): CommunityViewModel = LocalCommunityViewModel.current

@Composable
internal actual fun communityPostViewModel(): CommunityPostViewModel = LocalCommunityPostViewModel.current

@Composable
internal actual fun communityHostViewModel(): CommunityHostViewModel = LocalCommunityHostViewModel.current

@Composable
internal actual fun communityPickerViewModel(): CommunityPickerViewModel = LocalCommunityPickerViewModel.current

@Composable
internal actual fun postComposerViewModel(): PostComposerViewModel = LocalPostComposerViewModel.current

@Composable
internal actual fun rememberPlatformToast(): (String) -> Unit = { _ -> }

@Composable
internal actual fun CommunitySessionsHeader(
    now: Long,
    showAllPostsLabel: Boolean,
    onOpenPlayer: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenStation: (String) -> Unit,
) {
    // Sessions UI is Android-only for now.
}
