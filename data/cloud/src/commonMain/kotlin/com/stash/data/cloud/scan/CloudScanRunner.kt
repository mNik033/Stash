package com.stash.data.cloud.scan

/**
 * Schedules and cancels cloud folder scans.
 * Android implements this with WorkManager ([CloudScanScheduler]); Desktop uses coroutines.
 */
interface CloudScanRunner {
    suspend fun scanNow(folderId: Long? = null, full: Boolean = false)
    suspend fun ensurePeriodic()
    fun cancelRunning()
}
