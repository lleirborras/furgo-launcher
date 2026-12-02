package com.furgo.launcher.core.driving.policy

import com.furgo.launcher.core.common.Clock
import com.furgo.launcher.core.driving.state.DrivingState
import com.furgo.launcher.core.system.start.StartPath

/** What the policy may know about the override: read only. */
interface OverrideStatus {
    /**
     * True while the override holds. It is inactive once the state has entered PARKED since the grant
     * ([DrivingReading.parkedEpoch] changed), when the effective state is PARKED, when the reading
     * failed, or when the maximum duration has passed.
     */
    fun activeFor(reading: DrivingReading): Boolean
}

/**
 * Timing of the override. The three values are proposals, not decisions:
 * - [challengeMillis]: 10 s comes from REQ-UX-032 (designer); the 60 s ceiling is an owner choice.
 * - [minConfirmDelayMillis]: 500 ms is a designer decision pending; the floor of 300 ms is fixed here.
 * - [maxOverrideMillis]: 15 min is an OWNER QUESTION. A GPS-only unit never reports PARKED, so without
 *   this backstop an override would last until the next start path.
 */
data class OverrideConfig(
    /** A pending first step expires after this long. */
    val challengeMillis: Long = 10_000L,
    /** A second step sooner than this after the first is rejected and cancels the first. */
    val minConfirmDelayMillis: Long = 500L,
    /** A granted override ends this long after the grant even if the state never reached PARKED. */
    val maxOverrideMillis: Long = 15L * 60_000L,
) {
    init {
        require(challengeMillis in 2L..MAX_CHALLENGE_MILLIS) { "challenge" }
        require(minConfirmDelayMillis in MIN_CONFIRM_DELAY_MILLIS until challengeMillis) { "confirm delay" }
        require(maxOverrideMillis in challengeMillis..MAX_OVERRIDE_MILLIS) { "max override" }
    }

    companion object {
        const val MAX_CHALLENGE_MILLIS = 60_000L
        const val MIN_CONFIRM_DELAY_MILLIS = 300L
        const val MAX_OVERRIDE_MILLIS = 4L * 60L * 60_000L
    }
}

/**
 * The pending first step. Opaque: only [PassengerOverride] issues one, and a confirm compares it by
 * reference, so no value can be guessed or replayed. The factory is module-visible (`internal`).
 */
class OverrideChallenge private constructor() {
    internal companion object {
        fun issue() = OverrideChallenge()
    }
}

sealed interface OverrideRequestResult {
    data class Started(val challenge: OverrideChallenge) : OverrideRequestResult

    /** Nothing to lift: the effective state is PARKED. */
    object NotRestricted : OverrideRequestResult
}

enum class OverrideRejection { NO_PENDING, STALE, TOO_EARLY, EXPIRED, NOT_RESTRICTED, SOURCE_UNAVAILABLE }

sealed interface OverrideConfirmResult {
    object Granted : OverrideConfirmResult

    data class Rejected(val reason: OverrideRejection) : OverrideConfirmResult
}

/**
 * The passenger override (REQ-SYS-124, REQ-UX-032): a two-step action. [request] is "I am not driving";
 * [confirm] is "Unlock until the car stops" on a second target.
 *
 * - [confirm] needs the [OverrideChallenge] that [request] returned. A confirm with no first step, a
 *   repeated or stale event, or an older challenge is rejected. Every confirm consumes the pending step.
 * - A confirm sooner than [OverrideConfig.minConfirmDelayMillis] after the request is rejected and
 *   cancels the pending step, so a double tap or a duplicated event cannot finish both steps.
 * - A pending step expires after [OverrideConfig.challengeMillis]; a monotonic clock that went backwards
 *   counts as expired.
 * - A grant records the parked epoch. It ends, with no caller needed, once the epoch differs (the state
 *   entered PARKED in between), at [OverrideConfig.maxOverrideMillis], and at any start ([onStart]; the
 *   owner is asked whether RESUME should count). It is in memory only.
 * - The effective state (shared [DrivingInputs], so AS_PARKED applies) is also checked on every call:
 *   effective PARKED ends the override and makes [request] return NotRestricted. A mapped-Parked
 *   UNKNOWN has no epoch, so it is seen only when something asks.
 * - A failed source reads as MOVING with no epoch: the override does not apply while it fails (blocked),
 *   and no override is granted. It resumes if the source recovers within the limits.
 *
 * Lock order: [DrivingInputs.read] first, this lock second; the lock is never held across a source call.
 * Construct it in the composition root and give it to the setup surface (T-028) only; the policy gets
 * [status], which cannot be cast back to this class. Thread-safe.
 */
class PassengerOverride(
    private val clock: Clock,
    private val inputs: DrivingInputs,
    /** Read-only: a flow over this override takes its timing from here, so the two cannot disagree. */
    val config: OverrideConfig = OverrideConfig(),
) {
    private val lock = Any()
    private var grantedEpoch = 0L
    private var grantedAt = 0L
    private var granted = false
    private var pending: OverrideChallenge? = null
    private var pendingAt = 0L
    private var pendingEpoch = 0L

    /** Read-only view for [DrivingPolicy]. */
    val status: OverrideStatus = object : OverrideStatus {
        override fun activeFor(reading: DrivingReading): Boolean = isActive(reading)
    }

    /** First step. Replaces any pending step. */
    fun request(): OverrideRequestResult {
        val reading = inputs.read()
        return synchronized(lock) {
            endIfParked(reading)
            if (reading.effective == DrivingState.PARKED) return OverrideRequestResult.NotRestricted
            val challenge = OverrideChallenge.issue()
            pending = challenge
            pendingAt = clock.monotonicNanos()
            pendingEpoch = reading.parkedEpoch
            OverrideRequestResult.Started(challenge)
        }
    }

    /** Second step. */
    fun confirm(challenge: OverrideChallenge): OverrideConfirmResult {
        val reading = inputs.read()
        return synchronized(lock) {
            val current = pending
            val since = pendingAt
            val epochThen = pendingEpoch
            pending = null
            endIfParked(reading)
            when {
                current == null -> reject(OverrideRejection.NO_PENDING)
                reading.parkedEpoch < 0L -> reject(OverrideRejection.SOURCE_UNAVAILABLE)
                reading.effective == DrivingState.PARKED || reading.parkedEpoch != epochThen ->
                    reject(OverrideRejection.NOT_RESTRICTED)
                challenge !== current -> reject(OverrideRejection.STALE)
                else -> confirmTimed(since, reading)
            }
        }
    }

    private fun confirmTimed(since: Long, reading: DrivingReading): OverrideConfirmResult {
        val now = clock.monotonicNanos()
        val elapsed = now - since
        return when {
            elapsed < 0L || elapsed > config.challengeMillis * NANOS_PER_MILLI ->
                reject(OverrideRejection.EXPIRED)
            elapsed < config.minConfirmDelayMillis * NANOS_PER_MILLI -> reject(OverrideRejection.TOO_EARLY)
            else -> {
                granted = true
                grantedEpoch = reading.parkedEpoch
                grantedAt = now
                OverrideConfirmResult.Granted
            }
        }
    }

    /** Drops a pending first step, for example when the confirmation screen closes. */
    fun cancel() = synchronized(lock) { pending = null }

    /** Every start path ends the override and any pending step. */
    @Suppress("UNUSED_PARAMETER")
    fun onStart(path: StartPath) = synchronized(lock) {
        granted = false
        pending = null
    }

    private fun isActive(reading: DrivingReading): Boolean = synchronized(lock) {
        endIfParked(reading)
        if (!granted) return false
        val elapsed = clock.monotonicNanos() - grantedAt
        val inTime = elapsed in 0L..(config.maxOverrideMillis * NANOS_PER_MILLI)
        if (!inTime || (reading.parkedEpoch >= 0L && reading.parkedEpoch != grantedEpoch)) {
            granted = false
            return false
        }
        // A failed reading (epoch -1) cannot show that no Parked moment passed: blocked, not ended.
        reading.parkedEpoch >= 0L
    }

    private fun endIfParked(reading: DrivingReading) {
        if (reading.effective == DrivingState.PARKED) {
            granted = false
            pending = null
        }
    }

    private fun reject(reason: OverrideRejection): OverrideConfirmResult =
        OverrideConfirmResult.Rejected(reason)

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
