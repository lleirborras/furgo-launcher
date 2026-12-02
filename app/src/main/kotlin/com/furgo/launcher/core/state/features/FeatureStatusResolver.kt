package com.furgo.launcher.core.state.features

import com.furgo.launcher.core.system.unitcheck.Reading

/** Last API level on which a low-RAM unit cannot bind a notification listener. Shared with the unit summary. */
internal const val LAST_LOW_RAM_BLOCKED_API = 29

/** Decides per enabled feature whether it works, what is missing, or that the unit cannot support it (REQ-CORE-053). */
class FeatureStatusResolver(private val registry: FeatureRegistry) {
    /** One entry per enabled, registered feature, in registry order. Disabled features are not listed. */
    fun resolve(inputs: FeatureStatusInputs): List<ResolvedFeature> =
        registry.features.filter { it.id in inputs.enabled }.map { ResolvedFeature(it, statusOf(it, inputs)) }

    /** The features that are not working, for the top of settings (REQ-CORE-053). */
    fun notWorking(inputs: FeatureStatusInputs): List<ResolvedFeature> =
        resolve(inputs).filter { it.status != FeatureStatus.Working }

    /** Unsupported is decided over every capability and permission first; only then is a missing grant looked for. */
    private fun statusOf(feature: FeatureDeclaration, inputs: FeatureStatusInputs): FeatureStatus {
        unsupported(feature, inputs)?.let { return it }
        for (permission in feature.permissions) {
            if (inputs.granted[permission.id].isKnownTrue()) continue
            return FeatureStatus.NeedsPermission(permission, fixFor(permission, inputs))
        }
        return FeatureStatus.Working
    }

    private fun unsupported(feature: FeatureDeclaration, inputs: FeatureStatusInputs): FeatureStatus.Unsupported? {
        for (capability in feature.capabilities) {
            when (val reading = inputs.capabilities[capability.id] ?: Reading.Unknown) {
                Reading.Unknown -> return FeatureStatus.Unsupported(UnsupportedReason.CAPABILITY_UNKNOWN, capability)
                is Reading.Known -> if (!reading.value) {
                    return FeatureStatus.Unsupported(UnsupportedReason.CAPABILITY_MISSING, capability)
                }
            }
        }
        // The listener cannot be bound there even when a flag says granted (research 6.2), so a grant does not win.
        if (feature.permissions.any { it.id == FeaturePermissions.NOTIFICATION_ACCESS.id } && lowRamOnOldApi(inputs)) {
            return FeatureStatus.Unsupported(UnsupportedReason.LOW_RAM_NOTIFICATION_ACCESS)
        }
        return null
    }

    /** Only a known true counts; unknown, absent and denied all read as not granted. */
    private fun Reading<Boolean>?.isKnownTrue(): Boolean = (this as? Reading.Known)?.value == true

    /** Unknown API level or low-RAM flag never selects the unsupported branch. */
    private fun lowRamOnOldApi(inputs: FeatureStatusInputs): Boolean {
        val low = (inputs.lowRam as? Reading.Known)?.value ?: return false
        val api = (inputs.apiLevel as? Reading.Known)?.value ?: return false
        return low && api <= LAST_LOW_RAM_BLOCKED_API
    }

    /**
     * HYPOTHESIS: a restricted setting cannot be read from a sourced API, so "API 33+ and the user came back
     * from the system screen without a grant" stands in for it. That notification access is restricted at all
     * rests on an unopened excerpt (research 6.7); the official source (6.6) names only accessibility. T-108.
     * An unknown API level never selects this branch.
     */
    private fun fixFor(permission: FeaturePermission, inputs: FeatureStatusInputs): PermissionFix {
        val api = (inputs.apiLevel as? Reading.Known)?.value
        return when {
            permission.route == GrantRoute.RUNTIME_PROMPT -> PermissionFix.REQUEST_PERMISSION
            permission.restrictedSettingsCandidate && api != null && api >= RESTRICTED_SETTINGS_API &&
                permission.id in inputs.returnedFromSystemScreen -> PermissionFix.SHOW_RESTRICTED_SETTINGS_GUIDANCE
            else -> PermissionFix.OPEN_SYSTEM_SCREEN
        }
    }

    private companion object {
        const val RESTRICTED_SETTINGS_API = 33
    }
}
