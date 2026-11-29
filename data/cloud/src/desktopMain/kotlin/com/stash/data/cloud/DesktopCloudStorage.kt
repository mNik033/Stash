package com.stash.data.cloud

import com.stash.core.auth.crypto.EncryptionManager
import com.stash.core.auth.crypto.decryptString
import com.stash.core.auth.crypto.encryptString
import com.stash.core.auth.model.ServiceToken
import com.stash.core.common.Log
import com.stash.core.common.platform.AppPaths
import com.stash.core.data.db.dao.CloudDao
import com.stash.core.data.db.entity.CloudScanStatus
import com.stash.core.data.db.entity.CloudUploadState
import com.stash.core.model.CloudProvider
import com.stash.data.cloud.auth.CloudPendingAuthStore
import com.stash.data.cloud.auth.CloudTokenStore
import com.stash.data.cloud.auth.PendingCloudAuth
import com.stash.data.cloud.provider.CloudApiException
import com.stash.data.cloud.provider.CloudAuthRequiredException
import com.stash.data.cloud.provider.CloudItemNotFoundException
import com.stash.data.cloud.provider.gdrive.GooglePickStore
import com.stash.data.cloud.provider.gdrive.GoogleSilentAuthorizer
import com.stash.data.cloud.scan.CloudScanRunner
import com.stash.data.cloud.scan.CloudScanner
import com.stash.data.cloud.upload.CloudUploadRunner
import com.stash.data.cloud.upload.CloudUploadSettings
import com.stash.data.cloud.upload.DriveFullException
import com.stash.data.cloud.upload.DriveUploader
import com.stash.data.cloud.upload.LocalAudioFiles
import com.stash.data.cloud.upload.LocalFileException
import com.stash.data.cloud.upload.UploadResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.util.Properties
import javax.inject.Inject
import javax.inject.Singleton

@kotlinx.serialization.Serializable
private data class StoredCloudToken(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpoch: Long,
    val scope: String = "",
)

@Singleton
class DesktopCloudTokenStore @Inject constructor(
    private val appPaths: AppPaths,
    private val encryption: EncryptionManager,
) : CloudTokenStore {
    private val file: File by lazy { File(appPaths.noBackupFilesDir, "cloud_tokens.properties") }
    private val lock = Any()
    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    override suspend fun get(key: String): ServiceToken? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val encrypted = loadProps().getProperty(key) ?: return@synchronized null
            val raw = encryption.decryptString(encrypted) ?: return@synchronized null
            runCatching {
                val s = json.decodeFromString(StoredCloudToken.serializer(), raw)
                ServiceToken(
                    accessToken = s.accessToken,
                    refreshToken = s.refreshToken,
                    expiresAtEpoch = s.expiresAtEpoch,
                    scope = s.scope,
                )
            }.getOrNull()
        }
    }

    override suspend fun save(key: String, token: ServiceToken) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val props = loadProps()
            val stored = StoredCloudToken(
                accessToken = token.accessToken,
                refreshToken = token.refreshToken,
                expiresAtEpoch = token.expiresAtEpoch,
                scope = token.scope,
            )
            val raw = json.encodeToString(StoredCloudToken.serializer(), stored)
            props.setProperty(key, encryption.encryptString(raw))
            saveProps(props)
        }
    }

    override suspend fun clear(key: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val props = loadProps()
            if (props.remove(key) != null) saveProps(props)
        }
    }

    private fun loadProps(): Properties {
        val props = Properties()
        if (file.exists()) runCatching { file.inputStream().use { props.load(it) } }
        return props
    }

    private fun saveProps(props: Properties) {
        file.parentFile?.mkdirs()
        runCatching { file.outputStream().use { props.store(it, "Stash Cloud Tokens") } }
    }
}

@Singleton
class DesktopCloudPendingAuthStore @Inject constructor(
    private val appPaths: AppPaths,
) : CloudPendingAuthStore {
    private val file: File by lazy { File(appPaths.noBackupFilesDir, "cloud_auth_pending.properties") }
    private val lock = Any()

    override fun save(providerId: String, state: String, verifier: String, startedAt: Long) {
        synchronized(lock) {
            val props = Properties().apply {
                setProperty(KEY_PROVIDER, providerId)
                setProperty(KEY_STATE, state)
                setProperty(KEY_VERIFIER, verifier)
                setProperty(KEY_STARTED, startedAt.toString())
            }
            file.parentFile?.mkdirs()
            file.outputStream().use { props.store(it, "Stash Cloud Pending Auth") }
        }
    }

    override fun load(): PendingCloudAuth = synchronized(lock) {
        if (!file.exists()) return PendingCloudAuth(null, null, null, 0L)
        val props = Properties()
        runCatching { file.inputStream().use { props.load(it) } }
        PendingCloudAuth(
            providerId = props.getProperty(KEY_PROVIDER),
            state = props.getProperty(KEY_STATE),
            verifier = props.getProperty(KEY_VERIFIER),
            startedAt = props.getProperty(KEY_STARTED)?.toLongOrNull() ?: 0L,
        )
    }

    override fun clear() {
        synchronized(lock) { runCatching { file.delete() } }
    }

    private companion object {
        const val KEY_PROVIDER = "provider"
        const val KEY_STATE = "state"
        const val KEY_VERIFIER = "verifier"
        const val KEY_STARTED = "started"
    }
}

@Singleton
class DesktopGooglePickStore @Inject constructor(
    private val appPaths: AppPaths,
) : GooglePickStore {
    private val file: File by lazy { File(appPaths.filesDir, "cloud_gdrive_picks.properties") }
    private val lock = Any()

    override suspend fun pending(folderId: Long): Set<String> = withContext(Dispatchers.IO) {
        synchronized(lock) { readSet(loadProps(), folderId) }
    }

    override suspend fun add(folderId: Long, ids: Collection<String>) = update(folderId) { it + ids }
    override suspend fun remove(folderId: Long, ids: Collection<String>) = update(folderId) { it - ids.toSet() }
    override suspend fun clear(folderId: Long) = update(folderId) { emptySet() }

    private suspend fun update(folderId: Long, change: (Set<String>) -> Set<String>) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val props = loadProps()
            val before = readSet(props, folderId)
            val after = change(before)
            if (after == before) return@synchronized
            if (after.isEmpty()) props.remove(key(folderId)) else props.setProperty(key(folderId), after.joinToString("\n"))
            saveProps(props)
        }
    }

    private fun key(folderId: Long) = "picks_$folderId"
    private fun readSet(props: Properties, folderId: Long): Set<String> =
        props.getProperty(key(folderId))?.lineSequence()?.filter { it.isNotBlank() }?.toSet().orEmpty()

    private fun loadProps(): Properties {
        val props = Properties()
        if (file.exists()) runCatching { file.inputStream().use { props.load(it) } }
        return props
    }

    private fun saveProps(props: Properties) {
        file.parentFile?.mkdirs()
        runCatching { file.outputStream().use { props.store(it, "Stash Cloud Picks") } }
    }
}

@Singleton
class DesktopCloudUploadSettings @Inject constructor(
    private val appPaths: AppPaths,
) : CloudUploadSettings {
    private val file: File by lazy { File(appPaths.filesDir, "cloud_gdrive_uploads.properties") }
    private val lock = Any()
    private val backup by lazy { MutableStateFlow(loadProps().getProperty(KEY_BACKUP)?.toLongOrNull()?.takeIf { it > 0 }) }
    private val full by lazy { MutableStateFlow(loadProps().getProperty(KEY_FULL)?.toBooleanStrictOrNull() ?: false) }

    override val backupAccountId: StateFlow<Long?> get() = backup.asStateFlow()
    override val driveFull: StateFlow<Boolean> get() = full.asStateFlow()

    override suspend fun setBackupAccount(accountId: Long?) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val props = loadProps()
            if (accountId == null) props.remove(KEY_BACKUP) else props.setProperty(KEY_BACKUP, accountId.toString())
            saveProps(props)
            backup.value = accountId
        }
    }

    override suspend fun setDriveFull(full: Boolean) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val props = loadProps()
            props.setProperty(KEY_FULL, full.toString())
            saveProps(props)
            this@DesktopCloudUploadSettings.full.value = full
        }
    }

    override suspend fun get(accountId: Long, path: String): String? = withContext(Dispatchers.IO) {
        synchronized(lock) { loadProps().getProperty(folderKey(accountId, path)) }
    }

    override suspend fun put(accountId: Long, path: String, id: String) {
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                val props = loadProps()
                props.setProperty(folderKey(accountId, path), id)
                saveProps(props)
            }
        }
    }

    override suspend fun remove(accountId: Long, path: String) {
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                val props = loadProps()
                val key = folderKey(accountId, path)
                val doomed = props.stringPropertyNames().filter { it == key || it.startsWith("$key/") }
                if (doomed.isNotEmpty()) {
                    doomed.forEach { props.remove(it) }
                    saveProps(props)
                }
            }
        }
    }

    override suspend fun clear(accountId: Long) {
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                val props = loadProps()
                val prefix = "$FOLDER_PREFIX$accountId:"
                val doomed = props.stringPropertyNames().filter { it.startsWith(prefix) }
                if (doomed.isNotEmpty()) {
                    doomed.forEach { props.remove(it) }
                    saveProps(props)
                }
            }
        }
    }

    private fun folderKey(accountId: Long, path: String) = "$FOLDER_PREFIX$accountId:$path"

    private fun loadProps(): Properties {
        val props = Properties()
        if (file.exists()) runCatching { file.inputStream().use { props.load(it) } }
        return props
    }

    private fun saveProps(props: Properties) {
        file.parentFile?.mkdirs()
        runCatching { file.outputStream().use { props.store(it, "Stash Cloud Uploads") } }
    }

    private companion object {
        const val KEY_BACKUP = "backup_account"
        const val KEY_FULL = "drive_full"
        const val FOLDER_PREFIX = "folder:"
    }
}

@Singleton
class DesktopLocalAudioFiles @Inject constructor() : LocalAudioFiles {
    override suspend fun size(path: String): Long? = withContext(Dispatchers.IO) {
        File(path).takeIf { it.isFile }?.length()
    }

    override fun open(path: String, offset: Long): InputStream {
        val stream = FileInputStream(File(path))
        if (offset > 0) stream.channel.position(offset)
        return stream
    }
}

@Singleton
class DesktopGoogleSilentAuthorizer @Inject constructor() : GoogleSilentAuthorizer {
    override suspend fun silentToken(accountName: String?, stale: String?): String? = null
    override suspend fun clearToken(token: String) = Unit
}

@Singleton
class DesktopCloudScanRunner @Inject constructor(
    private val scanner: CloudScanner,
    private val dao: CloudDao,
    private val config: CloudConfig,
) : CloudScanRunner {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var scanJob: Job? = null
    private var periodicJob: Job? = null

    override suspend fun scanNow(folderId: Long?, full: Boolean) {
        if (!config.anyEnabled) return
        val prev = scanJob
        scanJob = scope.launch {
            prev?.join()
            runScan(folderId, full)
        }
    }

    override suspend fun ensurePeriodic() {
        if (!config.anyEnabled) return
        if (periodicJob?.isActive == true) return
        periodicJob = scope.launch {
            while (isActive) {
                delay(12 * 60 * 60 * 1000L)
                runScan(folderId = null, full = false)
            }
        }
    }

    override fun cancelRunning() {
        scanJob?.cancel()
        scanJob = null
        periodicJob?.cancel()
        periodicJob = null
    }

    private suspend fun runScan(folderId: Long?, full: Boolean) {
        val folders = if (folderId != null) listOfNotNull(dao.getFolder(folderId)) else dao.getAllFolders()
        for (folder in folders) {
            try {
                val r = scanner.scan(folder.id, full)
                if (r != null) Log.i(TAG, "folder ${folder.id}: +${r.added} ~${r.updated} -${r.removed} =${r.unchanged}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: CloudAuthRequiredException) {
                mark(folder.id, CloudScanStatus.ERROR, "Sign-in expired. Reconnect the account.")
            } catch (e: CloudItemNotFoundException) {
                mark(folder.id, CloudScanStatus.ERROR, "This folder is gone or was moved.")
            } catch (e: CloudApiException) {
                Log.w(TAG, "folder ${folder.id} scan failed: HTTP ${e.status}")
                mark(folder.id, CloudScanStatus.ERROR, "The scan failed (error ${e.status}).")
            } catch (e: IOException) {
                Log.w(TAG, "folder ${folder.id} scan interrupted: ${e.javaClass.simpleName}")
                mark(folder.id, CloudScanStatus.WAITING, "Paused. It carries on when the connection is back.")
            }
        }
    }

    private suspend fun mark(folderId: Long, status: CloudScanStatus, message: String) {
        dao.getFolder(folderId)?.let { dao.updateFolder(it.copy(lastScanStatus = status.name, lastScanError = message)) }
    }

    private companion object {
        const val TAG = "DesktopCloudScan"
    }
}

@Singleton
class DesktopCloudUploadRunner @Inject constructor(
    private val dao: CloudDao,
    private val uploader: DriveUploader,
    private val settings: CloudUploadSettings,
    private val config: CloudConfig,
) : CloudUploadRunner {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _running = MutableStateFlow(false)
    private var job: Job? = null

    override val running: Flow<Boolean> get() = _running.asStateFlow()
    override val wifiOnly: Flow<Boolean> = flowOf(false)

    override suspend fun kick() {
        if (!config.isEnabled(CloudProvider.GOOGLE_DRIVE)) return
        if (settings.driveFull.value) return
        if (job?.isActive == true) return
        job = scope.launch {
            _running.value = true
            try {
                while (isActive) {
                    val row = dao.nextQueuedUpload() ?: break
                    try {
                        when (val r = uploader.upload(row)) {
                            is UploadResult.Saved -> dao.finishUpload(row.trackId, CloudUploadState.DONE.name, r.fileId, null, System.currentTimeMillis())
                            is UploadResult.Skipped -> dao.finishUpload(row.trackId, CloudUploadState.SKIPPED.name, null, r.reason, System.currentTimeMillis())
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: DriveFullException) {
                        settings.setDriveFull(true)
                        break
                    } catch (e: CloudAuthRequiredException) {
                        break
                    } catch (e: LocalFileException) {
                        dao.failUploadAttempt(row.trackId, "Couldn't read this song's file.", MAX_ATTEMPTS, System.currentTimeMillis())
                    } catch (e: CloudApiException) {
                        dao.failUploadAttempt(row.trackId, "Upload failed (HTTP ${e.status}).", MAX_ATTEMPTS, System.currentTimeMillis())
                    } catch (e: IOException) {
                        Log.w(TAG, "upload interrupted: ${e.javaClass.simpleName}")
                        break
                    }
                }
            } finally {
                _running.value = false
            }
        }
    }

    override fun cancel() {
        job?.cancel()
        job = null
        _running.value = false
    }

    private companion object {
        const val TAG = "DesktopCloudUpload"
        const val MAX_ATTEMPTS = 5
    }
}
