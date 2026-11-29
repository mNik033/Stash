package com.stash.feature.sync

import android.text.format.DateUtils
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

@Composable
actual fun syncViewModel(): SyncViewModel = hiltViewModel<SyncViewModel>()

@Composable
actual fun downloadManagementViewModel(): DownloadManagementViewModel = hiltViewModel<DownloadManagementViewModel>()

@Composable
actual fun failedDownloadsViewModel(): FailedDownloadsViewModel = hiltViewModel<FailedDownloadsViewModel>()

@Composable
actual fun failedMatchesViewModel(): FailedMatchesViewModel = hiltViewModel<FailedMatchesViewModel>()

actual fun formatRelativeTime(timestampMs: Long): String {
    return DateUtils.getRelativeTimeSpanString(
        timestampMs,
        System.currentTimeMillis(),
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()
}

@Composable
internal actual fun SoundCloudMark() {
    androidx.compose.material3.Icon(
        androidx.compose.ui.res.painterResource(com.stash.core.ui.R.drawable.ic_brand_soundcloud),
        contentDescription = null,
        tint = androidx.compose.ui.graphics.Color(0xFFFF5500),
        modifier = androidx.compose.ui.Modifier.size(34.dp),
    )
}

@Composable
internal actual fun formatShortTime(timestampMs: Long): String {
    val context = androidx.compose.ui.platform.LocalContext.current
    return android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(timestampMs))
}

@Composable
internal actual fun resolvePhaseLabel(item: DownloadManagementItem): String =
    if (item.phaseLabelRes != 0) androidx.compose.ui.res.stringResource(item.phaseLabelRes) else item.phaseLabel

@Composable
internal actual fun resolveWaitingLabel(state: DownloadManagementUiState): String =
    androidx.compose.ui.res.stringResource(state.waitingLabelRes())
