package com.furgo.launcher.core.state.features

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-CORE-041. */
class FeatureStatusRegistryTest {
    private val speed = FeatureDeclaration("speed", listOf(FeaturePermissions.LOCATION), reason = "Used for speed.")
    private val media = FeatureDeclaration("media", listOf(FeaturePermissions.NOTIFICATION_ACCESS), reason = "Music.")
    private val sunrise = FeatureDeclaration("sunrise", listOf(FeaturePermissions.LOCATION), reason = "Day and night.")

    private fun rejected(block: () -> Unit) = assertThrows(IllegalArgumentException::class.java) { block() }

    @Test
    fun declarationsAreFoundWithTheirReason() {
        val registry = FeatureRegistry.of(listOf(speed, media))
        assertEquals("Used for speed.", registry.find("speed")?.reason)
        assertNull(registry.find("nope"))
    }

    @Test
    fun aPluginDeclarationAppearsWithItsPermissionAndReason() {
        val plugin = FeatureDeclaration(
            "plugin.test",
            listOf(FeaturePermissions.LOCATION),
            reason = "Shows your speed.",
            source = FeatureSource.PLUGIN,
        )
        val registry = FeatureRegistry.of(listOf(speed, plugin))
        assertEquals(listOf(FeaturePermissions.LOCATION), registry.find("plugin.test")?.permissions)
        assertTrue(registry.features.any { it.reason == "Shows your speed." })
    }

    @Test
    fun aPluginMayNotDeclareLauncherHeldPermissions() {
        for (held in listOf(FeaturePermissions.NOTIFICATION_ACCESS, FeaturePermissions.OVERLAY)) {
            val plugin = FeatureDeclaration("plugin.x", listOf(held), reason = "r", source = FeatureSource.PLUGIN)
            rejected { FeatureRegistry.of(listOf(plugin)) }
        }
        val launcher = FeatureDeclaration("media", listOf(FeaturePermissions.NOTIFICATION_ACCESS), reason = "r")
        FeatureRegistry.of(listOf(launcher))
    }

    @Test
    fun aForgedPermissionWithTheSameIdIsRejected() {
        val forged = FeaturePermission("notification.access", GrantRoute.RUNTIME_PROMPT)
        rejected { FeatureRegistry.of(listOf(FeatureDeclaration("f", listOf(forged), reason = "r"))) }
        val unknown = FeaturePermission("camera", GrantRoute.RUNTIME_PROMPT)
        rejected { FeatureRegistry.of(listOf(FeatureDeclaration("f", listOf(unknown), reason = "r"))) }
    }

    @Test
    fun anUnknownCapabilityIsRejected() {
        val d = FeatureDeclaration("f", capabilities = listOf(FeatureCapability("flux.capacitor")), reason = "r")
        rejected { FeatureRegistry.of(listOf(d)) }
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
        rejected { FeatureRegistry.of(listOf(speed, speed)) }
    }

    @Test
    fun blankReasonAndBadIdsAreRejected() {
        rejected { FeatureDeclaration("x", reason = " ") }
        rejected { FeatureDeclaration("Bad Id", reason = "r") }
        rejected { FeaturePermission("", GrantRoute.RUNTIME_PROMPT) }
        rejected { FeatureCapability("A B") }
        rejected { FeatureDeclaration("a".repeat(FeatureRegistry.MAX_ID_LENGTH + 1), reason = "r") }
    }

    @Test
    fun reasonIsCappedSingleLineAndFreeOfControlAndBidiCharacters() {
        FeatureDeclaration("x", reason = "a".repeat(FeatureRegistry.MAX_REASON_LENGTH))
        rejected { FeatureDeclaration("x", reason = "a".repeat(FeatureRegistry.MAX_REASON_LENGTH + 1)) }
        rejected { FeatureDeclaration("x", reason = "two\nlines") }
        rejected { FeatureDeclaration("x", reason = "tab\there") }
        rejected { FeatureDeclaration("x", reason = "nul\u0000") }
        rejected { FeatureDeclaration("x", reason = "flip‮me") }
        rejected { FeatureDeclaration("x", reason = "isolate⁦x") }
        rejected { FeatureDeclaration("x", reason = "mark‏x") }
        rejected { FeatureDeclaration("x", reason = "sep x") }
    }

    @Test
    fun countsAreCapped() {
        val ids = (0..FeatureRegistry.MAX_FEATURES).map { FeatureDeclaration("f$it", reason = "r") }
        FeatureRegistry.of(ids.take(FeatureRegistry.MAX_FEATURES))
        rejected { FeatureRegistry.of(ids) }
        val many = List(FeatureRegistry.MAX_ITEMS_PER_FEATURE + 1) { FeaturePermissions.LOCATION }
        rejected { FeatureDeclaration("x", permissions = many, reason = "r") }
        val manyCaps = List(FeatureRegistry.MAX_ITEMS_PER_FEATURE + 1) { FeatureCapabilities.APP_WIDGETS }
        rejected { FeatureDeclaration("x", capabilities = manyCaps, reason = "r") }
    }
}
