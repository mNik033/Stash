package com.stash.core.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.likeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "like_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

@Singleton
actual class LikePreferences @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val heartDefaultStashKey = booleanPreferencesKey("heart_default_stash")
    private val heartDefaultSpotifyKey = booleanPreferencesKey("heart_default_spotify")
    private val heartDefaultYtMusicKey = booleanPreferencesKey("heart_default_ytmusic")
    private val mirrorLikesSpotifyKey = booleanPreferencesKey("mirror_likes_spotify")
    private val mirrorLikesYtMusicKey = booleanPreferencesKey("mirror_likes_youtube")
    private val mirrorLikesLastFmKey = booleanPreferencesKey("mirror_likes_lastfm")

    actual val heartDefaultStash: Flow<Boolean> =
        context.likeDataStore.data.map { it[heartDefaultStashKey] ?: true }

    actual val heartDefaultSpotify: Flow<Boolean> =
        context.likeDataStore.data.map { it[heartDefaultSpotifyKey] ?: true }

    actual val heartDefaultYtMusic: Flow<Boolean> =
        context.likeDataStore.data.map { it[heartDefaultYtMusicKey] ?: false }

    actual val mirrorLikesSpotify: Flow<Boolean> =
        context.likeDataStore.data.map { it[mirrorLikesSpotifyKey] ?: false }

    actual val mirrorLikesYtMusic: Flow<Boolean> =
        context.likeDataStore.data.map { it[mirrorLikesYtMusicKey] ?: false }

    actual val mirrorLikesLastFm: Flow<Boolean> =
        context.likeDataStore.data.map { it[mirrorLikesLastFmKey] ?: false }

    actual suspend fun heartDefaultStashNow(): Boolean = heartDefaultStash.first()
    actual suspend fun heartDefaultSpotifyNow(): Boolean = heartDefaultSpotify.first()
    actual suspend fun heartDefaultYtMusicNow(): Boolean = heartDefaultYtMusic.first()
    actual suspend fun mirrorLikesSpotifyNow(): Boolean = mirrorLikesSpotify.first()
    actual suspend fun mirrorLikesYtMusicNow(): Boolean = mirrorLikesYtMusic.first()
    actual suspend fun mirrorLikesLastFmNow(): Boolean = mirrorLikesLastFm.first()

    actual suspend fun setHeartDefaultStash(value: Boolean) {
        context.likeDataStore.edit { it[heartDefaultStashKey] = value }
    }

    actual suspend fun setHeartDefaultSpotify(value: Boolean) {
        context.likeDataStore.edit { it[heartDefaultSpotifyKey] = value }
    }

    actual suspend fun setHeartDefaultYtMusic(value: Boolean) {
        context.likeDataStore.edit { it[heartDefaultYtMusicKey] = value }
    }

    actual suspend fun setMirrorLikesSpotify(value: Boolean) {
        context.likeDataStore.edit { it[mirrorLikesSpotifyKey] = value }
    }

    actual suspend fun setMirrorLikesYtMusic(value: Boolean) {
        context.likeDataStore.edit { it[mirrorLikesYtMusicKey] = value }
    }

    actual suspend fun setMirrorLikesLastFm(value: Boolean) {
        context.likeDataStore.edit { it[mirrorLikesLastFmKey] = value }
    }
}
