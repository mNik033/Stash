package com.stash.core.data.sync

/** Who asked for the queue to run. */
enum class ResumeTrigger {
    /** Something on its own: a cold start, the app coming back, a sync that left songs, a retry later. */
    AUTO,

    /** The user: Resume, Download now. Clears the pause and the out-of-space hold, and runs on any network. */
    USER,

    /**
     * Retry all / Retry group: the user's tap, so it clears the pause and the out-of-space hold and
     * takes over a waiting run, but it downloads under the automatic rules (the Sync tab's Wi-Fi
     * only, a battery that isn't low): the run takes the whole queue, not just the retried songs,
     * and that must not go over mobile data the user said not to use.
     */
    RETRY,
}

/** What the download queue is doing, for the Downloads screen, the Sync tab and the tests. */
sealed interface QueueRunState {
    /** A download runs now. */
    data object Running : QueueRunState

    /** A run waits for Wi-Fi (the Sync tab's Wi-Fi only) and the device isn't on Wi-Fi. */
    data object WaitingForWifi : QueueRunState

    /** A run waits for any connection and the device has none. */
    data object WaitingForConnection : QueueRunState

    /** A run is scheduled for [atMs]: a retry after a failure, or YouTube asked us to wait. */
    data class RetryAt(val atMs: Long) : QueueRunState

    /** A run is about to start (or waits behind a sync's other steps, or for the battery). */
    data object Scheduled : QueueRunState

    /** The user paused downloads. */
    data object Paused : QueueRunState

    /** A download ran out of space; nothing runs until Resume. */
    data object StorageFull : QueueRunState

    /** Nothing runs and nothing is scheduled. */
    data object Idle : QueueRunState
}
