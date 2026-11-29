package com.stash.desktop

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.stash.core.common.Log
import com.stash.core.common.platform.AppPaths
import com.stash.core.data.db.dao.DownloadQueueDao
import com.stash.core.data.db.dao.TrackDao
import com.stash.core.data.repository.DesktopMusicRepository
import com.stash.data.download.YtCookieFiles
import com.stash.data.download.prefs.StreamingQualityPreferences
import kotlinx.coroutines.flow.first
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cold-start database, file, and download-queue recovery for Desktop, mirroring
 * Android's `StashApplication.onCreate` housekeeping sequence.
 *
 * Crucially, `resetStaleInProgress()` executes BEFORE `resumeWaitingDownloads()`
 * triggers the download queue drain, so any download left IN_PROGRESS when the
 * app last exited is cleanly returned to PENDING and never wedges the queue.
 */
@Singleton
class DesktopStartupRecovery @Inject constructor(
    private val appPaths: AppPaths,
    private val downloadQueueDao: DownloadQueueDao,
    private val trackDao: TrackDao,
    private val musicRepository: DesktopMusicRepository,
    private val streamingQualityPreferences: StreamingQualityPreferences,
) {
    private val migrationStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = {
            File(appPaths.filesDir, "datastore/startup_migrations.preferences_pb").apply {
                parentFile?.mkdirs()
            }
        },
    )

    private val lyricsMissResetKey = booleanPreferencesKey("lyrics_miss_stamp_reset_v1")

    suspend fun run() {
        // 1. Clean up stale temporary cookie files from prior yt-dlp runs.
        runCatching { YtCookieFiles.sweep(appPaths.noBackupFilesDir) }
            .onFailure { Log.w(TAG, "YtCookieFiles sweep failed", it) }

        // 2. Reset any IN_PROGRESS rows left over from a previous crash/exit
        //    BEFORE triggering the queue drain.
        runCatching {
            val reset = downloadQueueDao.resetStaleInProgress()
            if (reset > 0) {
                Log.i(TAG, "Reset $reset stale IN_PROGRESS download row(s) -> PENDING")
            }
        }.onFailure { Log.w(TAG, "Stale IN_PROGRESS reset failed", it) }

        // 3. Startup DB & file hygiene (exhausted retries, stale syncs, seeder data,
        //    missing/corrupt downloaded files, orphaned sync queue rows).
        runCatching { musicRepository.runStartupMigrations() }
            .onFailure { Log.w(TAG, "runStartupMigrations failed", it) }

        // 4. Ensure the built-in "Your Downloads" mix playlist exists.
        runCatching { musicRepository.ensureDownloadsMixSeeded() }
            .onFailure { Log.w(TAG, "ensureDownloadsMixSeeded failed", it) }

        // 5. Drop leftover discovery rows nobody asked for, then resume pending downloads.
        runCatching { musicRepository.resumeWaitingDownloads() }
            .onFailure { Log.w(TAG, "resumeWaitingDownloads failed", it) }

        // 6. One-shot repair: clear poisoned 0L lyrics miss stamps from older DBs/backups.
        runCatching {
            val alreadyDone = migrationStore.data.first()[lyricsMissResetKey] ?: false
            if (!alreadyDone) {
                val reset = trackDao.resetMissedLyricsStamps()
                migrationStore.edit { it[lyricsMissResetKey] = true }
                if (reset > 0) {
                    Log.i(TAG, "Reset $reset poisoned lyrics miss-stamp(s) -> NULL")
                }
            }
        }.onFailure { Log.w(TAG, "Lyrics miss-stamp reset failed", it) }

        // 7. Seed Wi-Fi streaming tier from download quality tier on first run.
        runCatching { streamingQualityPreferences.migrateIfNeeded() }
            .onFailure { Log.w(TAG, "StreamingQualityPreferences migration failed", it) }
    }

    companion object {
        private const val TAG = "DesktopStartup"
    }
}
