package com.stash.feature.sync

import android.content.res.Resources
import com.stash.feature.sync.components.RecentSyncRow

fun SyncHistoryInfo.toRecentSyncRow(
    relativeTime: String,
    res: Resources,
): RecentSyncRow = toRecentSyncRow(
    relativeTime = relativeTime,
    onlineLabel = res.getString(R.string.sync_history_mode_online),
    offlineLabel = res.getString(R.string.sync_history_mode_offline),
    surfacedNoun = res.getString(R.string.sync_history_surfaced),
    downloadedNoun = res.getString(R.string.sync_history_downloaded),
)
