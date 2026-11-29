package com.stash.data.cloud.auth

data class PendingCloudAuth(
    val providerId: String?,
    val state: String?,
    val verifier: String?,
    val startedAt: Long,
)

/**
 * Persistence for a single in-flight PKCE sign-in attempt (provider, state, verifier, timestamp).
 * Survives process death on Android (SharedPreferences) and uses a local properties file on Desktop.
 */
interface CloudPendingAuthStore {
    fun save(providerId: String, state: String, verifier: String, startedAt: Long)
    fun load(): PendingCloudAuth
    fun clear()
}
