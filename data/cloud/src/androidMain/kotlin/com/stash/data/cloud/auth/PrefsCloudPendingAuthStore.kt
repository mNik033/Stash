package com.stash.data.cloud.auth

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PrefsCloudPendingAuthStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : CloudPendingAuthStore {
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    override fun save(providerId: String, state: String, verifier: String, startedAt: Long) {
        prefs.edit()
            .putString(KEY_PROVIDER, providerId)
            .putString(KEY_STATE, state)
            .putString(KEY_VERIFIER, verifier)
            .putLong(KEY_STARTED, startedAt)
            .apply()
    }

    override fun load(): PendingCloudAuth = PendingCloudAuth(
        providerId = prefs.getString(KEY_PROVIDER, null),
        state = prefs.getString(KEY_STATE, null),
        verifier = prefs.getString(KEY_VERIFIER, null),
        startedAt = prefs.getLong(KEY_STARTED, 0L),
    )

    override fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val PREFS = "cloud_auth_pending"
        const val KEY_PROVIDER = "provider"
        const val KEY_STATE = "state"
        const val KEY_VERIFIER = "verifier"
        const val KEY_STARTED = "started"
    }
}
