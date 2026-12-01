package com.furgo.launcher.core.state.features

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-CORE-041. */
class FeatureRegistryTest {
    private val speed = FeatureDeclaration("speed", listOf(FeaturePermissions.LOCATION), reason = "Used for speed.")
    private val media = FeatureDeclaration("media", listOf(FeaturePermissions.NOTIFICATION_ACCESS), reason = "Music.")
    private val sunrise = FeatureDeclaration("sunrise", listOf(FeaturePermissions.LOCATION), reason = "Day and night.")

    @Test
    fun declarationsAreFoundWithTheirReason() {
        val registry = FeatureRegistry.of(listOf(speed, media))
        assertEquals("Used for speed.", registry.find("speed")?.reason)
        assertNull(registry.find("nope"))
    }

    @Test
    fun aPluginDeclarationAppearsWithItsPermissionAndReason() {
        val plugin = FeatureDeclaration("plugin.test", listOf(FeaturePermissions.OVERLAY), reason = "Draws over apps.")
        val registry = FeatureRegistry.of(listOf(speed, plugin))
        assertEquals(listOf(FeaturePermissions.OVERLAY), registry.find("plugin.test")?.permissions)
        assertTrue(registry.features.any { it.reason == "Draws over apps." })
    }

    @Test
    fun disabledFeaturesContributeNoPermissions() {
        val registry = FeatureRegistry.of(listOf(speed, media, sunrise))
        assertTrue(registry.permissionsFor(emptySet()).isEmpty())
        assertEquals(listOf(FeaturePermissions.NOTIFICATION_ACCESS), registry.permissionsFor(setOf("media")))
    }

    @Test
    fun sharedPermissionIsListedOnce() {
        val registry = FeatureRegistry.of(listOf(speed, sunrise))
        assertEquals(listOf(FeaturePermissions.LOCATION), registry.permissionsFor(setOf("speed", "sunrise")))
    }

    @Test
    fun duplicateFeatureIdIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { FeatureRegistry.of(listOf(speed, speed)) }
    }

    @Test
    fun blankReasonAndBadIdsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { FeatureDeclaration("x", reason = " ") }
        assertThrows(IllegalArgumentException::class.java) { FeatureDeclaration("Bad Id", reason = "r") }
        assertThrows(IllegalArgumentException::class.java) { FeaturePermission("", GrantRoute.RUNTIME_PROMPT) }
        assertThrows(IllegalArgumentException::class.java) { FeatureCapability("A B") }
    }
}
