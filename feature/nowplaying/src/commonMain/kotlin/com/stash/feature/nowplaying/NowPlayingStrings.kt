package com.stash.feature.nowplaying

import androidx.compose.runtime.Composable

internal class StringRes(val value: String) {
    fun format(vararg args: Any): String = runCatching { value.format(*args) }.getOrDefault(value)
}

internal class PluralRes(val one: String, val other: String) {
    fun format(count: Int, vararg args: Any): String {
        val pattern = if (count == 1) one else other
        return runCatching { pattern.format(*args) }.getOrDefault(pattern)
    }
}

@Composable
internal fun stringResource(id: StringRes): String = id.value

@Composable
internal fun stringResource(id: StringRes, vararg args: Any): String = id.format(*args)

@Composable
internal fun pluralStringResource(id: PluralRes, count: Int, vararg args: Any): String = id.format(count, *args)

internal object NowPlayingR {
    object string {
        val play_on_title = StringRes("Play on")
        val play_on_button = StringRes("Play on")
        val play_on_button_playing = StringRes("Playing on %s")
        val play_on_this_phone = StringRes("This phone")
        val play_on_browsers = StringRes("Browsers")
        val play_on_browser_unavailable = StringRes("Browser unavailable")
        val play_on_browser_volume = StringRes("Browser volume")
        val play_on_browser_note = StringRes("Volume is controlled in this browser")
        val play_on_speakers = StringRes("Speakers")
        val play_on_browser_ready = StringRes("Ready")
        val play_on_browser_playing = StringRes("Playing %s")
        val play_on_browser_needs_click = StringRes("Click the Stash tab once first")
        val play_on_browser_reload = StringRes("Reload the Stash tab to play there")
        val play_on_browser_not_open = StringRes("Open play.stashfm.app to play there")
        val play_on_starting_on = StringRes("Starting on %s…")
        val play_on_click_tab = StringRes("Click the Stash tab once in %s")
        val play_on_reconnecting = StringRes("Reconnecting to %s…")
        val play_on_playing_on = StringRes("Playing on %s")
        val play_on_connecting_to = StringRes("Connecting to %s…")
        val lyrics_credit_uploaded_by = StringRes("Uploaded by %s")
        val lyrics_credit_made_by = StringRes("Made by %s")
        val play_on_queue_phone_only = StringRes("Plays on this phone only")
        val play_on_queue_play_here = StringRes("Play here")
        val play_on_queue_phone_only_tap = StringRes("'%s' is only on this phone")
        val np_hidden_casting = StringRes("Not available while casting")
        val np_hidden_download_mode = StringRes("Only in Online mode")
        val np_hidden_preview = StringRes("Not available for preview tracks")
        val np_hidden_soundcloud = StringRes("Not available for SoundCloud tracks")
        val np_hidden_together = StringRes("Not available in Listen Together")
        val np_hidden_scanned = StringRes("Not available for local files")
        val np_hidden_cloud = StringRes("Not available for cloud files")
        val np_hidden_no_cast = StringRes("No cast devices available")
        val np_hidden_other = StringRes("Not available")
        val np_hidden_overflow = StringRes("More")
        val play_on_computers = StringRes("Computers")
        val play_on_computer_not_open = StringRes("Open Stash on that computer to play there")
        val play_on_computer_volume = StringRes("Computer volume")
        val play_on_computer_note = StringRes("The computer keeps the queue: what you play, add or reorder here goes to it, and it plays on when this device is closed.")
        val play_on_computer_unavailable = StringRes("Stash isn't open on that computer any more.")
        val listen_remove_from_up_next = StringRes("Remove from Up next")
        val listen_someone = StringRes("Someone")
        val listen_a_song = StringRes("a song")
        val listen_added_song = StringRes("%1\$s added %2\$s")
        val listen_skipped_unavailable = StringRes("Skipped %1\$s: %2\$s can't play it")
        val listen_skipped_unavailable_you = StringRes("Skipped %1\$s: you can't play it")
        val listen_guests_add_title = StringRes("Let guests add songs")
        val listen_guests_add_on = StringRes("Their Play next and Add to queue go straight in")
        val listen_guests_add_off = StringRes("You approve each song first")
        val listen_guests_add_offline_hint = StringRes("You're Offline: songs you haven't downloaded will be skipped")
        val listen_host_needs_update = StringRes("%1\$s's Stash needs an update to let you add songs")
        val listen_host_needs_update_unnamed = StringRes("The host's Stash needs an update to let you add songs")
        val room_station = StringRes("Station")
        val room_leave = StringRes("Leave")
        val mini_session_live = StringRes("%1\$s · LIVE")
        val mini_session_live_count = StringRes("%1\$s · LIVE · %2\$d")
        val np_tuning_heading_standard = StringRes("Tuning · Standard")
        val np_tuning_heading_hz = StringRes("Tuning · A = %1\$s Hz")
        val np_tuning_action_mark = StringRes("A%1\$s")
        val np_tuning_custom = StringRes("Custom")
        val np_tuning_custom_title = StringRes("Custom tuning")
        val np_tuning_exact_label = StringRes("Exact Hz")
        val np_tuning_hz_suffix = StringRes("Hz")
        val np_tuning_exact_range = StringRes("Any value from %1\$s to %2\$s Hz")
        val np_tuning_exact_lowest = StringRes("Sets %1\$s Hz, the lowest")
        val np_tuning_exact_highest = StringRes("Sets %1\$s Hz, the highest")
        val np_tuning_exact_invalid = StringRes("Type a number, like %1\$s or %2\$s")
        val np_tuning_cents_lower = StringRes("%1\$s cents lower")
        val np_tuning_cents_higher = StringRes("%1\$s cents higher")
        val np_tuning_cents_standard = StringRes("Standard pitch, as recorded")
        val np_tuning_set = StringRes("Set")
        val np_tuning_cancel = StringRes("Cancel")
        val np_tuning_song_recorded = StringRes("This song was recorded at A = %1\$s Hz.")
        val np_tuning_song_lower = StringRes("This song was recorded at A = %1\$s Hz. Shifted %2\$s cents lower.")
        val np_tuning_song_higher = StringRes("This song was recorded at A = %1\$s Hz. Shifted %2\$s cents higher.")
        val np_tuning_song_already = StringRes("This song is already at A = %1\$s Hz. Not shifted.")
        val np_tuning_song_no_pitch = StringRes("This song's tuning couldn't be measured. Shifted as a standard recording.")
        val np_tuning_song_not_measured = StringRes("This song is being measured as it plays. Until then it's shifted as a standard recording.")
        val np_tuning_output_on = StringRes("Measured at the output: A = %1\$s Hz")
        val np_tuning_output_off = StringRes("Measured at the output: A = %1\$s Hz, %2\$s cents off")
        val np_tuning_measure_again = StringRes("Measure again")
        val np_tuning_measuring = StringRes("Measuring…")
    }

    object plurals {
        val play_on_notice_skipped = PluralRes("Skipped %d song only on this phone", "Skipped %d songs only on this phone")
        val listen_added_songs = PluralRes("%1\$s added %2\$d song", "%1\$s added %2\$d songs")
    }
}

