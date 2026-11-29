package com.stash.core.data.lastfm.recap

import com.stash.core.data.lastfm.LastFmSession
import com.stash.core.data.lastfm.LastFmSessionPreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A Last.fm username to point the Last.fm recap at for testing, set from adb. DEBUG BUILDS ONLY:
 * the app module binds [None] in release builds (see LastFmRecapDebugModule), so a release build
 * never reads a value even if one were somehow written.
 */
interface LastFmRecapDebugUser {
    val username: Flow<String?>

    /** Release builds and Desktop: no override. */
    object None : LastFmRecapDebugUser {
        override val username: Flow<String?> = flowOf(null)
    }
}

/**
 * Whose history a Last.fm recap reads. [sessionKey] is the connected account's own session key,
 * set only when [name] IS that account (never for the debug test user), so a profile that hides
 * its listening can still read itself with a signed request.
 */
data class LastFmRecapUser(val name: String, val sessionKey: String?) {
    override fun toString(): String = "LastFmRecapUser($name, session=${sessionKey != null})"
}

/**
 * Whose Last.fm history the Last.fm recap reads: the connected account (Settings -> Last.fm), or
 * in a debug build the adb-set test username when there is one. Null = not connected: no Last.fm
 * recap is offered. Reads are unsigned (public profiles); only a private profile reading itself
 * signs with its own session key.
 */
@Singleton
class LastFmRecapAccount internal constructor(
    session: Flow<LastFmSession?>,
    debugUser: LastFmRecapDebugUser,
) {
    @Inject
    constructor(session: LastFmSessionPreference, debugUser: LastFmRecapDebugUser) :
        this(session.session, debugUser)

    val user: Flow<LastFmRecapUser?> =
        combine(session, debugUser.username) { connected, debug ->
            when {
                debug != null -> LastFmRecapUser(debug, sessionKey = null)
                connected != null && connected.username.isNotBlank() -> LastFmRecapUser(connected.username, connected.sessionKey)
                else -> null
            }
        }.distinctUntilChanged()

    val username: Flow<String?> = user.map { it?.name }.distinctUntilChanged()
}
