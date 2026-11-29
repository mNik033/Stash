package com.stash.core.data.social

/** How [RealLikeCoordinator] schedules background retries and checks connectivity. */
interface LikeMirrorScheduler {
    /** Queues a drain after [delayMs], needing a connection; one already waiting or running is kept. */
    fun schedule(delayMs: Long = 0L)

    /** Whether a connection that reaches the internet is up now. */
    fun online(): Boolean

    /** Calls [onBack] each time connectivity comes back up, for the app's lifetime. */
    fun watchConnectivity(onBack: () -> Unit)
}
