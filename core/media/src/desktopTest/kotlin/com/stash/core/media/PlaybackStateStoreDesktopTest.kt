package com.stash.core.media

import com.google.common.truth.Truth.assertThat
import com.stash.core.common.platform.AppPaths
import com.stash.core.model.PlaybackSource
import com.stash.core.model.RepeatMode
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PlaybackStateStoreDesktopTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun testPaths(dir: File): AppPaths = object : AppPaths {
        override val filesDir: File = File(dir, "files").apply { mkdirs() }
        override val cacheDir: File = File(dir, "cache").apply { mkdirs() }
        override val noBackupFilesDir: File = File(dir, "no_backup").apply { mkdirs() }
        override fun getDatabasePath(name: String): File = File(dir, "databases/$name")
    }

    @Test
    fun saveAndRestoreQueueAndPosition() = runBlocking {
        val paths = testPaths(tempFolder.newFolder("playback"))
        val store = PlaybackStateStore(paths)

        assertThat(store.getLastPlaybackState()).isNull()

        store.saveQueue(
            trackIds = listOf(10L, 20L, 30L),
            isShuffled = true,
            repeatMode = RepeatMode.ALL,
            source = PlaybackSource.Radio("Radiohead"),
        )
        store.savePosition(trackId = 20L, positionMs = 45_250L, queueIndex = 1)

        val restored = store.getLastPlaybackState()
        assertThat(restored).isNotNull()
        assertThat(restored!!.trackId).isEqualTo(20L)
        assertThat(restored.positionMs).isEqualTo(45_250L)
        assertThat(restored.queueIndex).isEqualTo(1)
        assertThat(restored.queueTrackIds).containsExactly(10L, 20L, 30L).inOrder()
        assertThat(restored.isShuffled).isTrue()
        assertThat(restored.repeatMode).isEqualTo(RepeatMode.ALL)
        assertThat(restored.source).isEqualTo(PlaybackSource.Radio("Radiohead"))

        val pbFile = File(paths.filesDir, "datastore/playback_state.preferences_pb")
        assertThat(pbFile.exists()).isTrue()

        store.clear()
        assertThat(store.getLastPlaybackState()).isNull()
    }
}
