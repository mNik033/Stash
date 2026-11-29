package com.stash.core.data.prefs

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.stash.core.common.platform.AppPaths
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
actual class LikePreferences @Inject constructor(
    appPaths: AppPaths,
) {
    private val dataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = {
            File(appPaths.filesDir, "datastore/like_preferences.preferences_pb").apply {
                parentFile?.mkdirs()
            }
        },
    )

    private val heartDefaultStashKey = booleanPreferencesKey("heart_default_stash")
    private val heartDefaultSpotifyKey = booleanPreferencesKey("heart_default_spotify")
    private val heartDefaultYtMusicKey = booleanPreferencesKey("heart_default_ytmusic")
    private val mirrorLikesSpotifyKey = booleanPreferencesKey("mirror_likes_spotify")
    private val mirrorLikesYtMusicKey = booleanPreferencesKey("mirror_likes_youtube")
    private val mirrorLikesLastFmKey = booleanPreferencesKey("mirror_likes_lastfm")

    actual val heartDefaultStash: Flow<Boolean> =
        dataStore.data.map { it[heartDefaultStashKey] ?: true }

    actual val heartDefaultSpotify: Flow<Boolean> =
        dataStore.data.map { it[heartDefaultSpotifyKey] ?: true }

    actual val heartDefaultYtMusic: Flow<Boolean> =
        dataStore.data.map { it[heartDefaultYtMusicKey] ?: false }

    actual val mirrorLikesSpotify: Flow<Boolean> =
        dataStore.data.map { it[mirrorLikesSpotifyKey] ?: false }

    actual val mirrorLikesYtMusic: Flow<Boolean> =
        dataStore.data.map { it[mirrorLikesYtMusicKey] ?: false }

    actual val mirrorLikesLastFm: Flow<Boolean> =
        dataStore.data.map { it[mirrorLikesLastFmKey] ?: false }

    actual suspend fun heartDefaultStashNow(): Boolean = heartDefaultStash.first()
    actual suspend fun heartDefaultSpotifyNow(): Boolean = heartDefaultSpotify.first()
    actual suspend fun heartDefaultYtMusicNow(): Boolean = heartDefaultYtMusic.first()
    actual suspend fun mirrorLikesSpotifyNow(): Boolean = mirrorLikesSpotify.first()
    actual suspend fun mirrorLikesYtMusicNow(): Boolean = mirrorLikesYtMusic.first()
    actual suspend fun mirrorLikesLastFmNow(): Boolean = mirrorLikesLastFm.first()

    actual suspend fun setHeartDefaultStash(value: Boolean) {
        dataStore.edit { it[heartDefaultStashKey] = value }
    }

    actual suspend fun setHeartDefaultSpotify(value: Boolean) {
        dataStore.edit { it[heartDefaultSpotifyKey] = value }
    }

    actual suspend fun setHeartDefaultYtMusic(value: Boolean) {
        dataStore.edit { it[heartDefaultYtMusicKey] = value }
    }

    actual suspend fun setMirrorLikesSpotify(value: Boolean) {
        dataStore.edit { it[mirrorLikesSpotifyKey] = value }
    }

    actual suspend fun setMirrorLikesYtMusic(value: Boolean) {
        dataStore.edit { it[mirrorLikesYtMusicKey] = value }
    }

    actual suspend fun setMirrorLikesLastFm(value: Boolean) {
        dataStore.edit { it[mirrorLikesLastFmKey] = value }
    }
}
