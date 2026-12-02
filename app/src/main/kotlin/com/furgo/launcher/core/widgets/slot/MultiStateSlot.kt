package com.furgo.launcher.core.widgets.slot

import com.furgo.launcher.core.common.Clock
import com.furgo.launcher.core.driving.state.DrivingState

/**
 * The state of one multi-state slot (REQ-PLUG-030, -031, -032). Pure logic: no timers, no threads.
 * Every call applies the current inputs, so a switch the dwell or hold time deferred happens at the first
 * call after the time has passed. Thread-safe.
 *
 * - [cycle] shows the next usable member and wraps. It is a manual action: it starts the hold.
 * - Automatic mode shows the highest-priority usable member whose source is active, else the first usable
 *   member in member order. Only the inputs at the time of the check count, so a source that flips back and
 *   forth inside the dwell time causes no switch. When a higher-priority member clears, the next check
 *   returns to the member that is then the best.
 * - No automatic switch within [MultiSlotTiming.dwellMillis] of the last change, within
 *   [MultiSlotTiming.holdMillis] of the last cycle or touch, or while the user touches the slot.
 * - Restricted (driving state MOVING or UNKNOWN, fail closed; the initial state is UNKNOWN): members that are
 *   not allowed while restricted are never shown. The visible member is replaced at once if it is one of
 *   them, as it is when it goes stale or empty. Activity of non-guidance members is frozen at its value
 *   when the restriction began, so only guidance start and end switch the slot; the live values apply
 *   when the restriction ends.
 */
class MultiStateSlot(
    private val clock: Clock,
    private val config: MultiSlotConfig,
    private val timing: MultiSlotTiming = MultiSlotTiming(),
    automatic: Boolean = true,
) {
    private val lock = Any()
    private val byId = config.members.associateBy { it.id }
    private val signals = HashMap<String, MemberSignal>()
    private var frozenActive: Map<String, Boolean>? = null
    private var automatic = automatic
    private var touching = false
    private var visibleId: String? = null
    private var lastChangeNanos: Long? = null
    private var lastManualNanos: Long? = null
    private var drivingRestricted = true

    init {
        frozenActive = snapshotActive()
    }

    /** Records what [id]'s source reports. An id that is not a member is ignored. */
    fun update(id: String, signal: MemberSignal) {
        synchronized(lock) {
            if (id in byId) signals[id] = signal
            apply()
        }
    }

    fun setDrivingState(state: DrivingState) {
        synchronized(lock) {
            val restricted = state == DrivingState.MOVING || state == DrivingState.UNKNOWN
            if (restricted && frozenActive == null) frozenActive = snapshotActive()
            if (!restricted) frozenActive = null
            drivingRestricted = restricted
            apply()
        }
    }

    fun setAutomatic(on: Boolean) {
        synchronized(lock) {
            automatic = on
            apply()
        }
    }

    /** The user presses the slot. Automatic switching waits until [touchEnded] plus the hold time. */
    fun touchStarted() {
        synchronized(lock) { touching = true }
    }

    fun touchEnded() {
        synchronized(lock) {
            if (touching) lastManualNanos = clock.monotonicNanos()
            touching = false
            apply()
        }
    }

    /** The id of the member to show now, or null when no member is usable. */
    fun visible(): String? = synchronized(lock) {
        apply()
        visibleId
    }

    /** One tap on the cycle target. Returns the visible member afterwards. */
    fun cycle(): String? = synchronized(lock) {
        apply()
        val now = clock.monotonicNanos()
        lastManualNanos = now
        val usable = config.members.filter { eligible(it) }
        val current = visibleId
        if (usable.isNotEmpty()) {
            val at = usable.indexOfFirst { it.id == current }
            val next = usable[(at + 1) % usable.size].id
            if (next != current) show(next, now)
        }
        visibleId
    }

    private fun snapshotActive(): Map<String, Boolean> =
        config.members.associate { it.id to (signals[it.id]?.active == true) }

    private fun signalOf(id: String): MemberSignal = signals[id] ?: MemberSignal.ABSENT

    private fun eligible(m: SlotMemberSpec): Boolean =
        signalOf(m.id).usable && (!drivingRestricted || m.allowedWhileRestricted)

    private fun effectiveActive(m: SlotMemberSpec): Boolean {
        val frozen = frozenActive
        return if (drivingRestricted && frozen != null && !m.isGuidance) {
            frozen[m.id] == true
        } else {
            signalOf(m.id).active
        }
    }

    private fun show(id: String?, now: Long) {
        visibleId = id
        lastChangeNanos = now
    }

    private fun apply() {
        val now = clock.monotonicNanos()
        val current = visibleId?.let { byId[it] }
        if (current == null || !eligible(current)) {
            val next = if (automatic) best()?.id else config.members.firstOrNull { eligible(it) }?.id
            if (next != visibleId) show(next, now)
            return
        }
        if (!automatic || touching) return
        if (elapsed(lastChangeNanos, now) < timing.dwellMillis) return
        if (elapsed(lastManualNanos, now) < timing.holdMillis) return
        val target = best() ?: return
        if (target.id != visibleId) show(target.id, now)
    }

    private fun best(): SlotMemberSpec? =
        config.priority.asSequence().mapNotNull { byId[it] }.firstOrNull { eligible(it) && effectiveActive(it) }
            ?: config.members.firstOrNull { eligible(it) }

    /** Millis since [since], or Long.MAX_VALUE when it never happened. A clock that went back counts as just now. */
    private fun elapsed(since: Long?, now: Long): Long =
        if (since == null) Long.MAX_VALUE else maxOf(0L, now - since) / NANOS_PER_MILLI

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
