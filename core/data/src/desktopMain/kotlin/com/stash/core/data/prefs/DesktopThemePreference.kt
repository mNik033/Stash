package com.stash.core.data.prefs

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.stash.core.common.platform.AppPaths
import com.stash.core.model.AlbumColourMode
import com.stash.core.model.ThemeMode
import com.stash.core.model.UiScale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Desktop DataStore-backed implementation of [ThemePreference], matching Android's
 * [ThemePreferencesManager] defaults (System theme, AMOLED pure-black dark enabled,
 * and dynamic Album colours following the playing song).
 */
@Singleton
class DesktopThemePreference @Inject constructor(
    appPaths: AppPaths,
) : ThemePreference {

    private val dataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = {
            File(appPaths.filesDir, "datastore/theme_preferences.preferences_pb").apply {
                parentFile?.mkdirs()
            }
        },
    )

    private val themeKey = stringPreferencesKey("theme_mode")
    private val amoledKey = booleanPreferencesKey("amoled_dark")
    private val albumColoursKey = stringPreferencesKey("album_colours")
    private val uiScaleKey = floatPreferencesKey("ui_scale")

    @Volatile
    private var cachedUiScale: Float = UiScale.DEFAULT

    override val themeMode: Flow<ThemeMode> = dataStore.data.map { prefs ->
        prefs[themeKey]?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
            ?: ThemeMode.DARK
    }.distinctUntilChanged()

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[themeKey] = mode.name
        }
    }

    override val amoledDark: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[amoledKey] ?: true
    }.distinctUntilChanged()

    override suspend fun setAmoledDark(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[amoledKey] = enabled
        }
    }

    override val albumColours: Flow<AlbumColourMode> = dataStore.data.map { prefs ->
        prefs[albumColoursKey]?.let { name -> AlbumColourMode.entries.firstOrNull { it.name == name } }
            ?: AlbumColourMode.FOLLOW_SONG
    }.distinctUntilChanged()

    override suspend fun setAlbumColours(mode: AlbumColourMode) {
        dataStore.edit { prefs ->
            prefs[albumColoursKey] = mode.name
        }
    }

    override val uiScale: Flow<Float> = dataStore.data.map { prefs ->
        UiScale.snap(prefs[uiScaleKey] ?: UiScale.DEFAULT).also { cachedUiScale = it }
    }.distinctUntilChanged()

    override val uiScaleNow: Float
        get() = cachedUiScale

    override suspend fun setUiScale(scale: Float) {
        val snapped = UiScale.snap(scale)
        cachedUiScale = snapped
        dataStore.edit { prefs ->
            prefs[uiScaleKey] = snapped
        }
    }
}
