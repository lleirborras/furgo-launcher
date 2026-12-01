package com.furgo.launcher.core.driving.state

import com.furgo.launcher.core.common.Clock

/**
 * Computes the driving state from speed, the gear-park flag and the park brake, any of which may be
 * absent (REQ-SYS-120, -121, -122). Inputs follow the signal catalogue booleans `vehicle.gear_park` and
 * `vehicle.handbrake`.
 *
 * Report each input with its `update*` call whenever it arrives; pass null when the source says it is
 * absent or stale. Absent is never zero. An input not refreshed within
 * [DrivingStateConfig.inputTimeoutMillis] counts as absent, so sources must keep re-reporting a steady
 * value. Time comes from [clock] (monotonic).
 *
 * Speed side (hysteresis, fail closed):
 * - Speed at or above the threshold commits MOVING at once from no prior state, or at twice the
 *   threshold; otherwise after min(hold, 1 s) of high samples. Low samples cancel a pending MOVING only
 *   when they have lasted the full hold.
 * - MOVING changes to STOPPED only after a low sample that arrives a full hold after the first low
 *   one, with no high sample in between. Time passing alone never commits a change.
 * - One absent or invalid sample keeps MOVING; MOVING ends as UNKNOWN when the timeout passes. Any other
 *   state falls to UNKNOWN at once on an absent sample.
 *
 * State, in order:
 * - Committed MOVING: MOVING.
 * - Fresh speed under the parked limit and no MOVING change pending: PARKED when gear-park or the park
 *   brake is set. This is the spec's brake rule for inputs that exist, plus gear-park.
 * - Otherwise STOPPED when speed is slow and committed, UNKNOWN while the first low reading is held.
 * - No fresh speed: PARKED only when gear-park AND park brake are both set (conservative reading: gear
 *   or brake alone, without speed, cannot tell parked from rolling; the spec owner should confirm);
 *   otherwise UNKNOWN.
 *
 * Use [restrictionState] where a decision needs Parked, Stopped or Moving only.
 */
class DrivingStateMachine(
    private val clock: Clock,
    private val unknownPolicy: UnknownPolicy = UnknownPolicy.AS_MOVING,
    private val config: DrivingStateConfig = DrivingStateConfig(),
) {
    private val lock = Any()

    private var speedKmh: Double? = null
    private var speedAt = 0L
    private var gearPark: Boolean? = null
    private var gearParkAt = 0L
    private var parkBrake: Boolean? = null
    private var parkBrakeAt = 0L

    /** Null before any reading or after loss; true for moving. */
    private var committedMoving: Boolean? = null
    private var pendingMoving: Boolean? = null
    private var pendingSince = 0L
    private var opposeSince: Long? = null

    fun updateSpeed(kmh: Double?) = synchronized(lock) {
        val now = clock.monotonicNanos()
        expire(now)
        applySpeed(kmh, now)
        trackParked(now)
    }

    private fun applySpeed(kmh: Double?, now: Long) {
        if (kmh == null || !kmh.isFinite() || kmh < 0.0) {
            if (committedMoving == true) {
                pendingMoving = null
            } else {
                speedKmh = null
                resetSpeedSide()
            }
            return
        }
        speedKmh = kmh
        speedAt = now
        observe(kmh, now)
    }

    fun updateGearPark(set: Boolean?) = synchronized(lock) {
        val now = clock.monotonicNanos()
        expire(now)
        gearPark = set
        gearParkAt = now
        trackParked(now)
    }

    fun updateParkBrake(set: Boolean?) = synchronized(lock) {
        val now = clock.monotonicNanos()
        expire(now)
        parkBrake = set
        parkBrakeAt = now
        trackParked(now)
    }

    /** The state now, [DrivingState.UNKNOWN] included. */
    fun state(): DrivingState = synchronized(lock) {
        val now = clock.monotonicNanos()
        expire(now)
        trackParked(now)
    }

    /**
     * Counts every transition into PARKED, checked inside each `update*` call and each [state] call, so a
     * Parked moment is counted even if nobody polls (inputs re-report). A reader that saw epoch N and
     * later sees another value knows the machine was Parked in between. Starts at 0.
     */
    fun parkedEpoch(): Long = synchronized(lock) {
        val now = clock.monotonicNanos()
        expire(now)
        trackParked(now)
        parkedEpoch
    }

    private var parkedEpoch = 0L
    private var wasParked = false

    private fun trackParked(now: Long): DrivingState {
        val s = compute(now)
        if (s == DrivingState.PARKED) {
            if (!wasParked) parkedEpoch++
            wasParked = true
        } else {
            wasParked = false
        }
        return s
    }

    /** The state with UNKNOWN mapped by [unknownPolicy]; never UNKNOWN. */
    fun restrictionState(): DrivingState = restrictionState(state(), unknownPolicy)

    private fun ms(millis: Long) = millis * NANOS_PER_MILLI

    private fun fresh(at: Long, now: Long) = now - at <= ms(config.inputTimeoutMillis)

    private fun resetSpeedSide() {
        committedMoving = null
        pendingMoving = null
        opposeSince = null
    }

    /** Drops a stale speed. Never commits a change. */
    private fun expire(now: Long) {
        if (speedKmh != null && !fresh(speedAt, now)) {
            speedKmh = null
            resetSpeedSide()
        }
    }

    private fun commit(moving: Boolean) {
        committedMoving = moving
        pendingMoving = null
        opposeSince = null
    }

    private fun observe(kmh: Double, now: Long) {
        val high = kmh >= config.movingThresholdKmh
        val holdNanos = ms(config.holdMillis)
        val movingHoldNanos = ms(minOf(config.holdMillis, MOVING_HOLD_MAX_MILLIS))
        if (high) {
            when {
                committedMoving == true -> pendingMoving = null
                committedMoving == null || kmh >= 2 * config.movingThresholdKmh -> commit(true)
                else -> {
                    if (pendingMoving != true) {
                        pendingMoving = true
                        pendingSince = now
                    }
                    opposeSince = null
                    if (now - pendingSince >= movingHoldNanos) commit(true)
                }
            }
        } else {
            when (committedMoving) {
                false -> if (pendingMoving == true) {
                    val since = opposeSince ?: now.also { opposeSince = it }
                    if (now - since >= holdNanos) {
                        pendingMoving = null
                        opposeSince = null
                    }
                }
                else -> {
                    if (pendingMoving != false) {
                        pendingMoving = false
                        pendingSince = now
                    }
                    if (now - pendingSince >= holdNanos) commit(false)
                }
            }
        }
    }

    private fun compute(now: Long): DrivingState {
        val speed = speedKmh
        val gp = gearPark?.takeIf { fresh(gearParkAt, now) }
        val brake = parkBrake?.takeIf { fresh(parkBrakeAt, now) }
        if (speed == null) {
            return if (gp == true && brake == true) DrivingState.PARKED else DrivingState.UNKNOWN
        }
        if (committedMoving == true) return DrivingState.MOVING
        val parked = pendingMoving != true &&
            speed < config.parkedMaxSpeedKmh && (gp == true || brake == true)
        return when {
            parked -> DrivingState.PARKED
            committedMoving == null -> DrivingState.UNKNOWN
            else -> DrivingState.STOPPED
        }
    }

    companion object {
        private const val NANOS_PER_MILLI = 1_000_000L
        private const val MOVING_HOLD_MAX_MILLIS = 1_000L

        /** Maps UNKNOWN by [policy]: AS_MOVING gives MOVING, AS_PARKED gives PARKED. Others pass through. */
        fun restrictionState(state: DrivingState, policy: UnknownPolicy): DrivingState =
            if (state != DrivingState.UNKNOWN) state
            else if (policy == UnknownPolicy.AS_MOVING) DrivingState.MOVING else DrivingState.PARKED
    }
}
