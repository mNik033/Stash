package com.stash.core.data.di

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.stash.core.data.db.ALL_MIGRATIONS
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.db.reconcileFtsIfNeeded
import com.stash.core.data.db.dao.AddonRefDao
import com.stash.core.data.db.dao.ArtistGenreDao
import com.stash.core.data.db.dao.ArtistImageDao
import com.stash.core.data.db.dao.ArtistProfileCacheDao
import com.stash.core.data.db.dao.CloudDao
import com.stash.core.data.db.dao.DiscoveryQueueDao
import com.stash.core.data.db.dao.DownloadQueueDao
import com.stash.core.data.db.dao.FlacUpgradeQueueDao
import com.stash.core.data.db.dao.LastFmCacheDao
import com.stash.core.data.db.dao.ListenSubmissionDao
import com.stash.core.data.db.dao.ListeningEventDao
import com.stash.core.data.db.dao.ListeningHistoryDao
import com.stash.core.data.db.dao.LyricsDao
import com.stash.core.data.db.dao.MirrorDao
import com.stash.core.data.db.dao.PlaylistDao
import com.stash.core.data.db.dao.RemoteSnapshotDao
import com.stash.core.data.db.dao.ScannedSongDao
import com.stash.core.data.db.dao.SharedMixDao
import com.stash.core.data.db.dao.SourceAccountDao
import com.stash.core.data.db.dao.SpotifyAccountDao
import com.stash.core.data.db.dao.SpotifyResolutionDao
import com.stash.core.data.db.dao.StashMixRecipeDao
import com.stash.core.data.db.dao.SyncHistoryDao
import com.stash.core.data.db.dao.SyncUndoDao
import com.stash.core.data.db.dao.TrackBlocklistDao
import com.stash.core.data.db.dao.TrackDao
import com.stash.core.data.db.dao.TrackSkipEventDao
import com.stash.core.data.db.dao.TrackTagDao
import com.stash.core.data.db.dao.WebLibraryExportDao
import com.stash.core.common.platform.AppPaths
import dagger.Module
import dagger.Provides
import kotlinx.coroutines.Dispatchers
import java.io.File
import javax.inject.Singleton

@Module
object DesktopDatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(appPaths: AppPaths): StashDatabase {
        val dbFile = appPaths.getDatabasePath(StashDatabase.DATABASE_NAME)
        dbFile.parentFile?.mkdirs()
        return Room.databaseBuilder<StashDatabase>(name = dbFile.absolutePath)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .addMigrations(*StashDatabase.ALL_MIGRATIONS)
            .addCallback(object : RoomDatabase.Callback() {
                override fun onOpen(connection: SQLiteConnection) {
                    super.onOpen(connection)
                    reconcileFtsIfNeeded(connection)
                }
            })
            .build()
    }

    @Provides
    fun provideTrackDao(db: StashDatabase): TrackDao = db.trackDao()

    @Provides
    fun provideCloudDao(db: StashDatabase): CloudDao = db.cloudDao()

    @Provides
    fun providePlaylistDao(db: StashDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideSyncHistoryDao(db: StashDatabase): SyncHistoryDao = db.syncHistoryDao()

    @Provides
    fun provideDownloadQueueDao(db: StashDatabase): DownloadQueueDao = db.downloadQueueDao()

    @Provides
    fun provideSourceAccountDao(db: StashDatabase): SourceAccountDao = db.sourceAccountDao()

    @Provides
    fun provideRemoteSnapshotDao(db: StashDatabase): RemoteSnapshotDao = db.remoteSnapshotDao()

    @Provides
    fun provideArtistProfileCacheDao(db: StashDatabase): ArtistProfileCacheDao =
        db.artistProfileCacheDao()

    @Provides
    fun provideArtistImageDao(db: StashDatabase): ArtistImageDao = db.artistImageDao()

    @Provides
    fun provideArtistGenreDao(db: StashDatabase): ArtistGenreDao = db.artistGenreDao()

    @Provides
    fun provideAlbumBackCoverDao(db: StashDatabase): com.stash.core.data.db.dao.AlbumBackCoverDao = db.albumBackCoverDao()

    @Provides
    fun provideListeningEventDao(db: StashDatabase): ListeningEventDao = db.listeningEventDao()

    @Provides
    fun provideTrackTagDao(db: StashDatabase): TrackTagDao = db.trackTagDao()

    @Provides
    fun provideStashMixRecipeDao(db: StashDatabase): StashMixRecipeDao = db.stashMixRecipeDao()

    @Provides
    fun provideDiscoveryQueueDao(db: StashDatabase): DiscoveryQueueDao = db.discoveryQueueDao()

    @Provides
    fun provideTrackBlocklistDao(db: StashDatabase): TrackBlocklistDao = db.trackBlocklistDao()

    @Provides
    fun provideTrackSkipEventDao(db: StashDatabase): TrackSkipEventDao = db.trackSkipEventDao()

    @Provides
    fun provideLyricsDao(db: StashDatabase): LyricsDao = db.lyricsDao()

    @Provides
    fun provideLastFmCacheDao(db: StashDatabase): LastFmCacheDao = db.lastFmCacheDao()

    @Provides
    fun provideSpotifyResolutionDao(db: StashDatabase): SpotifyResolutionDao =
        db.spotifyResolutionDao()

    @Provides
    fun provideAddonRefDao(db: StashDatabase): AddonRefDao = db.addonRefDao()

    @Provides
    fun provideSpotifyAccountDao(db: StashDatabase): SpotifyAccountDao = db.spotifyAccountDao()

    @Provides
    fun provideFlacUpgradeQueueDao(db: StashDatabase): FlacUpgradeQueueDao =
        db.flacUpgradeQueueDao()

    @Provides
    fun provideListenSubmissionDao(db: StashDatabase): ListenSubmissionDao =
        db.listenSubmissionDao()

    @Provides
    fun provideSyncUndoDao(db: StashDatabase): SyncUndoDao = db.syncUndoDao()

    @Provides
    fun provideSharedMixDao(db: StashDatabase): SharedMixDao = db.sharedMixDao()

    @Provides
    fun provideScannedSongDao(db: StashDatabase): ScannedSongDao = db.scannedSongDao()

    @Provides
    fun provideListeningHistoryDao(db: StashDatabase): ListeningHistoryDao =
        db.listeningHistoryDao()

    @Provides
    fun provideMirrorDao(db: StashDatabase): MirrorDao = db.mirrorDao()

    @Provides
    fun provideWebLibraryExportDao(db: StashDatabase): WebLibraryExportDao = db.webLibraryExportDao()

    @Provides
    fun providePlaylistOrderDao(db: StashDatabase): com.stash.core.data.db.dao.PlaylistOrderDao = db.playlistOrderDao()

    @Provides
    fun provideRecordPlayDao(db: StashDatabase): com.stash.core.data.db.dao.RecordPlayDao = db.recordPlayDao()

    @Provides
    fun provideRecordLengthDao(db: StashDatabase): com.stash.core.data.db.dao.RecordLengthDao = db.recordLengthDao()

    @Provides
    fun provideRecordHiddenDao(db: StashDatabase): com.stash.core.data.db.dao.RecordHiddenDao = db.recordHiddenDao()

    @Provides
    fun provideRecordTasteDao(db: StashDatabase): com.stash.core.data.db.dao.RecordTasteDao = db.recordTasteDao()

    @Provides
    fun provideLibraryArtDao(db: StashDatabase): com.stash.core.data.db.dao.LibraryArtDao = db.libraryArtDao()

    @Provides
    @Singleton
    fun provideArtistGenreRefreshTrigger(
        impl: com.stash.core.data.genre.DesktopArtistGenreRefreshTrigger,
    ): com.stash.core.data.genre.ArtistGenreRefreshTrigger = impl

    @Provides
    @Singleton
    fun provideLastFmRecapDebugUser(): com.stash.core.data.lastfm.recap.LastFmRecapDebugUser =
        com.stash.core.data.lastfm.recap.LastFmRecapDebugUser.None

    @Provides
    @Singleton
    fun provideSpotifySyncModeProvider(
        impl: com.stash.core.data.sync.DesktopSyncPreferences,
    ): com.stash.core.data.sync.SpotifySyncModeProvider = impl

    @Provides
    @Singleton
    fun provideLikeMirrorScheduler(
        impl: com.stash.core.data.social.DesktopLikeMirrorScheduler,
    ): com.stash.core.data.social.LikeMirrorScheduler = impl

    @Provides
    @Singleton
    fun provideLikeCoordinator(
        impl: com.stash.core.data.social.RealLikeCoordinator,
    ): com.stash.core.data.social.LikeCoordinator = impl

    @Provides
    @Singleton
    fun provideLyricsPreference(impl: com.stash.core.data.prefs.DesktopLyricsPreference): com.stash.core.data.prefs.LyricsPreference =
        impl

    @Provides
    @Singleton
    fun provideNowPlayingPreference(impl: com.stash.core.data.prefs.DesktopNowPlayingPreference): com.stash.core.data.prefs.NowPlayingPreference =
        impl

    @Provides
    @Singleton
    fun provideSharePreference(impl: com.stash.core.data.share.DesktopSharePreference): com.stash.core.data.share.SharePreference =
        impl

    @Provides
    @Singleton
    fun provideSharedMixScheduler(impl: com.stash.core.data.share.DesktopSharedMixScheduler): com.stash.core.data.share.SharedMixScheduler =
        impl

    @Provides
    @Singleton
    fun provideStreamingPreference(impl: com.stash.core.data.prefs.DesktopStreamingPreference): com.stash.core.data.prefs.StreamingPreference =
        impl

    @Provides
    @Singleton
    fun provideFlacUpgradeEnqueuer(impl: com.stash.core.data.sync.DesktopFlacUpgradeEnqueuer): com.stash.core.data.sync.FlacUpgradeEnqueuer =
        impl

    @Provides
    @Singleton
    fun provideLibraryScopePreference(impl: com.stash.core.data.prefs.DesktopLibraryScopePreference): com.stash.core.data.prefs.LibraryScopePreference =
        impl

    @Provides
    @Singleton
    fun provideLastFmRecommendationSource(impl: com.stash.core.data.mix.DesktopLastFmRecommendationSource): com.stash.core.data.mix.LastFmRecommendationSource =
        impl

    @Provides
    @Singleton
    fun provideBlocklistGuard(impl: com.stash.core.data.blocklist.DesktopBlocklistGuard): com.stash.core.data.blocklist.BlocklistGuard =
        impl

    @Provides
    @Singleton
    fun provideMusicRepository(impl: com.stash.core.data.repository.DesktopMusicRepository): com.stash.core.data.repository.MusicRepository =
        impl

    @Provides
    @Singleton
    fun provideArtistCache(
        dao: ArtistProfileCacheDao,
        api: com.stash.data.ytmusic.YTMusicApiClient,
    ): com.stash.core.data.cache.ArtistCache = com.stash.core.data.cache.ArtistCache(
        dao = dao,
        api = api,
    )

    @Provides
    @Singleton
    fun provideAudioDurationExtractor(impl: com.stash.core.data.audio.DesktopAudioDurationExtractor): com.stash.core.data.audio.AudioDurationExtractor =
        impl

    @Provides
    @Singleton
    fun provideChargingMonitor(impl: com.stash.core.data.audio.DesktopChargingMonitor): com.stash.core.data.audio.ChargingMonitor =
        impl

    @Provides
    @Singleton
    fun provideFFmpegBridge(impl: com.stash.core.data.audio.DesktopFFmpegBridge): com.stash.core.data.audio.FFmpegBridge =
        impl

    @Provides
    @Singleton
    fun provideLocalFileOps(impl: com.stash.core.data.files.DesktopLocalFileOps): com.stash.core.data.files.LocalFileOps =
        impl

    @Provides
    @Singleton
    fun provideSupporterRepository(
        paths: AppPaths,
        sharedClient: okhttp3.OkHttpClient,
        encryption: com.stash.core.auth.crypto.EncryptionManager,
    ): com.stash.core.data.supporter.SupporterRepository = com.stash.core.data.supporter.SupporterRepository(
        store = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
            corruptionHandler = androidx.datastore.core.handlers.ReplaceFileCorruptionHandler { androidx.datastore.preferences.core.emptyPreferences() },
            produceFile = { java.io.File(paths.filesDir, "datastore/" + com.stash.core.data.supporter.SupporterRepository.DATASTORE_FILE) }
        ),
        sharedClient = sharedClient,
        tipJarUrl = "",
        encryption = encryption,
    )

    @Provides
    @Singleton
    fun provideAlbumCache(
        api: com.stash.data.ytmusic.YTMusicApiClient,
    ): com.stash.core.data.cache.AlbumCache = com.stash.core.data.cache.AlbumCache(
        api = api,
        qobuzFetcher = object : com.stash.core.data.discography.QobuzAlbumFetcher {
            override suspend fun getAlbum(qobuzAlbumId: String): com.stash.data.ytmusic.model.AlbumDetail =
                error("Qobuz albums are not supported on desktop yet")

            override suspend fun getPlaylist(playlistId: String): com.stash.data.ytmusic.model.AlbumDetail =
                error("Qobuz playlists are not supported on desktop yet")
        },
    )
}



