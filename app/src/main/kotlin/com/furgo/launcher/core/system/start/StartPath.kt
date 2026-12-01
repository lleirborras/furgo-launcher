package com.furgo.launcher.core.system.start

import com.furgo.launcher.core.common.Clock

/** How this launcher start came about (REQ-SYS-002). */
enum class StartPath(val logName: String) {
    BOOT("boot"),
    WAKE("wake"),
    PROCESS_RESTART("process_restart"),
    RESUME("resume"),
}

/**
 * Proposal, not a decision: gap above which a fresh process without a boot signal counts as a wake.
 * Pending the head-unit measurements of T-031 (D-SYS-02). Callers pass the threshold, so changing this
 * value touches no other code.
 */
const val WAKE_GAP_THRESHOLD_PROPOSAL_MILLIS: Long = 120_000L

/** What the platform layer can tell at the moment of a start. */
interface StartSignalSource {
    /** True when this call is the first start in this process, false for a return to a living process. */
    fun isFreshProcess(): Boolean

    /** True when the boot-completed signal reached this process since the device booted. */
    fun bootSeen(): Boolean

    /**
     * [Clock.monotonicNanos] at the moment home was last visible, or null when it is not known on
     * this boot (never recorded, or recorded before a reboot).
     */
    fun lastVisibleMonotonicNanos(): Long?
}

/**
 * The signals behind a classification. [gapMillis] is null when the last-visible time is unknown;
 * it is never negative.
 */
data class StartInputs(
    val freshProcess: Boolean,
    val bootSeen: Boolean,
    val gapMillis: Long?,
    val thresholdMillis: Long,
)

/** The classification and its inputs, as one value for the autostart chain, media resume and the log (REQ-SYS-052). */
data class StartClassification(val path: StartPath, val inputs: StartInputs) {
    /** Only a boot or a wake may start the autostart chain (REQ-SYS-020). */
    val autostartEligible: Boolean
        get() = path == StartPath.BOOT || path == StartPath.WAKE

    /** One line without personal data, for the local log. */
    fun toLogLine(): String =
        "start path=${path.logName} fresh=${inputs.freshProcess} boot=${inputs.bootSeen} " +
            "gapMs=${inputs.gapMillis ?: "unknown"} thresholdMs=${inputs.thresholdMillis}"
}

/**
 * Pure mapping from signals to a start path. The mapping is a hypothesis until T-031 reports.
 *
 * An unknown gap on a fresh process without a boot signal gives [StartPath.PROCESS_RESTART]: a wrong
 * "wake" would start the autostart chain on a Home press mid-drive (open question 4 of the spec),
 * a wrong "restart" only skips it.
 */
fun classifyStart(inputs: StartInputs): StartClassification {
    val gap = inputs.gapMillis
    val path = when {
        !inputs.freshProcess -> StartPath.RESUME
        inputs.bootSeen -> StartPath.BOOT
        gap != null && gap > inputs.thresholdMillis -> StartPath.WAKE
        else -> StartPath.PROCESS_RESTART
    }
    return StartClassification(path, inputs)
}

class StartPathClassifier(
    private val source: StartSignalSource,
    private val clock: Clock,
    private val wakeGapThresholdMillis: Long = WAKE_GAP_THRESHOLD_PROPOSAL_MILLIS,
) {
    init {
        require(wakeGapThresholdMillis >= 0) { "threshold cannot be negative" }
    }

    fun classify(): StartClassification {
        val last = source.lastVisibleMonotonicNanos()
        val now = clock.monotonicNanos()
        // A stamp ahead of now means the monotonic clock restarted (reboot): the gap is unknown.
        val gap = if (last == null || last > now) null else (now - last) / NANOS_PER_MILLI
        return classifyStart(
            StartInputs(source.isFreshProcess(), source.bootSeen(), gap, wakeGapThresholdMillis),
        )
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
