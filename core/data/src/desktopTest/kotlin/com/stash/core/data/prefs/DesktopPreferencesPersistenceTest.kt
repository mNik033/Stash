package com.stash.core.data.prefs

import com.google.common.truth.Truth.assertThat
import com.stash.core.common.platform.AppPaths
import com.stash.core.data.share.DesktopSharePreference
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DesktopPreferencesPersistenceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun testPaths(dir: File): AppPaths = object : AppPaths {
        override val filesDir: File = File(dir, "files").apply { mkdirs() }
        override val cacheDir: File = File(dir, "cache").apply { mkdirs() }
        override val noBackupFilesDir: File = File(dir, "no_backup").apply { mkdirs() }
        override fun getDatabasePath(name: String): File = File(dir, "databases/$name")
    }

    @Test
    fun lyricsPreferenceWritesToDataStoreFile() = runBlocking {
        val paths = testPaths(tempFolder.newFolder("lyrics"))
        val prefs = DesktopLyricsPreference(paths)

        prefs.setLiveBarEnabled(true)
        prefs.setSourcePreference(LyricsSourcePreference.LRC_ONLY)
        prefs.setOutputOffsetMs("speakers", -150L)
        prefs.setBulkFetchCursor(42L)
        prefs.setTtmlUpgradeCursor(99L)
        prefs.setRecheckCursor(7L)
        prefs.finishRecheck(123456L)

        assertThat(prefs.liveBarEnabled.first()).isTrue()
        assertThat(prefs.sourcePreference.first()).isEqualTo(LyricsSourcePreference.LRC_ONLY)
        assertThat(prefs.outputOffsetMs("speakers").first()).isEqualTo(-150L)
        assertThat(prefs.bulkFetchCursor.first()).isEqualTo(42L)
        assertThat(prefs.ttmlUpgradeCursor.first()).isEqualTo(99L)
        assertThat(prefs.recheckCursor.first()).isEqualTo(0L)
        assertThat(prefs.recheckFinishedAt.first()).isEqualTo(123456L)

        val pbFile = File(paths.filesDir, "datastore/lyrics_preference.preferences_pb")
        assertThat(pbFile.exists()).isTrue()
        assertThat(pbFile.length()).isGreaterThan(0L)
    }

    @Test
    fun nowPlayingPreferenceWritesToDataStoreFile() = runBlocking {
        val paths = testPaths(tempFolder.newFolder("nowplaying"))
        val prefs = DesktopNowPlayingPreference(paths)

        prefs.setAmbientAnimationEnabled(false)
        prefs.setCycleAlbumArt(false)
        prefs.setFullArt(false)
        prefs.setTitleAlign(NpTitleAlign.CENTER)
        prefs.setTitleButton(TitleButton.SLEEP_TIMER)
        prefs.setFullArtBlend(FullArtBlend.DEFAULT)
        prefs.setDiscogsArt(true)
        prefs.setFullArtZoom(5f) // clamped to max
        prefs.setFullArtPan(FullArtPan.DEFAULT)
        prefs.setAmbientStyle(AmbientStyle.SOFT_GLOW)
        prefs.setPinnedActions(emptySet())
        assertThat(prefs.pinnedActions.first()).isEmpty()
        prefs.resetPinnedActions()

        assertThat(prefs.ambientAnimationEnabled.first()).isFalse()
        assertThat(prefs.cycleAlbumArt.first()).isFalse()
        assertThat(prefs.fullArt.first()).isFalse()
        assertThat(prefs.titleAlign.first()).isEqualTo(NpTitleAlign.CENTER)
        assertThat(prefs.discogsArtOnSince.first()).isGreaterThan(0L)
        assertThat(prefs.fullArtZoom.first()).isEqualTo(NowPlayingPreference.FULL_ART_ZOOM_MAX)
        assertThat(prefs.pinnedActions.first()).isEqualTo(NowPlayingAction.DefaultPins)

        val pbFile = File(paths.filesDir, "datastore/now_playing_preference.preferences_pb")
        assertThat(pbFile.exists()).isTrue()
        assertThat(pbFile.length()).isGreaterThan(0L)
    }

    @Test
    fun sharePreferencePersistsAndTrimsDisplayName() = runBlocking {
        val paths = testPaths(tempFolder.newFolder("share"))
        val prefs = DesktopSharePreference(paths)

        assertThat(prefs.displayName()).isNull()
        prefs.setDisplayName("  " + "A".repeat(50) + "  ")
        assertThat(prefs.displayName()).isEqualTo("A".repeat(40))

        val pbFile = File(paths.filesDir, "datastore/share_preference.preferences_pb")
        assertThat(pbFile.exists()).isTrue()

        prefs.setDisplayName("   ")
        assertThat(prefs.displayName()).isNull()
    }
}
