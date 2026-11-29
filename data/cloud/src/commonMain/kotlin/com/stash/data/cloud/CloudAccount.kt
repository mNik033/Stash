package com.stash.data.cloud

import com.stash.core.model.CloudProvider

/** A connected account as Settings shows it. */
data class CloudAccount(
    val id: Long,
    val provider: CloudProvider,
    val displayName: String,
    val email: String?,
    val connectedAt: Long,
) {
    /** What tells this account apart from another of the same provider: its email, when it has one. */
    val label: String get() = email?.takeIf { it.isNotBlank() } ?: displayName
}
