package com.stash.data.download.lossless

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.stash.core.auth.crypto.EncryptionManager
import com.stash.core.auth.crypto.NoOpEncryptionManager
import com.stash.core.auth.crypto.decryptString
import com.stash.core.auth.crypto.encryptString
import com.stash.core.data.db.dao.DownloadQueueDao
import com.stash.core.model.DownloadMode
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull


/**
 * Persists user preferences for the lossless-source resolver chain:
 *
 *  - The play order (which source both chains ask first, second, etc.), read through `PlayOrder`
 *  - Minimum quality threshold (skip sources whose stated format is lower)
 *
 * Per-source enable/disable lives on the [LosslessSource] implementation
 * itself (typically gated on whether the user has provided required
 * credentials or a configured URL template), except the Tidal rung and the
 * default add-ons, which Settings › Add-ons can switch off ([playOrderOff]).
 *
 * The order is stored as a comma-joined string of keys: it survives across
 * app versions, tolerates unknown keys (the chains skip them), and keeps the
 * schema trivially debuggable.
 */
@Singleton
class LosslessSourcePreferences @Inject constructor(
    appPaths: com.stash.core.common.platform.AppPaths,
    private val downloadQueueDao: DownloadQueueDao,
    private val encryption: EncryptionManager,
) {
    private val dataStore: DataStore<Preferences> = getDataStore(
        java.io.File(appPaths.filesDir, "datastore/lossless_source_preferences.preferences_pb")
    )

    /** Secondary constructor for testing */
    constructor(
        appPaths: com.stash.core.common.platform.AppPaths,
        downloadQueueDao: DownloadQueueDao,
    ) : this(appPaths, downloadQueueDao, NoOpEncryptionManager)

    // The play order (add-ons phase 4 §2.8): the saved order's keys, and the rows switched off.
    private val playOrderKey = stringPreferencesKey("play_order")
    private val playOrderOffKey = stringPreferencesKey("play_order_off")
    private val minQualityKey = stringPreferencesKey("min_quality")
    private val enabledKey = booleanPreferencesKey("enabled")
    private val bitchordEndpointKey = stringPreferencesKey("bitchord_endpoint")
    private val bitchordAccessTokenKey = stringPreferencesKey("bitchord_access_token")
    private val bannerDismissedKey = booleanPreferencesKey("home_banner_dismissed")
    private val losslessOfflineDismissedKey = booleanPreferencesKey("lossless_offline_dismissed")
    private val qualityTierKey = stringPreferencesKey("lossless_quality_tier")
    private val youtubeFallbackKey = booleanPreferencesKey("youtube_fallback_enabled")
    private val tidalAacFallbackKey = booleanPreferencesKey("tidal_aac_fallback")
    private val downloadModeKey = stringPreferencesKey("download_mode")
    // Retained only so [purgeRetiredSourceKeys] can delete them from existing
    // installs; the antra, arcod and squid.wtf sources and the custom endpoint were removed.
    private val antraSessionKey = stringPreferencesKey("antra_session_cookie")
    private val antraCfClearanceKey = stringPreferencesKey("antra_cf_clearance_cookie")
    private val antraUsernameKey = stringPreferencesKey("antra_username")
    private val arcodRescueDismissedKey = booleanPreferencesKey("arcod_rescue_dismissed")
    // The custom relay endpoint, retired with the shared Qobuz relay (2026-11).
    private val customLosslessEndpointKey = stringPreferencesKey("custom_lossless_endpoint")
    // The squid.wtf captcha cookie and when it was set, retired with squid.wtf (2026-11).
    private val squidCaptchaCookieKey = stringPreferencesKey("squid_wtf_captcha_verified_at")
    private val squidCaptchaSetAtKey = longPreferencesKey("squid_wtf_captcha_set_at_ms")
    // The priority list no screen ever wrote, replaced by the play order (add-ons phase 4 §2.8).
    private val retiredPriorityKey = stringPreferencesKey("priority_order")

    /**
     * Master switch for the lossless-source pipeline. When false, the
     * download path skips the registry entirely and goes straight to
     * yt-dlp — same behaviour as before the lossless feature shipped.
     *
     * Defaults to true (v0.9.8+): fresh installs land lossless-ready;
     * existing v0.9.7 users who explicitly toggled it off keep their
     * saved value (DataStore preserves explicit writes). Users who
     * never opened the toggle pick up the new default.
     *
     * The toggle lives on this preferences class (rather than its own
     * DataStore) so all lossless-related settings stay in one place
     * and the schema can evolve together.
     *
     * Deduped, and caught so a read error cannot terminate the chain: this feeds
     * two of Home's banner combines, and a DataStore IOException that killed the
     * flow would leave Home stuck in `isLoading` forever.
     *
     * The catch fails OPEN — `emit(true)`, the same default the `map` documents
     * above. Deliberate: failing to `false` would switch lossless off for a
     * paying user on one transient IOException. (Contrast [bitchordEndpoint]
     * and the dismissal flags below, whose defaults happen to be the closed ones.)
     * Note `catch {}` COMPLETES the flow: after an error these emit their fallback
     * once and never re-emit for the process lifetime.
     */
    val enabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[enabledKey] ?: true
    }.distinctUntilChanged().catch { emit(true) }

    suspend fun enabledNow(): Boolean = enabled.first()

    /**
     * The OLD place of the user's own Tidal server: the Custom Tidal server field kept its base
     * here in plain text (https, normalised by [normaliseEndpoint]; BitChord's
     * `https://host/<ACCESS_TOKEN>` form kept its path). Add-ons phase 4 §2.10 moves it into the
     * sealed add-on store ([com.stash.data.download.lossless.tidal.OwnTidalServerMigration]), and
     * nothing writes it any more. Read only by that move and by
     * [com.stash.data.download.lossless.tidal.OwnTidalServer], which falls back to it until the
     * move has happened. Deduped and fail-closed.
     */
    val bitchordEndpoint: Flow<String?> = dataStore.data.map { prefs ->
        prefs[bitchordEndpointKey]?.takeIf { it.isNotBlank() }
    }.distinctUntilChanged().catch { emit(null) }

    suspend fun bitchordEndpointNow(): String? = bitchordEndpoint.first()

    /**
     * The OLD place of that server's `ACCESS_TOKEN` (sent as `X-Access-Token`), as for
     * [bitchordEndpoint]. A secret: never logged, never in the diagnostics bundle, never in a
     * backup (`DatabaseBackupManager` drops it on export and on import).
     */
    val bitchordAccessToken: Flow<String?> = dataStore.data.map { prefs ->
        prefs[bitchordAccessTokenKey]?.takeIf { it.isNotBlank() }?.let { encryption.decryptString(it) }
    }.distinctUntilChanged().catch { emit(null) }

    suspend fun bitchordAccessTokenNow(): String? = bitchordAccessToken.first()

    /** Deletes both old keys in one edit: after the move, or when the user removes their server. */
    suspend fun clearBitchordServer() {
        dataStore.edit { prefs ->
            prefs.remove(bitchordEndpointKey)
            prefs.remove(bitchordAccessTokenKey)
        }
    }

    /**
     * The Lossless switch, which now governs STREAMING only: downloads follow [downloadMode].
     * The download mode is pinned first, in the same edit, so turning lossless streaming
     * off or on never changes what a download saves (a user who never had a stored mode
     * would otherwise have it follow this switch through [legacyDownloadMode]). It no longer
     * releases waiting downloads: they wait under the download mode, which this doesn't touch.
     */
    suspend fun setEnabled(value: Boolean) {
        dataStore.edit { prefs ->
            if (prefs[downloadModeKey] == null) prefs[downloadModeKey] = legacyDownloadMode(prefs).name
            prefs[enabledKey] = value
        }
    }

    /**
     * What a download saves: Lossless, AAC 320 or Opus ([DownloadMode]). One setting for every
     * download path; streaming keeps [enabled].
     *
     * Before this setting, the Lossless switch decided downloads too: on = FLAC first, off = the
     * lossy chain. Until a mode is stored it reads from that switch ([legacyDownloadMode]), and
     * [migrateDownloadMode] stores it once at app start, so an existing user's downloads carry
     * on as they were.
     */
    val downloadMode: Flow<DownloadMode> = dataStore.data.map { prefs ->
        DownloadMode.fromName(prefs[downloadModeKey]) ?: legacyDownloadMode(prefs)
    }.distinctUntilChanged().catch { emit(DownloadMode.LOSSLESS) }

    suspend fun downloadModeNow(): DownloadMode = downloadMode.first()

    suspend fun setDownloadMode(mode: DownloadMode) {
        dataStore.edit { prefs -> prefs[downloadModeKey] = mode.name }
    }

    /**
     * Stores the download mode the old Lossless switch implied (on = [DownloadMode.LOSSLESS],
     * off = [DownloadMode.OPUS]) when none is stored yet. Once, silently; a no-op afterwards.
     * Returns the stored mode.
     */
    suspend fun migrateDownloadMode(): DownloadMode {
        var mode = DownloadMode.LOSSLESS
        dataStore.edit { prefs ->
            val stored = DownloadMode.fromName(prefs[downloadModeKey])
            mode = stored ?: legacyDownloadMode(prefs).also { prefs[downloadModeKey] = it.name }
        }
        return mode
    }

    /** The mode the old Lossless switch meant for downloads: on (the default) = Lossless, off = Opus. */
    private fun legacyDownloadMode(prefs: Preferences): DownloadMode =
        if (prefs[enabledKey] ?: true) DownloadMode.LOSSLESS else DownloadMode.OPUS

    /** Tests only: write keys as an older build stored them, bypassing today's setters. No app code may call it. */
    @androidx.annotation.VisibleForTesting
    internal suspend fun writeRawForTest(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        dataStore.edit { block(it) }
    }

    /**
     * Tidal's 320 kbps AAC when a song has no lossless version, for streaming and
     * downloads. Default ON; OFF keeps Tidal FLAC-only.
     */
    val tidalAacFallback: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[tidalAacFallbackKey] ?: true
    }

    suspend fun tidalAacFallbackNow(): Boolean = tidalAacFallback.first()

    suspend fun setTidalAacFallback(value: Boolean) {
        dataStore.edit { prefs -> prefs[tidalAacFallbackKey] = value }
    }

    val youtubeFallbackEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[youtubeFallbackKey] ?: false
    }

    suspend fun youtubeFallbackEnabledNow(): Boolean = youtubeFallbackEnabled.first()

    suspend fun setYoutubeFallbackEnabled(value: Boolean) {
        dataStore.edit { prefs -> prefs[youtubeFallbackKey] = value }
        // Enabling YouTube fallback means deferred rows can now be
        // satisfied via the legacy yt-dlp pipeline — release them back
        // to PENDING. Disabling fallback is a no-op for the queue.
        if (value) downloadQueueDao.requeueWaitingForLossless()
    }

    /**
     * One-shot cleanup for removed sources: deletes the harvested antra.hoshi.cfd
     * session cookie, cf_clearance cookie and username, arcod's retired banner
     * flag, the retired custom relay endpoint, the squid.wtf captcha cookie
     * with its timestamp and the priority list the play order replaced, so no
     * stale login state or dead setting lingers on disk. Called once at startup (see StashApplication).
     * No-op when the keys are absent.
     */
    suspend fun purgeRetiredSourceKeys() {
        dataStore.edit { prefs ->
            prefs.remove(antraSessionKey)
            prefs.remove(antraCfClearanceKey)
            prefs.remove(antraUsernameKey)
            prefs.remove(arcodRescueDismissedKey)
            prefs.remove(customLosslessEndpointKey)
            prefs.remove(squidCaptchaCookieKey)
            prefs.remove(squidCaptchaSetAtKey)
            prefs.remove(retiredPriorityKey)
        }
    }

    /**
     * Whether the user has dismissed the "Try lossless audio" Home
     * banner. Once dismissed, the banner never shows again — same
     * forever-dismissed semantics as `LastFmSessionPreference.bannerDismissed`.
     */
    val bannerDismissed: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[bannerDismissedKey] ?: false
    }.distinctUntilChanged().catch { emit(false) }

    suspend fun setBannerDismissed(dismissed: Boolean) {
        dataStore.edit { prefs -> prefs[bannerDismissedKey] = dismissed }
    }

    /**
     * Whether the user has dismissed the "No lossless right now" Home banner.
     * Forever-dismissed. Deduped and fail-closed for the same reason as [enabled].
     */
    val losslessOfflineDismissed: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[losslessOfflineDismissedKey] ?: false
    }.distinctUntilChanged().catch { emit(false) }

    suspend fun setLosslessOfflineDismissed(dismissed: Boolean) {
        dataStore.edit { prefs -> prefs[losslessOfflineDismissedKey] = dismissed }
    }

    /**
     * User-selected lossless quality tier.
     */
    val qualityTier: Flow<LosslessQualityTier> = dataStore.data.map { prefs ->
        prefs[qualityTierKey]
            ?.let { runCatching { LosslessQualityTier.valueOf(it) }.getOrNull() }
            ?: defaultQualityTier(prefs)
    }

    suspend fun qualityTierNow(): LosslessQualityTier = qualityTier.first()

    suspend fun setQualityTier(tier: LosslessQualityTier) {
        dataStore.edit { prefs -> prefs[qualityTierKey] = tier.name }
    }

    private fun defaultQualityTier(prefs: Preferences): LosslessQualityTier {
        val enabledExplicitlyTrue = prefs[enabledKey] == true
        return if (enabledExplicitlyTrue) LosslessQualityTier.MAX else LosslessQualityTier.HI_RES
    }

    /**
     * The saved play order (add-ons phase 4 §2.8): the keys of `PlayOrder`, in the order the user
     * dragged them into. Null until the first drag: the order is automatic until then. One order
     * for streaming and downloads. Deduped and fail-open to automatic: a read error must never
     * leave the chains without an order.
     */
    val playOrder: Flow<List<String>?> = dataStore.data.map { prefs ->
        prefs[playOrderKey]?.let(::keys)?.takeIf { it.isNotEmpty() }
    }.distinctUntilChanged().catch { emit(null) }

    suspend fun playOrderNow(): List<String>? = playOrder.first()

    /** Saves the whole order; null goes back to automatic. */
    suspend fun setPlayOrder(order: List<String>?) {
        dataStore.edit { prefs ->
            if (order.isNullOrEmpty()) prefs.remove(playOrderKey) else prefs[playOrderKey] = order.distinct().joinToString(",")
        }
    }

    /**
     * The rows of the play order the user switched off in Settings › Add-ons: `tidal` (the Tidal
     * rung) and `addon:<id>` for an add-on Stash turns on by default. An add-on the user added
     * carries its switch in its own sealed entry. Fail-open to "everything on".
     */
    val playOrderOff: Flow<Set<String>> = dataStore.data.map { prefs ->
        prefs[playOrderOffKey]?.let(::keys)?.toSet().orEmpty()
    }.distinctUntilChanged().catch { emit(emptySet()) }

    suspend fun setPlayOrderOff(key: String, off: Boolean) {
        dataStore.edit { prefs ->
            val now = prefs[playOrderOffKey]?.let(::keys)?.toSet().orEmpty()
            val next = if (off) now + key else now - key
            if (next.isEmpty()) prefs.remove(playOrderOffKey) else prefs[playOrderOffKey] = next.joinToString(",")
        }
    }

    private fun keys(raw: String): List<String> = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * Minimum acceptable quality. Sources whose [SourceResult.format]
     * doesn't meet this threshold are skipped during resolve.
     */
    val minQuality: Flow<MinQuality> = dataStore.data.map { prefs ->
        val raw = prefs[minQualityKey]
        raw?.let { runCatching { MinQuality.valueOf(it) }.getOrNull() }
            ?: MinQuality.LOSSLESS
    }

    suspend fun minQualityNow(): MinQuality = minQuality.first()

    suspend fun setMinQuality(value: MinQuality) {
        dataStore.edit { prefs -> prefs[minQualityKey] = value.name }
    }

    /**
     * Threshold an [AudioFormat] must meet to be accepted by the chain.
     */
    enum class MinQuality {
        LOSSLESS, HIGH_LOSSY, ANY;

        fun accepts(format: AudioFormat): Boolean = when (this) {
            LOSSLESS -> format.isLossless
            HIGH_LOSSY -> format.isLossless || format.bitrateKbps >= 256
            ANY -> true
        }
    }

    companion object {
        private val dataStores = java.util.concurrent.ConcurrentHashMap<String, DataStore<Preferences>>()

        internal fun getDataStore(file: java.io.File): DataStore<Preferences> =
            dataStores.computeIfAbsent(file.canonicalPath) {
                androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
                    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                    produceFile = { file },
                )
            }

        /**
         * Validates + normalises a relay base URL: must parse as an https URL
         * (OkHttp's rules — a bad host is rejected here, never at request time),
         * scheme/host lower-cased, query and fragment dropped, trailing slashes
         * trimmed. A path prefix is kept (a relay behind a reverse-proxy subpath
         * is legitimate). Null when unusable.
         */
        fun normaliseEndpoint(raw: String?): String? {
            val u = raw?.trim()?.toHttpUrlOrNull()?.takeIf { it.scheme == "https" } ?: return null
            return u.newBuilder().query(null).fragment(null).build().toString().trimEnd('/')
        }
    }
}
