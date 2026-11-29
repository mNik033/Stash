package com.stash.data.cloud.upload

import kotlinx.coroutines.flow.Flow

/** Runs the upload queue: [CloudUploadScheduler] on Android, [DesktopCloudUploadRunner] on Desktop. */
interface CloudUploadRunner {
    /** Runs the queue (after any run in progress: it may be on its last song already). */
    suspend fun kick()

    /** Stops uploading (disconnect). Sessions stay on their rows; no file is touched in Drive. */
    suspend fun cancel()

    /** True while an upload run is actually running (false while it waits for Wi-Fi). */
    val running: Flow<Boolean>

    /** True while the network rule is Wi-Fi only (for "Waiting for Wi-Fi"). */
    val wifiOnly: Flow<Boolean>
}
