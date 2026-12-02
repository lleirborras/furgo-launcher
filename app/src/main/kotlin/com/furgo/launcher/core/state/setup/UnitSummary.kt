package com.furgo.launcher.core.state.setup

import com.furgo.launcher.core.state.features.FeatureCapabilities
import com.furgo.launcher.core.state.features.FeaturePermissions
import com.furgo.launcher.core.state.features.FeatureRegistry
import com.furgo.launcher.core.state.features.FeatureSource
import com.furgo.launcher.core.state.features.FeatureStatus
import com.furgo.launcher.core.state.features.FeatureStatusInputs
import com.furgo.launcher.core.state.features.FeatureStatusResolver
import com.furgo.launcher.core.state.features.PermissionFix
import com.furgo.launcher.core.state.features.UnsupportedReason
import com.furgo.launcher.core.system.unitcheck.Reading
import com.furgo.launcher.core.system.unitcheck.UnitCapabilityReport

/**
 * Why a feature is unavailable. [id] is stable; [stringName] is the Android string resource that holds the plain
 * words, so core holds no display text.
 */
enum class UnitReasonId(val id: String) {
    NOTIFICATION_ACCESS_BLOCKED("notification.access.blocked"),

    /** The API level or low-RAM flag was not answered, so a block cannot be ruled out. */
    NOTIFICATION_ACCESS_UNKNOWN("notification.access.unknown"),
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

    /**
     * The unit allows it, but a grant is missing or could not be read. [fix] is the route the resolver chose;
     * T-068 puts the feature name into the sentence.
     */
    data class NeedsPermission(val permissionId: String, val fix: PermissionFix) : UnitFeatureState

    data class Unavailable(val reason: UnitReasonId) : UnitFeatureState
}

/**
 * One feature row. Ids only; no text from the report or from a declaration reaches it.
 *
 * Label contract: the UI shows a feature by [labelKey] only and never by [featureId]. For
 * [FeatureSource.LAUNCHER] the id is launcher-owned, so [labelKey] is that id. For [FeatureSource.PLUGIN] the
 * [featureId] is chosen by the plugin; [labelKey] is null unless the caller's [FeatureLabeler] mapped it to a
 * launcher-owned or manifest label key. A null [labelKey] means the UI shows a generic launcher string.
 */
data class UnitFeatureItem(
    val featureId: String,
    val source: FeatureSource,
    val state: UnitFeatureState,
    val labelKey: String? = if (source == FeatureSource.LAUNCHER) featureId else null,
)

/** Maps a plugin-declared feature id to a launcher-owned or manifest label key, or null when none is known. */
fun interface FeatureLabeler {
    fun labelKeyFor(featureId: String): String?

    companion object {
        val NONE = FeatureLabeler { null }
    }
}

/**
 * Result of the unit step (REQ-CORE-046). Holds enums, booleans and ids only.
 * The report has no location grant yet, so features needing location read as NeedsPermission (safe).
 */
data class UnitSummary(
    val features: List<UnitFeatureItem>,
    val shortcutsAvailable: Reading<Boolean>,
) {
    val unavailable: List<UnitFeatureItem> get() = features.filter { it.state is UnitFeatureState.Unavailable }

    companion object {
        /** Bounds the rows; must stay at least [FeatureRegistry.MAX_FEATURES] or rows would be cut silently. */
        const val MAX_ITEMS = 128

        /**
         * Lists every registered feature with its state on this unit, using [FeatureStatusResolver].
         * [shortcutsAvailable] null means the caller could not tell.
         * A feature that needs notification access never reads as Working while the API level or low-RAM flag is
         * unknown: the resolver cannot rule out the low-RAM block then, so the row is
         * Unavailable(NOTIFICATION_ACCESS_UNKNOWN). A known value that already rules the block out (low-RAM
         * Known(false), or API level Known above 29) keeps the resolver's answer.
         * [labeler] names plugin features; see [UnitFeatureItem].
         */
        fun of(
            report: UnitCapabilityReport,
            registry: FeatureRegistry,
            shortcutsAvailable: Boolean?,
            labeler: FeatureLabeler = FeatureLabeler.NONE,
        ): UnitSummary {
            val notificationId = FeaturePermissions.NOTIFICATION_ACCESS.id
            val inputs = FeatureStatusInputs(
                apiLevel = report.apiLevel,
                lowRam = report.lowRam,
                capabilities = mapOf(
                    FeatureCapabilities.APP_WIDGETS.id to report.appWidgetFeature,
                    FeatureCapabilities.MULTI_WINDOW.id to report.multiWindowUsable,
                ),
                granted = mapOf(
                    notificationId to report.notificationAccess,
                    FeaturePermissions.OVERLAY.id to report.overlayPermission,
                ),
                enabled = registry.features.map { it.id }.toSet(),
            )
            val api = (report.apiLevel as? Reading.Known)?.value
            val lowRam = (report.lowRam as? Reading.Known)?.value
            val ruledOut = lowRam == false || (api != null && api > LAST_LOW_RAM_BLOCKED_API)
            val blockUnknown = !ruledOut && (api == null || lowRam == null)
            val items = FeatureStatusResolver(registry).resolve(inputs).take(MAX_ITEMS).map {
                var state = state(it.status)
                if (state == UnitFeatureState.Working && blockUnknown &&
                    it.feature.permissions.any { p -> p.id == notificationId }
                ) {
                    state = UnitFeatureState.Unavailable(UnitReasonId.NOTIFICATION_ACCESS_UNKNOWN)
                }
                val label = if (it.feature.source == FeatureSource.LAUNCHER) it.feature.id else labeler.labelKeyFor(it.feature.id)
                UnitFeatureItem(it.feature.id, it.feature.source, state, label)
            }
            return UnitSummary(items, shortcutsAvailable?.let { Reading.Known(it) } ?: Reading.Unknown)
        }

        /** Mirrors the resolver's last API level where low-RAM units cannot bind notification listeners. */
        private const val LAST_LOW_RAM_BLOCKED_API = 29

        private fun state(status: FeatureStatus): UnitFeatureState = when (status) {
            FeatureStatus.Working -> UnitFeatureState.Working
            is FeatureStatus.NeedsPermission -> UnitFeatureState.NeedsPermission(status.permission.id, status.fix)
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
    }
}
