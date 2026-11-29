package com.stash.feature.listening.recap

import com.stash.core.media.recap.RecapAudio
import com.stash.core.model.Track
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class RecapStoryAudioImpl @Inject constructor(private val audio: RecapAudio) : RecapStoryAudio {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val order = Mutex()

    private fun inOrder(block: suspend () -> Unit) {
        scope.launch { order.withLock { block() } }
    }

    override fun begin() = inOrder { audio.begin() }
    override fun play(track: Track) = inOrder { audio.play(track) }
    override fun pause() = inOrder { audio.pause() }
    override fun resume() = inOrder { audio.resume() }
    override fun end(restoreMain: Boolean) = inOrder { audio.end(restoreMain) }
    override suspend fun endAndWait(restoreMain: Boolean) = order.withLock { audio.end(restoreMain) }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class RecapStoryAudioModule {
    @Binds
    abstract fun bind(impl: RecapStoryAudioImpl): RecapStoryAudio
}
