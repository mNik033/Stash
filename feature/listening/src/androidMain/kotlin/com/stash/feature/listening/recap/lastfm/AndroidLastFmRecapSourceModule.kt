package com.stash.feature.listening.recap.lastfm

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class LastFmRecapSourceModule {
    @Binds
    abstract fun bind(impl: LastFmRecapLoader): LastFmRecapSource
}
