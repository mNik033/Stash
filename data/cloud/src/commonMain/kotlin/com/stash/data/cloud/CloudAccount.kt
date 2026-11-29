package com.stash.data.cloud

import com.stash.core.model.CloudProvider

/** A connected account as Settings shows it. */
data class CloudAccount(
    val id: Long,
    val provider: CloudProvider,
    val displayName: String,
    val email: String?,
    val connectedAt: Long,
)
