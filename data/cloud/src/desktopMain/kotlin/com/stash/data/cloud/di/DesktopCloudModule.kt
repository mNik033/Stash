package com.stash.data.cloud.di

import com.stash.core.common.platform.AppPaths
import com.stash.core.data.db.dao.CloudDao
import com.stash.core.model.CloudProvider
import com.stash.data.cloud.CloudConfig
import com.stash.data.cloud.DesktopCloudLibrary
import com.stash.data.cloud.DesktopCloudPendingAuthStore
import com.stash.data.cloud.DesktopCloudScanRunner
import com.stash.data.cloud.DesktopCloudTokenStore
import com.stash.data.cloud.DesktopCloudUploadRunner
import com.stash.data.cloud.DesktopCloudUploadSettings
import com.stash.data.cloud.DesktopGooglePickStore
import com.stash.data.cloud.DesktopGoogleSilentAuthorizer
import com.stash.data.cloud.DesktopLocalAudioFiles
import com.stash.data.cloud.auth.CloudPendingAuthStore
import com.stash.data.cloud.auth.CloudTokenManager
import com.stash.data.cloud.auth.CloudTokenStore
import com.stash.data.cloud.auth.ProviderAuth
import com.stash.data.cloud.net.CloudHttp
import com.stash.data.cloud.net.RangeFetcher
import com.stash.data.cloud.net.RequestGate
import com.stash.data.cloud.playback.CloudLinkResolver
import com.stash.data.cloud.provider.CloudStorageProvider
import com.stash.data.cloud.provider.dropbox.DropboxAuth
import com.stash.data.cloud.provider.dropbox.DropboxProvider
import com.stash.data.cloud.provider.gdrive.GoogleDriveAuth
import com.stash.data.cloud.provider.gdrive.GoogleDriveProvider
import com.stash.data.cloud.provider.gdrive.GooglePickStore
import com.stash.data.cloud.provider.gdrive.GoogleSilentAuthorizer
import com.stash.data.cloud.provider.onedrive.OneDriveAuth
import com.stash.data.cloud.provider.onedrive.OneDriveProvider
import com.stash.data.cloud.scan.CloudArtStore
import com.stash.data.cloud.scan.CloudScanRunner
import com.stash.data.cloud.scan.CloudScanner
import com.stash.data.cloud.upload.CloudUploadRunner
import com.stash.data.cloud.upload.CloudUploadSettings
import com.stash.data.cloud.upload.DriveFolders
import com.stash.data.cloud.upload.DriveUploadApi
import com.stash.data.cloud.upload.DriveUploader
import com.stash.data.cloud.upload.LocalAudioFiles
import com.stash.data.cloud.upload.ResumableUpload
import com.stash.data.cloud.upload.UploadKeys
import com.stash.data.cloud.upload.UploadNaming
import com.stash.data.cloud.upload.UploadPlace
import dagger.Binds
import dagger.Module
import dagger.Provides
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

@Module(includes = [DesktopCloudBindings::class])
object DesktopCloudModule {

    const val CONTENT_CLIENT = "cloud_content"
    const val DRIVE_GATE = "gdrive_gate"

    @Provides
    @Singleton
    fun provideCloudConfig(): CloudConfig = CloudConfig(
        dropboxAppKey = System.getenv("DROPBOX_APP_KEY").orEmpty(),
        oneDriveClientId = System.getenv("ONEDRIVE_CLIENT_ID").orEmpty(),
        applicationId = "com.stash.desktop",
        googleDriveEnabled = false,
    )

    @Provides
    @Singleton
    @Named(CONTENT_CLIENT)
    fun provideContentClient(shared: OkHttpClient): OkHttpClient = shared.newBuilder()
        .apply { interceptors().clear(); networkInterceptors().clear() }
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun provideRangeFetcher(@Named(CONTENT_CLIENT) client: OkHttpClient): RangeFetcher = RangeFetcher(client)

    @Provides
    @Singleton
    fun provideCloudArtStore(appPaths: AppPaths): CloudArtStore = CloudArtStore(appPaths.filesDir)

    @Provides
    @Singleton
    fun provideDropboxAuth(config: CloudConfig, client: OkHttpClient): DropboxAuth =
        DropboxAuth(config.dropboxAppKey, client)

    @Provides
    @Singleton
    fun provideOneDriveAuth(config: CloudConfig, client: OkHttpClient): OneDriveAuth =
        OneDriveAuth(
            clientId = config.oneDriveClientId,
            applicationId = config.applicationId,
            client = client,
            redirectUriOverride = DesktopCloudLibrary.ONEDRIVE_LOOPBACK_REDIRECT,
        )

    @Provides
    @Singleton
    fun provideGoogleDriveAuth(authorizer: GoogleSilentAuthorizer, client: OkHttpClient): GoogleDriveAuth =
        GoogleDriveAuth(authorizer, client)

    @Provides
    @Singleton
    fun provideAuths(
        config: CloudConfig,
        dropbox: DropboxAuth,
        oneDrive: OneDriveAuth,
        googleDrive: GoogleDriveAuth,
    ): Map<CloudProvider, ProviderAuth> = buildMap {
        if (config.isEnabled(CloudProvider.DROPBOX)) put(CloudProvider.DROPBOX, dropbox)
        if (config.isEnabled(CloudProvider.ONEDRIVE)) put(CloudProvider.ONEDRIVE, oneDrive)
        if (config.isEnabled(CloudProvider.GOOGLE_DRIVE)) put(CloudProvider.GOOGLE_DRIVE, googleDrive)
    }

    @Provides
    @Singleton
    @Named(DRIVE_GATE)
    fun provideDriveGate(): RequestGate = RequestGate()

    @Provides
    @Singleton
    fun provideProviders(
        config: CloudConfig,
        client: OkHttpClient,
        dropboxAuth: DropboxAuth,
        oneDriveAuth: OneDriveAuth,
        googleDriveAuth: GoogleDriveAuth,
        tokens: CloudTokenManager,
        dao: CloudDao,
        picks: GooglePickStore,
        @Named(DRIVE_GATE) driveGate: RequestGate,
    ): Map<CloudProvider, CloudStorageProvider> = mapOf(
        CloudProvider.DROPBOX to DropboxProvider(config.dropboxAppKey, dropboxAuth, CloudHttp(client, RequestGate()), tokens),
        CloudProvider.ONEDRIVE to OneDriveProvider(config.oneDriveClientId, oneDriveAuth, CloudHttp(client, RequestGate()), tokens),
        CloudProvider.GOOGLE_DRIVE to GoogleDriveProvider(
            config.isEnabled(CloudProvider.GOOGLE_DRIVE),
            googleDriveAuth,
            CloudHttp(client, driveGate),
            tokens,
            dao,
            picks,
        ),
    )

    @Provides
    @Singleton
    fun provideUploadNaming(): UploadNaming = UploadNaming { artist, album, title, ext ->
        fun clean(s: String) = s.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "Unknown" }
        val artistDir = clean(artist)
        val albumDir = album.trim().takeIf { it.isNotEmpty() }?.let(::clean) ?: "singles"
        UploadPlace(listOf(artistDir, albumDir), "${clean(title)}.$ext")
    }

    @Provides
    @Singleton
    fun provideDriveUploadApi(
        @Named(CONTENT_CLIENT) client: OkHttpClient,
        @Named(DRIVE_GATE) gate: RequestGate,
        tokens: CloudTokenManager,
    ): DriveUploadApi = DriveUploadApi(CloudHttp(client, gate), tokens)

    @Provides
    @Singleton
    fun provideDriveUploader(
        dao: CloudDao,
        api: DriveUploadApi,
        settings: CloudUploadSettings,
        @Named(CONTENT_CLIENT) client: OkHttpClient,
        @Named(DRIVE_GATE) gate: RequestGate,
        files: LocalAudioFiles,
        naming: UploadNaming,
    ): DriveUploader = DriveUploader(
        dao = dao,
        api = api,
        folders = DriveFolders(api, settings),
        session = ResumableUpload(client.newBuilder().writeTimeout(60, TimeUnit.SECONDS).build(), gate, files),
        files = files,
        naming = naming,
    )

    @Provides
    @Singleton
    fun provideLinkResolver(providers: Map<CloudProvider, @JvmSuppressWildcards CloudStorageProvider>): CloudLinkResolver =
        CloudLinkResolver(providers)

    @Provides
    @Singleton
    fun provideScanner(
        dao: CloudDao,
        providers: Map<CloudProvider, @JvmSuppressWildcards CloudStorageProvider>,
        links: CloudLinkResolver,
        ranges: RangeFetcher,
        art: CloudArtStore,
    ): CloudScanner = CloudScanner(
        dao,
        providers,
        links,
        { link, offset, length -> ranges.fetch(link.url, offset, length, link.headers) },
        art::save,
        localSongs = { UploadKeys.downloadsByKey(dao) },
    )
}

@Module
interface DesktopCloudBindings {
    @Binds
    fun tokenStore(impl: DesktopCloudTokenStore): CloudTokenStore

    @Binds
    fun pendingAuthStore(impl: DesktopCloudPendingAuthStore): CloudPendingAuthStore

    @Binds
    fun googleAuthorizer(impl: DesktopGoogleSilentAuthorizer): GoogleSilentAuthorizer

    @Binds
    fun googlePickStore(impl: DesktopGooglePickStore): GooglePickStore

    @Binds
    fun uploadSettings(impl: DesktopCloudUploadSettings): CloudUploadSettings

    @Binds
    fun localAudioFiles(impl: DesktopLocalAudioFiles): LocalAudioFiles

    @Binds
    fun scanRunner(impl: DesktopCloudScanRunner): CloudScanRunner

    @Binds
    fun uploadRunner(impl: DesktopCloudUploadRunner): CloudUploadRunner
}
