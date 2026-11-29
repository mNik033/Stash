@file:JvmName("ListenTogetherControllerAndroidKt")

package com.stash.core.media.listen

import android.content.Context
import android.content.Intent
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import com.stash.core.media.service.StashPlaybackService
import com.stash.core.model.listen.ServerMessage
import com.stash.core.model.listen.SongStats
import com.stash.core.model.listen.SessionInfo
import com.stash.core.model.share.SharedTrack
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

fun ListenTogetherController(context: Context): AndroidListenTogetherController = AndroidListenTogetherController(context)

/**
 * The one door between the UI and the Listen Together engine (spec §5). A singleton, so the UI,
 * PlayerRepositoryImpl and StashPlaybackService share it. The session inside the service reads
 * [commands] and publishes [state]. [active] gates everything else that reacts to the player.
 */
@Singleton
class AndroidListenTogetherController @Inject constructor(@ApplicationContext private val context: Context) : ListenTogetherController {
    private val _active = MutableStateFlow(false)
    /** True from the moment a session starts until it ends (spec §4 "One session-active flag"). */
    override val active: StateFlow<Boolean> = _active.asStateFlow()

    private val _sessionEnds = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Fires once each time a session ends; PlayerRepositoryImpl puts the user's queue back on it. */
    override val sessionEnds: SharedFlow<Unit> = _sessionEnds.asSharedFlow()

    private val _state = MutableStateFlow<ListenTogetherState>(ListenTogetherState.Idle)
    override val state: StateFlow<ListenTogetherState> = _state.asStateFlow()

    private val _reactions = MutableSharedFlow<ServerMessage.Reaction>(extraBufferCapacity = 16)
    override val reactions: SharedFlow<ServerMessage.Reaction> = _reactions.asSharedFlow()

    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 8)
    /** Named room events for the Now Playing notice; never replayed. */
    override val events: SharedFlow<SessionEvent> = _events.asSharedFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** One-line notices for a toast: "Session ended", "This session is full", … */
    override val messages: SharedFlow<String> = _messages.asSharedFlow()

    /** Read by the session in the playback service; commands queue up until it is running. */
    internal val commands = Channel<ListenTogetherController.Command>(Channel.UNLIMITED)

    @Volatile internal var serviceAttached = false

    /**
     * Whether Stash is on this phone's screen, from the app's own lifecycle. A session's host says it to the room
     * ("Maya is in the booth" / "Maya is away"), when it changes and after every reconnect.
     */
    @Volatile override var inBooth: Boolean = true
        private set

    /** The app came to the screen ([on]) or left it. Outside a room this only remembers: it never starts the service. */
    override fun setInBooth(on: Boolean) {
        if (inBooth == on) return
        inBooth = on
        if (_active.value) commands.trySend(ListenTogetherController.Command.PresenceChanged)
    }

    /**
     * The person chose to leave the room they're in (rather than it ending around them): what the recap recorder
     * reads to tell the two apart. Set by [send], cleared by the recorder.
     */
    @Volatile override var userLeft: Boolean = false

    override fun send(command: ListenTogetherController.Command) {
        if (command == ListenTogetherController.Command.Leave) userLeft = true
        commands.trySend(command)
        // The session lives in the playback service, which stops itself after 5 idle minutes.
        // The user is looking at the app when they tap Start or Join, so a plain start is allowed.
        if (!serviceAttached) runCatching { context.startService(Intent(context, StashPlaybackService::class.java)) }
    }

    override fun rejoin() = send(ListenTogetherController.Command.Rejoin)

    /**
     * True from a session's end until PlayerRepositoryImpl has put the user's queue back ([sessionEnds]).
     * Until then the player may still hold the session's song, so the repository saves nothing.
     * ponytail: relies on PlayerRepositoryImpl (a singleton the UI creates before any session can start)
     * already collecting [sessionEnds]; an emit with no collector would leave this set until the process dies.
     */
    @Volatile override var restorePending: Boolean = false

    /**
     * [restore] = false is the service shutting down: end quietly, with no [sessionEnds]. A restore then
     * would drive the dying service's player; the next launch's cold-start restore brings the queue back.
     */
    internal fun setActive(on: Boolean, restore: Boolean = true) {
        val was = _active.value
        val ending = was && !on && restore
        if (ending) restorePending = true // before `active` drops, so the save gate never opens in between
        _active.value = on
        if (ending) _sessionEnds.tryEmit(Unit)
    }

    internal fun publish(state: ListenTogetherState) { _state.value = state }
    internal fun reaction(reaction: ServerMessage.Reaction) { _reactions.tryEmit(reaction) }

    private val _deckOuts = MutableSharedFlow<ServerMessage.DeckOut>(extraBufferCapacity = 8)

    /** DJs the room took off the decks (skipped twice), for the feed. */
    override val deckOuts: SharedFlow<ServerMessage.DeckOut> = _deckOuts.asSharedFlow()
    internal fun deckOut(out: ServerMessage.DeckOut) { _deckOuts.tryEmit(out) }

    private val _said = MutableSharedFlow<ServerMessage.Said>(extraBufferCapacity = 16)

    /** Quick phrases as they're said in the session, for its feed. */
    override val said: SharedFlow<ServerMessage.Said> = _said.asSharedFlow()
    internal fun said(said: ServerMessage.Said) { _said.tryEmit(said) }
    internal fun message(text: String) { _messages.tryEmit(text) }
    internal fun message(@StringRes id: Int, vararg args: Any) = message(text(id, *args))
    internal fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)
    internal fun quantityMessage(@PluralsRes id: Int, count: Int, vararg args: Any) =
        message(context.resources.getQuantityString(id, count, *args))
    internal fun event(event: SessionEvent) { _events.tryEmit(event) }
}
