package com.furgo.launcher.core.widgets.slot

import com.furgo.launcher.core.common.Clock

/**
 * The state of one multi-state slot (REQ-PLUG-030, -031, -032). Pure logic: no timers, no threads.
 * A check happens on every call; a switch the dwell or hold time deferred happens at the first call after
 * the time has passed. The UI schedules that call from [nextCheckAtNanos]. Thread-safe.
 *
 * - [cycle] shows the next usable member and wraps. It is the only manual action and the only thing that
 *   starts the hold. It starts from the member the user last saw ([visible]); it never applies a pending
 *   automatic switch first, so one tap is one jump. Only the replacement of an unusable member is applied
 *   before it (the user could not see that one anyway).
 * - Automatic mode shows the highest-priority usable member whose source is active, else the first usable
 *   member in member order. Only the inputs at the time of the check count, so a source that flips back and
 *   forth inside the dwell time causes no switch. When a higher-priority member clears, the next check
 *   returns to the member that is then the best.
 *   Spec conflict, left to the owner: REQ-PLUG-031's acceptance text says a slot ordered
 *   [navigation, media, clock] shows clock when nothing is active; the issue (T-136) says the first member.
 *   This class follows the issue (navigation).
 * - No automatic switch within [MultiSlotTiming.dwellMillis] of the last change or within
 *   [MultiSlotTiming.holdMillis] of the last cycle. A monotonic clock that went back counts the last change
 *   as just now.
 * - Restricted ([setRestricted]; the initial value is true, fail closed). The caller passes the one REQ-UX-024
 *   restricted value of the driving policy; what counts as restricted (Stopped, Unknown) is not decided here.
 *   While restricted: a member that is not allowed while restricted is never shown, and the visible member is
 *   replaced at once if it is one, or if it goes stale or empty, but never faster than once per second
 *   (an unusable member is then hidden and its replacement waits). The only automatic switch otherwise is
 *   one caused by a guidance member whose activity changed since the restriction began (start or end),
 *   and only to a live guidance member or back to the member shown before it; when guidance ends and no
 *   earlier member is known, the slot stays on the guidance member until the restriction ends. It is still
 *   held back by hold and by the longer of the dwell and one second. The replacement of an unusable member
 *   is the return member if usable, else the first usable member. A switch that dwell or hold deferred before the restriction does not
 *   fire during it; it is evaluated again when the restriction ends. Non-guidance activity is frozen at its
 *   value when the restriction began.
 *
 * Trust: [SlotMemberSpec.isGuidance] and [SlotMemberSpec.allowedWhileRestricted] must be set by the launcher,
 * never taken from plugin input. [update] does not authenticate its caller: the integration slice must give
 * each source a handle bound to one member id.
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
    private var automatic = automatic
    private var restricted = true
    private var frozenActive: Map<String, Boolean> = snapshotActive()
    private var guidanceChanged = false
    private var returnId: String? = null
    private var visibleId: String? = null
    private var lastChangeNanos: Long? = null
    private var lastManualNanos: Long? = null

    /** Records what [id]'s source reports. An id that is not a member is ignored. */
    fun update(id: String, signal: MemberSignal) {
        synchronized(lock) {
            val member = byId[id] ?: return
            val before = liveActive(member)
            signals[id] = signal
            if (member.isGuidance && liveActive(member) != before) guidanceChanged = true
            apply()
        }
    }

    /**
     * [value] is the REQ-UX-024 restricted value, as the driving policy decides it. How Stopped and Unknown
     * map to it is not decided here (T-023). Repeating the current value changes nothing.
     */
    fun setRestricted(value: Boolean) {
        synchronized(lock) {
            if (value == restricted) return
            restricted = value
            guidanceChanged = false
            returnId = null
            if (value) frozenActive = snapshotActive()
            apply()
        }
    }

    fun setAutomatic(on: Boolean) {
        synchronized(lock) {
            automatic = on
            apply()
        }
    }

    /** The id of the member to show now, or null when no member is usable. */
    fun visible(): String? = synchronized(lock) {
        apply()
        visibleId
    }

    /** One tap on the cycle target. Returns the visible member afterwards. Starts the hold. */
    fun cycle(): String? = synchronized(lock) {
        val now = clock.monotonicNanos()
        clampClocks(now)
        replaceUnusable(now)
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

    /**
     * The monotonic time (same base as [Clock.monotonicNanos]) at which a deferred automatic switch becomes
     * allowed, or null when none is waiting. A value at or before now means the switch is allowed already
     * and the next [visible] call applies it. The UI calls [visible] at that time.
     */
    fun nextCheckAtNanos(): Long? = synchronized(lock) {
        apply()
        val now = clock.monotonicNanos()
        if (restricted && visibleId == null && config.members.any { eligible(it) }) {
            return lastChangeNanos?.plus(MIN_RESTRICTED_GAP_MILLIS * NANOS_PER_MILLI) ?: now
        }
        if (!switchWanted()) return null
        val dwellEnd = lastChangeNanos?.plus(dwellMillis() * NANOS_PER_MILLI) ?: now
        val holdEnd = lastManualNanos?.plus(timing.holdMillis * NANOS_PER_MILLI) ?: now
        maxOf(dwellEnd, holdEnd)
    }

    private fun snapshotActive(): Map<String, Boolean> =
        config.members.associate { it.id to (signals[it.id]?.let { s -> s.active && s.usable } == true) }

    private fun signalOf(id: String): MemberSignal = signals[id] ?: MemberSignal.ABSENT

    private fun liveActive(m: SlotMemberSpec): Boolean = signalOf(m.id).let { it.active && it.usable }

    private fun eligible(m: SlotMemberSpec): Boolean =
        signalOf(m.id).usable && (!restricted || m.allowedWhileRestricted)

    private fun effectiveActive(m: SlotMemberSpec): Boolean =
        if (restricted && !m.isGuidance) frozenActive[m.id] == true else liveActive(m)

    private fun best(): SlotMemberSpec? =
        config.priority.asSequence().mapNotNull { byId[it] }.firstOrNull { eligible(it) && effectiveActive(it) }
            ?: config.members.firstOrNull { eligible(it) }

    private fun show(id: String?, now: Long) {
        visibleId = id
        lastChangeNanos = now
    }

    private fun clampClocks(now: Long) {
        lastChangeNanos?.let { if (now < it) lastChangeNanos = now }
        lastManualNanos?.let { if (now < it) lastManualNanos = now }
    }

    /**
     * Replaces a visible member that can no longer be shown, ignoring dwell and hold. True if it did.
     * While restricted, replacements keep [MIN_RESTRICTED_GAP_MILLIS] between changes (REQ-UX-015): when
     * that floor blocks, an unusable member is hidden (null, the placeholder) and the replacement waits.
     * Hiding does not restart the floor.
     */
    private fun replaceUnusable(now: Long): Boolean {
        val current = visibleId?.let { byId[it] }
        if (current != null && eligible(current)) return false
        val next = when {
            restricted -> returnId?.let { byId[it] }?.takeIf { eligible(it) }?.id
                ?: config.members.firstOrNull { eligible(it) }?.id
            automatic -> best()?.id
            else -> config.members.firstOrNull { eligible(it) }?.id
        }
        if (next == visibleId) return false
        if (restricted && next != null && elapsedMillis(lastChangeNanos, now) < MIN_RESTRICTED_GAP_MILLIS) {
            if (visibleId == null) return false
            visibleId = null
            return true
        }
        show(next, now)
        return true
    }

    /**
     * The member automatic mode wants. Restricted, it is only a live guidance member, or else the member shown
     * before the guidance change; never a non-guidance member picked from activity frozen before the restriction.
     */
    private fun target(): SlotMemberSpec? {
        if (!restricted) return best()
        val guidance = config.priority.asSequence().mapNotNull { byId[it] }
            .firstOrNull { it.isGuidance && eligible(it) && liveActive(it) }
        if (guidance != null) return guidance
        val current = visibleId?.let { byId[it] }
        if (current != null && !current.isGuidance) return current
        return returnId?.let { byId[it] }?.takeIf { eligible(it) } ?: current
    }

    private fun dwellMillis(): Long =
        if (restricted) maxOf(timing.dwellMillis, MIN_RESTRICTED_GAP_MILLIS) else timing.dwellMillis

    /** True when automatic mode would change the visible member if time allowed it. */
    private fun switchWanted(): Boolean {
        if (!automatic || visibleId == null) return false
        if (restricted && !guidanceChanged) return false
        val target = target() ?: return false
        return target.id != visibleId
    }

    private fun apply() {
        val now = clock.monotonicNanos()
        clampClocks(now)
        if (replaceUnusable(now)) return
        if (!automatic || (restricted && !guidanceChanged)) return
        val target = target()
        if (target == null || target.id == visibleId) {
            guidanceChanged = false
            return
        }
        if (elapsedMillis(lastChangeNanos, now) < dwellMillis()) return
        if (elapsedMillis(lastManualNanos, now) < timing.holdMillis) return
        guidanceChanged = false
        val current = visibleId?.let { byId[it] }
        returnId = if (restricted && target.isGuidance && current != null && !current.isGuidance) current.id else null
        show(target.id, now)
    }

    /** Millis since [since], or Long.MAX_VALUE when it never happened. */
    private fun elapsedMillis(since: Long?, now: Long): Long =
        if (since == null) Long.MAX_VALUE else (now - since) / NANOS_PER_MILLI

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
        const val MIN_RESTRICTED_GAP_MILLIS = 1_000L
    }
}
