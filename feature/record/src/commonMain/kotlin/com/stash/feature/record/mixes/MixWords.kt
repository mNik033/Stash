package com.stash.feature.record.mixes

import com.stash.feature.record.card.RecordCard
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The words of the history mixes (stash-player `src/lib/spotify/mixes.ts`, `src/lib/ui/spotify/mix.ts` `card`, `aboutLength`,
 * `years.ts`): titles, lines, lengths and the Mixes tab's cards.
 */
interface MixWords {
    /** years.ts `monthYear`: "June 2022", in UTC. */
    fun monthYear(t: Long): String

    /** An era across years: "June 2022 – March 2023". */
    fun span(a: String, b: String): String
    fun early(year: Int): String
    fun mid(year: Int): String
    fun late(year: Int): String

    /** "Radiohead · Late 2016". */
    fun dot(a: String, b: String): String

    /** andList's last join, "A & B", and the comma before it. */
    fun and(a: String, b: String): String
    val comma: String

    val constantsTitle: String
    val constantsSub: String
    val lostTitle: String
    val lostSub: String
    val repeatTitle: String
    val repeatSub: String
    val startedTitle: String
    val startedSub: String
    fun year(year: Int): String
    fun yearSoFar(year: Int): String
    fun artistTitle(name: String): String
    fun artistSub(since: Int): String
    val weekTitle: String

    /** [month0] 0..11, [day] of the month (UTC). */
    fun weekOneYear(month0: Int, day: Int, year: Int): String
    fun weekYears(month0: Int, day: Int, years: Int): String

    /** aboutLength: "about 45 min", "about 2 hr 50 min", "about 3 hr". */
    fun about(minutes: Int): String

    /** format.ts `songs`: "1 song", "12 songs". */
    fun songs(n: Int): String

    // ── the Mixes tab's cards (mix.ts `card`) ──
    fun cardWith(list: String): String
    fun cardShare(percent: Int): String
    val cardConstants: String
    fun cardUpToYears(sub: String, years: Int): String
    val cardRepeat: String
    fun cardObsession(title: String, plays: Int, monthYear: String): String
    val cardWeek: String
    val cardYearNow: String
    val cardYear: String
    fun cardHours(hours: Long): String
    val cardStarted: String
    fun cardFromTo(a: String, aYear: Int, b: String, bYear: Int): String
    val cardLost: String

    /** A year as a card's big words ("2019"). */
    fun number(n: Int): String

    // ── the rest of the Mixes tab ──
    fun artistLine(listenedMs: Long, plays: Int): String
    fun lostLine(songs: Int): String
    val fromRecord: String
}

/** Pure-Kotlin English [MixWords] used on Desktop and in JVM unit tests. */
object EnglishMixWords : MixWords {
    private val locale = Locale.US
    private val monthYearFmt = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
    private val monthDayFmt = DateTimeFormatter.ofPattern("MMMM d", locale)

    override fun monthYear(t: Long): String = monthYearFmt.format(Instant.ofEpochMilli(t).atZone(ZoneOffset.UTC))
    override fun span(a: String, b: String): String = "$a – $b"
    override fun early(year: Int): String = "Early $year"
    override fun mid(year: Int): String = "Mid-$year"
    override fun late(year: Int): String = "Late $year"
    override fun dot(a: String, b: String): String = "$a · $b"
    override fun and(a: String, b: String): String = "$a & $b"
    override val comma: String = ", "

    override val constantsTitle: String = "Your constants"
    override val constantsSub: String = "Songs you keep coming back to"
    override val lostTitle: String = "Rediscover"
    override val lostSub: String = "Loved once, not played in a year"
    override val repeatTitle: String = "On repeat"
    override val repeatSub: String = "Songs you played over and over"
    override val startedTitle: String = "Where it started"
    override val startedSub: String = "Your earliest favorites"
    override fun year(year: Int): String = "$year"
    override fun yearSoFar(year: Int): String = "$year so far"
    override fun artistTitle(name: String): String = name
    override fun artistSub(since: Int): String = "With you since $since"
    override val weekTitle: String = "This week, years ago"

    private fun monthDay(month0: Int, day: Int): String = monthDayFmt.format(LocalDate.of(2000, month0 + 1, day))
    override fun weekOneYear(month0: Int, day: Int, year: Int): String = "Around ${monthDay(month0, day)} in $year"
    override fun weekYears(month0: Int, day: Int, years: Int): String =
        if (years == 1) "Around ${monthDay(month0, day)} across 1 year" else "Around ${monthDay(month0, day)} across $years years"

    override fun about(minutes: Int): String = when {
        minutes < 60 -> "about $minutes min"
        minutes % 60 == 0 -> "about ${minutes / 60} hr"
        else -> "about ${minutes / 60} hr ${minutes % 60} min"
    }

    override fun songs(n: Int): String = if (n == 1) "1 song" else "$n songs"
    override fun cardWith(list: String): String = "With $list"
    override fun cardShare(percent: Int): String = "$percent% of your listening"
    override val cardConstants: String = "Year after year"
    override fun cardUpToYears(sub: String, years: Int): String =
        if (years == 1) "$sub · 1 year" else "$sub · up to $years years"
    override val cardRepeat: String = "Played on repeat"
    override fun cardObsession(title: String, plays: Int, monthYear: String): String =
        "$title · $plays plays in $monthYear"
    override val cardWeek: String = "Time capsule"
    override val cardYearNow: String = "This year"
    override val cardYear: String = "Year in music"
    override fun cardHours(hours: Long): String =
        if (hours == 1L) "1 hour" else "${RecordCard.count(hours, locale)} hours"
    override val cardStarted: String = "Early days"
    override fun cardFromTo(a: String, aYear: Int, b: String, bYear: Int): String = "$a ($aYear) to $b ($bYear)"
    override val cardLost: String = "Rediscover"
    override fun number(n: Int): String = n.toString()

    override fun artistLine(listenedMs: Long, plays: Int): String {
        val hours = HistoryMixes.hours(listenedMs)
        val hStr = if (hours == 1L) "1 hour" else "${RecordCard.count(hours, locale)} hours"
        val pStr = if (plays == 1) "1 play" else "${RecordCard.count(plays.toLong(), locale)} plays"
        return "$hStr · $pStr"
    }

    override fun lostLine(songs: Int): String =
        if (songs == 1) "1 song you loved and haven’t played in a year." else "$songs songs you loved and haven’t played in a year."

    override val fromRecord: String = "Your record"
}
