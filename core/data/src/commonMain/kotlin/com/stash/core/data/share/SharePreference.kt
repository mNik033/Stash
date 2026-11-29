package com.stash.core.data.share

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** The optional display name on shared mixes (spec §5), remembered between shares, plus Listen Together / Sessions prefs. */
interface SharePreference {
    val guestsAdd: Flow<Boolean> get() = flowOf(true)
    suspend fun guestsAddNow(): Boolean = true
    suspend fun setGuestsAdd(on: Boolean) = Unit

    val autoAccept: Flow<Boolean> get() = flowOf(false)
    suspend fun autoAcceptNow(): Boolean = false
    suspend fun setAutoAccept(on: Boolean) = Unit

    suspend fun tuneInNameSeen(): Boolean = true
    suspend fun setTuneInNameSeen() = Unit

    suspend fun displayName(): String?
    suspend fun setDisplayName(name: String?)
}
