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
import com.furgo.launcher.core.system.start.StartPath

/** The two Tier D targets of REQ-UX-032. */
enum class OverrideTarget {
    /** "I am not driving", on the blocked notice. */
    NOT_DRIVING,

    /** "Unlock until parked", on the confirmation. */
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

    /**
     * The second step was refused and the confirmation is closed: by [PassengerOverride.confirm], or by the flow
     * itself with [OverrideRejection.SOURCE_UNAVAILABLE] because the first step's read failed.
     */
    data class Rejected(val reason: OverrideRejection) : OverrideOutcome
}

/**
 * The two-step passenger override as a state machine (REQ-UX-032). It holds no driving policy and no
 * override timing of its own: [PassengerOverride.request] and [PassengerOverride.confirm] decide, and
 * the flow only keeps the first step's challenge and the confirmation's timer.
 *
 * - First target, one tap: requests the confirmation. Blocking stays. A repeat of that tap while the
 *   confirmation shows is ignored and does not restart the timer. The check, the request and the store
 *   of the pending step are one step under the lock, so concurrent taps issue one request.
 * - Second target, one tap, only while the confirmation shows: lifts blocking through the override call. If the
 *   first step's read failed (no parked epoch), the flow rejects it with [OverrideRejection.SOURCE_UNAVAILABLE]
 *   and cancels the override without calling [PassengerOverride.confirm].
 * - Long-press and double-tap on either target do nothing.
 * - [leave], [onStart], a wait of [OverrideConfig.challengeMillis] or more (exactly the limit cancels),
 *   and the end of the restriction (effective PARKED or a changed parked epoch) cancel the confirmation.
 *   A grant that already happened is not undone by any of them.
 * - A confirm with no live confirmation or an expired one is ignored and does not reach the override call.
 *
 * Expiry is poll-only: nothing fires at the deadline. The UI asks [state] (and [remainingMillis] for its
 * timer) and every input applies the timeout first.
 *
 * A call that re-enters from inside another call (a source calling back into this class) throws
 * [IllegalStateException] instead of running nested. The guard is per thread: another thread waits for the lock
 * instead of failing. [DrivingInputs.read] swallows the exception when it escapes the source, so the outer call
 * reads MOVING with epoch -1 for that call, and the pending step keeps that epoch. The next [state] or
 * [remainingMillis] poll with a successful read drops the confirmation. While the source keeps failing,
 * [OverrideUiState.Confirming] can persist, but a second tap is rejected with [OverrideRejection.SOURCE_UNAVAILABLE]
 * (fail closed) and never reaches [PassengerOverride.confirm]. A nested [leave] or [onStart] is dropped the same
 * way, so cancel and start signals must come from outside any source call.
 *
 * Thread-safe. Lock order: this lock, then [DrivingInputs.read] (every read happens under this lock,
 * so the epoch matches the pending step) or [PassengerOverride]'s own lock; neither calls back into
 * this class, and the [DrivingStateSource] must not block. The lock is held across [PassengerOverride.request] and
 * [PassengerOverride.confirm], so a [leave] either runs before the step (nothing is left to confirm) or
 * after the grant (a grant is not undone). [timeoutMillis] may shorten the timer, never lengthen it.
 *
 * [config] is [PassengerOverride.config]; a different one is rejected at construction.
 */
class OverrideConfirmation(
    private val clock: Clock,
    private val inputs: DrivingInputs,
    private val override: PassengerOverride,
    config: OverrideConfig = override.config,
    timeoutMillis: Long = config.challengeMillis,
) {
    init {
        require(config == override.config) { "config differs from the override's" }
        require(timeoutMillis in (config.minConfirmDelayMillis + 1)..config.challengeMillis) { "timeout" }
    }

    private val timeoutNanos = timeoutMillis * NANOS_PER_MILLI

    private class Pending(val challenge: OverrideChallenge, val at: Long, val epoch: Long)

    private val lock = Any()
    private var pending: Pending? = null
    private var active = false

    /** Runs [body] under the lock. A call that re-enters from inside [body] (a source calling back) throws. */
    private inline fun <T> guarded(body: () -> T): T = synchronized(lock) {
        check(!active) { "re-entrant call into OverrideConfirmation" }
        active = true
        try {
            body()
        } finally {
            active = false
        }
    }

    /** Applies the timeout and the end of the restriction, then says whether the confirmation shows. */
    fun state(): OverrideUiState = guarded {
        applyEndsLocked()
        if (pending == null) OverrideUiState.Idle else OverrideUiState.Confirming
    }

    /** Milliseconds left on the confirmation (rounded up), or null when none shows. Poll-only, like [state]. */
    fun remainingMillis(): Long? = guarded {
        applyEndsLocked()
        val p = pending ?: return null
        val left = timeoutNanos - (clock.monotonicNanos() - p.at)
        (left + NANOS_PER_MILLI - 1) / NANOS_PER_MILLI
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
        guarded {
            pending = null
            override.cancel()
        }
    }

    /** Every start path ends the override and the confirmation. */
    fun onStart(path: StartPath) {
        guarded {
            pending = null
            override.onStart(path)
        }
    }

    private fun first(): OverrideOutcome = guarded {
        expireLocked()
        if (pending != null) return OverrideOutcome.Ignored
        val epoch = inputs.read().parkedEpoch
        when (val r = override.request()) {
            is OverrideRequestResult.Started -> {
                // The stamp follows request(); the gap is not part of the 10 s the override measures.
                pending = Pending(r.challenge, clock.monotonicNanos(), epoch)
                OverrideOutcome.ConfirmationRequested
            }
            OverrideRequestResult.NotRestricted -> OverrideOutcome.NotRestricted
        }
    }

    private fun second(): OverrideOutcome = guarded {
        expireLocked()
        val taken = pending ?: return OverrideOutcome.Ignored
        pending = null
        if (taken.epoch < 0L) {
            override.cancel()
            return OverrideOutcome.Rejected(OverrideRejection.SOURCE_UNAVAILABLE)
        }
        when (val r = override.confirm(taken.challenge)) {
            OverrideConfirmResult.Granted -> OverrideOutcome.Lifted
            is OverrideConfirmResult.Rejected -> OverrideOutcome.Rejected(r.reason)
        }
    }

    /** Caller holds [lock]. The timeout, then the end of the restriction (effective PARKED or a new parked epoch). */
    private fun applyEndsLocked() {
        expireLocked()
        val p = pending ?: return
        val reading = inputs.read()
        if (reading.effective == DrivingState.PARKED || reading.parkedEpoch != p.epoch) {
            pending = null
            override.cancel()
        }
    }

    /** Caller holds [lock]. A clock that went backwards counts as expired. */
    private fun expireLocked() {
        val p = pending ?: return
        val elapsed = clock.monotonicNanos() - p.at
        if (elapsed < 0L || elapsed >= timeoutNanos) {
            pending = null
            override.cancel()
        }
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
