package com.stash.core.data.sync

import com.google.common.truth.Truth.assertThat
import com.stash.core.common.platform.AppPaths
import com.stash.core.data.prefs.LikePreferences
import com.stash.core.data.social.Destination
import com.stash.core.data.social.LikeMirrorDataStoreProvider
import com.stash.core.data.social.LikeMirrorError
import com.stash.core.data.social.LikeOutbox
import com.stash.core.model.SyncMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DesktopSyncAndLikeTest {

    private lateinit var tempDir: File
    private lateinit var appPaths: AppPaths

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("stash_sync_like_test_").toFile()
        appPaths = object : AppPaths {
            override val filesDir: File = File(tempDir, "files").apply { mkdirs() }
            override val cacheDir: File = File(tempDir, "cache").apply { mkdirs() }
            override val noBackupFilesDir: File = File(tempDir, "nobackup").apply { mkdirs() }
            override fun getDatabasePath(name: String): File = File(tempDir, name)
        }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun desktopSyncPreferencesPersistAcrossInstances(): Unit = runBlocking {
        val prefs = DesktopSyncPreferences(appPaths)
        prefs.setAutoSyncEnabled(true)
        prefs.setWifiOnly(true)
        prefs.setSyncTime(hour = 22, minute = 45)
        prefs.setSyncDays(DayOfWeekSet.WEEKDAYS.bitmask)
        prefs.setSpotifySyncMode(SyncMode.REFRESH)
        prefs.setYoutubeSyncMode(SyncMode.REFRESH)
        prefs.setYoutubeLikedStudioOnly(true)
        prefs.setDiscoverAutoMixes(false)
        prefs.setSyncSpotifySavedAlbums(false)

        val current = prefs.current()
        assertThat(current.autoSyncEnabled).isTrue()
        assertThat(current.wifiOnly).isTrue()
        assertThat(current.syncHour).isEqualTo(22)
        assertThat(current.syncMinute).isEqualTo(45)
        assertThat(current.syncDays).isEqualTo(DayOfWeekSet.WEEKDAYS.bitmask)
        assertThat(current.spotifySyncMode).isEqualTo(SyncMode.REFRESH)
        assertThat(current.youtubeSyncMode).isEqualTo(SyncMode.REFRESH)
        assertThat(current.youtubeLikedStudioOnly).isTrue()
        assertThat(current.discoverAutoMixes).isFalse()
        assertThat(current.syncSpotifySavedAlbums).isFalse()
        assertThat(prefs.spotifySyncMode.first()).isEqualTo(SyncMode.REFRESH)
    }

    @Test
    fun likePreferencesAndOutboxPersistAndConverge(): Unit = runBlocking {
        val likePrefs = LikePreferences(appPaths)
        likePrefs.setMirrorLikesSpotify(true)
        likePrefs.setMirrorLikesYtMusic(true)
        likePrefs.setMirrorLikesLastFm(true)
        assertThat(likePrefs.mirrorLikesSpotifyNow()).isTrue()
        assertThat(likePrefs.mirrorLikesYtMusicNow()).isTrue()
        assertThat(likePrefs.mirrorLikesLastFmNow()).isTrue()

        val provider = LikeMirrorDataStoreProvider(appPaths)
        val outbox = LikeOutbox(provider)
        outbox.put(
            trackId = 42L,
            liked = true,
            destinations = setOf(Destination.SPOTIFY, Destination.YT_MUSIC),
            now = 1_000L,
        )
        assertThat(outbox.current()).hasSize(2)

        // Newer intent for the same track/destination replaces the older one
        outbox.put(
            trackId = 42L,
            liked = false,
            destinations = setOf(Destination.SPOTIFY),
            now = 2_000L,
        )
        val ops = outbox.current()
        assertThat(ops).hasSize(2)
        val spotifyOp = ops.first { it.destination == Destination.SPOTIFY }
        assertThat(spotifyOp.liked).isFalse()

        // Failure increments attempt count except OFFLINE
        outbox.recordFailure(spotifyOp, LikeMirrorError.OFFLINE, now = 3_000L)
        assertThat(outbox.current().first { it.seq == spotifyOp.seq }.attempts).isEqualTo(0)

        outbox.recordFailure(spotifyOp, LikeMirrorError.RATE_LIMITED, now = 4_000L)
        val afterFail = outbox.current().first { it.seq == spotifyOp.seq }
        assertThat(afterFail.attempts).isEqualTo(1)
        assertThat(afterFail.lastError).isEqualTo(LikeMirrorError.RATE_LIMITED)

        // Settling removes the op
        outbox.settle(afterFail)
        assertThat(outbox.current().map { it.destination }).containsExactly(Destination.YT_MUSIC)
    }
}
