package com.furgo.launcher.core.state.settings

private const val MAX_ID_LENGTH = 64
private val ID_PATTERN = Regex("[a-z0-9._-]{1,$MAX_ID_LENGTH}")

/** True when [value] is a valid id or section id: 1 to 64 of a-z, 0-9, dot, underscore, hyphen. */
internal fun isValidSettingsId(value: String): Boolean = ID_PATTERN.matches(value)

/** Stable id of one setting. Same shape as `SetupAction` ids. Throws on a malformed value. */
data class SettingId(val id: String) {
    init {
        require(isValidSettingsId(id)) { "setting id" }
    }
}

/** Who contributes a setting (REQ-CORE-050): a launcher feature or a plugin. */
sealed interface SettingOwner {
    val id: String

    data class Feature(override val id: String) : SettingOwner {
        init {
            require(isValidSettingsId(id)) { "feature id" }
        }
    }

    data class Plugin(override val id: String) : SettingOwner {
        init {
            require(isValidSettingsId(id)) { "plugin id" }
        }
    }
}

/**
 * One searchable setting (REQ-CORE-050, REQ-CORE-051).
 *
 * [sectionPath] is the chain of section ids from the settings root to the screen that shows the
 * setting: one or two ids. [explanation] is the one-line text shown in place. The registry validates
 * the rest; an entry that fails is not registered.
 */
data class SettingEntry(
    val id: SettingId,
    val sectionPath: List<String>,
    val title: String,
    val explanation: String,
    val synonyms: List<String> = emptyList(),
    val owner: SettingOwner,
)
