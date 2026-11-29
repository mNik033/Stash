package com.stash.data.spotify.di

import com.stash.core.auth.spotify.SpotifyAccounts
import com.stash.core.auth.spotify.SpotifyAuthManager
import com.stash.data.spotify.SpotifyApiClient
import com.stash.data.spotify.SpotifyLibrary
import dagger.Module
import dagger.Provides
import okhttp3.OkHttpClient
import javax.inject.Singleton

@Module
object DesktopSpotifyDataModule {

    @Provides
    @Singleton
    fun provideSpotifyApiClient(
        okHttpClient: OkHttpClient,
        spotifyAccounts: SpotifyAccounts,
        spotifyAuthManager: SpotifyAuthManager,
    ): SpotifyApiClient = SpotifyApiClient(okHttpClient, spotifyAccounts, spotifyAuthManager)

    @Provides
    @Singleton
    fun provideSpotifyLibrary(apiClient: SpotifyApiClient): SpotifyLibrary = apiClient
}
