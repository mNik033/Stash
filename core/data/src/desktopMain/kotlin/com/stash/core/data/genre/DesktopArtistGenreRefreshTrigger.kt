package com.stash.core.data.genre

import com.stash.core.common.Log
import com.stash.core.data.db.dao.ArtistGenreDao
import com.stash.core.data.db.entity.ArtistGenreEntity
import com.stash.core.data.lastfm.LastFmApiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DesktopArtistGenreRefreshTrigger @Inject constructor(
    private val artistGenreDao: ArtistGenreDao,
    private val lastFmApiClient: LastFmApiClient,
) : ArtistGenreRefreshTrigger {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = Mutex()

    override fun requestRefresh(unmeteredOnly: Boolean) {
        scope.launch {
            if (!running.tryLock()) return@launch
            try {
                val now = System.currentTimeMillis()
                val missing = artistGenreDao.missingArtists(limit = BATCH_LIMIT, now = now)
                if (missing.isEmpty()) return@launch

                val batch = ArrayList<ArtistGenreEntity>(missing.size)
                for (artist in missing) {
                    val fetchedAt = System.currentTimeMillis()
                    val result = lastFmApiClient.getArtistTopTags(artist)
                    val row = result.fold(
                        onSuccess = { tags ->
                            val top = GenreNormalizer.topGenres(tags)
                            if (top.isNotEmpty()) {
                                ArtistGenreEntity(
                                    artistName = artist,
                                    genres = WeightedGenreCodec.encode(top),
                                    status = ArtistGenreEntity.STATUS_TAGGED,
                                    fetchedAt = fetchedAt,
                                )
                            } else {
                                ArtistGenreEntity(
                                    artistName = artist,
                                    genres = "[]",
                                    status = ArtistGenreEntity.STATUS_UNTAGGABLE,
                                    fetchedAt = fetchedAt,
                                )
                            }
                        },
                        onFailure = { err ->
                            if (err is CancellationException) throw err
                            ArtistGenreEntity(
                                artistName = artist,
                                genres = "[]",
                                status = ArtistGenreEntity.STATUS_FAILED,
                                fetchedAt = fetchedAt,
                            )
                        },
                    )
                    batch += row
                    if (batch.size >= 10) {
                        artistGenreDao.upsertAll(batch.toList())
                        batch.clear()
                    }
                    delay(250L)
                }
                if (batch.isNotEmpty()) {
                    artistGenreDao.upsertAll(batch)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Desktop artist genre refresh failed: ${e.message}")
            } finally {
                running.unlock()
            }
        }
    }

    companion object {
        private const val TAG = "DesktopArtistGenre"
        private const val BATCH_LIMIT = 40
    }
}
