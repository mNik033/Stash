package com.stash.core.data.social

import com.stash.core.common.platform.Connectivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-process [LikeMirrorScheduler] for Desktop: checks [Connectivity] and schedules
 * debounced retries without requiring Android WorkManager.
 */
@Singleton
class DesktopLikeMirrorScheduler @Inject constructor(
    private val connectivity: Connectivity,
) : LikeMirrorScheduler {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var retryCallback: (() -> Unit)? = null
    @Volatile private var scheduledJob: Job? = null

    override fun schedule(delayMs: Long) {
        if (scheduledJob?.isActive == true) return
        val waitMs = delayMs.coerceAtLeast(DEFAULT_RETRY_DELAY_MS)
        scheduledJob = scope.launch {
            delay(waitMs)
            if (connectivity.isConnected()) {
                retryCallback?.invoke()
            }
        }
    }

    override fun online(): Boolean = connectivity.isConnected()

    override fun watchConnectivity(onBack: () -> Unit) {
        retryCallback = onBack
        scope.launch {
            var wasOnline = connectivity.isConnected()
            while (true) {
                delay(CONNECTIVITY_POLL_MS)
                val nowOnline = connectivity.isConnected()
                if (nowOnline && !wasOnline) {
                    onBack()
                }
                wasOnline = nowOnline
            }
        }
    }

    private companion object {
        const val DEFAULT_RETRY_DELAY_MS = 30_000L
        const val CONNECTIVITY_POLL_MS = 15_000L
    }
}
