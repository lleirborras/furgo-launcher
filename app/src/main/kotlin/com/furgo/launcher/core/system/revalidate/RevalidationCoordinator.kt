package com.furgo.launcher.core.system.revalidate

import com.furgo.launcher.core.common.Clock
import com.furgo.launcher.core.state.features.FeatureRegistry
import com.furgo.launcher.core.state.features.PermissionFix

/** What one check found (REQ-SYS-003). Reason text is cut to [RevalidationCoordinator.MAX_REASON_LENGTH]. */
sealed interface CheckResult {
    data object Healthy : CheckResult

    /** Broken, and the app may try [RevalidationCheck.repair] once for this visible event. */
    data class Repairable(val reason: String, val fix: PermissionFix? = null) : CheckResult

    /** Broken, and the app cannot repair it. */
    data class Unrepairable(val reason: String, val fix: PermissionFix? = null) : CheckResult
}

/**
 * One dependency check, registered by its owner. [id] doubles as the key of the owning card's reason state.
 * Both calls run on the coordinator's thread after the first frame, so keep them short.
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
 * Runs [step] later, on the platform's choice of thread or frame. The coordinator posts one step at a time.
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
 * Fail closed: a check that throws publishes a generic reason and does not stop the others; a repair that throws
 * or returns false publishes the check's reason; a healthy check, or a repair followed by a healthy re-check,
 * clears the reason. The same reason published again keeps its earlier `sinceNanos`.
 */
class RevalidationCoordinator(
    private val clock: Clock,
    private val scheduler: RevalidationScheduler,
    private val sink: RevalidationSink,
) {
    private val checks = LinkedHashMap<String, RevalidationCheck>()
    private val shown = HashMap<String, RevalidationState.Reason>()
    private var visible = false
    private var frameDrawn = false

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
        if (checks.remove(id) == null) return
        publish(id, RevalidationState.Ok)
    }

    fun onVisible() {
        visible = true
        frameDrawn = false
        event++
    }

    fun onHidden() {
        visible = false
        frameDrawn = false
        event++
    }

    fun onFirstFrameDrawn() {
        if (!visible || frameDrawn) return
        frameDrawn = true
        postStep(checks.values.toList(), 0, event)
    }

    private fun postStep(list: List<RevalidationCheck>, index: Int, mine: Long) {
        if (index >= list.size) return
        scheduler.post {
            if (event == mine) {
                val check = list[index]
                if (checks[check.id] === check) run(check, mine)
                if (event == mine) postStep(list, index + 1, mine)
            }
        }
    }

    private fun attempt(check: RevalidationCheck): CheckResult = try {
        check.check()
    } catch (e: Exception) {
        CheckResult.Unrepairable(CHECK_FAILED_REASON)
    }

    private fun run(check: RevalidationCheck, mine: Long) {
        var result = attempt(check)
        if (!current(check, mine)) return
        if (result is CheckResult.Repairable) {
            val repaired = try {
                check.repair()
            } catch (e: Exception) {
                false
            }
            if (!current(check, mine)) return
            if (repaired) {
                result = attempt(check)
                if (!current(check, mine)) return
            }
        }
        when (result) {
            CheckResult.Healthy -> publish(check.id, RevalidationState.Ok)
            is CheckResult.Unrepairable -> publishReason(check.id, result.reason, result.fix)
            is CheckResult.Repairable -> publishReason(check.id, result.reason, result.fix)
        }
    }

    private fun current(check: RevalidationCheck, mine: Long) = event == mine && checks[check.id] === check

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
        try {
            sink.publish(id, state)
        } catch (e: Exception) {
            // A failing sink must not stop the other checks.
        }
    }

    companion object {
        const val MAX_CHECKS = 32
        const val MAX_REASON_LENGTH = FeatureRegistry.MAX_REASON_LENGTH
        const val CHECK_FAILED_REASON = "Check failed"

        /** One line, no control or bidi characters, at most [MAX_REASON_LENGTH] chars, no lone surrogates. */
        internal fun clean(text: String): String {
            val sb = StringBuilder()
            var i = 0
            while (i < text.length && sb.length < MAX_REASON_LENGTH) {
                val c = text[i]
                if (Character.isHighSurrogate(c)) {
                    val paired = i + 1 < text.length && Character.isLowSurrogate(text[i + 1])
                    if (paired && sb.length + 2 <= MAX_REASON_LENGTH) {
                        sb.append(c).append(text[i + 1])
                        i += 2
                    } else {
                        i += if (paired) 2 else 1
                    }
                    continue
                }
                if (Character.isLowSurrogate(c)) {
                    i++
                    continue
                }
                val type = Character.getType(c).toByte()
                val bad = type == Character.CONTROL || type == Character.FORMAT ||
                    type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR
                sb.append(if (bad) ' ' else c)
                i++
            }
            return sb.toString().trim().ifEmpty { CHECK_FAILED_REASON }
        }
    }
}
