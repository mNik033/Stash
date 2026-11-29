package com.stash.core.data.mix

import android.content.SharedPreferences

/**
 * Asks the next cold start to retune the built-ins again. A replace-restore swaps in the backup's recipe rows (one
 * made before tuning v3 holds an 85% Daily Discover), while this flag, in SharedPreferences that a restore leaves
 * alone, still says the current tuning ran. Written to disk at once, since a restore restarts the app straight after.
 */
fun StashMixDefaults.rearmRetune(prefs: SharedPreferences) {
    prefs.edit().remove(StashMixDefaults.TUNING_VERSION_KEY).commit()
}
