package com.stash.core.data.community

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.stash.core.auth.crypto.EncryptionManager
import com.stash.core.auth.crypto.NoOpEncryptionManager
import com.stash.core.auth.crypto.decryptString
import com.stash.core.auth.crypto.encryptString
import com.stash.core.common.Log
import java.io.IOException
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

private const val TAG = "CommunityKey"

/** 32 random bytes as base64url, 43 characters: the format the Worker's `validEditKey` accepts. */
internal fun newCommunityKey(): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(SecureRandom()::nextBytes))

/**
 * This device's Community key (spec 2026-09-26 §2 Identity); the Worker keeps only its SHA-256. Made on the
 * first post or vote. Reads send it only once it exists, so just reading never makes one.
 *
 * Encrypted at rest using [EncryptionManager].
 */
@Singleton
class CommunityKeyStore internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val encryption: EncryptionManager,
) {
    @Inject
    constructor(
        provider: CommunityDataStoreProvider,
        encryption: EncryptionManager,
    ) : this(provider.dataStore, encryption)

    /** Secondary constructor for testing. */
    constructor(provider: CommunityDataStoreProvider) : this(provider.dataStore, NoOpEncryptionManager)

    private val keyPref = stringPreferencesKey("community_key")

    suspend fun existingKey(): String? =
        try {
            dataStore.data.first()[keyPref]?.let { encryption.decryptString(it) }
        } catch (e: IOException) {
            null
        }

    /** The key, made and saved first when there is none. DataStore runs edits one at a time, so concurrent first uses agree. */
    suspend fun key(): String = existingKey() ?: newCommunityKey().let { k ->
        try {
            val encrypted = encryption.encryptString(k)
            dataStore.edit { if (it[keyPref] == null) it[keyPref] = encrypted }[keyPref]
                ?.let { encryption.decryptString(it) } ?: k
        } catch (e: IOException) {
            Log.w(TAG, "community key not saved", e)
            k
        }
    }
}
