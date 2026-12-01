package com.furgo.launcher.core.common

class FakeClock(
    private var monotonicNanos: Long = 0L,
    private var wallMillis: Long = 0L,
) : Clock {
    override fun monotonicNanos(): Long = monotonicNanos

    override fun wallMillis(): Long = wallMillis

    /** Moves both clocks forward by [millis]. */
    fun advanceMillis(millis: Long) {
        require(millis >= 0) { "monotonic clock cannot go back" }
        monotonicNanos += millis * 1_000_000L
        wallMillis += millis
    }

    /** Moves only the wall clock, forward or back, as a user or network time change would. */
    fun jumpWallMillis(delta: Long) {
        wallMillis += delta
    }
}
