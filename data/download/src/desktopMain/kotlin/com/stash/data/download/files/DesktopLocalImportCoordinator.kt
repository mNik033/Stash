package com.stash.data.download.files

import com.stash.core.common.Log
import com.stash.core.common.platform.AppPaths
import com.stash.core.data.audio.DesktopAudioTagReader
import com.stash.core.data.blocklist.BlocklistGuard
import com.stash.core.data.db.dao.TrackDao
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.data.library.canonicalWordsForSave
import com.stash.core.model.MusicSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DesktopLocalImportCoordinator @Inject constructor(
    private val appPaths: AppPaths,
    private val trackDao: TrackDao,
    private val tagReader: DesktopAudioTagReader,
    private val blocklistGuard: BlocklistGuard,
) : LocalImportCoordinator {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var importJob: Job? = null

    private val _state = MutableStateFlow<LocalImportState>(LocalImportState.Idle)
    override val state: StateFlow<LocalImportState> = _state.asStateFlow()

    override fun start(uris: List<String>) {
        if (uris.isEmpty()) return
        if (importJob?.isActive == true) return

        importJob = scope.launch {
            try {
                val audioExts = setOf("mp3", "flac", "m4a", "aac", "ogg", "wav", "opus", "alac")
                val files = uris.flatMap { raw ->
                    val f = fileFromUri(raw)
                    when {
                        f.isDirectory -> f.walkTopDown().filter { it.isFile && it.extension.lowercase() in audioExts }.toList()
                        f.isFile && f.extension.lowercase() in audioExts -> listOf(f)
                        else -> emptyList()
                    }
                }.distinctBy { it.canonicalPath }

                if (files.isEmpty()) {
                    _state.value = LocalImportState.Done(imported = 0, failed = 0)
                    return@launch
                }

                var imported = 0
                var failed = 0
                val total = files.size
                _state.value = LocalImportState.Running(current = 0, total = total)

                files.forEachIndexed { idx, file ->
                    _state.value = LocalImportState.Running(current = idx + 1, total = total)
                    try {
                        val tags = tagReader.read(file, unknownArtist = "Unknown Artist")
                        val artPath = saveImportedArt(tags.artworkBytes)
                        val (cTitle, cArtist) = blocklistGuard.canonicalWordsForSave(tags.title, tags.artist)
                        trackDao.insert(
                            TrackEntity(
                                title = tags.title,
                                artist = tags.artist,
                                album = tags.album,
                                albumArtist = tags.albumArtist,
                                durationMs = tags.durationMs,
                                filePath = file.canonicalPath,
                                fileFormat = tags.format.ifBlank { file.extension.lowercase() },
                                qualityKbps = tags.bitrateKbps,
                                sampleRateHz = tags.sampleRateHz,
                                bitsPerSample = tags.bitsPerSample,
                                fileSizeBytes = file.length(),
                                albumArtPath = artPath,
                                source = MusicSource.LOCAL,
                                isDownloaded = true,
                                isStreamable = false,
                                canonicalTitle = cTitle,
                                canonicalArtist = cArtist,
                            ),
                        )
                        imported++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to import ${file.name}: ${e.message}")
                        failed++
                    }
                }
                _state.value = LocalImportState.Done(imported = imported, failed = failed)
            } catch (e: CancellationException) {
                _state.value = LocalImportState.Idle
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Local import failed", e)
                _state.value = LocalImportState.Error(e.message ?: "Import failed")
            }
        }
    }

    override fun cancel() {
        importJob?.cancel()
        importJob = null
        _state.value = LocalImportState.Idle
    }

    override fun dismiss() {
        if (importJob?.isActive != true) {
            _state.value = LocalImportState.Idle
        }
    }

    private fun fileFromUri(uri: String): File {
        if (uri.startsWith("file:")) {
            runCatching { return File(java.net.URI(uri)) }
        }
        return File(uri.removePrefix("file://").removePrefix("file:"))
    }

    private fun saveImportedArt(bytes: ByteArray?): String? {
        if (bytes == null || bytes.isEmpty()) return null
        return runCatching {
            val dir = File(appPaths.filesDir, "imported_art").apply { mkdirs() }
            val hash = MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }
            val file = File(dir, "art_$hash.jpg")
            if (!file.exists()) file.writeBytes(bytes)
            file.absolutePath
        }.getOrNull()
    }

    companion object {
        private const val TAG = "DesktopLocalImport"
    }
}
