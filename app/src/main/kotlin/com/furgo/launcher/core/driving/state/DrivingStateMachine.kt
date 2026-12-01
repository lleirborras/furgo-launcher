package com.furgo.launcher.core.driving.state

import com.furgo.launcher.core.common.Clock

/**
 * Computes the driving state from speed, gear and park brake, any of which may be absent
 * (REQ-SYS-120, -121, -122).
 *
 * Report each input with its `update*` call whenever it arrives; pass null when the source says the value
 * is absent or stale. Absent is never zero. An input not refreshed within
 * [DrivingStateConfig.inputTimeoutMillis] counts as absent, so sources must keep re-reporting a steady
 * value. Time comes from [clock] (monotonic).
 *
 * Rules, in order:
 * - Speed fresh and Moving (held for the hold time): MOVING. Speed above the threshold from no earlier
 *   state counts at once; a first reading below it waits the hold time, and the state is UNKNOWN until then.
 * - Otherwise PARKED when gear is PARK, or when the park brake is set, speed is under the parked limit and
 *   the gear is absent, neutral or manual. Park brake alone, without speed, is not enough.
 * - Otherwise STOPPED when speed is fresh and below the threshold.
 * - Without fresh speed: PARKED when gear is PARK, else UNKNOWN.
 * - No fresh input: UNKNOWN.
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
    private var gear: Gear? = null
    private var gearAt = 0L
    private var parkBrake: Boolean? = null
    private var parkBrakeAt = 0L

    /** The speed side: null before any reading or after loss; else true for moving. */
    private var committedMoving: Boolean? = null
    private var pendingMoving: Boolean? = null
    private var pendingSince = 0L

    fun updateSpeed(kmh: Double?) = synchronized(lock) {
        val now = clock.monotonicNanos()
        advance(now)
        if (kmh == null || kmh.isNaN() || kmh.isInfinite() || kmh < 0.0) {
            speedKmh = null
            resetSpeedSide()
            return@synchronized
        }
        speedKmh = kmh
        speedAt = now
        observe(kmh >= config.movingThresholdKmh, now)
    }

    fun updateGear(value: Gear?) = synchronized(lock) {
        val now = clock.monotonicNanos()
        advance(now)
        gear = value
        gearAt = now
    }

    fun updateParkBrake(set: Boolean?) = synchronized(lock) {
        val now = clock.monotonicNanos()
        advance(now)
        parkBrake = set
        parkBrakeAt = now
    }

    /** The state now, [DrivingState.UNKNOWN] included. */
    fun state(): DrivingState = synchronized(lock) {
        val now = clock.monotonicNanos()
        advance(now)
        compute(now)
    }

    /** The state with UNKNOWN mapped by [unknownPolicy]; never UNKNOWN. */
    fun restrictionState(): DrivingState = restrictionState(state(), unknownPolicy)

    private fun timeoutNanos() = config.inputTimeoutMillis * NANOS_PER_MILLI

    private fun fresh(at: Long, now: Long) = now - at <= timeoutNanos()

    private fun resetSpeedSide() {
        committedMoving = null
        pendingMoving = null
    }

    /** Expires a stale speed and commits a pending change whose hold time has passed. */
    private fun advance(now: Long) {
        if (speedKmh != null && !fresh(speedAt, now)) {
            speedKmh = null
            resetSpeedSide()
            return
        }
        val pending = pendingMoving ?: return
        if (now - pendingSince >= config.holdMillis * NANOS_PER_MILLI) {
            committedMoving = pending
            pendingMoving = null
        }
    }

    private fun observe(moving: Boolean, now: Long) {
        when {
            moving == committedMoving -> pendingMoving = null
            committedMoving == null && moving -> {
                committedMoving = true
                pendingMoving = null
            }
            pendingMoving != moving -> {
                pendingMoving = moving
                pendingSince = now
                if (config.holdMillis == 0L) advance(now)
            }
        }
    }

    private fun compute(now: Long): DrivingState {
        val speed = speedKmh
        val g = gear?.takeIf { fresh(gearAt, now) }
        val brake = parkBrake?.takeIf { fresh(parkBrakeAt, now) }
        if (speed == null) return if (g == Gear.PARK) DrivingState.PARKED else DrivingState.UNKNOWN
        return when (committedMoving) {
            true -> DrivingState.MOVING
            null -> DrivingState.UNKNOWN
            false -> if (parkedEvidence(g, brake, speed)) DrivingState.PARKED else DrivingState.STOPPED
        }
    }

    private fun parkedEvidence(g: Gear?, brake: Boolean?, speed: Double): Boolean {
        if (g == Gear.PARK) return true
        val brakeRuleApplies = g == null || g == Gear.NEUTRAL || g == Gear.MANUAL_FORWARD
        return brakeRuleApplies && brake == true && speed < config.parkedMaxSpeedKmh
    }

    companion object {
        private const val NANOS_PER_MILLI = 1_000_000L

        /** Maps UNKNOWN by [policy]: AS_MOVING gives MOVING, AS_PARKED gives PARKED. Others pass through. */
        fun restrictionState(state: DrivingState, policy: UnknownPolicy): DrivingState =
            if (state != DrivingState.UNKNOWN) state
            else if (policy == UnknownPolicy.AS_MOVING) DrivingState.MOVING else DrivingState.PARKED
    }
}
