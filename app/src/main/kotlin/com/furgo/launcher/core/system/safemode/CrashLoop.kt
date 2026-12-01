package com.furgo.launcher.core.system.safemode

import com.furgo.launcher.core.common.Clock

/** Proposal (architecture.md section 15): crashes that make a loop. Field use may change it. */
const val CRASH_LOOP_MAX_CRASHES_PROPOSAL: Int = 3

/** Proposal (architecture.md section 15): a crash counts when it comes this soon after a start. */
const val CRASH_LOOP_WINDOW_MILLIS_PROPOSAL: Long = 60_000L

/** [maxCrashes] counted crashes trigger safe mode; a crash counts when it is at most [windowMillis] after the start. */
data class CrashLoopConfig(
    val maxCrashes: Int = CRASH_LOOP_MAX_CRASHES_PROPOSAL,
    val windowMillis: Long = CRASH_LOOP_WINDOW_MILLIS_PROPOSAL,
) {
    init {
        require(maxCrashes >= 1) { "maxCrashes must be at least 1" }
        require(windowMillis >= 0) { "window cannot be negative" }
    }
}

/** One counted crash. [componentId] is the widget provider or plugin it was attributed to, or null. */
data class CrashRecord(val componentId: String?)

/**
 * What survives between starts. [startNanos] is [Clock.monotonicNanos] of the latest start, or null
 * when none is known.
 */
data class CrashLoopState(
    val startNanos: Long? = null,
    val crashes: List<CrashRecord> = emptyList(),
)

/**
 * Persistence seam (REQ-SYS-050). Production must survive process death and should drop the state
 * when the device reboots; the detector also drops a start stamp ahead of the clock. This slice
 * ships no production implementation.
 */
interface CrashLoopStore {
    fun load(): CrashLoopState
    fun save(state: CrashLoopState)
}

/** The groups safe mode can suspend. The driving-state gate and the reverse camera path are not here, by design. */
enum class SuspendedKind {
    THIRD_PARTY_ITEMS,
    AUTOSTART_CHAIN,
    RETURN_TO_HOME,
}

/** What the next start suspends (REQ-SYS-050, REQ-SYS-051). */
sealed interface SafeModeDecision {
    /** Open normally. */
    data object Normal : SafeModeDecision

    /** Safe mode, attributed: only these widget providers or plugins are suspended. */
    data class SuspendComponents(val componentIds: Set<String>) : SafeModeDecision {
        init {
            require(componentIds.isNotEmpty()) { "no components to suspend" }
        }
    }

    /** Safe mode, not attributed: all third-party items, the autostart chain and return-to-home. */
    data object SuspendAll : SafeModeDecision {
        val kinds: Set<SuspendedKind> = SuspendedKind.entries.toSet()
    }

    val isSafeMode: Boolean get() = this !is Normal
}

/**
 * Counts crashes shortly after a start and decides the next start (REQ-SYS-050, REQ-SYS-051).
 *
 * Call [onStart] once per process start, [recordCrash] from the uncaught-exception path, and
 * [checkStable] now and then while running. Not thread-safe: call from one thread or lock outside.
 *
 * Deciding safe mode consumes the counted crashes, so the start after a safe-mode start is normal
 * unless it crashes again. A crash with no known start, or later than the window after it, is not
 * counted and clears the count: the run before it was stable.
 *
 * Attribution rule: when every counted crash names a component the decision suspends those
 * components only; one crash without a name makes the whole loop unattributed.
 */
class CrashLoopDetector(
    private val store: CrashLoopStore,
    private val clock: Clock,
    private val config: CrashLoopConfig = CrashLoopConfig(),
) {
    /** Decides this start from the stored crashes, then stamps the start. */
    fun onStart(): SafeModeDecision {
        val now = clock.monotonicNanos()
        val state = store.load()
        val decision = decide(state.crashes)
        val crashes = if (decision.isSafeMode) emptyList() else state.crashes
        store.save(CrashLoopState(now, crashes))
        return decision
    }

    /** Records a crash. Counted only when it comes within the window after the current start. */
    fun recordCrash(componentId: String? = null) {
        val state = store.load()
        if (withinWindow(state.startNanos)) {
            store.save(state.copy(crashes = state.crashes + CrashRecord(componentId)))
        } else {
            store.save(state.copy(crashes = emptyList()))
        }
    }

    /** Clears the count once the run is past the window; returns true when it did. */
    fun checkStable(): Boolean {
        val state = store.load()
        if (withinWindow(state.startNanos) || state.crashes.isEmpty()) return false
        store.save(state.copy(crashes = emptyList()))
        return true
    }

    private fun withinWindow(startNanos: Long?): Boolean {
        val now = clock.monotonicNanos()
        // A stamp ahead of now means the monotonic clock restarted: the start is unknown.
        if (startNanos == null || startNanos < 0 || startNanos > now) return false
        return (now - startNanos) / NANOS_PER_MILLI <= config.windowMillis
    }

    private fun decide(crashes: List<CrashRecord>): SafeModeDecision {
        if (crashes.size < config.maxCrashes) return SafeModeDecision.Normal
        val ids = crashes.map { it.componentId }
        return if (ids.all { it != null }) {
            SafeModeDecision.SuspendComponents(ids.filterNotNull().toSet())
        } else {
            SafeModeDecision.SuspendAll
        }
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
