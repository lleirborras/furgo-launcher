package com.furgo.launcher.core.driving.state

/** The launcher's one driving state (REQ-SYS-120). */
enum class DrivingState { PARKED, STOPPED, MOVING, UNKNOWN }

/**
 * How [DrivingState.UNKNOWN] counts for restriction (REQ-SYS-121).
 * [AS_MOVING] is the restricted choice: unknown speed restricts like Moving. [AS_PARKED] fails open.
 */
enum class UnknownPolicy { AS_PARKED, AS_MOVING }

/**
 * Thresholds and times. Every default is a proposal pending a drive test (architecture.md section 15,
 * REQ-SYS-122); none comes from a source.
 */
data class DrivingStateConfig(
    /** Speed at or above this counts as moving. */
    val movingThresholdKmh: Double = 5.0,
    /** Moving to Stopped needs low speed for this long. Stopped to Moving needs at most min(this, 1 s). */
    val holdMillis: Long = 5_000L,
    /** An input that was not refreshed for longer than this counts as absent. */
    val inputTimeoutMillis: Long = 10_000L,
    /** Park rules: Parked needs speed under this (REQ-SYS-120). */
    val parkedMaxSpeedKmh: Double = 8.0,
) {
    init {
        require(movingThresholdKmh.isFinite() && movingThresholdKmh > 0.0) { "moving threshold" }
        require(parkedMaxSpeedKmh.isFinite() && parkedMaxSpeedKmh > 0.0) { "parked limit" }
        require(holdMillis in 0L..MAX_HOLD_MILLIS) { "hold" }
        require(inputTimeoutMillis in 1L..MAX_TIMEOUT_MILLIS) { "timeout" }
        require(holdMillis < inputTimeoutMillis) { "hold must be shorter than the timeout" }
    }

    companion object {
        const val MAX_HOLD_MILLIS = 60_000L
        const val MAX_TIMEOUT_MILLIS = 600_000L
    }
}
