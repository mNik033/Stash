package com.stash.feature.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stash.core.data.db.dao.DownloadManagementRow
import com.stash.core.data.db.dao.DownloadQueueDao
import com.stash.core.data.prefs.StreamingPreference
import com.stash.core.data.sync.DownloadCancellationController
import com.stash.core.data.sync.DownloadQueueResumer
import com.stash.core.data.sync.QueueRunState
import com.stash.core.data.sync.ResumeTrigger
import com.stash.core.data.sync.SingleTrackDownloadEnqueuer
import com.stash.core.model.DownloadFailureType
import com.stash.core.model.DownloadStatus as QueueStatus
import com.stash.core.model.DownloadWaitReason
import com.stash.data.download.DownloadProgressTracker
import com.stash.data.download.model.DownloadProgress
import com.stash.data.download.model.DownloadStatus as PipelineStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@androidx.annotation.StringRes
fun DownloadManagementUiState.waitingLabelRes(): Int {
    val reasons = waiting.map { it.waitReason ?: DownloadWaitReason.LOSSLESS }.distinct()
    return if (reasons.size > 1) R.string.sync_downloads_waiting_generic else when (reasons.singleOrNull()) {
        DownloadWaitReason.AAC -> R.string.sync_downloads_waiting_aac
        DownloadWaitReason.RESET -> R.string.sync_downloads_waiting_reset
        DownloadWaitReason.TIDAL_BUSY -> R.string.sync_downloads_waiting_tidal
        DownloadWaitReason.FALLBACK -> R.string.sync_downloads_waiting_fallback
        DownloadWaitReason.LOSSLESS, null -> R.string.sync_downloads_waiting_lossless
    }
}

/** What the screen shows beside the rows: the queue's state, the mode and the retry count. */
private data class QueueContext(
    val runState: QueueRunState,
    val onlineMode: Boolean,
    val retryableFailedCount: Int,
)
@HiltViewModel
actual open class DownloadManagementViewModel @Inject constructor(
    private val downloadQueueDao: DownloadQueueDao,
    private val downloadProgressTracker: DownloadProgressTracker,
    private val downloadEnqueuer: SingleTrackDownloadEnqueuer,
    private val cancellationController: DownloadCancellationController,
    private val resumer: DownloadQueueResumer,
    private val streamingPreference: StreamingPreference,
    @param:dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context? = null,
) : ViewModel() {
    private val selectedTab = MutableStateFlow(DownloadManagementTab.QUEUE)
    private val progressByTrackId = MutableStateFlow<Map<Long, DownloadProgress>>(emptyMap())
    private val message = MutableStateFlow<String?>(null)

    // Mapped once per history emission, not once per progress tick. Progress
    // updates arrive several times a second per active download and history
    // never depends on them, so mapping 100 rows inside the combine below was
    // pure waste on every tick.
    private val historyItems = downloadQueueDao.observeDownloadHistory(100)
        .map { rows -> rows.map { it.toItem(null) } }

    // The status line reads WorkManager and the connection: a failure there never blanks the list.
    private val queueContext = combine(
        resumer.runState().catch { emit(QueueRunState.Idle) },
        streamingPreference.enabled.catch { emit(false) }.distinctUntilChanged(),
        downloadQueueDao.observeRetryableFailedCount().catch { emit(0) },
    ) { runState, online, retryable -> QueueContext(runState, online, retryable) }

    actual val uiState: StateFlow<DownloadManagementUiState> = combine(
        downloadQueueDao.observeActiveDownloadRows(),
        historyItems,
        combine(selectedTab, message) { tab, msg -> tab to msg },
        progressByTrackId,
        queueContext,
    ) { active, history, (tab, currentMessage), progress, context ->
        DownloadManagementUiState(
            isLoading = false,
            selectedTab = tab,
            active = active.map { it.toItem(progress[it.trackId]) },
            history = history,
            message = currentMessage,
            runState = context.runState,
            onlineMode = context.onlineMode,
            retryableFailedCount = context.retryableFailedCount,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DownloadManagementUiState(),
    )

    init {
        viewModelScope.launch { cancellationController.releaseDeadClaims() }
        viewModelScope.launch {
            downloadProgressTracker.progress.collect { update ->
                progressByTrackId.value = when (update.status) {
                    PipelineStatus.COMPLETED,
                    PipelineStatus.FAILED,
                    PipelineStatus.UNMATCHED,
                    PipelineStatus.DEFERRED,
                    -> progressByTrackId.value - update.trackId
                    else -> progressByTrackId.value + (update.trackId to update)
                }
            }
        }
    }

    /** The mode chip's sheet, as on the Sync tab. Offline starts the songs a sync queued (StashApplication watches the switch). */
    actual fun setStreamingEnabled(enabled: Boolean) {
        viewModelScope.launch { streamingPreference.setEnabled(enabled) }
    }

    actual fun selectTab(tab: DownloadManagementTab) {
        selectedTab.value = tab
    }

    actual fun cancel(queueId: Long) {
        viewModelScope.launch {
            val cancelled = cancellationController.cancel(queueId)
            message.value = context?.getString(if (cancelled) R.string.sync_downloads_msg_cancelled else R.string.sync_downloads_msg_cancel_failed)
                ?: (if (cancelled) "Download cancelled" else "Download could not be cancelled")
        }
    }

    /**
     * Cancels every waiting and running download. Only this attempt: the songs aren't kept out,
     * so a playlist's Download or the next sync queues them again ([DownloadCancellationController.cancelAll]).
     */
    actual fun clearQueue() {
        viewModelScope.launch {
            val cancelled = cancellationController.cancelAll()
            message.value = if (cancelled == 0) {
                context?.getString(R.string.sync_downloads_msg_nothing_to_cancel) ?: "Nothing to cancel"
            } else {
                context?.resources?.getQuantityString(R.plurals.sync_downloads_msg_cancelled_count, cancelled, cancelled)
                    ?: "Cancelled $cancelled ${if (cancelled == 1) "download" else "downloads"}"
            }
        }
    }

    /** Removes finished and cancelled downloads from History; failed ones stay, so they can be retried. */
    actual fun clearHistory() {
        viewModelScope.launch {
            downloadQueueDao.deleteCompleted()
            message.value = context?.getString(R.string.sync_downloads_msg_history_cleared) ?: "History cleared"
        }
    }

    /** Pause: downloads stop and stay stopped until Resume (the songs stay queued). */
    actual fun pause() {
        viewModelScope.launch {
            resumer.pause()
        }
    }

    /** Resume downloads / Download now: the queue runs now, on any network, out of a pause. */
    actual fun resumeDownloads() {
        viewModelScope.launch {
            resumer.resume(ResumeTrigger.USER)
        }
    }

    /** Retry all failed: every failed song back to the queue, run once rather than a job per song. */
    actual fun retryAllFailed() {
        viewModelScope.launch {
            resumer.retryClaimed(downloadQueueDao.atomicallyClaimAllForRetry())
        }
    }

    actual fun retry(queueId: Long) {
        viewModelScope.launch {
            if (downloadQueueDao.atomicallyClaimForRetry(queueId) == 1) {
                // A tap ends a Pause, or the retry would wait for Resume without saying so.
                resumer.clearHold()
                downloadEnqueuer.enqueue(queueId)
                message.value = context?.getString(R.string.sync_downloads_msg_queued) ?: "Download queued"
            }
        }
    }

    actual fun dismissMessage() {
        message.value = null
    }
}

private fun DownloadManagementRow.toItem(progress: DownloadProgress?): DownloadManagementItem {
    val pipeline = progress?.status
    val waitReason = DownloadWaitReason.fromCode(errorMessage).takeIf { status == QueueStatus.WAITING_FOR_LOSSLESS }
    val phaseLabelRes = when {
        status == QueueStatus.SKIPPED -> R.string.sync_downloads_phase_cancelled
        pipeline == PipelineStatus.MATCHING -> R.string.sync_downloads_phase_matching
        pipeline == PipelineStatus.DOWNLOADING -> R.string.sync_downloads_phase_downloading
        pipeline == PipelineStatus.PROCESSING -> R.string.sync_downloads_phase_processing
        pipeline == PipelineStatus.TAGGING -> R.string.sync_downloads_phase_tagging
        status == QueueStatus.IN_PROGRESS -> R.string.sync_downloads_phase_in_progress
        status == QueueStatus.PENDING -> R.string.sync_downloads_phase_queued
        status == QueueStatus.WAITING_FOR_LOSSLESS -> waitLabelRes(waitReason)
        status == QueueStatus.COMPLETED -> R.string.sync_downloads_phase_downloaded
        status == QueueStatus.FAILED && failureType == DownloadFailureType.NO_MATCH -> R.string.sync_downloads_phase_needs_review
        status == QueueStatus.FAILED -> R.string.sync_downloads_phase_failed
        else -> 0
    }
    return DownloadManagementItem(
        queueId = queueId,
        trackId = trackId,
        title = title,
        artist = artist,
        albumArtUrl = albumArtUrl,
        playlistName = album.takeIf(String::isNotBlank),
        status = status,
        progress = progress?.progress?.coerceIn(0f, 1f),
        phaseLabel = when {
            status == QueueStatus.SKIPPED -> "Cancelled"
            pipeline == PipelineStatus.MATCHING -> "Finding a match"
            pipeline == PipelineStatus.DOWNLOADING -> "Downloading"
            pipeline == PipelineStatus.PROCESSING -> "Processing"
            pipeline == PipelineStatus.TAGGING -> "Adding metadata"
            status == QueueStatus.IN_PROGRESS -> "In progress"
            status == QueueStatus.PENDING -> "Queued"
            status == QueueStatus.WAITING_FOR_LOSSLESS -> waitLabel(waitReason)
            status == QueueStatus.COMPLETED -> "Downloaded"
            status == QueueStatus.FAILED && failureType == DownloadFailureType.NO_MATCH -> "Needs review"
            status == QueueStatus.FAILED -> "Failed"
            else -> status.name.lowercase().replaceFirstChar(Char::titlecase)
        },
        phaseLabelRes = phaseLabelRes,
        createdAt = createdAt,
        completedAt = completedAt,
        // A waiting row's error_message is its reason code, and a cancelled row's its mark
        // (DownloadQueueDao.KEPT_OUT_MARK): neither is an error.
        errorMessage = errorMessage.takeIf { waitReason == null && status != QueueStatus.SKIPPED },
        waitReason = waitReason,
        fromSync = syncId != null,
        action = when {
            // WAITING_FOR_LOSSLESS is an active queue row the user can be
            // parked on indefinitely (no lossless source has it yet) — it
            // needs a way out, and markCancelledIfActive already accepts it.
            status == QueueStatus.PENDING ||
                status == QueueStatus.IN_PROGRESS ||
                status == QueueStatus.WAITING_FOR_LOSSLESS -> DownloadManagementAction.CANCEL
            // Un-cancel. Without this a song cancelled on its own is a dead end:
            // nothing re-enqueues it (DownloadQueueDao.KEPT_OUT_MARK, on purpose),
            // so a mis-tap on Cancel was unrecoverable from this screen.
            status == QueueStatus.SKIPPED -> DownloadManagementAction.RETRY
            status == QueueStatus.FAILED && failureType != DownloadFailureType.NO_MATCH -> DownloadManagementAction.RETRY
            else -> DownloadManagementAction.NONE
        },
    )
}
@androidx.annotation.StringRes
internal fun waitLabelRes(reason: DownloadWaitReason?): Int = when (reason) {
    DownloadWaitReason.AAC -> R.string.sync_downloads_waiting_aac_item
    DownloadWaitReason.RESET -> R.string.sync_downloads_waiting_reset_item
    DownloadWaitReason.TIDAL_BUSY -> R.string.sync_downloads_waiting_tidal_item
    DownloadWaitReason.FALLBACK -> R.string.sync_downloads_waiting_fallback_item
    DownloadWaitReason.LOSSLESS, null -> R.string.sync_downloads_waiting_lossless_item
}
