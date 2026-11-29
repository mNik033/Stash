package com.stash.feature.community

import com.stash.core.model.community.CommunityPost

internal object CommunityStrings {
    const val TITLE = "Community"
    const val SEE_ALL = "See all"
    const val BACK = "Back"
    const val POST = "Post"

    const val SEGMENT_TOP = "Top this week"
    const val SEGMENT_TOP_ALL = "Top"
    const val SEGMENT_NEW = "New"
    const val SEGMENT_MINE = "Your posts"

    const val HERO_EYEBROW = "#1 this week"
    const val HERO_EYEBROW_ALL = "#1"

    const val SHARE_CARD_TITLE = "Share yours"
    const val SHARE_CARD_BODY = "A song or playlist"

    const val KIND_PLAYLIST = "Playlist"
    const val KIND_MIX = "Mix"
    const val KIND_SONG = "Song"

    fun songs(count: Int): String = if (count == 1) "1 song" else "$count songs"

    const val AGE_JUST_NOW = "just now"
    fun ageMinutesShort(n: Int): String = "${n}m"
    fun ageHoursShort(n: Int): String = "${n}h"
    fun ageDaysShort(n: Int): String = "${n}d"
    fun ageMinutes(n: Int): String = if (n == 1) "1 minute ago" else "$n minutes ago"
    fun ageHours(n: Int): String = if (n == 1) "1 hour ago" else "$n hours ago"
    fun ageDays(n: Int): String = if (n == 1) "1 day ago" else "$n days ago"

    fun leavesIn(days: Int): String = if (days == 1) "Leaves in 1 day" else "Leaves in $days days"
    const val LEAVES_TODAY = "Leaves today"
    const val HIDDEN = "Hidden by votes"
    const val YOU = "YOU"

    const val VOTE_UP = "Vote up"
    const val VOTE_DOWN = "Vote down"
    fun votes(count: Int): String = if (count == 1) "1 vote" else "$count votes"
    const val LISTEN_FIRST = "Listen first"
    const val LISTEN_FIRST_NOTE = "Play it for 30 seconds to vote."
    const val VOTE_TRY_AGAIN = "Couldn't vote right now. Try again."

    const val PLAY_ALL = "Play all"
    const val SHUFFLE = "Shuffle"

    const val EMPTY_TITLE = "Nothing posted this week yet"
    const val EMPTY_BODY = "Share a song or playlist you love."
    const val EMPTY_ACTION = "Be the first"
    const val NEW_EMPTY_TITLE = "Nothing new yet"
    const val MINE_EMPTY_TITLE = "You have no posts up"
    const val MINE_EMPTY_BODY = "A post stays up for 30 days."
    const val MINE_EMPTY_ACTION = "Share something"
    const val ERROR_TITLE = "Couldn't load Community"
    const val ERROR_BODY = "Check your connection and try again."
    const val RETRY = "Retry"

    const val POST_GONE = "This post is no longer available"
    const val MORE_OPTIONS = "More options"
    const val TAKE_DOWN_MENU = "Take down my post"
    const val TAKE_DOWN_TITLE = "Take down this post?"
    const val TAKE_DOWN_BODY = "It leaves Community for everyone."
    const val TAKE_DOWN_BODY_TODAY = "It leaves Community for everyone. It still counts toward today's two posts."
    const val TAKE_DOWN = "Take down"
    const val CANCEL = "Cancel"
    const val TAKEN_DOWN = "Post taken down"
    const val POSTED = "Posted to Community"
    fun postedBy(name: String, age: String): String = "Posted by $name · $age"
    const val PLAY = "Play"
    const val LIKE = "Like"
    const val LIKED = "Liked"
    const val SAVE_COPY = "Save a copy"
    fun asPosted(name: String): String = "As posted. $name's later changes don't show here."
    const val MORE_FROM = "More from Community"

    fun lengthMinutes(m: Int): String = "$m min"
    fun lengthHours(h: Int): String = "$h h"
    fun lengthHoursMinutes(h: Int, m: Int): String = "$h h $m min"

    fun kindText(kind: String): String = when (kind) {
        "mix" -> KIND_MIX
        "song" -> KIND_SONG
        else -> KIND_PLAYLIST
    }

    fun segmentLabel(segment: Segment, topThisWeek: Boolean = true): String = when (segment) {
        Segment.TOP -> if (topThisWeek) SEGMENT_TOP else SEGMENT_TOP_ALL
        Segment.NEW -> SEGMENT_NEW
        Segment.MINE -> SEGMENT_MINE
    }

    fun ageText(age: Age, long: Boolean = false): String = when (age) {
        Age.JustNow -> AGE_JUST_NOW
        is Age.Minutes -> if (long) ageMinutes(age.n) else ageMinutesShort(age.n)
        is Age.Hours -> if (long) ageHours(age.n) else ageHoursShort(age.n)
        is Age.Days -> if (long) ageDays(age.n) else ageDaysShort(age.n)
    }

    fun postFacts(post: CommunityPost): String {
        val what = if (post.kind == "song") post.artist.orEmpty() else songs(post.count)
        return listOf(kindText(post.kind), what).filter { it.isNotBlank() }.joinToString(SEP)
    }

    fun postLength(minutes: Long): String? = when {
        minutes <= 0 -> null
        minutes < 60 -> lengthMinutes(minutes.toInt())
        minutes % 60 == 0L -> lengthHours((minutes / 60).toInt())
        else -> lengthHoursMinutes((minutes / 60).toInt(), (minutes % 60).toInt())
    }

    fun postHeadline(post: CommunityPost): String {
        if (post.kind == "song") return post.track?.artist ?: post.artist.orEmpty()
        return listOfNotNull(postFacts(post), postLength(post.lengthMinutes())).joinToString(SEP)
    }

    fun posterLine(post: CommunityPost, now: Long, ownList: Boolean = false, long: Boolean = false): String {
        val left = daysLeft(post.expiresAt, now)
        val leaves = when {
            !ownList || left == null -> null
            left == 0 -> LEAVES_TODAY
            else -> leavesIn(left)
        }
        return listOfNotNull(post.name.takeUnless { post.mine }, ageText(ageOf(post.createdAt, now), long), leaves).joinToString(SEP)
    }
}
