package com.stash.feature.nowplaying

import androidx.compose.runtime.Composable
import com.stash.core.media.tuning.TuningMonitor
import com.stash.core.model.TuningMath
import com.stash.core.model.tuning.SongTuning
import kotlin.math.abs

/**
 * What Tuning did to the song that's playing, for the line under Tuning's chips (true tuning, spec 2026-11-21
 * §3.3). Pure, so the rule is tested without a screen.
 */
sealed interface SongTuningLine {
    /** Nothing to say: standard pitch, and the song has no reading. */
    data object None : SongTuningLine

    /** At standard, a measured song: what it was recorded at. Nothing is shifted. */
    data class RecordedAt(val songHz: Double) : SongTuningLine

    /** Retuned: the song's own tuning, and how far it was moved to reach the reference ([cents], [lower]). */
    data class Shifted(val songHz: Double, val cents: Double, val lower: Boolean) : SongTuningLine

    /** Retuned, and the song already sits at the reference. */
    data class AlreadyThere(val hz: Float) : SongTuningLine

    /** Retuned, measured, nothing to read: shifted as a standard recording. */
    data object NoPitch : SongTuningLine

    /** Retuned, not measured yet: shifted as a standard recording. */
    data object NotMeasured : SongTuningLine

    companion object {
        /** A shift smaller than this isn't one worth naming: half a cent. */
        private const val SAME_CENTS = 0.5

        fun of(referenceHz: Float, song: SongTuning): SongTuningLine {
            if (!TuningMath.isRetuned(referenceHz)) {
                return if (song is SongTuning.Measured) RecordedAt(song.hz) else None
            }
            return when (song) {
                SongTuning.NotMeasured -> NotMeasured
                SongTuning.NoPitch -> NoPitch
                is SongTuning.Measured -> {
                    val shift = TuningMath.shiftCents(referenceHz, song.cents)
                    if (abs(shift) < SAME_CENTS) AlreadyThere(TuningMath.sanitize(referenceHz))
                    else Shifted(song.hz, abs(shift), lower = shift < 0)
                }
            }
        }
    }
}

/**
 * What the output measures as while a retuned song plays (spec §3.4): the pitch it landed on, and how far that is
 * from the reference.
 */
data class OutputTuningLine(val hz: Double, val offCents: Double) {
    /** Within the estimator's own error on real songs. */
    val onTarget: Boolean get() = abs(offCents) <= ON_TARGET_CENTS

    companion object {
        const val ON_TARGET_CENTS = 5.0

        /** Null at standard, before there is a reading, and for output with no steady pitch to read. */
        fun of(referenceHz: Float, reading: TuningMonitor.Reading?): OutputTuningLine? {
            if (reading == null || !reading.measured || !TuningMath.isRetuned(referenceHz)) return null
            val off = TuningMonitor.offCents(reading.cents, referenceHz)
            return OutputTuningLine(hz = TuningMath.sanitize(referenceHz) * Math.pow(2.0, off / 1200.0), offCents = off)
        }
    }
}

/** Tuning on the Playback speed action: "A432" while it isn't 440, else null. */
@Composable
internal fun tuningMark(hz: Float): String? =
    if (TuningMath.isRetuned(hz)) stringResource(NowPlayingR.string.np_tuning_action_mark, TuningMath.number(hz, tuningLocale())) else null

/** The speed sheet's Tuning heading: "Tuning · Standard" or "Tuning · A = 432 Hz". */
@Composable
internal fun tuningHeading(hz: Float): String =
    if (TuningMath.isRetuned(hz)) stringResource(NowPlayingR.string.np_tuning_heading_hz, TuningMath.number(hz, tuningLocale()))
    else stringResource(NowPlayingR.string.np_tuning_heading_standard)

/** What the custom tuning field's text asks for, in words, under the field. */
@Composable
internal fun tuningEntryLine(entry: TuningMath.Entry): String {
    val locale = tuningLocale()
    return when (entry) {
        TuningMath.Entry.Empty -> stringResource(
            NowPlayingR.string.np_tuning_exact_range,
            TuningMath.plain(TuningMath.MIN_HZ.toDouble(), locale),
            TuningMath.plain(TuningMath.MAX_HZ.toDouble(), locale),
        )
        TuningMath.Entry.Invalid -> stringResource(
            NowPlayingR.string.np_tuning_exact_invalid,
            TuningMath.plain(432.0, locale),
            TuningMath.plain(431.5, locale),
        )
        is TuningMath.Entry.Value -> when {
            entry.clamped && entry.hz == TuningMath.MIN_HZ ->
                stringResource(NowPlayingR.string.np_tuning_exact_lowest, TuningMath.number(entry.hz, locale))
            entry.clamped -> stringResource(NowPlayingR.string.np_tuning_exact_highest, TuningMath.number(entry.hz, locale))
            !TuningMath.isRetuned(entry.hz) -> stringResource(NowPlayingR.string.np_tuning_cents_standard)
            TuningMath.isLower(entry.hz) ->
                stringResource(NowPlayingR.string.np_tuning_cents_lower, TuningMath.centsMagnitude(entry.hz, locale))
            else -> stringResource(NowPlayingR.string.np_tuning_cents_higher, TuningMath.centsMagnitude(entry.hz, locale))
        }
    }
}

/** The line about the playing song under Tuning's chips, or null when there's nothing to say. */
@Composable
internal fun songTuningText(line: SongTuningLine): String? {
    val locale = tuningLocale()
    return when (line) {
        SongTuningLine.None -> null
        is SongTuningLine.RecordedAt -> stringResource(NowPlayingR.string.np_tuning_song_recorded, TuningMath.plain(line.songHz, locale))
        is SongTuningLine.Shifted -> stringResource(
            if (line.lower) NowPlayingR.string.np_tuning_song_lower else NowPlayingR.string.np_tuning_song_higher,
            TuningMath.plain(line.songHz, locale),
            TuningMath.plain(line.cents, locale),
        )
        is SongTuningLine.AlreadyThere -> stringResource(NowPlayingR.string.np_tuning_song_already, TuningMath.number(line.hz, locale))
        SongTuningLine.NoPitch -> stringResource(NowPlayingR.string.np_tuning_song_no_pitch)
        SongTuningLine.NotMeasured -> stringResource(NowPlayingR.string.np_tuning_song_not_measured)
    }
}

/** What the output measures as, under the song's line. */
@Composable
internal fun outputTuningText(line: OutputTuningLine): String {
    val locale = tuningLocale()
    return if (line.onTarget) stringResource(NowPlayingR.string.np_tuning_output_on, TuningMath.plain(line.hz, locale))
    else stringResource(NowPlayingR.string.np_tuning_output_off, TuningMath.plain(line.hz, locale), TuningMath.plain(abs(line.offCents), locale))
}
