package com.furgo.launcher.core.driving.policy

import com.furgo.launcher.core.common.Clock
import com.furgo.launcher.core.driving.state.DrivingState
import com.furgo.launcher.core.system.start.StartPath

/** What the policy may know about the override: read only. */
interface OverrideStatus {
    /**
     * True while the override holds. A [state] of PARKED ends it first, so the lift never outlives the
     * next Parked state even when nobody asked in between.
     */
    fun activeFor(state: DrivingState): Boolean
}

/** Timing of the two-step confirmation. The expiry is the 10 s of REQ-UX-032; the delay is a proposal. */
data class OverrideConfig(
    /** A pending first step expires after this long. */
    val challengeMillis: Long = 10_000L,
    /** A second step sooner than this after the first is rejected and cancels the first. */
    val minConfirmDelayMillis: Long = 500L,
) {
    init {
        require(challengeMillis in 2L..MAX_CHALLENGE_MILLIS) { "challenge" }
        require(minConfirmDelayMillis in 1L until challengeMillis) { "confirm delay" }
    }

    companion object {
        const val MAX_CHALLENGE_MILLIS = 60_000L
    }
}

/** The pending first step. Hand [id] to [PassengerOverride.confirm] from the second, different target. */
data class OverrideChallenge(val id: Long)

sealed interface OverrideRequestResult {
    data class Started(val challenge: OverrideChallenge) : OverrideRequestResult

    /** Nothing to lift: the raw state is PARKED. */
    object NotRestricted : OverrideRequestResult
}

enum class OverrideRejection { NO_PENDING, STALE, TOO_EARLY, EXPIRED, NOT_RESTRICTED }

sealed interface OverrideConfirmResult {
    object Granted : OverrideConfirmResult

    data class Rejected(val reason: OverrideRejection) : OverrideConfirmResult
}

/**
 * The passenger override (REQ-SYS-124, REQ-UX-032): a two-step action. [request] is "I am not driving";
 * [confirm] is "Unlock until parked" on a second target.
 *
 * - [confirm] needs the id that [request] returned. A confirm with no first step, a repeated or stale
 *   event, or an id from an earlier request is rejected. Every confirm consumes the pending step.
 * - A confirm sooner than [OverrideConfig.minConfirmDelayMillis] after the request is rejected and
 *   cancels the pending step, so a double tap or a duplicated event cannot finish both steps.
 * - A pending step expires after [OverrideConfig.challengeMillis]. Time comes from the monotonic clock;
 *   a clock that went backwards counts as expired.
 * - A granted override ends at the next PARKED state or at any start ([onStart]). It is in memory only,
 *   so a process death ends it too.
 * - A state source that throws counts as UNKNOWN: never PARKED, so it never releases by accident.
 *
 * Construct it in the composition root and give it to the setup surface (T-028) only; the policy gets
 * the read-only [OverrideStatus]. Thread-safe.
 */
class PassengerOverride(
    private val clock: Clock,
    private val source: DrivingStateSource,
    private val config: OverrideConfig = OverrideConfig(),
) : OverrideStatus {
    private val lock = Any()
    private var active = false
    private var pendingId: Long? = null
    private var pendingAt = 0L
    private var lastId = 0L

    /** First step. Replaces any pending step. */
    fun request(): OverrideRequestResult = synchronized(lock) {
        if (stateNow() == DrivingState.PARKED) return OverrideRequestResult.NotRestricted
        val id = ++lastId
        pendingId = id
        pendingAt = clock.monotonicNanos()
        OverrideRequestResult.Started(OverrideChallenge(id))
    }

    /** Second step. */
    fun confirm(challenge: OverrideChallenge): OverrideConfirmResult = synchronized(lock) {
        val pending = pendingId
        val since = pendingAt
        pendingId = null
        if (pending == null) return OverrideConfirmResult.Rejected(OverrideRejection.NO_PENDING)
        if (stateNow() == DrivingState.PARKED) {
            return OverrideConfirmResult.Rejected(OverrideRejection.NOT_RESTRICTED)
        }
        if (challenge.id != pending) return OverrideConfirmResult.Rejected(OverrideRejection.STALE)
        val elapsed = clock.monotonicNanos() - since
        if (elapsed < 0L || elapsed > config.challengeMillis * NANOS_PER_MILLI) {
            return OverrideConfirmResult.Rejected(OverrideRejection.EXPIRED)
        }
        if (elapsed < config.minConfirmDelayMillis * NANOS_PER_MILLI) {
            return OverrideConfirmResult.Rejected(OverrideRejection.TOO_EARLY)
        }
        active = true
        OverrideConfirmResult.Granted
    }

    /** Drops a pending first step, for example when the confirmation screen closes. */
    fun cancel() = synchronized(lock) { pendingId = null }

    /** Every start path ends the override and any pending step. */
    @Suppress("UNUSED_PARAMETER")
    fun onStart(path: StartPath) = synchronized(lock) {
        active = false
        pendingId = null
    }

    /** Call on each driving-state change so a PARKED moment is never missed. */
    fun onDrivingState(state: DrivingState) {
        activeFor(state)
    }

    override fun activeFor(state: DrivingState): Boolean = synchronized(lock) {
        if (state == DrivingState.PARKED) endAll()
        active
    }

    private fun stateNow(): DrivingState {
        val state = try {
            source.state()
        } catch (_: Exception) {
            DrivingState.UNKNOWN
        }
        if (state == DrivingState.PARKED) endAll()
        return state
    }

    private fun endAll() {
        active = false
        pendingId = null
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
