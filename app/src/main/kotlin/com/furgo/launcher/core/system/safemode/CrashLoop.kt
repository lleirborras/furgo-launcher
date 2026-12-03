package com.furgo.launcher.core.system.safemode

import com.furgo.launcher.core.common.Clock
import java.util.Locale

/** Proposal (architecture.md section 15): crashes that make a loop. Field use may change it. */
const val CRASH_LOOP_MAX_CRASHES_PROPOSAL: Int = 3

/** Proposal (architecture.md section 15): a crash counts when it comes this soon after a start. */
const val CRASH_LOOP_WINDOW_MILLIS_PROPOSAL: Long = 60_000L

/** Proposal (architecture.md section 15): most packages one attributed suspension may name. */
const val SAFE_MODE_MAX_PACKAGES_PROPOSAL: Int = 8

/** Proposal (architecture.md section 15): most components one attributed suspension may name. */
const val SAFE_MODE_MAX_COMPONENTS_PROPOSAL: Int = 16

/**
 * [maxCrashes] counted crashes trigger safe mode; a crash counts when it is at most [windowMillis] after the start.
 * An attributed suspension that would name more than [maxSuspendedPackages] packages or
 * [maxSuspendedComponents] components escalates to [SafeModeDecision.SuspendAll].
 */
data class CrashLoopConfig(
    val maxCrashes: Int = CRASH_LOOP_MAX_CRASHES_PROPOSAL,
    val windowMillis: Long = CRASH_LOOP_WINDOW_MILLIS_PROPOSAL,
    val maxSuspendedPackages: Int = SAFE_MODE_MAX_PACKAGES_PROPOSAL,
    val maxSuspendedComponents: Int = SAFE_MODE_MAX_COMPONENTS_PROPOSAL,
) {
    init {
        require(maxCrashes >= 1) { "maxCrashes must be at least 1" }
        require(windowMillis >= 0) { "window cannot be negative" }
        require(maxSuspendedPackages >= 1) { "maxSuspendedPackages must be at least 1" }
        require(maxSuspendedComponents >= maxSuspendedPackages) {
            "maxSuspendedComponents must be at least maxSuspendedPackages"
        }
    }
}

/**
 * A third-party widget provider or plugin, named by package and class. First-party code cannot be
 * built here, so no [SafeModeDecision] can suspend the driving-state gate or the reverse camera path.
 * Use [of]; it throws [IllegalArgumentException] for anything malformed. The caller passes the
 * launcher's own application id, taken from the build or the system, never a literal. A package equal
 * to or under the launcher's own, ignoring case, is rejected.
 */
@JvmInline
value class ThirdPartyComponent private constructor(val flattened: String) {
    val packageName: String get() = flattened.substringBefore('/')

    companion object {
        private const val MAX_LENGTH = 255
        private val PACKAGE = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
        private val CLASS_NAME = Regex("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*")

        fun of(packageName: String, className: String, firstPartyPackage: String): ThirdPartyComponent {
            require(PACKAGE.matches(firstPartyPackage)) {
                "first-party package must be a plain dotted package name with no padding"
            }
            require(packageName.isNotBlank() && className.isNotBlank()) { "package and class must not be blank" }
            require(packageName.length + className.length + 1 <= MAX_LENGTH) { "component name too long" }
            require(PACKAGE.matches(packageName)) { "invalid package name" }
            require(CLASS_NAME.matches(className)) { "invalid class name" }
            val own = firstPartyPackage.lowercase(Locale.ROOT)
            val candidate = packageName.lowercase(Locale.ROOT)
            require(candidate != own && !candidate.startsWith("$own.")) {
                "first-party code cannot be suspended"
            }
            return ThirdPartyComponent("$packageName/$className")
        }

        /**
         * Like [of] for names a crash handler reads from outside: returns null instead of throwing for
         * a malformed or first-party name. A null is recorded as an unattributed crash. A bad
         * [firstPartyPackage] is a programming error and still throws.
         */
        fun ofOrNull(packageName: String, className: String, firstPartyPackage: String): ThirdPartyComponent? {
            require(PACKAGE.matches(firstPartyPackage)) {
                "first-party package must be a plain dotted package name with no padding"
            }
            return try {
                of(packageName, className, firstPartyPackage)
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
}

/** One counted crash. [component] is the third-party item it was attributed to, or null. */
data class CrashRecord(val component: ThirdPartyComponent?)

/**
 * What survives between starts. [startNanos] is [Clock.monotonicNanos] of the latest start, or null
 * when none is known. [crashes] holds at most the configured maximum. [suspension] is the persisted
 * safe-mode decision; it changes only through [CrashLoopDetector.reenable] and [CrashLoopDetector.reenableAll]
 * (or escalation), never by time.
 */
data class CrashLoopState(
    val startNanos: Long? = null,
    val crashes: List<CrashRecord> = emptyList(),
    val suspension: SafeModeDecision = SafeModeDecision.Normal,
)

/**
 * Persistence seam (REQ-SYS-050). Production must survive process death and reboot. After a reboot it
 * may drop only [CrashLoopState.startNanos] and the counted crashes, never the suspension; the
 * detector itself ignores a start stamp ahead of the clock. [load] must
 * not throw: on a missing or corrupt file it returns an empty [CrashLoopState]. This slice ships no
 * production implementation.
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

/** What a start suspends (REQ-SYS-050, REQ-SYS-051). */
sealed interface SafeModeDecision {
    /** Open normally. */
    data object Normal : SafeModeDecision

    /** Safe mode, attributed: only these widget providers or plugins are suspended. */
    data class SuspendComponents(val components: Set<ThirdPartyComponent>) : SafeModeDecision {
        init {
            require(components.isNotEmpty()) { "no components to suspend" }
        }
    }

    /** Safe mode, not attributed: all third-party items, the autostart chain and return-to-home. */
    data object SuspendAll : SafeModeDecision {
        val kinds: Set<SuspendedKind> = SuspendedKind.entries.toSet()
    }

    val isSafeMode: Boolean get() = this !is Normal
}

/**
 * Counts crashes shortly after a start and decides each start (REQ-SYS-050, REQ-SYS-051).
 *
 * Call [onStart] first in Application.onCreate, before any crash handler or third-party work. Then
 * call [recordCrash] from the uncaught-exception path and [checkStable] now and then while running.
 * Not thread-safe: call from one thread or lock outside.
 *
 * Safe mode persists: once decided it stays, and every start returns it, until [reenable] or
 * [reenableAll] clears it. A crash during a safe-mode start does not end it. If a start that is
 * already suspending components reaches the crash threshold again, the decision may escalate to
 * [SafeModeDecision.SuspendAll] (see below).
 *
 * A crash is counted when it comes at most the window after the start. A crash later than that,
 * or with no known start, is not counted and clears the count: the run before it was stable.
 * Counting is cumulative over crashes each within the window of its own start, so crashes 61 s or
 * more after each start never trigger safe mode. A crash recorded before [onStart] ran in this
 * process is counted. Only the first crash of a process counts.
 *
 * While components are suspended, a new loop adds the newly named components (within the package and
 * component caps of [CrashLoopConfig]), and escalates when a counted crash is unattributed or names a
 * component that is already suspended. A second provider of an already-suspended package is added, not
 * escalated.
 * Per-item re-enable under [SafeModeDecision.SuspendAll] belongs to T-072.
 *
 * Attribution rule: when every counted crash names a component the decision suspends those
 * components only; one crash without a name makes the whole loop unattributed.
 */
class CrashLoopDetector(
    private val store: CrashLoopStore,
    private val clock: Clock,
    private val config: CrashLoopConfig = CrashLoopConfig(),
) {
    private val windowNanos: Long =
        if (config.windowMillis > Long.MAX_VALUE / NANOS_PER_MILLI) Long.MAX_VALUE else config.windowMillis * NANOS_PER_MILLI
    private var startedInProcess = false
    private var crashRecordedInProcess = false

    /** Returns what this start suspends, then stamps the start. */
    fun onStart(): SafeModeDecision {
        val now = clock.monotonicNanos()
        val state = store.load()
        val atThreshold = state.crashes.size >= config.maxCrashes
        val decision = when (val current = state.suspension) {
            SafeModeDecision.Normal -> if (atThreshold) fromCrashes(state.crashes) else current
            is SafeModeDecision.SuspendComponents -> if (atThreshold) extend(current, state.crashes) else current
            SafeModeDecision.SuspendAll -> current
        }
        val crashes = if (atThreshold) emptyList() else state.crashes
        store.save(CrashLoopState(now, crashes, decision))
        startedInProcess = true
        crashRecordedInProcess = false
        return decision
    }

    /** Records a crash. Counted only within the window after the current start. */
    fun recordCrash(component: ThirdPartyComponent? = null) {
        if (crashRecordedInProcess) return
        crashRecordedInProcess = true
        val state = store.load()
        if (!startedInProcess || withinWindow(state.startNanos)) {
            val crashes = (state.crashes + CrashRecord(component)).takeLast(config.maxCrashes)
            store.save(state.copy(crashes = crashes))
        } else {
            store.save(state.copy(crashes = emptyList()))
        }
    }

    /** Clears the count once the run is past the window; returns true when it did. Safe mode stays. */
    fun checkStable(): Boolean {
        val state = store.load()
        if (withinWindow(state.startNanos) || state.crashes.isEmpty()) return false
        store.save(state.copy(crashes = emptyList()))
        return true
    }

    /**
     * Lifts the suspension of one component (REQ-SYS-050 banner). Returns false when it was not
     * suspended by name; an unattributed [SafeModeDecision.SuspendAll] cannot be lifted per item.
     */
    fun reenable(component: ThirdPartyComponent): Boolean {
        val state = store.load()
        val current = state.suspension as? SafeModeDecision.SuspendComponents ?: return false
        if (component !in current.components) return false
        val rest = current.components - component
        val next = if (rest.isEmpty()) SafeModeDecision.Normal else SafeModeDecision.SuspendComponents(rest)
        store.save(state.copy(suspension = next, crashes = emptyList()))
        return true
    }

    /**
     * Lifts the suspension of every component of [packageName] in one save (REQ-SYS-050 banner, the
     * package is the unit the banner shows). Returns false when none of its components is suspended.
     */
    fun reenablePackage(packageName: String): Boolean {
        val state = store.load()
        val current = state.suspension as? SafeModeDecision.SuspendComponents ?: return false
        val rest = current.components.filterNot { it.packageName == packageName }.toSet()
        if (rest.size == current.components.size) return false
        val next = if (rest.isEmpty()) SafeModeDecision.Normal else SafeModeDecision.SuspendComponents(rest)
        store.save(state.copy(suspension = next, crashes = emptyList()))
        return true
    }

    /** Ends safe mode and clears the count. */
    fun reenableAll() {
        store.save(store.load().copy(suspension = SafeModeDecision.Normal, crashes = emptyList()))
    }

    private fun withinWindow(startNanos: Long?): Boolean {
        val now = clock.monotonicNanos()
        // A stamp ahead of now means the monotonic clock restarted: the start is unknown.
        if (startNanos == null || startNanos < 0 || startNanos > now) return false
        return now - startNanos <= windowNanos
    }

    /**
     * Another loop while components are suspended. Escalates when a counted crash is unattributed
     * or names a component that is already suspended (the suspension did not help), or when the set
     * would pass the package or component cap; the caps also bound a package that names a new class
     * every loop. Otherwise adds the newly named components, including other providers of a suspended package.
     */
    private fun extend(current: SafeModeDecision.SuspendComponents, crashes: List<CrashRecord>): SafeModeDecision {
        val named = crashes.map { it.component }
        if (named.any { it == null || it in current.components }) return SafeModeDecision.SuspendAll
        return capped(current.components + named.filterNotNull())
    }

    private fun fromCrashes(crashes: List<CrashRecord>): SafeModeDecision {
        val components = crashes.map { it.component }
        return if (components.all { it != null }) {
            capped(components.filterNotNull().toSet())
        } else {
            SafeModeDecision.SuspendAll
        }
    }

    /** Two caps: packages are the user's unit, components bound the stored set. */
    private fun capped(components: Set<ThirdPartyComponent>): SafeModeDecision =
        if (components.size > config.maxSuspendedComponents ||
            components.map { it.packageName }.toSet().size > config.maxSuspendedPackages
        ) {
            SafeModeDecision.SuspendAll
        } else {
            SafeModeDecision.SuspendComponents(components)
        }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
