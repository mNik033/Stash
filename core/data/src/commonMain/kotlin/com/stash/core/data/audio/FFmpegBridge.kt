package com.stash.core.data.audio

/**
 * Adapter interface around an ffmpeg runner.
 *
 * The ebur128 filter writes its Summary block to **stderr**, so the contract
 * captures stderr specifically. stdout (typically empty for `-f null -`) is
 * discarded.
 */
interface FFmpegBridge {
    /**
     * Runs ffmpeg with [args] and returns its captured **stderr** as a single
     * String. stdout is consumed (to keep the process pipe drained) but
     * discarded.
     *
     * Suspends on `Dispatchers.IO` — safe to call from any coroutine.
     */
    suspend fun runWithStderrCapture(args: List<String>): String

    /**
     * Runs ffmpeg with [args] and hands its **stdout** to [onBytes] block by block as it arrives (the array is
     * reused: read `length` bytes of it before returning). For decoding to raw audio on `-`, where the output is
     * far too large to hold.
     *
     * Throws `IOException` as [runWithStderrCapture] does, with the end of stderr in the message. Cancelling the
     * caller kills ffmpeg.
     */
    suspend fun streamStdout(args: List<String>, onBytes: (bytes: ByteArray, length: Int) -> Unit) {
        throw UnsupportedOperationException("streamStdout")
    }
}
