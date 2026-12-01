package com.furgo.launcher.core.state.features

/** Test shorthand for a declaration written by launcher code. Plugin cases build [FeatureDeclaration] directly. */
internal fun launcherDeclaration(
    id: String,
    permissions: List<FeaturePermission> = emptyList(),
    capabilities: List<FeatureCapability> = emptyList(),
    reason: String,
) = FeatureDeclaration(id, permissions, capabilities, reason, FeatureSource.LAUNCHER)
