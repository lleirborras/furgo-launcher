package com.furgo.launcher.core.driving.override

import com.furgo.launcher.core.common.Clock
import com.furgo.launcher.core.driving.policy.DrivingInputs
import com.furgo.launcher.core.driving.policy.OverrideChallenge
import com.furgo.launcher.core.driving.policy.OverrideConfig
import com.furgo.launcher.core.driving.policy.OverrideConfirmResult
import com.furgo.launcher.core.driving.policy.OverrideRejection
import com.furgo.launcher.core.driving.policy.OverrideRequestResult
import com.furgo.launcher.core.driving.policy.PassengerOverride
import com.furgo.launcher.core.driving.state.DrivingState

/** The two Tier D targets of REQ-UX-032. */
enum class OverrideTarget {
    /** "I am not driving", on the blocked notice. */
    NOT_DRIVING,

    /** "Unlock until the car stops", on the confirmation. */
    UNLOCK,
}

/** The only input kinds the model knows. Anything but [TAP] is ignored. */
enum class TapKind { TAP, LONG_PRESS, DOUBLE_TAP }

sealed interface OverrideUiState {
    object Idle : OverrideUiState

    /** The confirmation is showing. */
    object Confirming : OverrideUiState
}

sealed interface OverrideOutcome {
    /** The input changed nothing. */
    object Ignored : OverrideOutcome

    /** First step taken; show the confirmation. Blocking stays. */
    object ConfirmationRequested : OverrideOutcome

    /** Nothing to lift: the effective state is PARKED. */
    object NotRestricted : OverrideOutcome

    /** The second step reached [PassengerOverride.confirm] and it granted. Blocking is lifted. */
    object Lifted : OverrideOutcome

    /** The second step reached [PassengerOverride.confirm] and it refused. The confirmation is closed. */
    data class Rejected(val reason: OverrideRejection) : OverrideOutcome
}

/**
 * The two-step passenger override as a state machine (REQ-UX-032). It holds no policy: the lift is
 * [PassengerOverride.confirm], called with the challenge that [PassengerOverride.request] issued.
 *
 * - First target, one tap: requests the confirmation. Blocking stays. A repeat of that tap while the
 *   confirmation shows is ignored and does not restart the timer.
 * - Second target, one tap, only while the confirmation shows: lifts blocking through the override call.
 * - Long-press and double-tap on either target do nothing.
 * - [leave] and a wait of [timeoutMillis] or more cancel the confirmation (exactly the limit cancels).
 * - A confirm with no live confirmation, an expired one, or one whose driving state turned MOVING after
 *   the request (it was not MOVING then) is ignored and does not reach the override call; a
 *   confirmation that dies this way is closed.
 *
 * Thread-safe. The lock is never held across a call into [DrivingInputs]; [PassengerOverride.cancel]
 * (own lock, no source call) may run under it.
 */
class OverrideConfirmation(
    private val clock: Clock,
    private val inputs: DrivingInputs,
    private val override: PassengerOverride,
    private val timeoutMillis: Long = OverrideConfig().challengeMillis,
) {
    init {
        require(timeoutMillis > 0L) { "timeout" }
    }

    private class Pending(val challenge: OverrideChallenge, val at: Long, val wasMoving: Boolean)

    private val lock = Any()
    private var pending: Pending? = null

    /** Applies the timeout, then says whether the confirmation shows. */
    fun state(): OverrideUiState = synchronized(lock) {
        expireLocked()
        if (pending == null) OverrideUiState.Idle else OverrideUiState.Confirming
    }

    fun onInput(target: OverrideTarget, kind: TapKind): OverrideOutcome {
        if (kind != TapKind.TAP) return OverrideOutcome.Ignored
        return when (target) {
            OverrideTarget.NOT_DRIVING -> first()
            OverrideTarget.UNLOCK -> second()
        }
    }

    /** The confirmation screen closed or lost focus. */
    fun leave() {
        synchronized(lock) { pending = null }
        override.cancel()
    }

    private fun first(): OverrideOutcome {
        if (state() == OverrideUiState.Confirming) return OverrideOutcome.Ignored
        val moving = inputs.read().raw == DrivingState.MOVING
        return when (val r = override.request()) {
            is OverrideRequestResult.Started -> {
                synchronized(lock) { pending = Pending(r.challenge, clock.monotonicNanos(), moving) }
                OverrideOutcome.ConfirmationRequested
            }
            OverrideRequestResult.NotRestricted -> OverrideOutcome.NotRestricted
        }
    }

    private fun second(): OverrideOutcome {
        val taken = synchronized(lock) {
            expireLocked()
            pending.also { pending = null }
        } ?: return OverrideOutcome.Ignored
        if (!taken.wasMoving && inputs.read().raw == DrivingState.MOVING) {
            override.cancel()
            return OverrideOutcome.Ignored
        }
        return when (val r = override.confirm(taken.challenge)) {
            OverrideConfirmResult.Granted -> OverrideOutcome.Lifted
            is OverrideConfirmResult.Rejected -> OverrideOutcome.Rejected(r.reason)
        }
    }

    /** Caller holds [lock]. A clock that went backwards counts as expired. */
    private fun expireLocked() {
        val p = pending ?: return
        val elapsed = clock.monotonicNanos() - p.at
        if (elapsed < 0L || elapsed >= timeoutMillis * NANOS_PER_MILLI) {
            pending = null
            override.cancel()
        }
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
