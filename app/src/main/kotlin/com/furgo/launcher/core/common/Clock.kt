package com.furgo.launcher.core.common

interface Clock {
    /**
     * Nanoseconds since boot, including deep sleep (production: `SystemClock.elapsedRealtimeNanos`).
     * Comparable across processes on the same boot. Resets to near zero on reboot, so never persist it
     * to measure a duration across a reboot. Use it for backoff, deadlines, timeouts and intervals.
     */
    fun monotonicNanos(): Long

    /**
     * Epoch milliseconds. The user or the network can move it in either direction at any time.
     * Use it only for display and `writtenAt` stamps, never for backoff or deadlines.
     */
    fun wallMillis(): Long
}
