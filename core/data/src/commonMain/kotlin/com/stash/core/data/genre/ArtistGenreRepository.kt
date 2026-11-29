package com.stash.core.data.genre

import com.stash.core.data.db.dao.ArtistGenreDao
import com.stash.core.data.db.entity.ArtistGenreEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Genres of listened artists, and top genres for any range, for "Your listening" and Recap.
 */
@Singleton
class ArtistGenreRepository internal constructor(
    private val artistGenreDao: ArtistGenreDao,
    private val refreshTrigger: ArtistGenreRefreshTrigger,
    scope: CoroutineScope,
) {

    @Inject
    constructor(
        artistGenreDao: ArtistGenreDao,
        refreshTrigger: ArtistGenreRefreshTrigger,
    ) : this(artistGenreDao, refreshTrigger, CoroutineScope(SupervisorJob() + Dispatchers.Default))

    /** Cached genres, keyed for lookup by any credit; artists without genres are absent. */
    val genreIndex: Flow<ArtistGenreIndex> =
        artistGenreDao.observeAll()
            .map(::toIndex)
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)
            .shareIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000), replay = 1)

    /**
     * Top genres of the artists [artistWeights] emits (minutes per artist for a range, typically),
     * at most [limit]. Check [TopGenres.isShowable] before showing them.
     */
    fun observeTopGenres(
        artistWeights: Flow<List<ArtistWeight>>,
        limit: Int = TopGenresCalculator.DEFAULT_LIMIT,
    ): Flow<TopGenres> =
        combine(artistWeights, genreIndex) { artists, index ->
            TopGenresCalculator.compute(artists, index, limit)
        }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    /** Asks for genres of newly listened artists now. Cheap to repeat. */
    fun requestRefresh(unmeteredOnly: Boolean = false) = refreshTrigger.requestRefresh(unmeteredOnly)

    internal companion object {
        /** Tagged rows only, decoded; unreadable or empty rows are left out. */
        fun toIndex(rows: List<ArtistGenreEntity>): ArtistGenreIndex =
            ArtistGenreIndex.fromStoredKeys(
                buildMap {
                    for (row in rows) {
                        if (row.status != ArtistGenreEntity.STATUS_TAGGED) continue
                        val genres = GenreNormalizer.renormalize(WeightedGenreCodec.decode(row.genres))
                        if (genres.isNotEmpty()) put(row.artistName, genres)
                    }
                },
            )
    }
}
