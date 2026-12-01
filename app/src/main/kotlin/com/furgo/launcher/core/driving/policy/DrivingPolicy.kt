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

    val isAllowed: Boolean get() = this !is Blocked
}

/** Where the policy reads the raw driving state (UNKNOWN included). Production: the state machine's `state()`. */
fun interface DrivingStateSource {
    fun state(): DrivingState
}

/**
 * The setup-action table. Every setup surface registers its action with [register] and asks [decide]
 * before it opens (REQ-SYS-123). It can read the passenger override but never grants it.
 *
 * Fail closed: an unregistered action is blocked in every state; a source that throws counts as UNKNOWN;
 * UNKNOWN follows [unknownPolicy], whose restricted default is [UnknownPolicy.AS_MOVING] (REQ-SYS-121).
 *
 * Row for STOPPED: blocked, the same as MOVING, until the T-023 decision (HD-10) says otherwise.
 *
 * Thread-safe.
 */
class DrivingPolicy(
    private val source: DrivingStateSource,
    private val override: OverrideStatus,
    private val unknownPolicy: UnknownPolicy = UnknownPolicy.AS_MOVING,
) {
    private val lock = Any()
    private val registered = LinkedHashSet<SetupAction>(SetupActions.ALL)

    /** Adds [action] to the table. Registering the same action again changes nothing. */
    fun register(action: SetupAction) {
        synchronized(lock) { registered.add(action) }
    }

    fun isRegistered(action: SetupAction): Boolean = synchronized(lock) { action in registered }

    fun registeredActions(): Set<SetupAction> = synchronized(lock) { registered.toSet() }

    /**
     * Allowed in PARKED (and in UNKNOWN only when [unknownPolicy] is AS_PARKED); blocked otherwise unless
     * the override is active.
     */
    fun decide(action: SetupAction): PolicyDecision {
        if (!isRegistered(action)) return PolicyDecision.Blocked(BlockReason.UNREGISTERED)
        val raw = sample()
        val overridden = override.activeFor(raw)
        val reason = reasonFor(raw) ?: return PolicyDecision.Allowed
        return if (overridden) PolicyDecision.AllowedByOverride else PolicyDecision.Blocked(reason)
    }

    private fun sample(): DrivingState = try {
        source.state()
    } catch (_: Exception) {
        DrivingState.UNKNOWN
    }

    private fun reasonFor(state: DrivingState): BlockReason? = when (state) {
        DrivingState.PARKED -> null
        DrivingState.MOVING -> BlockReason.MOVING
        DrivingState.STOPPED -> BlockReason.STOPPED
        DrivingState.UNKNOWN ->
            if (unknownPolicy == UnknownPolicy.AS_PARKED) null else BlockReason.UNKNOWN
    }
}
