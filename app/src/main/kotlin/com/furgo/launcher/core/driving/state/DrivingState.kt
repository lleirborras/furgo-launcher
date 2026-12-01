package com.furgo.launcher.core.driving.state

/** The launcher's one driving state (REQ-SYS-120). */
enum class DrivingState { PARKED, STOPPED, MOVING, UNKNOWN }

/** Gear as a gear source reports it. A missing gear is passed as null, never as one of these. */
enum class Gear { PARK, REVERSE, NEUTRAL, DRIVE, MANUAL_FORWARD }

/**
 * How [DrivingState.UNKNOWN] counts for restriction (REQ-SYS-121, decision HD-10).
 * [AS_MOVING] is the safe choice: unknown speed restricts like Moving. [AS_PARKED] fails open.
 */
enum class UnknownPolicy { AS_PARKED, AS_MOVING }

/**
 * Thresholds and times. Every default is a proposal pending a drive test (architecture.md section 15,
 * REQ-SYS-122); none comes from a source.
 */
data class DrivingStateConfig(
    /** Speed at or above this counts as moving. */
    val movingThresholdKmh: Double = 5.0,
    /** A Stopped/Moving change needs the new reading to hold this long. */
    val holdMillis: Long = 5_000L,
    /** An input that was not refreshed for longer than this counts as absent. */
    val inputTimeoutMillis: Long = 10_000L,
    /** Park brake rule: Parked needs speed under this (REQ-SYS-120). */
    val parkedMaxSpeedKmh: Double = 8.0,
) {
    init {
        require(movingThresholdKmh > 0.0 && holdMillis >= 0L && inputTimeoutMillis > 0L && parkedMaxSpeedKmh > 0.0)
    }
}
