package com.stash.desktop.di

import com.stash.core.auth.TokenManager
import com.stash.core.common.platform.AppPaths
import com.stash.core.common.platform.Connectivity
import com.stash.core.common.platform.PlatformInfo
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.di.DesktopDatabaseModule
import com.stash.core.data.repository.MusicRepository
import com.stash.core.media.PlayerRepository
import com.stash.core.media.di.DesktopMediaModule
import com.stash.core.media.engine.PlaybackEngine
import com.stash.core.network.di.DesktopNetworkModule
import com.stash.data.cloud.di.DesktopCloudModule
import com.stash.data.download.DesktopDownloadQueueProcessor
import com.stash.data.download.di.DesktopDownloadModule
import com.stash.data.lyrics.di.DesktopLyricsModule
import com.stash.data.spotify.di.DesktopSpotifyDataModule
import com.stash.data.ytmusic.di.DesktopYTMusicDataModule
import com.stash.desktop.platform.MacOsMediaControls
import com.stash.desktop.platform.MpvPlaybackEngine
import com.stash.feature.home.DesktopHomeModule
import com.stash.feature.library.DesktopLibraryModule
import com.stash.feature.library.LibraryViewModel
import com.stash.feature.library.allsongs.AllSongsViewModel
import com.stash.feature.search.DesktopSearchModule
import com.stash.feature.search.SearchViewModel
import com.stash.feature.sync.SyncViewModel
import dagger.Component
import okhttp3.OkHttpClient
import javax.inject.Singleton

@Singleton
@Component(
    modules = [
        DesktopPlatformModule::class,
        DesktopDatabaseModule::class,
        DesktopNetworkModule::class,
        DesktopMediaModule::class,
        DesktopDownloadModule::class,
        DesktopLyricsModule::class,
        DesktopSpotifyDataModule::class,
        DesktopYTMusicDataModule::class,
        DesktopCloudModule::class,
        DesktopLibraryModule::class,
        DesktopSearchModule::class,
        DesktopHomeModule::class,
        DesktopViewModelModule::class,
    ]
)
interface DesktopComponent {
    fun appPaths(): AppPaths
    fun connectivity(): Connectivity
    fun platformInfo(): PlatformInfo
    fun database(): StashDatabase
    fun musicRepository(): MusicRepository
    fun playerRepository(): PlayerRepository
    fun desktopPlayerRepository(): com.stash.core.media.DesktopPlayerRepository
    fun playbackEngine(): PlaybackEngine
    fun mpvPlaybackEngine(): MpvPlaybackEngine
    fun macOsMediaControls(): MacOsMediaControls
    fun tokenManager(): TokenManager
    fun spotifyAccounts(): com.stash.core.auth.spotify.SpotifyAccounts
    fun okHttpClient(): OkHttpClient
    fun desktopCloudLibrary(): com.stash.data.cloud.DesktopCloudLibrary
    fun cloudLinkResolver(): com.stash.data.cloud.playback.CloudLinkResolver

    fun homeViewModel(): com.stash.feature.home.HomeViewModel
    fun homeShelvesViewModel(): com.stash.feature.home.shelves.HomeShelvesViewModel
    fun desktopHomeViewModel(): com.stash.desktop.ui.home.DesktopHomeViewModel
    fun libraryViewModel(): LibraryViewModel
    fun allSongsViewModel(): AllSongsViewModel
    fun searchViewModel(): SearchViewModel
    fun moodBrowseViewModel(): com.stash.feature.search.MoodBrowseViewModel
    fun moodsRepository(): com.stash.core.data.home.MoodsRepository
    fun syncViewModel(): SyncViewModel
    fun downloadManagementViewModel(): com.stash.feature.sync.DownloadManagementViewModel
    fun failedDownloadsViewModel(): com.stash.feature.sync.FailedDownloadsViewModel
    fun failedMatchesViewModel(): com.stash.feature.sync.FailedMatchesViewModel
    fun artistProfileViewModelFactory(): DesktopArtistProfileViewModelFactory
    fun albumDiscoveryViewModelFactory(): DesktopAlbumDiscoveryViewModelFactory
    fun playlistDetailViewModelFactory(): DesktopPlaylistDetailViewModelFactory
    fun shareMixViewModelFactory(): DesktopShareMixViewModelFactory
    fun albumDetailViewModelFactory(): DesktopAlbumDetailViewModelFactory
    fun artistDetailViewModelFactory(): DesktopArtistDetailViewModelFactory
    fun yourListeningViewModel(): com.stash.feature.listening.YourListeningViewModel
    fun lastFmPastRecapsViewModel(): com.stash.feature.listening.recap.lastfm.LastFmPastRecapsViewModel
    fun listeningViewModelFactory(): DesktopListeningViewModelFactory
    fun communityViewModel(): com.stash.feature.community.CommunityViewModel
    fun communityHostViewModel(): com.stash.feature.community.CommunityHostViewModel
    fun communityPickerViewModel(): com.stash.feature.community.CommunityPickerViewModel
    fun postComposerViewModel(): com.stash.feature.community.PostComposerViewModel
    fun communityPostViewModelFactory(): DesktopCommunityPostViewModelFactory
    fun desktopRecordViewModel(): com.stash.feature.record.desktop.DesktopRecordViewModel
    fun lyricsRepository(): com.stash.data.lyrics.LyricsRepository
    fun likeCoordinator(): com.stash.core.data.social.LikeCoordinator
    fun downloadQueueProcessor(): DesktopDownloadQueueProcessor
    fun startupRecovery(): com.stash.desktop.DesktopStartupRecovery
    fun streamingPreference(): com.stash.core.data.prefs.StreamingPreference
    fun themePreference(): com.stash.core.data.prefs.ThemePreference
    fun albumColorSource(): com.stash.desktop.ui.DesktopAlbumColorSource
    fun qualityPreference(): com.stash.core.data.prefs.QualityPreference
    fun qbdlxCredentialStore(): com.stash.data.download.lossless.qbdlx.QbdlxCredentialStore
    fun qobuzAccountConnector(): com.stash.data.download.lossless.qbdlx.QobuzAccountConnector
    fun losslessSourcePreferences(): com.stash.data.download.lossless.LosslessSourcePreferences
    fun losslessConfigFetcher(): com.stash.data.download.lossless.relay.LosslessConfigFetcher
    fun losslessAvailability(): com.stash.data.download.lossless.LosslessAvailability
    fun homeDiscoveryRepository(): com.stash.core.data.discovery.HomeDiscoveryRepository
    fun mixWorkerScheduler(): com.stash.feature.library.mixbuilder.MixWorkerScheduler

    fun playlistBrowseViewModel(genre: String): com.stash.feature.home.PlaylistBrowseViewModel =
        com.stash.feature.home.PlaylistBrowseViewModel(
            savedStateHandle = androidx.lifecycle.SavedStateHandle(mapOf("genre" to genre)),
            repository = homeDiscoveryRepository(),
        )

    fun mixBuilderViewModel(recipeId: Long?): com.stash.feature.library.mixbuilder.MixBuilderViewModel =
        com.stash.feature.library.mixbuilder.MixBuilderViewModel(
            savedStateHandle = androidx.lifecycle.SavedStateHandle(if (recipeId != null) mapOf("recipeId" to recipeId) else emptyMap()),
            recipeDao = database().stashMixRecipeDao(),
            musicRepository = musicRepository(),
            mixWorkerScheduler = mixWorkerScheduler(),
        )

    fun moodViewModel(params: String, title: String): com.stash.feature.search.MoodViewModel =
        com.stash.feature.search.MoodViewModel(
            savedStateHandle = androidx.lifecycle.SavedStateHandle(
                mapOf(
                    com.stash.feature.search.MoodViewModel.ARG_PARAMS to params,
                    com.stash.feature.search.MoodViewModel.ARG_TITLE to title,
                ),
            ),
            moods = moodsRepository(),
            streamingPreference = streamingPreference(),
            playerRepository = playerRepository(),
        )

    @Component.Factory
    interface Factory {
        fun create(): DesktopComponent
    }
}
