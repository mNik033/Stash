package com.stash.feature.listening

/**
 * Shared UI strings and English pluralization rules for `:feature:listening`.
 */
internal object ListeningStrings {
    const val TITLE = "Your listening"
    const val OPEN = "Open Your listening"
    const val WEEK_EYEBROW = "Last 7 days"
    const val ABOUT = "about"
    const val WEEK_NOTHING = "Nothing in the last 7 days"

    const val DOOR_TOP = "Top songs"
    const val DOOR_TOP_RANGE = "30 days"
    const val DOOR_TOP_NONE = "Nothing in 30 days"
    const val DOOR_TOP_NONE_SPOKEN = "Top songs, last 30 days. Nothing yet."
    const val DOOR_HISTORY = "History"
    const val HISTORY_PAUSED = "Paused"

    fun weekSpoken(time: String, stats: String): String =
        "Last 7 days, $time listened. $stats. Opens your listening."

    fun statPlays(count: Int): String = if (count == 1) "play" else "plays"
    fun statSongs(count: Int): String = if (count == 1) "song" else "songs"
    fun statArtists(count: Int): String = if (count == 1) "artist" else "artists"
    fun statStreak(count: Int): String = if (count == 1) "day streak" else "days streak"

    /** Uses U+2011 non-breaking hyphen so "4‑" never breaks across lines. */
    fun weekStreak(formattedCount: String): String = "$formattedCount\u2011day streak"

    fun doorTopSpoken(title: String): String = "Top songs, last 30 days. Number 1: $title."
    fun historyToday(count: Int): String = if (count == 1) "$count play today" else "$count plays today"
    fun historyLastPlayed(ago: String): String = "Last played $ago"
    fun doorHistorySpoken(line: String): String = "History, $line."
}
