package com.furgo.launcher.core.system.revalidate

import com.furgo.launcher.core.common.Clock
import com.furgo.launcher.core.state.features.FeatureRegistry
import com.furgo.launcher.core.state.features.PermissionFix

/**
 * What one check found (REQ-SYS-003). Reason text is cut to [RevalidationCoordinator.MAX_REASON_LENGTH].
 * The `fix` is a hint only: the UI must resolve the fix target from the card's own `FeatureDeclaration` through
 * `FeatureStatusResolver`, never from what a check returns.
 */
sealed interface CheckResult {
    data object Healthy : CheckResult

    /** Broken, and the app may try [RevalidationCheck.repair] once for this visible event. */
    data class Repairable(val reason: String, val fix: PermissionFix? = null) : CheckResult

    /** Broken, and the app cannot repair it. */
    data class Unrepairable(val reason: String, val fix: PermissionFix? = null) : CheckResult
}

/**
 * One dependency check, registered by its owner. [id] doubles as the key of the owning card's reason state; the
 * coordinator reads it once, at registration.
 * Both calls run on the scheduler's thread after the first frame, so keep them short. A per-check deadline is the
 * scheduler's or the platform's duty (T-086, T-140), not the coordinator's.
 */
interface RevalidationCheck {
    val id: String
    fun check(): CheckResult

    /** Try the repair (for example a listener rebind request). True when the repair was issued; the coordinator then checks again. */
    fun repair(): Boolean
}

/** The state published for one check. */
sealed interface RevalidationState {
    data object Ok : RevalidationState

    /** The card shows [reason] and, when [fix] is not null, a fix action. [sinceNanos] is [Clock.monotonicNanos]. */
    data class Reason(val reason: String, val fix: PermissionFix?, val sinceNanos: Long) : RevalidationState
}

fun interface RevalidationSink {
    fun publish(checkId: String, state: RevalidationState)
}

/**
 * Runs [step] later, on the platform's choice of thread or frame. It must not run [step] inline inside [post].
 * The coordinator posts one step at a time.
 */
fun interface RevalidationScheduler {
    fun post(step: () -> Unit)
}

/**
 * Re-checks dependent services each time home becomes visible (REQ-SYS-003).
 *
 * Call [onVisible], [onFirstFrameDrawn] and [onHidden] from one thread (the UI thread); not thread-safe.
 * Threading contract: after the first frame the coordinator posts one step per check through the
 * [RevalidationScheduler]; each step runs one check and its repair. The platform decides whether steps run on a worker
 * or one per frame. [RevalidationCheck.check] and [RevalidationCheck.repair] must not need the main thread for binder
 * calls. The event counter is compared before every step, so a hidden or a new visible event cancels the steps not yet
 * run, and the result of a check that was already running is not published.
 *
 * A first-frame signal runs checks only for the current visible event, never before it, and never after hidden.
 * A repeated visible event without hidden is a new event. Each check runs once per event, its repair at most once,
 * and a repaired check is re-checked once.
 *
 * Re-entrancy: a lifecycle or unregister call made from inside the sink is deferred until the sink returns
 * and then applied in order, so the sink is never entered twice at once. [register] always applies at once. The same calls made from inside a check or
 * repair apply at once (they only change state and post, never run a step) and cancel the run as usual.
 *
 * Fail closed: a check that throws (any [Throwable] except [VirtualMachineError], which is rethrown) publishes a
 * generic reason and does not stop the others; a repair that throws or returns false publishes the check's reason; a
 * healthy check, or a repair followed by a healthy re-check, clears the reason. The same reason published again keeps
 * its earlier `sinceNanos`.
 */
class RevalidationCoordinator(
    private val clock: Clock,
    private val scheduler: RevalidationScheduler,
    private val sink: RevalidationSink,
) {
    private val checks = LinkedHashMap<String, RevalidationCheck>()
    private val shown = HashMap<String, RevalidationState.Reason>()
    private val deferred = ArrayDeque<() -> Unit>()
    private var visible = false
    private var frameDrawn = false
    private var inSink = false
    private var draining = false

    /** Counts visible and hidden events, so a step knows when it was cancelled. */
    private var event = 0L

    /** Throws [IllegalArgumentException] for a bad or duplicate id, [IllegalStateException] when full. */
    fun register(check: RevalidationCheck) {
        val id = check.id
        require(FeatureRegistry.ID_PATTERN.matches(id)) { "check id" }
        require(id !in checks) { "duplicate check id" }
        check(checks.size < MAX_CHECKS) { "too many checks" }
        checks[id] = check
    }

    /** Removes the check and clears its published reason. */
    fun unregister(id: String) {
        guarded {
            if (checks.remove(id) != null) publish(id, RevalidationState.Ok)
        }
    }

    fun onVisible() {
        guarded {
            visible = true
            frameDrawn = false
            event++
        }
    }

    fun onHidden() {
        guarded {
            visible = false
            frameDrawn = false
            event++
        }
    }

    fun onFirstFrameDrawn() {
        guarded {
            if (visible && !frameDrawn) {
                frameDrawn = true
                postStep(checks.entries.map { it.key to it.value }, 0, event)
            }
        }
    }

    private fun guarded(op: () -> Unit) {
        if (inSink) deferred.addLast(op) else op()
    }

    private fun postStep(list: List<Pair<String, RevalidationCheck>>, index: Int, mine: Long) {
        if (index >= list.size) return
        scheduler.post {
            if (event == mine) {
                val (id, check) = list[index]
                if (checks[id] === check) run(id, check, mine)
                if (event == mine) postStep(list, index + 1, mine)
            }
        }
    }

    private fun attempt(check: RevalidationCheck): CheckResult = try {
        check.check()
    } catch (t: Throwable) {
        if (t is VirtualMachineError) throw t
        CheckResult.Unrepairable(CHECK_FAILED_REASON)
    }

    private fun run(id: String, check: RevalidationCheck, mine: Long) {
        var result = attempt(check)
        if (!current(id, check, mine)) return
        if (result is CheckResult.Repairable) {
            val repaired = try {
                check.repair()
            } catch (t: Throwable) {
                if (t is VirtualMachineError) throw t
                false
            }
            if (!current(id, check, mine)) return
            if (repaired) {
                result = attempt(check)
                if (!current(id, check, mine)) return
            }
        }
        when (result) {
            CheckResult.Healthy -> publish(id, RevalidationState.Ok)
            is CheckResult.Unrepairable -> publishReason(id, result.reason, result.fix)
            is CheckResult.Repairable -> publishReason(id, result.reason, result.fix)
        }
    }

    private fun current(id: String, check: RevalidationCheck, mine: Long) = event == mine && checks[id] === check

    private fun publishReason(id: String, text: String, fix: PermissionFix?) {
        val cleaned = clean(text)
        val earlier = shown[id]
        val since = if (earlier != null && earlier.reason == cleaned && earlier.fix == fix) {
            earlier.sinceNanos
        } else {
            clock.monotonicNanos()
        }
        val state = RevalidationState.Reason(cleaned, fix, since)
        shown[id] = state
        publish(id, state)
    }

    private fun publish(id: String, state: RevalidationState) {
        if (state is RevalidationState.Ok) shown.remove(id)
        inSink = true
        try {
            sink.publish(id, state)
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
        } finally {
            inSink = false
        }
        drain()
    }

    private fun drain() {
        if (draining) return
        draining = true
        try {
            while (deferred.isNotEmpty()) deferred.removeFirst()()
        } finally {
            draining = false
        }
    }

    companion object {
        const val MAX_CHECKS = 32
        const val MAX_REASON_LENGTH = FeatureRegistry.MAX_REASON_LENGTH
        const val CHECK_FAILED_REASON = "Check failed"

        private fun isForbidden(type: Byte): Boolean = when (type) {
            Character.CONTROL, Character.FORMAT, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR,
            Character.PRIVATE_USE, Character.UNASSIGNED,
            -> true
            else -> false
        }

        /**
         * One line, at most [MAX_REASON_LENGTH] chars. Walks code points: control, format (bidi, tag, musical
         * format), separator, private-use and unassigned code points become a space; lone surrogates are dropped.
         */
        internal fun clean(text: String): String {
            val sb = StringBuilder()
            var i = 0
            while (i < text.length) {
                val cp = text.codePointAt(i)
                val width = Character.charCount(cp)
                i += width
                val type = Character.getType(cp).toByte()
                if (type == Character.SURROGATE) continue
                if (sb.length + width > MAX_REASON_LENGTH) break
                if (isForbidden(type)) sb.append(' ') else sb.appendCodePoint(cp)
            }
            return sb.toString().trim().ifEmpty { CHECK_FAILED_REASON }
        }
    }
}
