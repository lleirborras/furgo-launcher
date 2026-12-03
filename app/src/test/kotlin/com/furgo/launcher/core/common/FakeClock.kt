package com.furgo.launcher.core.common

/** All methods are synchronized, so tests can share one instance across threads. */
class FakeClock(
    private var monotonicNanos: Long = 0L,
    private var wallMillis: Long = 0L,
) : Clock {
    private var wallRemainderNanos = 0L

    @Synchronized
    override fun monotonicNanos(): Long = monotonicNanos

    @Synchronized
    override fun wallMillis(): Long = wallMillis

    /** Moves both clocks forward by [millis]. Nothing changes when the add would overflow. */
    @Synchronized
    fun advanceMillis(millis: Long) {
        require(millis >= 0) { "monotonic clock cannot go back" }
        val mono = Math.addExact(monotonicNanos, Math.multiplyExact(millis, 1_000_000L))
        val wall = Math.addExact(wallMillis, millis)
        monotonicNanos = mono
        wallMillis = wall
    }

    /**
     * Moves the monotonic clock forward by [nanos]. The wall clock moves by the whole milliseconds in it;
     * the sub-millisecond rest carries into the next advance. Nothing changes when the add would overflow.
     */
    @Synchronized
    fun advanceNanos(nanos: Long) {
        require(nanos >= 0) { "monotonic clock cannot go back" }
        val mono = Math.addExact(monotonicNanos, nanos)
        val total = Math.addExact(wallRemainderNanos, nanos)
        val wall = Math.addExact(wallMillis, total / 1_000_000L)
        monotonicNanos = mono
        wallMillis = wall
        wallRemainderNanos = total % 1_000_000L
    }

    /** Moves only the wall clock, forward or back, as a user or network time change would. */
    @Synchronized
    fun jumpWallMillis(delta: Long) {
        wallMillis = Math.addExact(wallMillis, delta)
    }

    /** A reboot: the monotonic clock restarts at [monotonicNanos]; the wall clock keeps its value. */
    @Synchronized
    fun reboot(monotonicNanos: Long = 0L) {
        this.monotonicNanos = monotonicNanos
    }
}
