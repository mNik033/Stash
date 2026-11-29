package com.stash.feature.settings.components

import android.content.res.Resources
import com.stash.core.auth.model.AuthState
import com.stash.feature.settings.R

/**
 * What an account card says about [authState]. [expired] is the last sync's
 * probe verdict for this source: the credential is still stored (so the auth
 * state reads Connected) but the service rejected it. "Connected as X" with
 * only a red Disconnect was the wrong thing to show then: the listener's next
 * step is to sign in again, so the card says so and leads with Reconnect.
 *
 * The flag only counts while Connected. A stale flag on a source that has
 * since been disconnected (or is mid sign-in) must not override what the card
 * otherwise shows.
 */
internal fun accountStatus(authState: AuthState, expired: Boolean, res: Resources): AccountStatus = when (authState) {
    is AuthState.Connected -> {
        val name = authState.user.displayName
        if (expired) {
            AccountStatus(
                text = if (name.isBlank()) {
                    res.getString(R.string.settings_account_session_expired)
                } else {
                    res.getString(R.string.settings_account_session_expired_for, name)
                },
                tone = AccountStatusTone.EXPIRED,
                offerReconnect = true,
            )
        } else {
            AccountStatus(res.getString(R.string.settings_connected_as, name), AccountStatusTone.CONNECTED)
        }
    }
    is AuthState.Connecting -> AccountStatus(res.getString(R.string.settings_account_connecting), AccountStatusTone.NEUTRAL)
    is AuthState.Error -> AccountStatus(authState.message, AccountStatusTone.ERROR)
    AuthState.NotConnected -> AccountStatus(res.getString(R.string.settings_account_not_connected), AccountStatusTone.NEUTRAL)
}
