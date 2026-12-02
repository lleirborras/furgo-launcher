package com.furgo.launcher.core.state.setup

import com.furgo.launcher.core.state.features.FeatureCapabilities
import com.furgo.launcher.core.state.features.FeatureRegistry
import com.furgo.launcher.core.state.features.FeatureSource
import com.furgo.launcher.core.state.features.FeatureStatus
import com.furgo.launcher.core.state.features.FeatureStatusInputs
import com.furgo.launcher.core.state.features.FeatureStatusResolver
import com.furgo.launcher.core.state.features.UnsupportedReason
import com.furgo.launcher.core.system.unitcheck.PerfProbeValues
import com.furgo.launcher.core.system.unitcheck.Reading
import com.furgo.launcher.core.system.unitcheck.UnitCapabilityReport
import com.furgo.launcher.core.system.unitcheck.UnitCheckPerf

/**
 * Why a feature is unavailable. [id] is stable; [stringName] is the Android string resource that holds the plain
 * words, so core holds no display text.
 */
enum class UnitReasonId(val id: String) {
    NOTIFICATION_ACCESS_BLOCKED("notification.access.blocked"),
    APP_WIDGETS_MISSING("app.widgets.missing"),
    APP_WIDGETS_UNKNOWN("app.widgets.unknown"),
    MULTI_WINDOW_MISSING("multi.window.missing"),
    MULTI_WINDOW_UNKNOWN("multi.window.unknown"),
    CAPABILITY_MISSING("capability.missing"),
    CAPABILITY_UNKNOWN("capability.unknown"),
    ;

    val stringName: String get() = "unit_reason_" + id.replace('.', '_')
}

sealed interface UnitFeatureState {
    data object Working : UnitFeatureState

    /** The unit allows it, but a grant is missing or could not be read. */
    data class NeedsPermission(val permissionId: String) : UnitFeatureState

    data class Unavailable(val reason: UnitReasonId) : UnitFeatureState
}

/** One feature row. Ids only; no text from the report or from a declaration reaches it. */
data class UnitFeatureItem(val featureId: String, val source: FeatureSource, val state: UnitFeatureState)

/**
 * What the reported hardware suggests. It never claims more than the reported values show: a missing,
 * implausible or unreadable value reads as [UNKNOWN], never as good. Reported values can be falsified
 * (REQ-CORE-085), so even [NO_LIMIT_REPORTED] is not a guarantee; the measured Recommend run decides.
 */
enum class ReportedHardware { LIMITED, UNKNOWN, NO_LIMIT_REPORTED }

/** Result of the unit step (REQ-CORE-046). Holds enums, booleans and registry ids only. */
data class UnitSummary(
    val features: List<UnitFeatureItem>,
    val shortcutsAvailable: Reading<Boolean>,
    val hardware: ReportedHardware,
) {
    val unavailable: List<UnitFeatureItem> get() = features.filter { it.state is UnitFeatureState.Unavailable }

    companion object {
        /** Bounds the rows even if the registry limit changes. */
        const val MAX_ITEMS = FeatureRegistry.MAX_FEATURES

        /** PROPOSAL, not from a spec: below this reported memory the unit reads as limited. */
        const val MIN_TOTAL_MEM_BYTES = 3L * 1024 * 1024 * 1024

        /** PROPOSAL: below this many processors the unit reads as limited. */
        const val MIN_PROCESSORS_FOR_NO_LIMIT = 4

        /** PROPOSAL: below this per-app memory class (MB) the unit reads as limited. */
        const val MIN_MEMORY_CLASS_MB_FOR_NO_LIMIT = 128

        /** PROPOSAL: reported total memory outside this range is implausible and reads as unknown. */
        const val MIN_PLAUSIBLE_TOTAL_MEM_BYTES = 256L * 1024 * 1024
        const val MAX_PLAUSIBLE_TOTAL_MEM_BYTES = 64L * 1024 * 1024 * 1024

        /**
         * Lists every registered feature with its state on this unit, using [FeatureStatusResolver].
         * [shortcutsAvailable] null means the caller could not tell. [perf] is optional.
         */
        fun of(
            report: UnitCapabilityReport,
            registry: FeatureRegistry,
            shortcutsAvailable: Boolean?,
            perf: PerfProbeValues? = null,
        ): UnitSummary {
            val inputs = FeatureStatusInputs(
                apiLevel = report.apiLevel,
                lowRam = report.lowRam,
                capabilities = mapOf(
                    FeatureCapabilities.APP_WIDGETS.id to report.appWidgetFeature,
                    FeatureCapabilities.MULTI_WINDOW.id to report.multiWindowUsable,
                ),
                granted = mapOf(
                    "notification.access" to report.notificationAccess,
                    "overlay" to report.overlayPermission,
                ),
                enabled = registry.features.map { it.id }.toSet(),
            )
            val items = FeatureStatusResolver(registry).resolve(inputs).take(MAX_ITEMS).map {
                UnitFeatureItem(it.feature.id, it.feature.source, state(it.status))
            }
            return UnitSummary(
                items,
                shortcutsAvailable?.let { Reading.Known(it) } ?: Reading.Unknown,
                hardware(report, perf),
            )
        }

        private fun state(status: FeatureStatus): UnitFeatureState = when (status) {
            FeatureStatus.Working -> UnitFeatureState.Working
            is FeatureStatus.NeedsPermission -> UnitFeatureState.NeedsPermission(status.permission.id)
            is FeatureStatus.Unsupported -> UnitFeatureState.Unavailable(reason(status))
        }

        private fun reason(status: FeatureStatus.Unsupported): UnitReasonId {
            val missing = status.reason == UnsupportedReason.CAPABILITY_MISSING
            return when {
                status.reason == UnsupportedReason.LOW_RAM_NOTIFICATION_ACCESS -> UnitReasonId.NOTIFICATION_ACCESS_BLOCKED
                status.capability == FeatureCapabilities.APP_WIDGETS ->
                    if (missing) UnitReasonId.APP_WIDGETS_MISSING else UnitReasonId.APP_WIDGETS_UNKNOWN
                status.capability == FeatureCapabilities.MULTI_WINDOW ->
                    if (missing) UnitReasonId.MULTI_WINDOW_MISSING else UnitReasonId.MULTI_WINDOW_UNKNOWN
                else -> if (missing) UnitReasonId.CAPABILITY_MISSING else UnitReasonId.CAPABILITY_UNKNOWN
            }
        }

        /** A known weak value gives LIMITED. NO_LIMIT_REPORTED needs every signal known, plausible and strong. */
        internal fun hardware(report: UnitCapabilityReport, perf: PerfProbeValues?): ReportedHardware {
            val low = (report.lowRam as? Reading.Known)?.value
            val mem = (report.totalMemBytes as? Reading.Known)?.value
                ?.takeIf { it in MIN_PLAUSIBLE_TOTAL_MEM_BYTES..MAX_PLAUSIBLE_TOTAL_MEM_BYTES }
            val cores = perf?.processors?.takeIf { it in UnitCheckPerf.MIN_PROCESSORS..UnitCheckPerf.MAX_PROCESSORS }
            val memClass = perf?.memoryClassMb
                ?.takeIf { it in UnitCheckPerf.MIN_MEMORY_CLASS_MB..UnitCheckPerf.MAX_MEMORY_CLASS_MB }
            val limited = low == true ||
                (mem != null && mem < MIN_TOTAL_MEM_BYTES) ||
                (cores != null && cores < MIN_PROCESSORS_FOR_NO_LIMIT) ||
                (memClass != null && memClass < MIN_MEMORY_CLASS_MB_FOR_NO_LIMIT)
            return when {
                limited -> ReportedHardware.LIMITED
                low == false && mem != null && cores != null && memClass != null -> ReportedHardware.NO_LIMIT_REPORTED
                else -> ReportedHardware.UNKNOWN
            }
        }
    }
}
