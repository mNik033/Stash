package com.stash.feature.sync

import androidx.lifecycle.ViewModel
import com.stash.core.data.sync.QueueRunState
import com.stash.core.model.DownloadWaitReason
import com.stash.core.model.DownloadStatus as QueueStatus
import kotlinx.coroutines.flow.StateFlow

enum class DownloadManagementTab { QUEUE, HISTORY }

enum class DownloadManagementAction { CANCEL, RETRY, NONE }

/** The button beside the Downloads screen's status line. */
enum class QueueButton {
    /** Downloads run, or are about to: stop them until Resume. */
    PAUSE,

    /** A run waits for Wi-Fi or a retry: start it now, on any network. */
    DOWNLOAD_NOW,

    /** Paused, out of space, or songs queued with nothing set to run them. */
    RESUME,
}

data class DownloadManagementItem(
    val queueId: Long,
    val trackId: Long,
    val title: String,
    val artist: String,
    val albumArtUrl: String?,
    val playlistName: String?,
    val status: QueueStatus,
    val progress: Float?,
    val phaseLabel: String,
    val createdAt: Long,
    val completedAt: Long?,
    val errorMessage: String?,
    val action: DownloadManagementAction,
    /** Why a waiting row waits (kept on the row), or null: not waiting, or from before reasons were kept. */
    val waitReason: DownloadWaitReason? = null,
    /** Android string resource id when populated by Android ViewModel; 0 otherwise. */
    val phaseLabelRes: Int = 0,
    /** Queued by a sync: in Online mode it downloads only once the user switches to Offline. */
    val fromSync: Boolean = false,
)

data class DownloadManagementUiState(
    val isLoading: Boolean = true,
    val selectedTab: DownloadManagementTab = DownloadManagementTab.QUEUE,
    val active: List<DownloadManagementItem> = emptyList(),
    val history: List<DownloadManagementItem> = emptyList(),
    val message: String? = null,
    /** What the queue is doing. */
    val runState: QueueRunState = QueueRunState.Idle,
    /** Download mode is Online: a sync's songs wait for Offline. */
    val onlineMode: Boolean = false,
    /** Failed songs Retry all failed retries (History tab). */
    val retryableFailedCount: Int = 0,
) {
    val downloading: List<DownloadManagementItem>
        get() = active.filter { it.status == QueueStatus.IN_PROGRESS }
    val queued: List<DownloadManagementItem>
        get() = active.filter { it.status == QueueStatus.PENDING && !(onlineMode && it.fromSync) }

    /**
     * Online mode: the songs a sync queued. Nothing downloads them until the user switches to
     * Offline, so they get their own section instead of sitting in "Up next" as if they were next.
     */
    val offlineOnly: List<DownloadManagementItem>
        get() = if (onlineMode) active.filter { it.status == QueueStatus.PENDING && it.fromSync } else emptyList()

    /** The button beside the status line, or none. */
    val queueButton: QueueButton?
        get() = queueButtonFor(runState, downloading.size + queued.size)

    val waiting: List<DownloadManagementItem>
        get() = active.filter { it.status == QueueStatus.WAITING_FOR_LOSSLESS }

    /** The waiting section's heading: what they all wait for, or just "Waiting" when it differs. */
    val waitingLabel: String
        get() {
            // A row from before reasons were kept waits for lossless.
            val reasons = waiting.map { it.waitReason ?: DownloadWaitReason.LOSSLESS }.distinct()
            return if (reasons.size > 1) "Waiting" else when (reasons.singleOrNull()) {
                DownloadWaitReason.AAC -> "Not available as AAC yet"
                DownloadWaitReason.RESET -> "Waiting for the daily reset"
                DownloadWaitReason.TIDAL_BUSY -> "Waiting for Tidal"
                DownloadWaitReason.FALLBACK -> "Waiting for Lossy fallback"
                DownloadWaitReason.LOSSLESS, null -> "Waiting for lossless"
            }
        }
}

internal fun queueButtonFor(state: QueueRunState, activeCount: Int): QueueButton? = when (state) {
    QueueRunState.Paused -> QueueButton.RESUME.takeIf { activeCount > 0 }
    QueueRunState.StorageFull -> QueueButton.RESUME
    QueueRunState.Running, QueueRunState.Scheduled -> QueueButton.PAUSE.takeIf { activeCount > 0 }
    QueueRunState.WaitingForWifi, is QueueRunState.RetryAt -> QueueButton.DOWNLOAD_NOW.takeIf { activeCount > 0 }
    QueueRunState.WaitingForConnection -> null
    QueueRunState.Idle -> QueueButton.RESUME.takeIf { activeCount > 0 }
}

/** What a waiting row says, by why it waits. */
internal fun waitLabel(reason: DownloadWaitReason?): String = when (reason) {
    DownloadWaitReason.AAC -> "Not available as AAC yet"
    DownloadWaitReason.RESET -> "Waiting for the daily reset"
    DownloadWaitReason.TIDAL_BUSY -> "Tidal is busy. Trying again shortly."
    DownloadWaitReason.FALLBACK -> "Waiting for Lossy fallback to be on"
    DownloadWaitReason.LOSSLESS, null -> "Waiting for a lossless source"
}

expect open class DownloadManagementViewModel : ViewModel {
    val uiState: StateFlow<DownloadManagementUiState>
    fun setStreamingEnabled(enabled: Boolean)
    fun selectTab(tab: DownloadManagementTab)
    fun cancel(queueId: Long)
    fun clearQueue()
    fun clearHistory()
    fun pause()
    fun resumeDownloads()
    fun retryAllFailed()
    fun retry(queueId: Long)
    fun dismissMessage()
}
