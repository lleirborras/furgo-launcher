package com.furgo.launcher.core.driving.policy

/**
 * A launcher setup surface or action that the driving policy gates (REQ-SYS-123, REQ-CORE-052).
 * Other domains build their own with a stable [id] and register it once with [DrivingPolicy.register].
 */
data class SetupAction(val id: String) {
    init {
        require(ID_PATTERN.matches(id)) { "setup action id" }
    }

    companion object {
        const val MAX_ID_LENGTH = 64
        private val ID_PATTERN = Regex("[a-z0-9._-]{1,$MAX_ID_LENGTH}")
    }
}

/** The setup surfaces REQ-SYS-123 lists. The policy registers these itself. */
object SetupActions {
    val LAYOUT_EDIT = SetupAction("layout.edit")
    val WIDGET_PICKER = SetupAction("widget.picker")
    val PLUGIN_INSTALL = SetupAction("plugin.install")
    val PLUGIN_PERMISSIONS = SetupAction("plugin.permissions")
    val AUTOSTART_EDITOR = SetupAction("autostart.editor")

    /** Every settings screen outside the short driving set (day/night, brightness, volume). */
    val SETTINGS_NON_DRIVING = SetupAction("settings.non_driving")

    val ALL: List<SetupAction> = listOf(
        LAYOUT_EDIT,
        WIDGET_PICKER,
        PLUGIN_INSTALL,
        PLUGIN_PERMISSIONS,
        AUTOSTART_EDITOR,
        SETTINGS_NON_DRIVING,
    )
}
