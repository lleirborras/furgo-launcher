package com.furgo.launcher.core.state.settings

private const val MAX_ID_LENGTH = 64
private val ID_PATTERN = Regex("[a-z0-9._-]{1,$MAX_ID_LENGTH}")

/** True when [value] is a valid id or section id: 1 to 64 of a-z, 0-9, dot, underscore, hyphen. */
internal fun isValidSettingsId(value: String): Boolean = ID_PATTERN.matches(value)

/** Stable id of one setting. Same shape as `SetupAction` ids. The constructor throws on a malformed value. */
data class SettingId(val id: String) {
    init {
        require(isValidSettingsId(id)) { "setting id" }
    }

    companion object {
        /** For ids that a plugin supplied: null instead of an exception. */
        fun ofOrNull(id: String): SettingId? = if (isValidSettingsId(id)) SettingId(id) else null
    }
}

/** Who contributes a setting (REQ-CORE-050): a launcher feature or a plugin. */
sealed interface SettingOwner {
    val id: String

    data class Feature(override val id: String) : SettingOwner {
        init {
            require(isValidSettingsId(id)) { "feature id" }
        }

        companion object {
            fun ofOrNull(id: String): Feature? = if (isValidSettingsId(id)) Feature(id) else null
        }
    }

    data class Plugin(override val id: String) : SettingOwner {
        init {
            require(isValidSettingsId(id)) { "plugin id" }
        }

        companion object {
            fun ofOrNull(id: String): Plugin? = if (isValidSettingsId(id)) Plugin(id) else null

            /**
             * The owner for an Android package name, or null when the name does not fit an owner id
             * (an uppercase letter, or more than 64 characters). The name is not lower-cased or shortened:
             * package names are case-sensitive, so a changed name could collide with another plugin's.
             * The host gives such a plugin a stable alias of its own choosing.
             */
            fun fromPackageName(packageName: String): Plugin? = ofOrNull(packageName)
        }
    }
}

/**
 * One searchable setting (REQ-CORE-050, REQ-CORE-051).
 *
 * [sectionPath] is the category id that owns the screen showing the setting: exactly one id
 * (REQ-UX-130, no third level). [explanation] is the one-line text shown in place. The registry
 * validates the rest and stores copies; an entry that fails is not registered.
 */
data class SettingEntry(
    val id: SettingId,
    val sectionPath: List<String>,
    val title: String,
    val explanation: String,
    val synonyms: List<String> = emptyList(),
    val owner: SettingOwner,
)

/**
 * What a plugin supplies for one setting. The registry builds the id (`ownerId.localId`), the section
 * (`plugins`) and the owner itself, so a plugin cannot choose any of them. [localId] has no dot.
 */
data class PluginSetting(
    val localId: String,
    val title: String,
    val explanation: String,
    val synonyms: List<String> = emptyList(),
)
