package com.furgo.launcher.core.driving.policy

import com.furgo.launcher.core.driving.state.DrivingState
import com.furgo.launcher.core.driving.state.UnknownPolicy

/** Why a setup action is blocked. */
enum class BlockReason { MOVING, STOPPED, UNKNOWN, UNREGISTERED }

/** The answer for one setup action (REQ-SYS-123). */
sealed interface PolicyDecision {
    object Allowed : PolicyDecision

    /** Blocked by the driving state, but lifted by the passenger override (REQ-SYS-124). */
    object AllowedByOverride : PolicyDecision

    data class Blocked(val reason: BlockReason) : PolicyDecision

    val isAllowed: Boolean get() = this === Allowed || this === AllowedByOverride
}

/**
 * Where the policy reads the driving state. Production: a thin adapter over [DrivingStateMachine]
 * (`state()` and `parkedEpoch()`).
 *
 * A production source is a direct pass-through to [DrivingStateMachine]: no blocking, and no callback
 * into the override flow or the policy. Both calls must be quick and non-blocking (a memory read, no I/O, no waiting on another thread):
 * callers such as `OverrideConfirmation` and `SetupFlow` call them while holding their own lock. A throwing source
 * reads as MOVING.
 */
interface DrivingStateSource {
    /** The raw state, UNKNOWN included. */
    fun state(): DrivingState

    /** Changes every time the state enters PARKED, whether or not anyone polled (see `DrivingStateMachine.parkedEpoch`). */
    fun parkedEpoch(): Long
}

/** One look at the driving state. [parkedEpoch] is -1 when the source failed. */
data class DrivingReading(val raw: DrivingState, val effective: DrivingState, val parkedEpoch: Long)

/**
 * The one state source and the one [UnknownPolicy] that [DrivingPolicy] and [PassengerOverride] share,
 * so they cannot drift apart.
 *
 * Fail closed: a source that throws reads as MOVING, whatever [unknownPolicy] says; AS_PARKED applies
 * only to a real UNKNOWN reading.
 */
class DrivingInputs(
    private val source: DrivingStateSource,
    val unknownPolicy: UnknownPolicy = UnknownPolicy.AS_MOVING,
) {
    /**
     * Takes no lock of its own and calls the source on the caller's thread. [PassengerOverride] reads
     * before taking its own lock; `OverrideConfirmation` and `SetupFlow` (through the policy) read while holding their lock, so the source
     * must be non-blocking and must never call back into either class.
     */
    fun read(): DrivingReading = try {
        val raw = source.state()
        val epoch = source.parkedEpoch()
        val effective = when {
            raw != DrivingState.UNKNOWN -> raw
            unknownPolicy == UnknownPolicy.AS_PARKED -> DrivingState.PARKED
            else -> DrivingState.UNKNOWN
        }
        DrivingReading(raw, effective, epoch)
    } catch (_: Exception) {
        DrivingReading(DrivingState.MOVING, DrivingState.MOVING, -1L)
    }
}

/**
 * The setup-action table. Every setup surface registers its action with [register] and asks [decide]
 * before it opens (REQ-SYS-123). It can read the passenger override but never grants it.
 *
 * Fail closed: an unregistered action is blocked in every state; UNKNOWN blocks unless the shared
 * [DrivingInputs] says AS_PARKED (REQ-SYS-121, default AS_MOVING).
 *
 * Row for STOPPED: blocked, the same as MOVING, until the T-023 decision (HD-10) says otherwise.
 *
 * Thread-safe.
 */
class DrivingPolicy(
    private val inputs: DrivingInputs,
    private val override: OverrideStatus,
) {
    private val lock = Any()
    private val registered = LinkedHashSet<SetupAction>(SetupActions.ALL)

    /**
     * Adds [action] to the table. Registering the same action again changes nothing. Returns false, and
     * leaves the action unregistered (so blocked), when the table already holds [MAX_ACTIONS].
     */
    fun register(action: SetupAction): Boolean = synchronized(lock) {
        action in registered || (registered.size < MAX_ACTIONS && registered.add(action))
    }

    fun isRegistered(action: SetupAction): Boolean = synchronized(lock) { action in registered }

    fun registeredActions(): Set<SetupAction> = synchronized(lock) { registered.toSet() }

    /**
     * Allowed when the effective state is PARKED; blocked otherwise unless the override is active.
     */
    fun decide(action: SetupAction): PolicyDecision {
        if (!isRegistered(action)) return PolicyDecision.Blocked(BlockReason.UNREGISTERED)
        val reading = inputs.read()
        val overridden = override.activeFor(reading)
        val reason = reasonFor(reading) ?: return PolicyDecision.Allowed
        return if (overridden) PolicyDecision.AllowedByOverride else PolicyDecision.Blocked(reason)
    }

    companion object {
        const val MAX_ACTIONS = 128
    }

    private fun reasonFor(reading: DrivingReading): BlockReason? = when (reading.effective) {
        DrivingState.PARKED -> null
        DrivingState.MOVING -> BlockReason.MOVING
        DrivingState.STOPPED -> BlockReason.STOPPED
        DrivingState.UNKNOWN -> BlockReason.UNKNOWN
    }
}
