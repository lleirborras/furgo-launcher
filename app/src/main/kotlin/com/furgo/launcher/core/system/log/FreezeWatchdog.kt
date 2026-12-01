package com.furgo.launcher.core.system.log

import com.furgo.launcher.core.common.Clock

/** Architecture.md section 15 proposal: 5 s, the platform ANR limit. Field use may change it. */
const val FREEZE_THRESHOLD_MILLIS_PROPOSAL: Long = 5_000L

/** Receives a freeze once per stall. */
fun interface FreezeListener {
    fun onFreeze(stalledMillis: Long)
}

/**
 * Detects a stalled main thread (REQ-SYS-052). The platform layer calls [heartbeat] from the main
 * thread on a regular tick and [check] from a background thread. When more than [thresholdMillis]
 * of monotonic time passed since the last heartbeat, [check] tells [listener] once with the stall
 * length and returns it; it reports again only after a new heartbeat. The listener runs on the
 * thread that calls [check]. Construction counts as a heartbeat.
 */
class FreezeWatchdog(
    private val clock: Clock,
    private val listener: FreezeListener,
    val thresholdMillis: Long = FREEZE_THRESHOLD_MILLIS_PROPOSAL,
) {
    private val lock = Any()
    private var lastBeatNanos = clock.monotonicNanos()
    private var reported = false

    init {
        require(thresholdMillis >= 0) { "threshold cannot be negative" }
    }

    fun heartbeat() {
        synchronized(lock) {
            lastBeatNanos = clock.monotonicNanos()
            reported = false
        }
    }

    /** Returns the stall in milliseconds when this call reported a freeze, otherwise null. */
    fun check(): Long? {
        val stalled = synchronized(lock) {
            val elapsed = clock.monotonicNanos() - lastBeatNanos
            val millis = elapsed / NANOS_PER_MILLI
            if (reported || elapsed <= 0 || millis <= thresholdMillis) return null
            reported = true
            millis
        }
        listener.onFreeze(stalled)
        return stalled
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
