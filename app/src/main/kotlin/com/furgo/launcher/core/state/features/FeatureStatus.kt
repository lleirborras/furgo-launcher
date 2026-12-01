package com.furgo.launcher.core.state.features

import com.furgo.launcher.core.system.unitcheck.Reading

/** The next step for a missing permission. */
enum class PermissionFix {
    REQUEST_PERMISSION,
    OPEN_SYSTEM_SCREEN,

    /** Show how to use "Allow restricted settings". Hypothesis branch, see [FeatureStatusResolver]. */
    SHOW_RESTRICTED_SETTINGS_GUIDANCE,
}

enum class UnsupportedReason {
    /** Notification listeners are unavailable on a low-RAM unit on API 29 or lower. */
    LOW_RAM_NOTIFICATION_ACCESS,
    CAPABILITY_MISSING,

    /** The unit did not answer, so the capability is not treated as available. */
    CAPABILITY_UNKNOWN,
}

sealed interface FeatureStatus {
    data object Working : FeatureStatus

    data class NeedsPermission(val permission: FeaturePermission, val fix: PermissionFix) : FeatureStatus

    data class Unsupported(val reason: UnsupportedReason, val capability: FeatureCapability? = null) : FeatureStatus
}

data class ResolvedFeature(val feature: FeatureDeclaration, val status: FeatureStatus)

/** Facts the resolver reads. A missing map entry reads as unknown. */
data class FeatureStatusInputs(
    val apiLevel: Reading<Int>,
    val lowRam: Reading<Boolean>,
    val capabilities: Map<FeatureCapability, Reading<Boolean>>,
    val granted: Map<FeaturePermission, Reading<Boolean>>,
    val enabled: Set<String>,
    /** Permissions whose system screen the user has just left (REQ-CORE-045). */
    val returnedFromSystemScreen: Set<FeaturePermission> = emptySet(),
)
