package com.stash.feature.community

import androidx.compose.runtime.Composable

@Composable
internal expect fun communityViewModel(): CommunityViewModel

@Composable
internal expect fun communityPostViewModel(): CommunityPostViewModel

@Composable
internal expect fun communityHostViewModel(): CommunityHostViewModel

@Composable
internal expect fun communityPickerViewModel(): CommunityPickerViewModel

@Composable
internal expect fun postComposerViewModel(): PostComposerViewModel

@Composable
internal expect fun rememberPlatformToast(): (String) -> Unit

@Composable
internal expect fun CommunitySessionsHeader(
    now: Long,
    showAllPostsLabel: Boolean,
    onOpenPlayer: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenStation: (String) -> Unit,
)
