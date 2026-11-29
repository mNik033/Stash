package com.stash.desktop.di

import androidx.lifecycle.SavedStateHandle
import com.stash.core.auth.TokenManager
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.blocklist.BlocklistGuard
import com.stash.core.data.sync.DownloadQueueTrigger
import com.stash.data.download.files.LibrarySizeHolder
import com.stash.core.data.db.dao.ArtistImageDao
import com.stash.core.data.db.dao.ScannedSongDao
import com.stash.core.data.navigation.LibraryDeepLinkController
import com.stash.core.data.prefs.LibraryScopePreference
import com.stash.core.data.prefs.StreamingPreference
import com.stash.core.data.repository.MusicRepository
import com.stash.core.data.share.SharedMixRepository
import com.stash.core.data.share.SharePreference
import com.stash.core.data.sync.FlacUpgradeEnqueuer
import com.stash.core.media.PlayerRepository
import com.stash.core.media.actions.TrackActionsDelegate
import com.stash.core.media.preview.LosslessUrlPrefetcher
import com.stash.data.download.files.LocalImportCoordinator
import com.stash.data.ytmusic.YTMusicApiClient
import com.stash.feature.library.LibraryPreferencesStore
import com.stash.feature.library.LibraryViewModel
import com.stash.feature.library.PlaylistImageHelper
import com.stash.feature.library.allsongs.AllSongsScanner
import com.stash.feature.library.allsongs.AllSongsViewModel
import com.stash.feature.library.allsongs.ScannedCoverStore
import com.stash.feature.search.PreviewPrefetcher
import com.stash.feature.search.RecentSearchesStore
import com.stash.feature.search.SearchViewModel
import com.stash.data.download.DownloadProgressTracker
import com.stash.feature.sync.DownloadManagementViewModel
import com.stash.feature.sync.FailedDownloadsViewModel
import com.stash.feature.sync.FailedMatchesViewModel
import com.stash.feature.sync.SyncViewModel
import dagger.Module
import dagger.Provides
import javax.inject.Singleton

@Module
object DesktopViewModelModule {

    @Provides
    @Singleton
    fun provideSavedStateHandle(): SavedStateHandle = SavedStateHandle()

    @Provides
    @Singleton
    fun provideDesktopHomeViewModel(
        musicRepository: MusicRepository,
        playerRepository: PlayerRepository,
        streamingPreference: StreamingPreference,
        ytMusicApiClient: YTMusicApiClient,
    ): com.stash.desktop.ui.home.DesktopHomeViewModel = com.stash.desktop.ui.home.DesktopHomeViewModel(
        musicRepository = musicRepository,
        playerRepository = playerRepository,
        streamingPreference = streamingPreference,
        ytMusicApiClient = ytMusicApiClient,
    )

    @Provides
    @Singleton
    fun provideLibraryViewModel(
        musicRepository: MusicRepository,
        playerRepository: PlayerRepository,
        tokenManager: TokenManager,
        spotifyAccounts: com.stash.core.auth.spotify.SpotifyAccounts,
        playlistImageHelper: PlaylistImageHelper,
        localImportCoordinator: LocalImportCoordinator,
        streamingPreference: StreamingPreference,
        ytMusicApiClient: YTMusicApiClient,
        flacUpgradeEnqueuer: FlacUpgradeEnqueuer,
        libraryPreferencesStore: LibraryPreferencesStore,
        libraryDeepLinkController: LibraryDeepLinkController,
        artistImageDao: ArtistImageDao,
        sharedMixRepository: SharedMixRepository,
        libraryScopePreference: LibraryScopePreference,
    ): LibraryViewModel = LibraryViewModel(
        musicRepository = musicRepository,
        playerRepository = playerRepository,
        tokenManager = tokenManager,
        spotifyAccounts = spotifyAccounts,
        playlistImageHelper = playlistImageHelper,
        localImportCoordinator = localImportCoordinator,
        streamingPreference = streamingPreference,
        ytMusicApiClient = ytMusicApiClient,
        flacUpgradeEnqueuer = flacUpgradeEnqueuer,
        libraryPreferencesStore = libraryPreferencesStore,
        libraryDeepLinkController = libraryDeepLinkController,
        artistImageDao = artistImageDao,
        sharedMixRepository = sharedMixRepository,
        libraryScopePreference = libraryScopePreference,
    )

    @Provides
    @Singleton
    fun provideAllSongsViewModel(
        dao: ScannedSongDao,
        scanner: AllSongsScanner,
        player: PlayerRepository,
        covers: ScannedCoverStore,
    ): AllSongsViewModel = AllSongsViewModel(
        dao = dao,
        scanner = scanner,
        player = player,
        covers = covers,
    )

    @Provides
    @Singleton
    fun provideSearchViewModel(
        api: YTMusicApiClient,
        prefetcher: PreviewPrefetcher,
        delegate: TrackActionsDelegate,
        losslessPrefetcher: LosslessUrlPrefetcher,
        playerRepository: PlayerRepository,
        streamingPreference: StreamingPreference,
        recentSearchesStore: RecentSearchesStore,
        savedStateHandle: SavedStateHandle,
    ): SearchViewModel = SearchViewModel(
        api = api,
        prefetcher = prefetcher,
        delegate = delegate,
        losslessPrefetcher = losslessPrefetcher,
        playerRepository = playerRepository,
        streamingPreference = streamingPreference,
        recentSearchesStore = recentSearchesStore,
        savedStateHandle = savedStateHandle,
    )

    @Provides
    @Singleton
    fun provideSyncViewModel(
        tokenManager: TokenManager,
        streamingPreference: StreamingPreference,
        database: StashDatabase,
        musicRepository: MusicRepository,
        librarySizeHolder: LibrarySizeHolder,
        downloadQueueTrigger: DownloadQueueTrigger,
        blocklistGuard: BlocklistGuard,
        syncStateManager: com.stash.core.data.sync.SyncStateManager,
        syncOrchestrator: com.stash.core.data.sync.DesktopSyncOrchestrator,
        syncPreferences: com.stash.core.data.sync.DesktopSyncPreferences,
        syncLog: com.stash.core.data.sync.SyncLog,
        playerRepository: PlayerRepository,
    ): SyncViewModel = SyncViewModel(
        tokenManager = tokenManager,
        streamingPreference = streamingPreference,
        playlistDao = database.playlistDao(),
        downloadQueueDao = database.downloadQueueDao(),
        syncHistoryDao = database.syncHistoryDao(),
        syncUndoDao = database.syncUndoDao(),
        musicRepository = musicRepository,
        librarySizeHolder = librarySizeHolder,
        downloadQueueTrigger = downloadQueueTrigger,
        blocklistGuard = blocklistGuard,
        syncStateManager = syncStateManager,
        syncOrchestrator = syncOrchestrator,
        syncPreferences = syncPreferences,
        syncLog = syncLog,
        playerRepository = playerRepository,
    )

    @Provides
    @Singleton
    fun provideMoodBrowseViewModel(
        moods: com.stash.core.data.home.MoodsRepository,
        streamingPreference: StreamingPreference,
        connectivity: com.stash.core.media.streaming.ConnectivityMonitor,
        homeSections: com.stash.core.data.prefs.HomeSectionsPreference,
    ): com.stash.feature.search.MoodBrowseViewModel = com.stash.feature.search.DefaultMoodBrowseViewModel(
        moods = moods,
        streamingPreference = streamingPreference,
        connectivity = connectivity,
        homeSections = homeSections,
    )

    @Provides
    @Singleton
    fun provideDownloadManagementViewModel(
        database: StashDatabase,
        progressTracker: DownloadProgressTracker,
        trigger: DownloadQueueTrigger,
        downloadJobRegistry: com.stash.core.data.sync.DownloadJobRegistry,
    ): DownloadManagementViewModel = DownloadManagementViewModel(
        downloadQueueDao = database.downloadQueueDao(),
        downloadProgressTracker = progressTracker,
        downloadQueueTrigger = trigger,
        downloadJobRegistry = downloadJobRegistry,
    )

    @Provides
    @Singleton
    fun provideFailedDownloadsViewModel(
        database: StashDatabase,
        trigger: DownloadQueueTrigger,
        blocklistGuard: BlocklistGuard,
    ): FailedDownloadsViewModel = FailedDownloadsViewModel(
        downloadQueueDao = database.downloadQueueDao(),
        trackDao = database.trackDao(),
        downloadQueueTrigger = trigger,
        blocklistGuard = blocklistGuard,
    )

    @Provides
    @Singleton
    fun provideFailedMatchesViewModel(
        musicRepository: MusicRepository,
        database: StashDatabase,
        searchExecutor: com.stash.data.download.matching.HybridSearchExecutor,
        albumMatchExecutor: com.stash.data.download.matching.AlbumMatchExecutor,
        downloadExecutor: com.stash.data.download.DownloadExecutor,
        fileOrganizer: com.stash.data.download.files.FileOrganizer,
        qualityPrefs: com.stash.data.download.prefs.QualityPreferencesManager,
        blocklistGuard: BlocklistGuard,
        localFileOps: com.stash.core.data.files.LocalFileOps,
        trackIdentityEvents: com.stash.core.data.sync.TrackIdentityEvents,
        audioExtractor: com.stash.core.data.audio.AudioDurationExtractor,
        metadataEmbedder: com.stash.data.download.files.MetadataEmbedder,
        albumArtCache: com.stash.data.download.files.AlbumArtCache,
        ytMusicApi: YTMusicApiClient,
        playerRepository: PlayerRepository,
    ): FailedMatchesViewModel = FailedMatchesViewModel(
        musicRepository = musicRepository,
        trackDao = database.trackDao(),
        downloadQueueDao = database.downloadQueueDao(),
        searchExecutor = searchExecutor,
        albumMatchExecutor = albumMatchExecutor,
        downloadExecutor = downloadExecutor,
        fileOrganizer = fileOrganizer,
        qualityPrefs = qualityPrefs,
        blocklistGuard = blocklistGuard,
        localFileOps = localFileOps,
        trackIdentityEvents = trackIdentityEvents,
        audioExtractor = audioExtractor,
        metadataEmbedder = metadataEmbedder,
        albumArtCache = albumArtCache,
        ytMusicApi = ytMusicApi,
        playerRepository = playerRepository,
    )

    @Provides
    @Singleton
    fun provideCommunityViewModel(
        repository: com.stash.core.data.community.CommunityRepository,
        chartPlayer: com.stash.feature.community.CommunityChartPlayer,
    ): com.stash.feature.community.CommunityViewModel = com.stash.feature.community.CommunityViewModel(
        repository = repository,
        chartPlayer = chartPlayer,
    )

    @Provides
    @Singleton
    fun provideCommunityHostViewModel(
        homeSections: com.stash.core.data.prefs.HomeSectionsPreference,
    ): com.stash.feature.community.CommunityHostViewModel = com.stash.feature.community.CommunityHostViewModel(
        homeSections = homeSections,
    )

    @Provides
    @Singleton
    fun provideCommunityPickerViewModel(
        musicRepository: MusicRepository,
        repository: com.stash.core.data.community.CommunityRepository,
    ): com.stash.feature.community.CommunityPickerViewModel = com.stash.feature.community.CommunityPickerViewModel(
        musicRepository = musicRepository,
        repository = repository,
    )

    @Provides
    @Singleton
    fun providePostComposerViewModel(
        repository: com.stash.core.data.community.CommunityRepository,
    ): com.stash.feature.community.PostComposerViewModel = com.stash.feature.community.PostComposerViewModel(
        repository = repository,
    )

    @Provides
    @Singleton
    fun provideCommunityPostViewModelFactory(
        repository: com.stash.core.data.community.CommunityRepository,
        sharedMixRepository: SharedMixRepository,
        musicRepository: MusicRepository,
        playerRepository: PlayerRepository,
        likeCoordinator: com.stash.core.data.social.LikeCoordinator,
        ytMusicApiClient: YTMusicApiClient,
        listenTracker: com.stash.feature.community.CommunityListenTracker,
    ): DesktopCommunityPostViewModelFactory = DesktopCommunityPostViewModelFactory(
        repository = repository,
        sharedMixRepository = sharedMixRepository,
        musicRepository = musicRepository,
        playerRepository = playerRepository,
        likeCoordinator = likeCoordinator,
        ytMusicApiClient = ytMusicApiClient,
        listenTracker = listenTracker,
    )

    @Provides
    @Singleton
    fun provideArtistProfileViewModelFactory(
        artistCache: com.stash.core.data.cache.ArtistCache,
        albumCache: com.stash.core.data.cache.AlbumCache,
        prefetcher: PreviewPrefetcher,
        playerRepository: PlayerRepository,
        musicRepository: MusicRepository,
        streamingPreference: StreamingPreference,
        delegateProvider: javax.inject.Provider<TrackActionsDelegate>,
        losslessPrefetcher: LosslessUrlPrefetcher,
        spotifyAccounts: com.stash.core.auth.spotify.SpotifyAccounts,
    ): DesktopArtistProfileViewModelFactory = DesktopArtistProfileViewModelFactory(
        artistCache = artistCache,
        albumCache = albumCache,
        prefetcher = prefetcher,
        playerRepository = playerRepository,
        musicRepository = musicRepository,
        streamingPreference = streamingPreference,
        delegateProvider = delegateProvider,
        losslessPrefetcher = losslessPrefetcher,
        spotifyAccounts = spotifyAccounts,
    )

    @Provides
    @Singleton
    fun provideAlbumDiscoveryViewModelFactory(
        albumCache: com.stash.core.data.cache.AlbumCache,
        ytMusicApiClient: YTMusicApiClient,
        prefetcher: PreviewPrefetcher,
        playerRepository: PlayerRepository,
        musicRepository: MusicRepository,
        streamingPreference: StreamingPreference,
        delegateProvider: javax.inject.Provider<TrackActionsDelegate>,
        losslessPrefetcher: LosslessUrlPrefetcher,
    ): DesktopAlbumDiscoveryViewModelFactory = DesktopAlbumDiscoveryViewModelFactory(
        albumCache = albumCache,
        ytMusicApiClient = ytMusicApiClient,
        prefetcher = prefetcher,
        playerRepository = playerRepository,
        musicRepository = musicRepository,
        streamingPreference = streamingPreference,
        delegateProvider = delegateProvider,
        losslessPrefetcher = losslessPrefetcher,
    )

    @Provides
    @Singleton
    fun providePlaylistDetailViewModelFactory(
        musicRepository: MusicRepository,
        playerRepository: PlayerRepository,
        playlistImageHelper: PlaylistImageHelper,
        streamingPreference: StreamingPreference,
        connectivityMonitor: com.stash.core.media.streaming.ConnectivityMonitor,
        recipeDao: com.stash.core.data.db.dao.StashMixRecipeDao,
        discoveryQueueDao: com.stash.core.data.db.dao.DiscoveryQueueDao,
        sharedMixRepository: SharedMixRepository,
        downloadQueueDao: com.stash.core.data.db.dao.DownloadQueueDao,
        orderDao: com.stash.core.data.db.dao.PlaylistOrderDao,
    ): DesktopPlaylistDetailViewModelFactory = DesktopPlaylistDetailViewModelFactory(
        musicRepository = musicRepository,
        playerRepository = playerRepository,
        playlistImageHelper = playlistImageHelper,
        streamingPreference = streamingPreference,
        connectivityMonitor = connectivityMonitor,
        recipeDao = recipeDao,
        discoveryQueueDao = discoveryQueueDao,
        sharedMixRepository = sharedMixRepository,
        downloadQueueDao = downloadQueueDao,
        orderDao = orderDao,
    )

    @Provides
    @Singleton
    fun provideAlbumDetailViewModelFactory(
        musicRepository: MusicRepository,
        playerRepository: PlayerRepository,
        connectivityMonitor: com.stash.core.media.streaming.ConnectivityMonitor,
    ): DesktopAlbumDetailViewModelFactory = DesktopAlbumDetailViewModelFactory(
        musicRepository = musicRepository,
        playerRepository = playerRepository,
        connectivityMonitor = connectivityMonitor,
    )

    @Provides
    @Singleton
    fun provideArtistDetailViewModelFactory(
        musicRepository: MusicRepository,
        playerRepository: PlayerRepository,
        artistImageDao: ArtistImageDao,
        connectivityMonitor: com.stash.core.media.streaming.ConnectivityMonitor,
    ): DesktopArtistDetailViewModelFactory = DesktopArtistDetailViewModelFactory(
        musicRepository = musicRepository,
        playerRepository = playerRepository,
        artistImageDao = artistImageDao,
        connectivityMonitor = connectivityMonitor,
    )

    @Provides
    @Singleton
    fun provideShareMixViewModelFactory(
        repository: SharedMixRepository,
        sharePreference: SharePreference,
    ): DesktopShareMixViewModelFactory = DesktopShareMixViewModelFactory(
        repository = repository,
        sharePreference = sharePreference,
    )

    @Provides
    @Singleton
    fun provideRecapStoryAudio(
        impl: com.stash.feature.listening.recap.DesktopRecapStoryAudio,
    ): com.stash.feature.listening.recap.RecapStoryAudio = impl

    @Provides
    @Singleton
    fun provideLastFmRecapSource(
        impl: com.stash.feature.listening.recap.lastfm.LastFmRecapLoader,
    ): com.stash.feature.listening.recap.lastfm.LastFmRecapSource = impl

    @Provides
    @Singleton
    fun provideYourListeningViewModel(
        history: com.stash.core.data.listening.ListeningHistoryRepository,
        historyPreference: com.stash.core.data.listening.ListeningHistoryPreference,
        playerRepository: PlayerRepository,
        connectivityMonitor: com.stash.core.media.streaming.ConnectivityMonitor,
        genres: com.stash.core.data.genre.ArtistGenreRepository,
    ): com.stash.feature.listening.YourListeningViewModel = com.stash.feature.listening.YourListeningViewModel(
        history = history,
        historyPreference = historyPreference,
        playerRepository = playerRepository,
        connectivityMonitor = connectivityMonitor,
        genres = genres,
    )

    @Provides
    @Singleton
    fun provideLastFmPastRecapsViewModel(
        account: com.stash.core.data.lastfm.recap.LastFmRecapAccount,
        repository: com.stash.core.data.lastfm.recap.LastFmRecapRepository,
    ): com.stash.feature.listening.recap.lastfm.LastFmPastRecapsViewModel =
        com.stash.feature.listening.recap.lastfm.LastFmPastRecapsViewModel(
            account = account,
            repository = repository,
        )

    @Provides
    @Singleton
    fun provideListeningViewModelFactory(
        history: com.stash.core.data.listening.ListeningHistoryRepository,
        historyPreference: com.stash.core.data.listening.ListeningHistoryPreference,
        artistImageDao: ArtistImageDao,
        genres: com.stash.core.data.genre.ArtistGenreRepository,
        recapStoryAudio: com.stash.feature.listening.recap.RecapStoryAudio,
        recapPreference: com.stash.core.data.listening.RecapPreference,
        playerRepository: PlayerRepository,
        musicRepository: MusicRepository,
        connectivityMonitor: com.stash.core.media.streaming.ConnectivityMonitor,
        radioStarter: com.stash.core.media.RadioStarter,
        lastFmRecapSource: com.stash.feature.listening.recap.lastfm.LastFmRecapSource,
    ): DesktopListeningViewModelFactory = DesktopListeningViewModelFactory(
        history = history,
        historyPreference = historyPreference,
        artistImageDao = artistImageDao,
        genres = genres,
        recapStoryAudio = recapStoryAudio,
        recapPreference = recapPreference,
        playerRepository = playerRepository,
        musicRepository = musicRepository,
        connectivityMonitor = connectivityMonitor,
        radioStarter = radioStarter,
        lastFmRecapSource = lastFmRecapSource,
    )
}

class DesktopListeningViewModelFactory(
    private val history: com.stash.core.data.listening.ListeningHistoryRepository,
    private val historyPreference: com.stash.core.data.listening.ListeningHistoryPreference,
    private val artistImageDao: ArtistImageDao,
    private val genres: com.stash.core.data.genre.ArtistGenreRepository,
    private val recapStoryAudio: com.stash.feature.listening.recap.RecapStoryAudio,
    private val recapPreference: com.stash.core.data.listening.RecapPreference,
    private val playerRepository: PlayerRepository,
    private val musicRepository: MusicRepository,
    private val connectivityMonitor: com.stash.core.media.streaming.ConnectivityMonitor,
    private val radioStarter: com.stash.core.media.RadioStarter,
    private val lastFmRecapSource: com.stash.feature.listening.recap.lastfm.LastFmRecapSource,
) {
    fun createStats(range: String? = null): com.stash.feature.listening.stats.ListeningStatsViewModel {
        val map = if (range != null) {
            mapOf(com.stash.feature.listening.stats.ListeningStatsViewModel.ARG_RANGE to range)
        } else {
            emptyMap()
        }
        return com.stash.feature.listening.stats.ListeningStatsViewModel(
            savedStateHandle = SavedStateHandle(map),
            history = history,
            artistImages = artistImageDao,
            playerRepository = playerRepository,
            connectivityMonitor = connectivityMonitor,
            genres = genres,
        )
    }

    fun createHistory(day: Long? = null): com.stash.feature.listening.history.HistoryViewModel {
        val map = if (day != null) {
            mapOf(com.stash.feature.listening.history.HistoryViewModel.ARG_DAY to day)
        } else {
            emptyMap()
        }
        return com.stash.feature.listening.history.HistoryViewModel(
            savedStateHandle = SavedStateHandle(map),
            history = history,
            historyPreference = historyPreference,
            playerRepository = playerRepository,
            musicRepository = musicRepository,
            connectivityMonitor = connectivityMonitor,
            radioStarter = radioStarter,
        )
    }

    fun createTop(kind: String, range: String): com.stash.feature.listening.top.TopViewModel =
        com.stash.feature.listening.top.TopViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf(
                    com.stash.feature.listening.top.TopViewModel.ARG_KIND to kind,
                    com.stash.feature.listening.top.TopViewModel.ARG_RANGE to range,
                ),
            ),
            history = history,
            artistImages = artistImageDao,
            playerRepository = playerRepository,
            connectivityMonitor = connectivityMonitor,
            genres = genres,
        )

    fun createRecap(kind: String, year: Int, month: Int, source: String = "stash"): com.stash.feature.listening.recap.RecapViewModel =
        com.stash.feature.listening.recap.RecapViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf(
                    com.stash.feature.listening.recap.RecapViewModel.ARG_KIND to kind,
                    com.stash.feature.listening.recap.RecapViewModel.ARG_YEAR to year,
                    com.stash.feature.listening.recap.RecapViewModel.ARG_MONTH to month,
                    com.stash.feature.listening.recap.RecapViewModel.ARG_SOURCE to source,
                ),
            ),
            history = history,
            artistImages = artistImageDao,
            genres = genres,
            audio = recapStoryAudio,
            recapPreference = recapPreference,
            playerRepository = playerRepository,
            musicRepository = musicRepository,
            connectivityMonitor = connectivityMonitor,
            lastFm = lastFmRecapSource,
        )
}

class DesktopShareMixViewModelFactory(
    private val repository: SharedMixRepository,
    private val sharePreference: SharePreference,
) {
    fun create(playlistId: Long): com.stash.feature.library.share.ShareMixViewModel {
        return com.stash.feature.library.share.ShareMixViewModel(repository, sharePreference)
    }
}

class DesktopArtistProfileViewModelFactory(
    private val artistCache: com.stash.core.data.cache.ArtistCache,
    private val albumCache: com.stash.core.data.cache.AlbumCache,
    private val prefetcher: PreviewPrefetcher,
    private val playerRepository: PlayerRepository,
    private val musicRepository: MusicRepository,
    private val streamingPreference: StreamingPreference,
    private val delegateProvider: javax.inject.Provider<TrackActionsDelegate>,
    private val losslessPrefetcher: LosslessUrlPrefetcher,
    private val spotifyAccounts: com.stash.core.auth.spotify.SpotifyAccounts,
) {
    fun create(
        artistId: String,
        name: String = "",
        avatarUrl: String? = null,
        focusAlbum: String? = null,
    ): com.stash.feature.search.ArtistProfileViewModel {
        val map = mutableMapOf<String, Any>("artistId" to artistId, "name" to name)
        if (avatarUrl != null) map["avatarUrl"] = avatarUrl
        if (focusAlbum != null) map["focusAlbum"] = focusAlbum
        return com.stash.feature.search.ArtistProfileViewModel(
            savedStateHandle = SavedStateHandle(map),
            artistCache = artistCache,
            albumCache = albumCache,
            prefetcher = prefetcher,
            playerRepository = playerRepository,
            musicRepository = musicRepository,
            streamingPreference = streamingPreference,
            delegate = delegateProvider.get(),
            losslessPrefetcher = losslessPrefetcher,
            spotifyAccounts = spotifyAccounts,
        )
    }
}

class DesktopAlbumDiscoveryViewModelFactory(
    private val albumCache: com.stash.core.data.cache.AlbumCache,
    private val ytMusicApiClient: YTMusicApiClient,
    private val prefetcher: PreviewPrefetcher,
    private val playerRepository: PlayerRepository,
    private val musicRepository: MusicRepository,
    private val streamingPreference: StreamingPreference,
    private val delegateProvider: javax.inject.Provider<TrackActionsDelegate>,
    private val losslessPrefetcher: LosslessUrlPrefetcher,
) {
    fun create(
        browseId: String,
        title: String = "",
        artist: String = "",
        thumbnailUrl: String? = null,
        year: String? = null,
        source: com.stash.data.ytmusic.model.AlbumSource = com.stash.data.ytmusic.model.AlbumSource.YOUTUBE,
        qobuzTrackCount: Int? = null,
    ): com.stash.feature.search.AlbumDiscoveryViewModel {
        val map = mutableMapOf<String, Any>(
            "browseId" to browseId,
            "title" to title,
            "artist" to artist,
            "source" to source,
        )
        if (thumbnailUrl != null) map["thumbnailUrl"] = thumbnailUrl
        if (year != null) map["year"] = year
        if (qobuzTrackCount != null) map["qobuzTrackCount"] = qobuzTrackCount
        return com.stash.feature.search.AlbumDiscoveryViewModel(
            savedStateHandle = SavedStateHandle(map),
            albumCache = albumCache,
            ytMusicApiClient = ytMusicApiClient,
            prefetcher = prefetcher,
            playerRepository = playerRepository,
            musicRepository = musicRepository,
            streamingPreference = streamingPreference,
            delegate = delegateProvider.get(),
            losslessPrefetcher = losslessPrefetcher,
        )
    }
}

class DesktopPlaylistDetailViewModelFactory(
    private val musicRepository: MusicRepository,
    private val playerRepository: PlayerRepository,
    private val playlistImageHelper: PlaylistImageHelper,
    private val streamingPreference: StreamingPreference,
    private val connectivityMonitor: com.stash.core.media.streaming.ConnectivityMonitor,
    private val recipeDao: com.stash.core.data.db.dao.StashMixRecipeDao,
    private val discoveryQueueDao: com.stash.core.data.db.dao.DiscoveryQueueDao,
    private val sharedMixRepository: SharedMixRepository,
    private val downloadQueueDao: com.stash.core.data.db.dao.DownloadQueueDao,
    private val orderDao: com.stash.core.data.db.dao.PlaylistOrderDao,
) {
    fun create(playlistId: Long): com.stash.feature.library.PlaylistDetailViewModel {
        val handle = SavedStateHandle(mapOf("playlistId" to playlistId))
        return com.stash.feature.library.PlaylistDetailViewModel(
            savedStateHandle = handle,
            musicRepository = musicRepository,
            playerRepository = playerRepository,
            playlistImageHelper = playlistImageHelper,
            streamingPreference = streamingPreference,
            connectivityMonitor = connectivityMonitor,
            recipeDao = recipeDao,
            discoveryQueueDao = discoveryQueueDao,
            sharedMixRepository = sharedMixRepository,
            downloadQueueDao = downloadQueueDao,
            orderDao = orderDao,
        )
    }
}

class DesktopAlbumDetailViewModelFactory(
    private val musicRepository: MusicRepository,
    private val playerRepository: PlayerRepository,
    private val connectivityMonitor: com.stash.core.media.streaming.ConnectivityMonitor,
) {
    fun create(albumName: String, artistName: String): com.stash.feature.library.AlbumDetailViewModel {
        val handle = SavedStateHandle(mapOf("albumName" to albumName, "artistName" to artistName))
        return com.stash.feature.library.AlbumDetailViewModel(
            savedStateHandle = handle,
            musicRepository = musicRepository,
            playerRepository = playerRepository,
            connectivityMonitor = connectivityMonitor,
        )
    }
}

class DesktopArtistDetailViewModelFactory(
    private val musicRepository: MusicRepository,
    private val playerRepository: PlayerRepository,
    private val artistImageDao: ArtistImageDao,
    private val connectivityMonitor: com.stash.core.media.streaming.ConnectivityMonitor,
) {
    fun create(artistName: String): com.stash.feature.library.ArtistDetailViewModel {
        val handle = SavedStateHandle(mapOf("artistName" to artistName))
        return com.stash.feature.library.ArtistDetailViewModel(
            savedStateHandle = handle,
            musicRepository = musicRepository,
            playerRepository = playerRepository,
            artistImageDao = artistImageDao,
            connectivityMonitor = connectivityMonitor,
        )
    }
}

class DesktopCommunityPostViewModelFactory(
    private val repository: com.stash.core.data.community.CommunityRepository,
    private val sharedMixRepository: SharedMixRepository,
    private val musicRepository: MusicRepository,
    private val playerRepository: PlayerRepository,
    private val likeCoordinator: com.stash.core.data.social.LikeCoordinator,
    private val ytMusicApiClient: YTMusicApiClient,
    private val listenTracker: com.stash.feature.community.CommunityListenTracker,
) {
    fun create(postId: String): com.stash.feature.community.CommunityPostViewModel =
        com.stash.feature.community.CommunityPostViewModel(
            savedStateHandle = SavedStateHandle(mapOf("postId" to postId)),
            repository = repository,
            sharedMixRepository = sharedMixRepository,
            musicRepository = musicRepository,
            playerRepository = playerRepository,
            likeCoordinator = likeCoordinator,
            ytMusicApiClient = ytMusicApiClient,
            listenTracker = listenTracker,
        )
}


