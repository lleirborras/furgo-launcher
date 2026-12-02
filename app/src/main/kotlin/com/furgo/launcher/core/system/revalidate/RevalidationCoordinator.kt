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

    /** Try the repair (for example a listener rebind request). True when it was issued and the service is back. */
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
 * Re-checks dependent services each time home becomes visible (REQ-SYS-003).
 *
 * Call [onVisible], [onFirstFrameDrawn] and [onHidden] from the UI thread; not thread-safe. Checks run only on a
 * first-frame signal that follows a visible event, never before. A hidden event cancels the checks that have not
 * run, and a first-frame signal that arrives after it runs none. A second visible event without a hidden one in
 * between is ignored. Each check runs once per visible event, and its repair at most once.
 *
 * Fail closed: a check that throws publishes a generic reason and does not stop the others; a repair that throws
 * or returns false publishes the check's reason; a healthy check or a successful repair clears the reason.
 */
class RevalidationCoordinator(private val clock: Clock, private val sink: RevalidationSink) {
    private val checks = LinkedHashMap<String, RevalidationCheck>()
    private var visible = false
    private var frameDrawn = false

    /** Counts visible and hidden events, so a run knows when it was cancelled. */
    private var event = 0L

    /** Throws [IllegalArgumentException] for a bad or duplicate id, [IllegalStateException] when full. */
    fun register(check: RevalidationCheck) {
        val id = check.id
        require(FeatureRegistry.ID_PATTERN.matches(id)) { "check id" }
        require(id !in checks) { "duplicate check id" }
        check(checks.size < MAX_CHECKS) { "too many checks" }
        checks[id] = check
    }

    fun unregister(id: String) {
        checks.remove(id)
    }

    fun onVisible() {
        if (visible) return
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
        val mine = event
        for (check in checks.values.toList()) {
            if (event != mine) return
            run(check, mine)
        }
    }

    private fun run(check: RevalidationCheck, mine: Long) {
        val result = try {
            check.check()
        } catch (e: Exception) {
            CheckResult.Unrepairable(CHECK_FAILED_REASON)
        }
        if (event != mine) return
        when (result) {
            CheckResult.Healthy -> publish(check.id, RevalidationState.Ok)
            is CheckResult.Unrepairable -> publish(check.id, reason(result.reason, result.fix))
            is CheckResult.Repairable -> {
                val repaired = try {
                    check.repair()
                } catch (e: Exception) {
                    false
                }
                if (event != mine) return
                publish(check.id, if (repaired) RevalidationState.Ok else reason(result.reason, result.fix))
            }
        }
    }

    private fun reason(text: String, fix: PermissionFix?) =
        RevalidationState.Reason(clean(text), fix, clock.monotonicNanos())

    private fun publish(id: String, state: RevalidationState) {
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
