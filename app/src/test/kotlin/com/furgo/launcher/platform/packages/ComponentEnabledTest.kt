package com.furgo.launcher.platform.packages

import android.content.pm.PackageManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComponentEnabledTest {
    @Test
    fun req_core_030_explicitEnabledWinsOverManifest() =
        assertTrue(componentEnabled(false) { PackageManager.COMPONENT_ENABLED_STATE_ENABLED })

    @Test
    fun req_core_030_defaultFollowsManifest() {
        assertTrue(componentEnabled(true) { PackageManager.COMPONENT_ENABLED_STATE_DEFAULT })
        assertFalse(componentEnabled(false) { PackageManager.COMPONENT_ENABLED_STATE_DEFAULT })
    }

    @Test
    fun req_core_030_disabledStatesAreDisabled() {
        assertFalse(componentEnabled(true) { PackageManager.COMPONENT_ENABLED_STATE_DISABLED })
        assertFalse(componentEnabled(true) { PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER })
        assertFalse(componentEnabled(true) { PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED })
    }

    @Test
    fun req_core_030_vanishedOrUnreadableComponentIsDisabled() {
        assertFalse(componentEnabled(true) { throw IllegalArgumentException("gone") })
        assertFalse(componentEnabled(true) { throw SecurityException("denied") })
        assertFalse(componentEnabled(true) { throw IllegalStateException("dead binder") })
    }
}
