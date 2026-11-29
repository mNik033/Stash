package com.stash.desktop.platform

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.stash.core.auth.crypto.EncryptionManager
import com.stash.core.auth.model.ServiceToken
import com.stash.core.auth.model.UserInfo
import com.stash.core.auth.spotify.SpotifyProfile
import com.stash.core.auth.store.StoredSpotifySignIn
import com.stash.core.auth.store.TokenStore
import com.stash.core.common.platform.AppPaths
import com.stash.data.download.YtCookieFiles
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class StoredToken(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpoch: Long,
    val scope: String = "",
    val userId: String = "",
    val displayName: String = "",
    val imageUrl: String = "",
) {
    fun afterRefresh(spDcCookie: String, refreshed: ServiceToken): StoredToken? =
        if (refreshToken != spDcCookie) null
        else copy(
            accessToken = refreshed.accessToken,
            refreshToken = refreshed.refreshToken,
            expiresAtEpoch = refreshed.expiresAtEpoch,
            scope = refreshed.scope,
        )
}

@Serializable
private data class StoredSpotifyAccount(
    val userId: String,
    val displayName: String = "",
)

@Singleton
class DesktopTokenStore @Inject constructor(
    private val appPaths: AppPaths,
    private val encryption: EncryptionManager,
) : TokenStore {

    private val json = Json { ignoreUnknownKeys = true }

    private val dataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = { File(appPaths.noBackupFilesDir, "desktop_tokens.preferences_pb") },
    )

    private companion object {
        const val CLOUD_PREFIX = "cloud_token_"
        val CLOUD_ACCOUNT_KEY = Regex("[a-z]+_[0-9]+")
        const val SPOTIFY_EXTRA_PREFIX = "spotify_extra_"
    }

    private object Keys {
        val SPOTIFY = stringPreferencesKey("spotify_token")
        val SPOTIFY_ACCOUNT = stringPreferencesKey("spotify_account")
        val YOUTUBE = stringPreferencesKey("youtube_token")
        val DISCORD = stringPreferencesKey("discord_token")
        val SOUNDCLOUD = stringPreferencesKey("soundcloud_session")
    }

    // ── Spotify ──────────────────────────────────────────────────────────

    override val spotifyToken: Flow<ServiceToken?> = dataStore.data.map { prefs ->
        prefs[Keys.SPOTIFY]?.let { decryptToken(it) }
    }

    override val spotifyUser: Flow<UserInfo?> = dataStore.data.map { prefs ->
        prefs[Keys.SPOTIFY]?.let { decryptUser(it) }
    }

    override suspend fun saveSpotifyToken(token: ServiceToken, user: UserInfo?) {
        val stored = token.toStoredToken(user)
        saveBlob(Keys.SPOTIFY, encryptStored(stored))
    }

    override suspend fun saveRefreshedSpotifyToken(spDcCookie: String, refreshed: ServiceToken): Boolean {
        var written = false
        editSweepingAfterKeysetReset { prefs ->
            val current = prefs[Keys.SPOTIFY]?.let { runCatching { decryptStored(it) }.getOrNull() }
            current?.afterRefresh(spDcCookie, refreshed)?.let {
                prefs[Keys.SPOTIFY] = encryptStored(it)
                written = true
            }
        }
        return written
    }

    override suspend fun readSpotifySignIn(): StoredSpotifySignIn {
        val prefs = dataStore.data.first()
        return StoredSpotifySignIn(
            token = prefs[Keys.SPOTIFY]?.let { decryptToken(it) },
            account = prefs[Keys.SPOTIFY_ACCOUNT]?.let { decryptAccount(it) },
        )
    }

    override suspend fun saveSpotifyConnection(token: ServiceToken, user: UserInfo, account: SpotifyProfile?) {
        val tokenBlob = encryptStored(token.toStoredToken(user))
        val accountBlob = account?.let { encryptAccount(it) }
        editSweepingAfterKeysetReset { prefs ->
            prefs[Keys.SPOTIFY] = tokenBlob
            if (accountBlob != null) prefs[Keys.SPOTIFY_ACCOUNT] = accountBlob else prefs.remove(Keys.SPOTIFY_ACCOUNT)
        }
    }

    override suspend fun saveSpotifyAccountFor(spDcCookie: String, account: SpotifyProfile): Boolean {
        val accountBlob = encryptAccount(account)
        var written = false
        editSweepingAfterKeysetReset { prefs ->
            val current = prefs[Keys.SPOTIFY]?.let { decryptToken(it) }
            if (current != null && current.refreshToken == spDcCookie) {
                prefs[Keys.SPOTIFY_ACCOUNT] = accountBlob
                written = true
            }
        }
        return written
    }

    override suspend fun clearSpotify() {
        dataStore.edit {
            it.remove(Keys.SPOTIFY)
            it.remove(Keys.SPOTIFY_ACCOUNT)
        }
    }

    override suspend fun readSpotifyExtraSignIn(rowId: Long): StoredSpotifySignIn {
        val stored = dataStore.data.first()[spotifyExtraKey(rowId)]
            ?.let { runCatching { decryptStored(it) }.getOrNull() }
            ?.takeIf { it.refreshToken.isNotEmpty() }
            ?: return StoredSpotifySignIn(token = null, account = null)
        return StoredSpotifySignIn(
            token = ServiceToken(stored.accessToken, stored.refreshToken, stored.expiresAtEpoch, stored.scope),
            account = stored.userId.takeIf { it.isNotBlank() }
                ?.let { SpotifyProfile(userId = it, displayName = stored.displayName.ifBlank { it }) },
        )
    }

    override suspend fun saveSpotifyExtra(rowId: Long, token: ServiceToken, account: SpotifyProfile) {
        val user = UserInfo(id = account.userId, displayName = account.displayName)
        saveBlob(spotifyExtraKey(rowId), encryptStored(token.toStoredToken(user)))
    }

    override suspend fun saveRefreshedSpotifyExtraToken(rowId: Long, spDcCookie: String, refreshed: ServiceToken): Boolean {
        val key = spotifyExtraKey(rowId)
        var written = false
        editSweepingAfterKeysetReset { prefs ->
            val current = prefs[key]?.let { runCatching { decryptStored(it) }.getOrNull() }
            current?.afterRefresh(spDcCookie, refreshed)?.let {
                prefs[key] = encryptStored(it)
                written = true
            }
        }
        return written
    }

    override suspend fun clearSpotifyExtra(rowId: Long) {
        dataStore.edit { it.remove(spotifyExtraKey(rowId)) }
    }

    override suspend fun spotifyExtraRowIds(): Set<Long> =
        dataStore.data.first().asMap().keys
            .map { it.name }
            .filter { it.startsWith(SPOTIFY_EXTRA_PREFIX) }
            .mapNotNull { it.removePrefix(SPOTIFY_EXTRA_PREFIX).toLongOrNull() }
            .toSet()

    // ── YouTube Music ────────────────────────────────────────────────────

    override val youTubeToken: Flow<ServiceToken?> = dataStore.data.map { prefs ->
        prefs[Keys.YOUTUBE]?.let { decryptToken(it) }
    }

    override val youTubeUser: Flow<UserInfo?> = dataStore.data.map { prefs ->
        prefs[Keys.YOUTUBE]?.let { decryptUser(it) }
    }

    override suspend fun saveYouTubeToken(token: ServiceToken, user: UserInfo?) {
        val stored = token.toStoredToken(user)
        saveBlob(Keys.YOUTUBE, encryptStored(stored))
    }

    override suspend fun clearYouTube() {
        dataStore.edit { it.remove(Keys.YOUTUBE) }
        runCatching {
            YtCookieFiles.sweep(appPaths.noBackupFilesDir)
        }
    }

    // ── Discord ──────────────────────────────────────────────────────────

    override val discordToken: Flow<ServiceToken?> = dataStore.data.map { prefs ->
        prefs[Keys.DISCORD]?.let { decryptToken(it) }
    }

    override val discordUser: Flow<UserInfo?> = dataStore.data.map { prefs ->
        prefs[Keys.DISCORD]?.let { decryptUser(it) }
    }

    override suspend fun saveDiscordToken(token: ServiceToken, user: UserInfo?) {
        val stored = token.toStoredToken(user)
        saveBlob(Keys.DISCORD, encryptStored(stored))
    }

    override suspend fun clearDiscord() {
        dataStore.edit { it.remove(Keys.DISCORD) }
    }

    // ── Cloud Accounts ───────────────────────────────────────────────────

    override suspend fun getCloudToken(accountKey: String): ServiceToken? =
        dataStore.data.first()[cloudKey(accountKey)]?.let { decryptToken(it) }

    override suspend fun saveCloudToken(accountKey: String, token: ServiceToken) {
        saveBlob(cloudKey(accountKey), encryptStored(token.toStoredToken(null)))
    }

    override suspend fun clearCloudToken(accountKey: String) {
        dataStore.edit { it.remove(cloudKey(accountKey)) }
    }

    // ── SoundCloud ───────────────────────────────────────────────────────

    override val soundCloudSession: Flow<com.stash.core.auth.soundcloud.SoundCloudSession?> = dataStore.data.map { prefs ->
        prefs[Keys.SOUNDCLOUD]?.let { encrypted ->
            try {
                val bytes = encryption.decrypt(Base64.getDecoder().decode(encrypted))
                json.decodeFromString<com.stash.core.auth.soundcloud.SoundCloudSession>(String(bytes, Charsets.UTF_8))
            } catch (_: Exception) {
                null
            }
        }
    }

    override suspend fun saveSoundCloudSession(session: com.stash.core.auth.soundcloud.SoundCloudSession) {
        val bytes = json.encodeToString(com.stash.core.auth.soundcloud.SoundCloudSession.serializer(), session).toByteArray(Charsets.UTF_8)
        saveBlob(Keys.SOUNDCLOUD, Base64.getEncoder().encodeToString(encryption.encrypt(bytes)))
    }

    override suspend fun clearSoundCloud() {
        dataStore.edit { it.remove(Keys.SOUNDCLOUD) }
    }

    private fun cloudKey(accountKey: String): Preferences.Key<String> {
        require(accountKey.matches(CLOUD_ACCOUNT_KEY)) { "bad cloud account key" }
        return stringPreferencesKey(CLOUD_PREFIX + accountKey)
    }

    private fun spotifyExtraKey(rowId: Long): Preferences.Key<String> {
        require(rowId > 0) { "bad spotify extra rowId" }
        return stringPreferencesKey(SPOTIFY_EXTRA_PREFIX + rowId)
    }

    private suspend fun editSweepingAfterKeysetReset(
        block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit,
    ) {
        dataStore.edit { prefs ->
            if (encryption.consumeKeysetReset()) {
                prefs.remove(Keys.SPOTIFY)
                prefs.remove(Keys.SPOTIFY_ACCOUNT)
                prefs.remove(Keys.YOUTUBE)
                prefs.remove(Keys.DISCORD)
                prefs.asMap().keys.map { it.name }
                    .filter { it.startsWith(CLOUD_PREFIX) || it.startsWith(SPOTIFY_EXTRA_PREFIX) }
                    .forEach { prefs.remove(stringPreferencesKey(it)) }
            }
            block(prefs)
        }
    }

    private suspend fun saveBlob(key: Preferences.Key<String>, blob: String) {
        editSweepingAfterKeysetReset { prefs ->
            prefs[key] = blob
        }
    }

    // ── Encryption helpers ───────────────────────────────────────────────

    private fun encryptAccount(account: SpotifyProfile): String {
        val stored = StoredSpotifyAccount(account.userId, account.displayName)
        val plaintext = json.encodeToString(StoredSpotifyAccount.serializer(), stored).toByteArray(Charsets.UTF_8)
        return Base64.getEncoder().encodeToString(encryption.encrypt(plaintext))
    }

    private fun decryptAccount(encrypted: String): SpotifyProfile? = try {
        val bytes = Base64.getDecoder().decode(encrypted)
        val plaintext = encryption.decrypt(bytes)
        val stored = json.decodeFromString(StoredSpotifyAccount.serializer(), String(plaintext, Charsets.UTF_8))
        if (stored.userId.isBlank()) null
        else SpotifyProfile(stored.userId, stored.displayName.ifBlank { stored.userId })
    } catch (_: Exception) {
        null
    }

    private fun encryptStored(stored: StoredToken): String {
        val plaintext = json.encodeToString(StoredToken.serializer(), stored).toByteArray(Charsets.UTF_8)
        val encrypted = encryption.encrypt(plaintext)
        return Base64.getEncoder().encodeToString(encrypted)
    }

    private fun decryptToken(encrypted: String): ServiceToken? = try {
        val stored = decryptStored(encrypted)
        if (stored.refreshToken.isEmpty()) null
        else ServiceToken(stored.accessToken, stored.refreshToken, stored.expiresAtEpoch, stored.scope)
    } catch (_: Exception) {
        null
    }

    private fun decryptUser(encrypted: String): UserInfo? = try {
        val stored = decryptStored(encrypted)
        if (stored.userId.isEmpty()) null
        else UserInfo(stored.userId, stored.displayName, stored.imageUrl.ifEmpty { null })
    } catch (_: Exception) {
        null
    }

    private fun decryptStored(encrypted: String): StoredToken {
        val bytes = Base64.getDecoder().decode(encrypted)
        val plaintext = encryption.decrypt(bytes)
        return json.decodeFromString(StoredToken.serializer(), String(plaintext, Charsets.UTF_8))
    }

    private fun ServiceToken.toStoredToken(user: UserInfo?): StoredToken = StoredToken(
        accessToken = accessToken,
        refreshToken = refreshToken,
        expiresAtEpoch = expiresAtEpoch,
        scope = scope,
        userId = user?.id ?: "",
        displayName = user?.displayName ?: "",
        imageUrl = user?.imageUrl ?: "",
    )
}
