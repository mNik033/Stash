package com.stash.core.data.prefs

import com.google.common.truth.Truth.assertThat
import com.stash.core.auth.crypto.NoOpEncryptionManager
import com.stash.core.common.platform.AppPaths
import com.stash.core.data.lastfm.LastFmSession
import com.stash.core.data.lastfm.LastFmSessionPreference
import com.stash.core.data.listenbrainz.ListenBrainzPreference
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DesktopScrobblerPreferencesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun testPaths(dir: File): AppPaths = object : AppPaths {
        override val filesDir: File = File(dir, "files").apply { mkdirs() }
        override val cacheDir: File = File(dir, "cache").apply { mkdirs() }
        override val noBackupFilesDir: File = File(dir, "no_backup").apply { mkdirs() }
        override fun getDatabasePath(name: String): File = File(dir, "databases/$name")
    }

    @Test
    fun lastFmSessionPersistsAndClears() = runBlocking {
        val paths = testPaths(tempFolder.newFolder("lastfm"))
        val prefs = LastFmSessionPreference(paths, NoOpEncryptionManager)

        assertThat(prefs.session.first()).isNull()
        prefs.save(LastFmSession("nik", "sk_12345"))
        prefs.setFirstArtistOnly(true)

        assertThat(prefs.session.first()).isEqualTo(LastFmSession("nik", "sk_12345"))
        assertThat(prefs.firstArtistOnly.first()).isTrue()
        assertThat(File(paths.filesDir, "datastore/lastfm_session.preferences_pb").exists()).isTrue()

        prefs.clear()
        assertThat(prefs.session.first()).isNull()
        // firstArtistOnly survives disconnect
        assertThat(prefs.firstArtistOnly.first()).isTrue()
    }

    @Test
    fun listenBrainzTokenPersistsWithCutoff() = runBlocking {
        val paths = testPaths(tempFolder.newFolder("listenbrainz"))
        val prefs = ListenBrainzPreference(paths, NoOpEncryptionManager)

        assertThat(prefs.tokenNow()).isNull()
        prefs.connect("  lb_token_abc  ", nowMs = 1_700_000_000_000L)
        assertThat(prefs.tokenNow()).isEqualTo("lb_token_abc")
        assertThat(prefs.connectedAtNow()).isEqualTo(1_700_000_000_000L)
        assertThat(prefs.nowPlayingEnabledNow()).isTrue()

        // Reconnecting with same token preserves cutoff
        prefs.connect("lb_token_abc", nowMs = 1_800_000_000_000L)
        assertThat(prefs.connectedAtNow()).isEqualTo(1_700_000_000_000L)

        prefs.setNowPlayingEnabled(false)
        assertThat(prefs.nowPlayingEnabledNow()).isFalse()
        assertThat(File(paths.filesDir, "datastore/listenbrainz.preferences_pb").exists()).isTrue()

        prefs.clear()
        assertThat(prefs.tokenNow()).isNull()
        assertThat(prefs.connectedAtNow()).isNull()
    }
}
