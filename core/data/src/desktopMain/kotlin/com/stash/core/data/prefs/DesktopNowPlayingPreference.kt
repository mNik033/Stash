package com.stash.core.data.prefs

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.stash.core.common.platform.AppPaths
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DesktopNowPlayingPreference @Inject constructor(
    appPaths: AppPaths,
) : NowPlayingPreference {

    private val dataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = {
            File(appPaths.filesDir, "datastore/now_playing_preference.preferences_pb").apply {
                parentFile?.mkdirs()
            }
        },
    )

    private val ambientAnimationKey = booleanPreferencesKey("ambient_animation_enabled")
    override val ambientAnimationEnabled: Flow<Boolean> = dataStore.data.map { it[ambientAnimationKey] ?: true }

    override suspend fun setAmbientAnimationEnabled(enabled: Boolean) {
        dataStore.edit { it[ambientAnimationKey] = enabled }
    }

    private val cycleAlbumArtKey = booleanPreferencesKey("cycle_album_art")
    override val cycleAlbumArt: Flow<Boolean> = dataStore.data.map { it[cycleAlbumArtKey] ?: true }

    override suspend fun setCycleAlbumArt(enabled: Boolean) {
        dataStore.edit { it[cycleAlbumArtKey] = enabled }
    }

    private val fullArtKey = booleanPreferencesKey("full_art")
    override val fullArt: Flow<Boolean> = dataStore.data.map { it[fullArtKey] ?: true }

    override suspend fun setFullArt(on: Boolean) {
        dataStore.edit { it[fullArtKey] = on }
    }

    override suspend fun toggleFullArt() {
        dataStore.edit { it[fullArtKey] = !(it[fullArtKey] ?: true) }
    }

    private val titleAlignKey = stringPreferencesKey("title_align")
    override val titleAlign: Flow<NpTitleAlign> = dataStore.data.map { prefs ->
        prefs[titleAlignKey]?.let { name -> NpTitleAlign.entries.firstOrNull { it.name == name } }
            ?: NpTitleAlign.DEFAULT
    }

    override suspend fun setTitleAlign(align: NpTitleAlign) {
        dataStore.edit { it[titleAlignKey] = align.name }
    }

    private val titleButtonKey = stringPreferencesKey("title_button")
    override val titleButton: Flow<TitleButton> = dataStore.data.map { prefs ->
        prefs[titleButtonKey]?.let { name -> TitleButton.entries.firstOrNull { it.name == name } }
            ?: TitleButton.SLEEP_TIMER
    }

    override suspend fun setTitleButton(button: TitleButton) {
        dataStore.edit { it[titleButtonKey] = button.name }
    }

    private val fullArtBlendKey = stringPreferencesKey("full_art_blend")
    override val fullArtBlend: Flow<FullArtBlend> = dataStore.data.map { prefs ->
        prefs[fullArtBlendKey]?.let { name -> FullArtBlend.entries.firstOrNull { it.name == name } }
            ?: FullArtBlend.DEFAULT
    }

    override suspend fun setFullArtBlend(blend: FullArtBlend) {
        dataStore.edit { it[fullArtBlendKey] = blend.name }
    }

    private val discogsArtKey = booleanPreferencesKey("discogs_art")
    private val discogsArtOnSinceKey = longPreferencesKey("discogs_art_on_since")

    override val discogsArt: Flow<Boolean> = dataStore.data.map { it[discogsArtKey] ?: true }
    override val discogsArtOnSince: Flow<Long> = dataStore.data.map { it[discogsArtOnSinceKey] ?: 0L }

    override suspend fun setDiscogsArt(on: Boolean) {
        dataStore.edit {
            it[discogsArtKey] = on
            if (on) it[discogsArtOnSinceKey] = System.currentTimeMillis()
        }
    }

    private val fullArtZoomKey = floatPreferencesKey("full_art_zoom")
    override val fullArtZoom: Flow<Float> = dataStore.data.map {
        (it[fullArtZoomKey] ?: NowPlayingPreference.FULL_ART_ZOOM_DEFAULT)
            .coerceIn(NowPlayingPreference.FULL_ART_ZOOM_MIN, NowPlayingPreference.FULL_ART_ZOOM_MAX)
    }

    override suspend fun setFullArtZoom(zoom: Float) {
        dataStore.edit {
            it[fullArtZoomKey] = zoom.coerceIn(
                NowPlayingPreference.FULL_ART_ZOOM_MIN,
                NowPlayingPreference.FULL_ART_ZOOM_MAX,
            )
        }
    }

    private val fullArtPanKey = stringPreferencesKey("full_art_pan")
    override val fullArtPan: Flow<FullArtPan> = dataStore.data.map { prefs ->
        prefs[fullArtPanKey]?.let { name -> FullArtPan.entries.firstOrNull { it.name == name } }
            ?: FullArtPan.DEFAULT
    }

    override suspend fun setFullArtPan(pan: FullArtPan) {
        dataStore.edit { it[fullArtPanKey] = pan.name }
    }

    private val ambientStyleKey = stringPreferencesKey("ambient_style")
    override val ambientStyle: Flow<AmbientStyle> = dataStore.data.map { prefs ->
        prefs[ambientStyleKey]?.let { name -> AmbientStyle.entries.firstOrNull { it.name == name } }
            ?: AmbientStyle.SOFT_GLOW
    }

    override suspend fun setAmbientStyle(style: AmbientStyle) {
        dataStore.edit { it[ambientStyleKey] = style.name }
    }

    private val pinnedActionsKey = stringSetPreferencesKey("pinned_actions")
    override val pinnedActions: Flow<Set<NowPlayingAction>> = dataStore.data.map { prefs ->
        NowPlayingAction.parsePins(prefs[pinnedActionsKey])
    }

    override suspend fun setPinnedActions(pins: Set<NowPlayingAction>) {
        dataStore.edit { it[pinnedActionsKey] = pins.mapTo(HashSet()) { a -> a.name } }
    }

    override suspend fun togglePin(action: NowPlayingAction): Boolean {
        var changed = false
        dataStore.edit { prefs ->
            val next = NowPlayingAction.togglePin(NowPlayingAction.parsePins(prefs[pinnedActionsKey]), action)
            if (next != null) {
                prefs[pinnedActionsKey] = next.mapTo(HashSet()) { a -> a.name }
                changed = true
            }
        }
        return changed
    }

    override suspend fun resetPinnedActions() {
        dataStore.edit { it.remove(pinnedActionsKey) }
    }
}
