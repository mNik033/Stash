package com.stash.data.download.di

import com.stash.core.addons.AddonCatalog
import com.stash.core.addons.AddonHostOptions
import com.stash.core.addons.AddonInstallSigner
import com.stash.core.addons.AddonManifestStore
import com.stash.core.addons.AddonMediaRefusals
import com.stash.core.addons.AddonRateGate
import com.stash.core.addons.AddonRegistry
import com.stash.core.addons.AddonSwitches
import com.stash.core.addons.AddonTrust
import com.stash.core.addons.DefaultAddons
import com.stash.core.addons.InTreeAddonRegistry
import com.stash.core.addons.UserAddons
import com.stash.core.common.AppVersionProvider
import com.stash.core.data.prefs.QualityPreference
import com.stash.data.download.DesktopDownloadExecutor
import com.stash.data.download.DownloadExecutor
import com.stash.data.download.DownloadManager
import com.stash.data.download.DownloadProgressTracker
import com.stash.data.download.files.DesktopEmbedArtScaler
import com.stash.data.download.files.DesktopFfmpegBinaryResolver
import com.stash.data.download.files.DesktopFileOrganizer
import com.stash.data.download.files.DesktopLocalImportCoordinator
import com.stash.data.download.files.EmbedArtScaler
import com.stash.data.download.files.FfmpegBinaryResolver
import com.stash.data.download.files.FileOrganizer
import com.stash.data.download.files.LocalImportCoordinator
import com.stash.data.download.lossless.LosslessSource
import com.stash.data.download.lossless.PlayOrderSwitches
import com.stash.data.download.lossless.addon.DataStoreAddonManifestStore
import com.stash.data.download.lossless.addon.EncryptedUserAddons
import com.stash.data.download.lossless.addon.RateLimiterAddonGate
import com.stash.data.download.lossless.addon.RefsMediaRefusals
import com.stash.data.download.lossless.addon.RelayAddonSigner
import com.stash.data.download.lossless.addon.SignedConfigAddonTrust
import com.stash.data.download.lossless.addon.SignedConfigDefaultAddons
import com.stash.data.download.lossless.addon.SignedIndexAddonCatalog
import com.stash.data.download.lossless.qbdlx.QbdlxCredentialStore
import com.stash.data.download.lossless.qbdlx.QbdlxQobuzSource
import com.stash.data.download.lossless.qbdlx.QbdlxSigner
import com.stash.data.download.lossless.qbdlx.QbdlxSigningResolver
import com.stash.data.download.lossless.qbdlx.QobuzWebCredentials
import com.stash.data.download.lossless.qbdlx.QobuzWebCredentialsClient
import com.stash.data.download.lossless.tidal.TidalLosslessSource
import com.stash.data.download.lyrics.LyricsFetchTrigger
import com.stash.data.download.prefs.QualityPreferencesManager
import com.stash.data.download.ytdlp.DesktopYtDlpRunner
import com.stash.data.download.ytdlp.YtDlpRunner
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds
import javax.inject.Singleton

@Module
abstract class DesktopDownloadModule {

    @Binds
    @Singleton
    abstract fun bindYtDlpRunner(impl: DesktopYtDlpRunner): YtDlpRunner

    @Binds
    @Singleton
    abstract fun bindLocalImportCoordinator(impl: DesktopLocalImportCoordinator): LocalImportCoordinator

    @Binds
    @Singleton
    abstract fun bindLibrarySizeHolder(impl: com.stash.data.download.files.DesktopLibrarySizeHolder): com.stash.data.download.files.LibrarySizeHolder

    @Binds
    @Singleton
    abstract fun bindDownloadQueueTrigger(impl: com.stash.data.download.DesktopDownloadQueueProcessor): com.stash.core.data.sync.DownloadQueueTrigger

    @Binds
    @Singleton
    abstract fun bindDownloadProgressTracker(impl: DownloadManager): DownloadProgressTracker

    @Binds
    @Singleton
    abstract fun bindQualityPreference(impl: QualityPreferencesManager): QualityPreference

    @Binds
    @Singleton
    abstract fun bindFfmpegBinaryResolver(impl: DesktopFfmpegBinaryResolver): FfmpegBinaryResolver

    @Binds
    @Singleton
    abstract fun bindEmbedArtScaler(impl: DesktopEmbedArtScaler): EmbedArtScaler

    @Binds
    @Singleton
    abstract fun bindFileOrganizer(impl: DesktopFileOrganizer): FileOrganizer

    @Binds
    @Singleton
    abstract fun bindDownloadExecutor(impl: DesktopDownloadExecutor): DownloadExecutor

    @Multibinds
    abstract fun losslessSources(): Set<LosslessSource>

    @Binds
    @IntoSet
    abstract fun bindQbdlxQobuzSource(impl: QbdlxQobuzSource): LosslessSource

    @Binds
    @IntoSet
    abstract fun bindTidalLosslessSource(impl: TidalLosslessSource): LosslessSource

    @Binds
    @Singleton
    abstract fun bindQbdlxSigningResolver(impl: QbdlxCredentialStore): QbdlxSigningResolver

    @Binds
    @Singleton
    abstract fun bindHomeDiscoveryRepository(impl: com.stash.data.download.lossless.qbdlx.HomeDiscoveryRepositoryImpl): com.stash.core.data.discovery.HomeDiscoveryRepository

    @Binds
    @Singleton
    abstract fun bindQobuzAlbumFetcher(impl: com.stash.data.download.lossless.qbdlx.QobuzAlbumFetcherImpl): com.stash.core.data.discography.QobuzAlbumFetcher

    @Binds @Singleton
    abstract fun bindAddonRegistry(impl: InTreeAddonRegistry): AddonRegistry

    @Binds @Singleton
    abstract fun bindRateGate(impl: RateLimiterAddonGate): AddonRateGate

    @Binds @Singleton
    abstract fun bindTrust(impl: SignedConfigAddonTrust): AddonTrust

    @Binds @Singleton
    abstract fun bindSigner(impl: RelayAddonSigner): AddonInstallSigner

    @Binds @Singleton
    abstract fun bindDefaultAddons(impl: SignedConfigDefaultAddons): DefaultAddons

    @Binds @Singleton
    abstract fun bindUserAddons(impl: EncryptedUserAddons): UserAddons

    @Binds @Singleton
    abstract fun bindManifestStore(impl: DataStoreAddonManifestStore): AddonManifestStore

    @Binds @Singleton
    abstract fun bindCatalog(impl: SignedIndexAddonCatalog): AddonCatalog

    @Binds @Singleton
    abstract fun bindSwitches(impl: PlayOrderSwitches): AddonSwitches

    @Binds @Singleton
    abstract fun bindMediaRefusals(impl: RefsMediaRefusals): AddonMediaRefusals

    companion object {
        @Provides
        @Singleton
        fun provideAddonHostOptions(appVersionProvider: AppVersionProvider): AddonHostOptions = object : AddonHostOptions {
            override val allowLocalHttp: Boolean = false
            override val userAgent: String = appVersionProvider.versionName
                .takeIf { it.isNotBlank() && it.all { c -> c in '!'..'~' } }
                ?.let { "${AddonHostOptions.DEFAULT_USER_AGENT}/$it" }
                ?: AddonHostOptions.DEFAULT_USER_AGENT
            override val appBuildCode: Long = appVersionProvider.versionCode.toLong()
        }

        @Provides
        @Singleton
        fun provideQbdlxSigner(): QbdlxSigner = QbdlxSigner()

        @Provides
        @Singleton
        fun provideQobuzWebCredentials(c: QobuzWebCredentialsClient): QobuzWebCredentials =
            QobuzWebCredentials(c::fetch)

        @Provides
        @Singleton
        fun provideLyricsFetchTrigger(): LyricsFetchTrigger = object : LyricsFetchTrigger {
            override fun enqueueFor(trackId: Long) = Unit
        }
    }
}
