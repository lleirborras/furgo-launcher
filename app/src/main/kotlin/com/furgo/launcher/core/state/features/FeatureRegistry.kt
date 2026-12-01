package com.furgo.launcher.core.state.features

private val ID_PATTERN = Regex("[a-z0-9._-]{1,64}")

/** How the user grants a permission. */
enum class GrantRoute {
    /** System prompt shown by the launcher. */
    RUNTIME_PROMPT,

    /** The user flips a switch on a system screen. */
    SYSTEM_SCREEN,
}

/**
 * A permission a feature needs. [restrictedSettingsCandidate] marks one that API 33+ may block for sideloaded
 * builds. For notification access this rests on a source that was not opened (hypothesis until T-108).
 */
data class FeaturePermission(
    val id: String,
    val route: GrantRoute,
    val restrictedSettingsCandidate: Boolean = false,
) {
    init {
        require(ID_PATTERN.matches(id)) { "permission id" }
    }
}

/** A unit capability a feature needs. Whether the unit has it comes from the unit check. */
data class FeatureCapability(val id: String) {
    init {
        require(ID_PATTERN.matches(id)) { "capability id" }
    }
}

object FeaturePermissions {
    val NOTIFICATION_ACCESS = FeaturePermission("notification.access", GrantRoute.SYSTEM_SCREEN, restrictedSettingsCandidate = true)
    val OVERLAY = FeaturePermission("overlay", GrantRoute.SYSTEM_SCREEN)
    val LOCATION = FeaturePermission("location", GrantRoute.RUNTIME_PROMPT)
}

object FeatureCapabilities {
    val APP_WIDGETS = FeatureCapability("app.widgets")
    val MULTI_WINDOW = FeatureCapability("multi.window")
}

/** What one feature or plugin needs, and the sentence setup shows before it asks (REQ-CORE-041). */
data class FeatureDeclaration(
    val id: String,
    val permissions: List<FeaturePermission> = emptyList(),
    val capabilities: List<FeatureCapability> = emptyList(),
    val reason: String,
) {
    init {
        require(ID_PATTERN.matches(id)) { "feature id" }
        require(reason.isNotBlank()) { "reason" }
    }
}

/** The one registry that setup and settings read. Order is registration order. */
class FeatureRegistry private constructor(val features: List<FeatureDeclaration>) {
    fun find(id: String): FeatureDeclaration? = features.firstOrNull { it.id == id }

    /** Permissions needed by [enabled] features only. A disabled feature adds none. */
    fun permissionsFor(enabled: Set<String>): List<FeaturePermission> =
        features.filter { it.id in enabled }.flatMap { it.permissions }.distinct()

    companion object {
        fun of(declarations: List<FeatureDeclaration>): FeatureRegistry {
            val duplicate = declarations.groupBy { it.id }.entries.firstOrNull { it.value.size > 1 }
            require(duplicate == null) { "duplicate feature id ${duplicate?.key}" }
            return FeatureRegistry(declarations.toList())
        }
    }
}
