package com.stash.data.cloud.upload

import kotlinx.coroutines.flow.StateFlow

/**
 * The upload side's small state: whether "Back up my downloads" is on (and for which Drive
 * account), which account saves go to, which accounts are paused because their Drive is full, and
 * the remembered Stash folder ids ([DriveFolderCache]). Nothing secret: ids and switches.
 */
interface CloudUploadSettings : DriveFolderCache {
    /** The Drive account backup uploads to; null = backup is off. */
    val backupAccountId: StateFlow<Long?>
    suspend fun setBackupAccount(accountId: Long?)

    /** The Drive account the user chose for saves and backup; null = never chose ([CloudUploads.saveAccountId] decides). */
    val saveAccountId: StateFlow<Long?>
    suspend fun setSaveAccount(accountId: Long?)

    /** The accounts whose Drive said it's full: their uploads wait until the user tries again. */
    val fullAccounts: StateFlow<Set<Long>>
    suspend fun setDriveFull(accountId: Long, full: Boolean)
}
