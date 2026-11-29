package com.stash.core.data.genre

import android.content.Context
import com.stash.core.data.sync.workers.ArtistGenreWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidArtistGenreRefreshTrigger @Inject constructor(
    @ApplicationContext private val context: Context,
) : ArtistGenreRefreshTrigger {
    override fun requestRefresh(unmeteredOnly: Boolean) {
        ArtistGenreWorker.requestNow(context, unmeteredOnly)
    }
}
