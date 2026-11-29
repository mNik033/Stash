package com.stash.data.cloud.upload

import kotlinx.coroutines.flow.StateFlow

/**
 * The upload side's small state: whether "Back up my downloads" is on (and for which Drive
 * account), whether backup is paused because Drive is full, and the remembered Stash folder ids
 * ([DriveFolderCache]). Nothing secret: ids and switches.
 */
interface CloudUploadSettings : DriveFolderCache {
    /** The Drive account backup uploads to; null = backup is off. */
    val backupAccountId: StateFlow<Long?>
    suspend fun setBackupAccount(accountId: Long?)

    /** True after Drive said it's full: uploads wait until the user tries again. */
    val driveFull: StateFlow<Boolean>
    suspend fun setDriveFull(full: Boolean)
}
