package com.furgo.launcher.core.system.revalidate

import com.furgo.launcher.core.common.Clock
import com.furgo.launcher.core.state.features.FeatureRegistry
import com.furgo.launcher.core.state.features.PermissionFix
import java.util.concurrent.atomic.AtomicBoolean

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

/**
 * Proof of ownership of one registration. Only [RevalidationCoordinator.register] creates it; whoever holds it may
 * unregister that registration, and nobody else can, because the id alone is not enough. Compared by identity.
 */
class RevalidationHandle internal constructor(val id: String)

fun interface RevalidationSink {
    fun publish(checkId: String, state: RevalidationState)
}

/**
 * Runs checks off the owner thread and brings results back to it.
 *
 * Contract of [post]: call [work] once, on any thread, then call [deliver] once, on the owner thread (the thread that
 * called [post]), after [work] has returned. Everything [work] wrote must be visible to [deliver]. [deliver] may run
 * inside [post] (for example `post = { w, d -> executor.submit(w).get(); d() }`) or later; the coordinator handles
 * both with a loop, not recursion. [post] must not call [deliver] before [work] has returned. A [deliver] that never
 * comes stalls that run, so a per-check deadline is the scheduler's or the platform's duty (T-086, T-140). A
 * [deliver] that comes without [work] having produced a result publishes a generic "Check failed" reason for that
 * check. A [deliver] on another thread throws [IllegalStateException] before it touches any state and does not
 * consume the step, so the right thread may still deliver it. If [post] throws, the run ends: every unrun check gets
 * the generic reason, and when nothing had started the first-frame signal stays armed for a retry.
 */
fun interface RevalidationScheduler {
    fun post(work: () -> Unit, deliver: () -> Unit)
}

/**
 * Re-checks dependent services each time home becomes visible (REQ-SYS-003).
 *
 * Threading contract. One owner thread (the UI thread) calls [onVisible], [onFirstFrameDrawn], [onHidden], [register]
 * and [unregister], receives every [RevalidationScheduler] delivery, and is the only thread that reads or writes the
 * coordinator's state (event counter, checks, shown reasons, deferred calls, flags) and the only one that calls the
 * sink. Nothing here is thread-safe or `@Volatile`, because no other thread touches that state. The only code that may
 * run on a worker is the body of [RevalidationCheck.check] and [RevalidationCheck.repair]; it must not call the
 * coordinator and must not need the main thread for binder calls. The only cross-thread values are two cancel
 * tokens (per run, per check) that a worker reads before it starts and between its check and repair.
 *
 * After the first frame the coordinator hands the scheduler one check at a time. The work is the check, its repair
 * and one re-check. The result is delivered on the owner thread, and the event counter is compared there: a hidden or
 * a new visible event cancels the steps not yet started, and a result that arrives after it is dropped, never
 * published. A check body that is already running cannot be stopped, only ignored.
 *
 * A first-frame signal runs checks only for the current visible event, never before it, and never after hidden.
 * A repeated visible event without hidden is a new event. Each check runs once per event, its repair at most once,
 * and a repaired check is re-checked once. Only checks registered when the first frame is signalled run in that
 * event; a late registrant waits for the next visible event. [unregister] means the feature no longer applies, so it
 * also clears the check's published reason. Ownership: [register] returns a [RevalidationHandle] and [unregister]
 * needs it. A handle that is stale (already unregistered, or the id was registered again since) or that came from
 * another coordinator does nothing. A caller that holds no handle cannot remove or replace a check. The cap of
 * [MAX_CHECKS] is global, not per owner, so a caller can still fill it; the plugin host must police that.
 *
 * Order: when a new run starts, the checks that were posted least recently come first, so a check that
 * is skipped, hangs or fails fatally does not keep the others from running; ties keep registration order.
 *
 * Re-entrancy: a lifecycle, register or unregister call made from inside the sink is deferred until the sink returns
 * and then applied in order, so the sink is never entered twice at once. A deferred [register] is validated at call
 * time (bad id, duplicate, full, counting the ones still deferred) and throws to its caller then, so it is never lost
 * later. The same calls made from inside a check or repair body (on the owner thread, as a test scheduler may do)
 * apply at once. A deferred call raised from the sink while a deferred call is itself being applied (a nested drain,
 * for example a deferred first-frame signal whose run publishes) waits until that whole deferred call returns, so the
 * run it started finishes against the old state: its remaining steps still publish. If the sink or a delivery throws
 * a [VirtualMachineError], it is rethrown and the deferred calls still queued are dropped. A deferred call that
 * throws any [Throwable] also drops the rest and rethrows it. A handle from a deferred [register] may be passed to
 * [unregister] before the deferred add runs; that cancels the add.
 *
 * Not covered here: who may claim which id (id squatting) and which ids a plugin may use. That is the plugin host's
 * and the integration slice's duty, with the ids declared in `FeatureRegistry`.
 *
 * Fail closed: a check that throws (any [Throwable] except [VirtualMachineError], which is rethrown on the owner
 * thread, after the failing check and the checks of the run not yet delivered get the generic reason) publishes a
 * generic reason and does not stop the others; a repair that throws or returns false publishes
 * the check's reason; a healthy check, or a repair followed by a healthy re-check, clears the reason. An
 * [InterruptedException] restores the thread's interrupt flag and publishes the generic reason for that check. The
 * same reason published again keeps its earlier `sinceNanos`.
 *
 * A [VirtualMachineError] from a check body is rethrown on the owner thread at delivery and abandons the run for that
 * event, after the failing check and the unrun checks have been published as "Check failed"; the next visible event
 * starts clean. A check body that hangs is not stopped here: the deadline is the
 * production scheduler's duty (T-086, T-140).
 */
class RevalidationCoordinator(
    private val clock: Clock,
    private val scheduler: RevalidationScheduler,
    private val sink: RevalidationSink,
) {
    private val checks = LinkedHashMap<String, RevalidationCheck>()
    private val shown = HashMap<String, RevalidationState.Reason>()
    private val deferred = ArrayDeque<() -> Unit>()
    private val pendingIds = HashSet<String>()
    private val pendingHandles = HashSet<RevalidationHandle>()
    private val removedTokens = HashMap<String, AtomicBoolean>()
    private val handles = HashMap<String, RevalidationHandle>()

    /**
     * When each check was last posted, as a running number, so a check that is posted but never delivers (a hang, a
     * fatal error) goes behind the others on the next event. A new or re-registered check gets the current number.
     */
    private val lastChecked = HashMap<String, Long>()
    private var postSeq = 0L
    private var visible = false
    private var frameDrawn = false
    private var inSink = false
    private var draining = false

    /** Counts visible and hidden events, so a delivery knows when it was cancelled. */
    private var event = 0L

    /** Set on every event change so work that has not started yet is skipped. */
    private var cancel = AtomicBoolean(false)

    private sealed interface Outcome {
        data class Done(val result: CheckResult) : Outcome
        data object Interrupted : Outcome
        data class Fatal(val error: Throwable) : Outcome
    }

    /** Throws [IllegalArgumentException] for a bad or duplicate id, [IllegalStateException] when full. */
    fun register(check: RevalidationCheck): RevalidationHandle {
        val id = check.id
        require(FeatureRegistry.ID_PATTERN.matches(id)) { "check id" }
        require(id !in checks && id !in pendingIds) { "duplicate check id" }
        check(checks.size + pendingIds.size < MAX_CHECKS) { "too many checks" }
        val handle = RevalidationHandle(id)
        if (inSink) {
            pendingIds.add(id)
            pendingHandles.add(handle)
            deferred.addLast {
                if (pendingHandles.remove(handle)) {
                    pendingIds.remove(id)
                    add(handle, check)
                }
            }
        } else {
            add(handle, check)
        }
        return handle
    }

    private fun add(handle: RevalidationHandle, check: RevalidationCheck) {
        val id = handle.id
        checks[id] = check
        removedTokens[id] = AtomicBoolean(false)
        handles[id] = handle
        lastChecked[id] = postSeq
    }

    /** Removes the check and clears its published reason. Does nothing for a stale or foreign [handle]. */
    fun unregister(handle: RevalidationHandle) {
        guarded {
            val id = handle.id
            if (pendingHandles.remove(handle)) {
                pendingIds.remove(id)
            } else if (handles[id] === handle) {
                handles.remove(id)
                lastChecked.remove(id)
                removedTokens.remove(id)?.set(true)
                if (checks.remove(id) != null) publish(id, RevalidationState.Ok)
            }
        }
    }

    fun onVisible() {
        guarded { newEvent(true) }
    }

    fun onHidden() {
        guarded { newEvent(false) }
    }

    private fun newEvent(nowVisible: Boolean) {
        visible = nowVisible
        frameDrawn = false
        event++
        cancel.set(true)
        cancel = AtomicBoolean(false)
    }

    fun onFirstFrameDrawn() {
        guarded {
            if (visible && !frameDrawn) {
                frameDrawn = true
                val list = checks.entries
                    .map { Entry(it.key, it.value, removedTokens.getValue(it.key)) }
                    .sortedBy { lastChecked[it.id] ?: postSeq }
                pump(Run(list, event))
            }
        }
    }

    private fun guarded(op: () -> Unit) {
        if (inSink) deferred.addLast(op) else op()
    }

    private class Entry(val id: String, val check: RevalidationCheck, val removed: AtomicBoolean)

    private class Run(val list: List<Entry>, val mine: Long) {
        var index = 0
        var waiting = false
        var abandoned = false
        var pumping = false
        var workStarted = AtomicBoolean(false)
    }

    private fun live(entry: Entry) = checks[entry.id] === entry.check && removedTokens[entry.id] === entry.removed

    /**
     * Posts the steps of [run] one after another in a loop. A [deliver] that runs inside [post] only advances the
     * run and returns, so this loop continues; one that comes later calls [pump] again. The guard is per run, so a
     * newer run that starts inside this one's call stack is pumped on its own.
     */
    private fun pump(run: Run) {
        if (run.pumping) return
        run.pumping = true
        try {
            while (!run.abandoned && event == run.mine && !run.waiting && run.index < run.list.size) {
                val entry = run.list[run.index]
                if (!live(entry)) {
                    run.index++
                    continue
                }
                try {
                    postOne(run, entry)
                } catch (t: Throwable) {
                    if (t is VirtualMachineError) {
                        run.abandoned = true
                        throw t
                    }
                    endChain(run)
                    return
                }
            }
        } finally {
            run.pumping = false
        }
    }

    /** A step could not be posted. Fail closed for the checks that did not run. */
    private fun endChain(run: Run) {
        run.abandoned = true
        run.waiting = false
        if (event != run.mine) return
        val untouched = run.index == 0 && !run.workStarted.get()
        for (i in run.index until run.list.size) {
            val entry = run.list[i]
            if (event == run.mine && live(entry)) publishReason(entry.id, CHECK_FAILED_REASON, null)
        }
        if (untouched && event == run.mine) frameDrawn = false
    }

    private fun postOne(run: Run, entry: Entry) {
        val token = cancel
        val owner = Thread.currentThread()
        val worked = AtomicBoolean(false)
        val delivered = AtomicBoolean(false)
        val box = arrayOfNulls<Outcome>(1)
        run.workStarted = worked
        lastChecked[entry.id] = ++postSeq
        run.waiting = true
        scheduler.post(
            {
                if (worked.compareAndSet(false, true) && !token.get() && !entry.removed.get()) {
                    box[0] = compute(entry.check) { token.get() || entry.removed.get() }
                }
            },
            {
                if (Thread.currentThread() !== owner) {
                    throw IllegalStateException("deliver must run on the owner thread")
                }
                if (delivered.compareAndSet(false, true)) deliver(run, entry, box[0])
            },
        )
    }

    /** Runs on the owner thread. */
    private fun deliver(run: Run, entry: Entry, outcome: Outcome?) {
        if (run.abandoned) return
        run.waiting = false
        run.index++
        if (outcome is Outcome.Fatal) {
            run.abandoned = true
            val error = outcome.error
            for (i in run.index - 1 until run.list.size) {
                val e = run.list[i]
                if (event != run.mine || !live(e)) continue
                try {
                    publishReason(e.id, CHECK_FAILED_REASON, null)
                } catch (t: Throwable) {
                    if (t !== error) error.addSuppressed(t)
                }
            }
            throw error
        }
        if (event == run.mine && live(entry)) {
            when (outcome) {
                null, Outcome.Interrupted -> publishReason(entry.id, CHECK_FAILED_REASON, null)
                is Outcome.Done -> when (val result = outcome.result) {
                    CheckResult.Healthy -> publish(entry.id, RevalidationState.Ok)
                    is CheckResult.Unrepairable -> publishReason(entry.id, result.reason, result.fix)
                    is CheckResult.Repairable -> publishReason(entry.id, result.reason, result.fix)
                }
                is Outcome.Fatal -> Unit
            }
        }
        pump(run)
    }

    /**
     * Runs on the scheduler's thread. Touches no coordinator state. [stopped] reads the cancel tokens; once it is true
     * the repair and the re-check are skipped, because the result will be dropped.
     */
    private fun compute(check: RevalidationCheck, stopped: () -> Boolean): Outcome {
        var fatal: Throwable? = null
        var interrupted = false
        fun <T> guard(fallback: T, body: () -> T): T {
            if (fatal != null || interrupted) return fallback
            return try {
                body()
            } catch (t: Throwable) {
                if (t is VirtualMachineError) {
                    fatal = t
                } else if (t is InterruptedException) {
                    interrupted = true
                    Thread.currentThread().interrupt()
                }
                fallback
            }
        }
        var result = guard<CheckResult>(CheckResult.Unrepairable(CHECK_FAILED_REASON)) { check.check() }
        if (result is CheckResult.Repairable && !stopped() && guard(false) { check.repair() } && !stopped()) {
            result = guard<CheckResult>(CheckResult.Unrepairable(CHECK_FAILED_REASON)) { check.check() }
        }
        val f = fatal
        return when {
            f != null -> Outcome.Fatal(f)
            interrupted -> Outcome.Interrupted
            else -> Outcome.Done(result)
        }
    }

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
        var fatal: Throwable? = null
        inSink = true
        try {
            sink.publish(id, state)
        } catch (t: Throwable) {
            if (t is VirtualMachineError) fatal = t
            if (t is InterruptedException) Thread.currentThread().interrupt()
        } finally {
            inSink = false
        }
        if (fatal != null) {
            deferred.clear()
            pendingIds.clear()
            pendingHandles.clear()
            throw fatal
        }
        drain()
    }

    private fun drain() {
        if (draining) return
        draining = true
        try {
            while (deferred.isNotEmpty()) deferred.removeFirst()()
        } catch (t: Throwable) {
            deferred.clear()
            pendingIds.clear()
            pendingHandles.clear()
            throw t
        } finally {
            draining = false
        }
    }

    companion object {
        const val MAX_CHECKS = 32
        const val MAX_REASON_LENGTH = FeatureRegistry.MAX_REASON_LENGTH
        const val CHECK_FAILED_REASON = "Check failed"
        const val MAX_COMBINING_MARKS = 2

        private fun isForbidden(type: Byte): Boolean = when (type) {
            Character.CONTROL, Character.FORMAT, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR,
            Character.PRIVATE_USE, Character.UNASSIGNED,
            -> true
            else -> false
        }

        /** Best-effort list of letters and symbols that draw nothing: Hangul fillers and the braille blank. */
        private fun isInvisibleFiller(cp: Int): Boolean =
            cp == 0x115F || cp == 0x1160 || cp == 0x3164 || cp == 0xFFA0 || cp == 0x2800

        private fun isMark(type: Byte): Boolean =
            type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK ||
                type == Character.COMBINING_SPACING_MARK

        /**
         * One line, at most [MAX_REASON_LENGTH] chars. Walks code points: control, format (bidi, tag, musical
         * format), separator, private-use and unassigned code points and the invisible filler letters become a space;
         * lone surrogates are dropped, and so are combining marks beyond [MAX_COMBINING_MARKS] in a row and marks
         * with no base (at the start, or right after a replaced code point). The filler list is best-effort.
         */
        internal fun clean(text: String): String {
            val sb = StringBuilder()
            var i = 0
            var marks = 0
            var based = false
            while (i < text.length) {
                val cp = text.codePointAt(i)
                val width = Character.charCount(cp)
                i += width
                val type = Character.getType(cp).toByte()
                if (type == Character.SURROGATE) continue
                val mark = isMark(type)
                if (mark && (!based || marks >= MAX_COMBINING_MARKS)) continue
                if (sb.length + width > MAX_REASON_LENGTH) break
                if (isForbidden(type) || isInvisibleFiller(cp)) {
                    sb.append(' ')
                    marks = 0
                    based = false
                } else {
                    sb.appendCodePoint(cp)
                    based = true
                    marks = if (mark) marks + 1 else 0
                }
            }
            return sb.toString().trim().ifEmpty { CHECK_FAILED_REASON }
        }
    }
}
