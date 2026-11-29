package com.stash.data.cloud.upload

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** [CloudUploadSettings] in private app preferences. */
@Singleton
class PrefsCloudUploadSettings @Inject constructor(
    @ApplicationContext private val context: Context,
) : CloudUploadSettings {
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    private val backup by lazy { MutableStateFlow(prefs.getLong(KEY_BACKUP, -1L).takeIf { it > 0 }) }
    private val save by lazy { MutableStateFlow(prefs.getLong(KEY_SAVE, -1L).takeIf { it > 0 }) }
    private val full by lazy { MutableStateFlow(loadFull()) }

    override val backupAccountId: StateFlow<Long?> get() = backup.asStateFlow()
    override val saveAccountId: StateFlow<Long?> get() = save.asStateFlow()
    override val fullAccounts: StateFlow<Set<Long>> get() = full.asStateFlow()

    override suspend fun setBackupAccount(accountId: Long?) = withContext(Dispatchers.IO) {
        prefs.edit().putLong(KEY_BACKUP, accountId ?: -1L).commit()
        backup.value = accountId
    }

    override suspend fun setSaveAccount(accountId: Long?) = withContext(Dispatchers.IO) {
        prefs.edit().putLong(KEY_SAVE, accountId ?: -1L).commit()
        save.value = accountId
    }

    override suspend fun setDriveFull(accountId: Long, full: Boolean) = withContext(Dispatchers.IO) {
        val key = "$FULL_PREFIX$accountId"
        prefs.edit().apply { if (full) putBoolean(key, true) else remove(key) }.commit()
        this@PrefsCloudUploadSettings.full.update { if (full) it + accountId else it - accountId }
    }

    /**
     * The per-account flags. The old one-for-all `drive_full` flag says nothing about which account
     * it meant, so it goes: if that Drive is still full, its next upload says so again and sets the
     * account's own flag, at the cost of one request.
     */
    private fun loadFull(): Set<Long> {
        if (prefs.contains(KEY_LEGACY_FULL)) prefs.edit().remove(KEY_LEGACY_FULL).apply()
        return prefs.all.keys.mapNotNull { key -> key.takeIf { it.startsWith(FULL_PREFIX) }?.removePrefix(FULL_PREFIX)?.toLongOrNull() }.toSet()
    }

    override suspend fun get(accountId: Long, path: String): String? = withContext(Dispatchers.IO) {
        prefs.getString(folderKey(accountId, path), null)
    }

    override suspend fun put(accountId: Long, path: String, id: String) {
        withContext(Dispatchers.IO) { prefs.edit().putString(folderKey(accountId, path), id).apply() }
    }

    /** Forgets [path] and every folder remembered below it. */
    override suspend fun remove(accountId: Long, path: String) {
        withContext(Dispatchers.IO) {
            val key = folderKey(accountId, path)
            val doomed = prefs.all.keys.filter { it == key || it.startsWith("$key/") }
            if (doomed.isNotEmpty()) prefs.edit().apply { doomed.forEach(::remove) }.apply()
        }
    }

    override suspend fun clear(accountId: Long) {
        withContext(Dispatchers.IO) {
            val prefix = "$FOLDER_PREFIX$accountId:"
            val doomed = prefs.all.keys.filter { it.startsWith(prefix) }
            if (doomed.isNotEmpty()) prefs.edit().apply { doomed.forEach(::remove) }.apply()
        }
    }

    private fun folderKey(accountId: Long, path: String) = "$FOLDER_PREFIX$accountId:$path"

    private companion object {
        const val PREFS = "cloud_gdrive_uploads"
        const val KEY_BACKUP = "backup_account"
        const val KEY_SAVE = "save_account"
        const val KEY_LEGACY_FULL = "drive_full"
        const val FULL_PREFIX = "drive_full:"
        const val FOLDER_PREFIX = "folder:"
    }
}
