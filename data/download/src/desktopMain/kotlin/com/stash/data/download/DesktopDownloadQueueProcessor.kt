package com.stash.data.download

import com.stash.core.common.Log
import com.stash.core.data.audio.AudioDurationExtractor
import com.stash.core.data.db.dao.DownloadQueueDao
import com.stash.core.data.db.dao.TrackDao
import com.stash.core.data.db.entity.DownloadQueueEntity
import com.stash.core.data.files.LocalFileOps
import com.stash.core.data.mapper.toDomain
import com.stash.core.data.sync.DownloadJobRegistry
import com.stash.core.data.sync.DownloadQueueTrigger
import com.stash.core.model.DownloadFailureType
import com.stash.core.model.DownloadStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DesktopDownloadQueueProcessor @Inject constructor(
    private val downloadManager: DownloadManager,
    private val downloadQueueDao: DownloadQueueDao,
    private val trackDao: TrackDao,
    private val localFileOps: LocalFileOps,
    private val audioDurationExtractor: AudioDurationExtractor,
    private val downloadJobRegistry: DownloadJobRegistry,
) : DownloadQueueTrigger {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val triggerChannel = Channel<Unit>(Channel.CONFLATED)
    private val drainMutex = Mutex()
    private val explicitQueueIds = ConcurrentHashMap.newKeySet<Long>()

    init {
        scope.launch {
            for (trigger in triggerChannel) {
                drain()
            }
        }
    }

    override fun triggerDrain() {
        triggerChannel.trySend(Unit)
    }

    override suspend fun enqueue(queueId: Long) {
        if (queueId > 0L) {
            explicitQueueIds.add(queueId)
        }
        triggerDrain()
    }

    private suspend fun nextBatch(): List<DownloadQueueEntity> {
        val byId = LinkedHashMap<Long, DownloadQueueEntity>()

        // 1. Explicitly enqueued single-track / retry requests (including sync-partition rows).
        val requestedIds = explicitQueueIds.toList()
        if (requestedIds.isNotEmpty()) {
            explicitQueueIds.removeAll(requestedIds.toSet())
            for (id in requestedIds) {
                val entry = downloadQueueDao.getById(id) ?: continue
                val runnable = entry.status == DownloadStatus.PENDING ||
                    (entry.status == DownloadStatus.FAILED && entry.retryCount < 3)
                if (runnable) {
                    byId[entry.id] = entry
                }
            }
        }

        // 2. Discovery-partition rows the user asked for (taps, kept playlists, followed mixes).
        for (entry in downloadQueueDao.pendingDiscoveryDownloads()) {
            byId.putIfAbsent(entry.id, entry)
        }

        // 3. Sync-partition rows explicitly requested or retried by the user.
        for (entry in downloadQueueDao.pendingUserRequestedSyncDownloads()) {
            byId.putIfAbsent(entry.id, entry)
        }

        return byId.values.toList()
    }

    private suspend fun drain() {
        drainMutex.withLock {
            while (scope.isActive) {
                val pendingList = nextBatch()
                if (pendingList.isEmpty()) break

                var processedAny = false
                for (entry in pendingList) {
                    if (!scope.isActive) break
                    val claimed = coroutineScope {
                        val itemJob = launch(start = CoroutineStart.LAZY) {
                            processClaimedEntry(entry)
                        }
                        val ok = downloadJobRegistry.claimAndRegister(entry.id, itemJob) {
                            downloadQueueDao.claimForDownload(entry.id) == 1
                        }
                        if (!ok) {
                            itemJob.cancel()
                            false
                        } else {
                            itemJob.join()
                            true
                        }
                    }
                    if (claimed) {
                        processedAny = true
                    }
                }

                if (!processedAny) break
            }
        }
    }

    private suspend fun processClaimedEntry(entry: DownloadQueueEntity) {
        val trackEntity = trackDao.getById(entry.trackId)
        if (trackEntity == null) {
            downloadQueueDao.failIfInProgress(
                id = entry.id,
                errorMessage = "Track not found in library",
                failureType = DownloadFailureType.UNKNOWN,
                completedAt = System.currentTimeMillis(),
            )
            return
        }

        if (trackEntity.isDownloaded && trackEntity.filePath != null && File(trackEntity.filePath).exists()) {
            downloadQueueDao.completeIfInProgress(entry.id, System.currentTimeMillis())
            return
        }

        val track = trackEntity.toDomain()
        val result = try {
            downloadManager.downloadTrack(track, entry.youtubeUrl)
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                // Only revert if the row wasn't explicitly cancelled (SKIPPED) by the user.
                if (downloadQueueDao.getStatusById(entry.id) == DownloadStatus.IN_PROGRESS) {
                    downloadQueueDao.revertToPendingAfterInterruption(
                        queueId = entry.id,
                        lastErrorMessage = "Download cancelled",
                        lastFailureType = DownloadFailureType.NETWORK,
                    )
                }
            }
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Download failed for track ${track.id}: ${e.message}", e)
            TrackDownloadResult.Failed(e.message ?: "Unknown error")
        }

        when (result) {
            is TrackDownloadResult.Success -> {
                if (localFileOps.acceptDownloadOrDelete(result.filePath)) {
                    val fileSize = try { File(result.filePath).length() } catch (_: Exception) { 0L }
                    val meta = audioDurationExtractor.extract(result.filePath)
                    trackDao.markAsDownloaded(
                        trackId = entry.trackId,
                        filePath = result.filePath,
                        fileSizeBytes = fileSize,
                        sampleRateHz = meta?.sampleRateHz,
                        bitsPerSample = meta?.bitsPerSample,
                    )
                    downloadQueueDao.completeIfInProgress(entry.id, System.currentTimeMillis())
                } else {
                    downloadQueueDao.failIfInProgress(
                        id = entry.id,
                        errorMessage = "Downloaded file too small",
                        failureType = DownloadFailureType.STORAGE_ERROR,
                        completedAt = System.currentTimeMillis(),
                    )
                }
            }
            is TrackDownloadResult.Unmatched -> {
                downloadQueueDao.failIfInProgress(
                    id = entry.id,
                    errorMessage = "No matching audio found",
                    failureType = DownloadFailureType.NO_MATCH,
                    completedAt = System.currentTimeMillis(),
                )
            }
            is TrackDownloadResult.Failed -> {
                val lower = result.error.lowercase()
                val failureType = when {
                    lower.contains("login") || lower.contains("sign in") || lower.contains("403") || lower.contains("unauthorized") || lower.contains("401") ->
                        DownloadFailureType.AUTH_EXPIRED
                    lower.contains("timeout") || lower.contains("network") || lower.contains("connection") || lower.contains("offline") ->
                        DownloadFailureType.NETWORK
                    lower.contains("ffmpeg") ->
                        DownloadFailureType.FFMPEG_ERROR
                    lower.contains("space") || lower.contains("disk") || lower.contains("storage") ->
                        DownloadFailureType.STORAGE_ERROR
                    else ->
                        DownloadFailureType.UNKNOWN
                }
                downloadQueueDao.failIfInProgress(
                    id = entry.id,
                    errorMessage = result.error,
                    failureType = failureType,
                    completedAt = System.currentTimeMillis(),
                )
            }
            is TrackDownloadResult.Deferred -> {
                downloadQueueDao.deferIfInProgress(entry.id, result.reason.code)
            }
        }
    }

    companion object {
        private const val TAG = "DesktopDownloadQueue"
    }
}
