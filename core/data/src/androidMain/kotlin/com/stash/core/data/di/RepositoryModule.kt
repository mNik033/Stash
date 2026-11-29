package com.stash.core.data.di

import com.stash.core.data.audio.FFmpegBridge
import com.stash.core.data.audio.FFmpegBridgeImpl
import com.stash.core.data.prefs.AndroidLyricsPreference
import com.stash.core.data.prefs.AndroidNowPlayingPreference
import com.stash.core.data.prefs.AutoplayRadioPreference
import com.stash.core.data.prefs.AutoplayRadioPreferencesManager
import com.stash.core.data.prefs.CrossfadePreference
import com.stash.core.data.prefs.CrossfadePreferencesManager
import com.stash.core.data.prefs.HiResOutputPreference
import com.stash.core.data.prefs.HiResOutputPreferencesManager
import com.stash.core.data.prefs.LyricsPreference
import com.stash.core.data.prefs.NowPlayingPreference
import com.stash.core.data.prefs.StoragePreference
import com.stash.core.data.prefs.StoragePreferencesManager
import com.stash.core.data.prefs.ThemePreference
import com.stash.core.data.prefs.ThemePreferencesManager
import com.stash.core.data.prefs.TuningPreference
import com.stash.core.data.prefs.TuningPreferencesManager
import com.stash.core.data.repository.MusicRepository
import com.stash.core.data.repository.MusicRepositoryImpl
import com.stash.core.data.share.AndroidSharePreference
import com.stash.core.data.share.SharePreference
import com.stash.core.data.social.LikeCoordinator
import com.stash.core.data.social.RealLikeCoordinator
import com.stash.core.data.youtube.OkHttpPingSubmitter
import com.stash.core.data.youtube.PingSubmitter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module that binds abstractions defined in `:core:data` to their
 * concrete implementations in the same module.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindMusicRepository(impl: MusicRepositoryImpl): MusicRepository

    @Binds
    @Singleton
    abstract fun bindThemePreference(impl: ThemePreferencesManager): ThemePreference

    @Binds
    @Singleton
    abstract fun bindStoragePreference(impl: StoragePreferencesManager): StoragePreference

    @Binds
    @Singleton
    abstract fun bindCrossfadePreference(impl: CrossfadePreferencesManager): CrossfadePreference

    @Binds
    @Singleton
    abstract fun bindHiResOutputPreference(impl: HiResOutputPreferencesManager): HiResOutputPreference

    @Binds
    @Singleton
    abstract fun bindTuningPreference(impl: TuningPreferencesManager): TuningPreference

    @Binds
    @Singleton
    abstract fun bindAutoplayRadioPreference(impl: AutoplayRadioPreferencesManager): AutoplayRadioPreference

    @Binds
    @Singleton
    abstract fun bindHeadphonePreference(impl: com.stash.core.data.prefs.HeadphonePreferencesManager): com.stash.core.data.prefs.HeadphonePreference

    @Binds
    @Singleton
    abstract fun bindRecordInMixesPreference(impl: com.stash.core.data.prefs.RecordInMixesPreferencesManager): com.stash.core.data.prefs.RecordInMixesPreference

    @Binds
    @Singleton
    abstract fun bindRecordMixTaste(impl: com.stash.core.data.record.RoomRecordMixTaste): com.stash.core.data.record.RecordMixTaste

    @Binds
    @Singleton
    abstract fun bindPingSubmitter(impl: OkHttpPingSubmitter): PingSubmitter

    @Binds
    @Singleton
    abstract fun bindFFmpegBridge(impl: FFmpegBridgeImpl): FFmpegBridge

    @Binds
    @Singleton
    abstract fun bindLyricsPreference(impl: AndroidLyricsPreference): LyricsPreference

    @Binds
    @Singleton
    abstract fun bindLikeCoordinator(impl: RealLikeCoordinator): LikeCoordinator

    @Binds
    @Singleton
    abstract fun bindArtistGenreRefreshTrigger(
        impl: com.stash.core.data.genre.AndroidArtistGenreRefreshTrigger,
    ): com.stash.core.data.genre.ArtistGenreRefreshTrigger

    @Binds
    @Singleton
    abstract fun bindSpotifySyncModeProvider(
        impl: com.stash.core.data.sync.SyncPreferencesManager,
    ): com.stash.core.data.sync.SpotifySyncModeProvider

    @Binds
    @Singleton
    abstract fun bindLikeMirrorScheduler(
        impl: com.stash.core.data.social.WorkManagerLikeMirrorScheduler,
    ): com.stash.core.data.social.LikeMirrorScheduler

    @Binds
    @Singleton
    abstract fun bindSharePreference(impl: AndroidSharePreference): SharePreference

    @Binds
    @Singleton
    abstract fun bindSharedMixScheduler(impl: com.stash.core.data.share.AndroidSharedMixScheduler): com.stash.core.data.share.SharedMixScheduler

    @Binds
    @Singleton
    abstract fun bindNowPlayingPreference(impl: AndroidNowPlayingPreference): NowPlayingPreference

    @Binds
    @Singleton
    abstract fun bindStreamingPreference(impl: com.stash.core.data.prefs.AndroidStreamingPreference): com.stash.core.data.prefs.StreamingPreference

    @Binds
    @Singleton
    abstract fun bindFlacUpgradeEnqueuer(impl: com.stash.core.data.sync.AndroidFlacUpgradeEnqueuer): com.stash.core.data.sync.FlacUpgradeEnqueuer

    @Binds
    @Singleton
    abstract fun bindLibraryScopePreference(impl: com.stash.core.data.prefs.AndroidLibraryScopePreference): com.stash.core.data.prefs.LibraryScopePreference

    @Binds
    @Singleton
    abstract fun bindLastFmRecommendationSource(impl: com.stash.core.data.mix.AndroidLastFmRecommendationSource): com.stash.core.data.mix.LastFmRecommendationSource

    @Binds
    @Singleton
    abstract fun bindBlocklistGuard(impl: com.stash.core.data.blocklist.AndroidBlocklistGuard): com.stash.core.data.blocklist.BlocklistGuard
}


