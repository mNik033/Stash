package com.stash.feature.nowplaying.listen

import android.content.res.Resources
import com.stash.core.media.listen.SessionEvent
import com.stash.feature.nowplaying.R

internal fun eventText(e: SessionEvent, myId: String?, res: Resources): String {
    val who = e.name ?: res.getString(R.string.listen_someone)
    val song = e.song ?: res.getString(R.string.listen_a_song)
    return when (e.kind) {
        SessionEvent.Kind.JOINED -> "$who joined"
        SessionEvent.Kind.LEFT -> "$who left"
        SessionEvent.Kind.SKIPPED -> "$who skipped"
        SessionEvent.Kind.WENT_BACK -> "$who went back"
        SessionEvent.Kind.PAUSED -> "$who paused"
        SessionEvent.Kind.RESUMED -> "$who resumed"
        SessionEvent.Kind.HOSTING -> if (e.memberId == myId) "You're hosting now" else "$who is hosting now"
        SessionEvent.Kind.ADDED ->
            if (e.count <= 1 && e.song != null) res.getString(R.string.listen_added_song, who, e.song)
            else res.getQuantityString(R.plurals.listen_added_songs, e.count, who, e.count)
        SessionEvent.Kind.SKIPPED_UNAVAILABLE ->
            if (e.memberId == myId) res.getString(R.string.listen_skipped_unavailable_you, song)
            else res.getString(R.string.listen_skipped_unavailable, song, who)
    }
}
