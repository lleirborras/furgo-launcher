package com.furgo.launcher.core.state.features

/** How the user grants a permission. */
enum class GrantRoute {
    /** System prompt shown by the launcher. */
    RUNTIME_PROMPT,

    /** The user flips a switch on a system screen. */
    SYSTEM_SCREEN,
}

/** Who declared a feature. A plugin may not declare a permission the launcher holds back ([FeaturePermission.pluginDeclarable]). */
enum class FeatureSource {
    LAUNCHER,
    PLUGIN,
}

/**
 * A permission a feature needs. Identity is the [id]: the registry accepts only the instances of [FeaturePermissions]
 * and the resolver reads grants by id, so a copy with other attributes cannot change a decision.
 * [restrictedSettingsCandidate] marks one that API 33+ may block for sideloaded builds. For notification access this
 * rests on a source that was not opened (hypothesis until T-108).
 */
data class FeaturePermission(
    val id: String,
    val route: GrantRoute,
    val restrictedSettingsCandidate: Boolean = false,
    val pluginDeclarable: Boolean = true,
) {
    init {
        require(FeatureRegistry.ID_PATTERN.matches(id)) { "permission id" }
    }
}

/** A unit capability a feature needs. Whether the unit has it comes from the unit check. */
data class FeatureCapability(val id: String) {
    init {
        require(FeatureRegistry.ID_PATTERN.matches(id)) { "capability id" }
    }
}

/** The permissions the registry accepts. */
object FeaturePermissions {
    val NOTIFICATION_ACCESS = FeaturePermission(
        "notification.access",
        GrantRoute.SYSTEM_SCREEN,
        restrictedSettingsCandidate = true,
        pluginDeclarable = false,
    )
    val OVERLAY = FeaturePermission("overlay", GrantRoute.SYSTEM_SCREEN, pluginDeclarable = false)
    val LOCATION = FeaturePermission("location", GrantRoute.RUNTIME_PROMPT)

    val ALL: List<FeaturePermission> = listOf(NOTIFICATION_ACCESS, OVERLAY, LOCATION)
}

/** The capabilities the registry accepts. */
object FeatureCapabilities {
    val APP_WIDGETS = FeatureCapability("app.widgets")
    val MULTI_WINDOW = FeatureCapability("multi.window")

    val ALL: List<FeatureCapability> = listOf(APP_WIDGETS, MULTI_WINDOW)
}

/**
 * What one feature or plugin needs, and the sentence setup shows before it asks (REQ-CORE-041).
 * [reason] is one line of at most [FeatureRegistry.MAX_REASON_LENGTH] characters without control or bidi characters.
 * [source] has no default: plugin adapters must build declarations with [FeatureSource.PLUGIN] and the plugin package,
 * and launcher declarations come only from launcher code.
 * For permissions the launcher holds back from plugins the UI shows launcher-owned text, not this one.
 */
data class FeatureDeclaration(
    val id: String,
    val permissions: List<FeaturePermission> = emptyList(),
    val capabilities: List<FeatureCapability> = emptyList(),
    val reason: String,
    val source: FeatureSource,
) {
    init {
        require(FeatureRegistry.ID_PATTERN.matches(id)) { "feature id" }
        require(reason.isNotBlank() && reason.length <= FeatureRegistry.MAX_REASON_LENGTH) { "reason length" }
        require(!hasForbiddenCharacter(reason)) { "reason characters" }
        require(permissions.size <= FeatureRegistry.MAX_ITEMS_PER_FEATURE) { "too many permissions" }
        require(capabilities.size <= FeatureRegistry.MAX_ITEMS_PER_FEATURE) { "too many capabilities" }
    }

}

/**
 * True when [text] holds a code point that must not be shown: control, format (bidi, zero width, tags,
 * soft hyphen), line or paragraph separator, unpaired surrogate, private use or unassigned. Walks code points, so
 * supplementary characters are judged whole. Shared by reasons and plugin text.
 */
internal fun hasForbiddenCharacter(text: String): Boolean {
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        when (Character.getType(cp).toByte()) {
            Character.CONTROL, Character.FORMAT, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR,
            Character.SURROGATE, Character.PRIVATE_USE, Character.UNASSIGNED,
            -> return true
            else -> Unit
        }
        i += Character.charCount(cp)
    }
    return false
}

/**
 * The one registry that setup and settings read. Order is registration order.
 * Callers must re-read grants on resume and on return from a system screen, and clear the returned set after one resolve.
 */
class FeatureRegistry private constructor(val features: List<FeatureDeclaration>) {
    fun find(id: String): FeatureDeclaration? = features.firstOrNull { it.id == id }

    /** Permissions needed by [enabled] features only. A disabled feature adds none. */
    fun permissionsFor(enabled: Set<String>): List<FeaturePermission> =
        features.filter { it.id in enabled }.flatMap { it.permissions }.distinct()

    companion object {
        const val MAX_ID_LENGTH = 64
        const val MAX_FEATURES = 128
        const val MAX_ITEMS_PER_FEATURE = 16
        const val MAX_REASON_LENGTH = 200
        internal val ID_PATTERN = Regex("[a-z0-9._-]{1,$MAX_ID_LENGTH}")

        fun of(declarations: List<FeatureDeclaration>): FeatureRegistry {
            require(declarations.size <= MAX_FEATURES) { "too many features" }
            val duplicate = declarations.groupBy { it.id }.entries.firstOrNull { it.value.size > 1 }
            require(duplicate == null) { "duplicate feature id ${duplicate?.key}" }
            for (feature in declarations) {
                for (permission in feature.permissions) {
                    require(permission in FeaturePermissions.ALL) { "unknown or altered permission ${permission.id}" }
                    require(feature.source == FeatureSource.LAUNCHER || permission.pluginDeclarable) {
                        "plugin may not declare ${permission.id}"
                    }
                }
                for (capability in feature.capabilities) {
                    require(capability in FeatureCapabilities.ALL) { "unknown capability ${capability.id}" }
                }
            }
            return FeatureRegistry(declarations.toList())
        }
    }
}
