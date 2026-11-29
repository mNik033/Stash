package com.stash.feature.settings.components

import com.stash.core.auth.model.AuthState

/** How an [AccountConnectionCard]'s status line is coloured. */
enum class AccountStatusTone { CONNECTED, EXPIRED, ERROR, NEUTRAL }

/** The status line under an account's name, and which action leads. */
internal data class AccountStatus(
    val text: String,
    val tone: AccountStatusTone,
    /** True when the card leads with Reconnect (Disconnect stays, secondary). */
    val offerReconnect: Boolean = false,
)

/** Platform-neutral version of [accountStatus] for KMP callers without Android Resources. */
internal fun accountStatus(authState: AuthState, expired: Boolean): AccountStatus = when (authState) {
    is AuthState.Connected -> {
        val name = authState.user.displayName
        if (expired) {
            AccountStatus(
                text = if (name.isBlank()) "Session expired" else "Session expired ($name)",
                tone = AccountStatusTone.EXPIRED,
                offerReconnect = true,
            )
        } else {
            AccountStatus("Connected as $name", AccountStatusTone.CONNECTED)
        }
    }
    is AuthState.Connecting -> AccountStatus("Connecting…", AccountStatusTone.NEUTRAL)
    is AuthState.Error -> AccountStatus(authState.message, AccountStatusTone.ERROR)
    AuthState.NotConnected -> AccountStatus("Not connected", AccountStatusTone.NEUTRAL)
}
