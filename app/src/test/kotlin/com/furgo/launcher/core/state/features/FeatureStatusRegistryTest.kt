package com.furgo.launcher.core.state.features

import com.furgo.launcher.core.common.u
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-CORE-041. */
class FeatureStatusRegistryTest {
    private val speed = launcherDeclaration("speed", listOf(FeaturePermissions.LOCATION), reason = "Used for speed.")
    private val media = launcherDeclaration("media", listOf(FeaturePermissions.NOTIFICATION_ACCESS), reason = "Music.")
    private val sunrise = launcherDeclaration("sunrise", listOf(FeaturePermissions.LOCATION), reason = "Day and night.")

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
        val launcher = launcherDeclaration("media", listOf(FeaturePermissions.NOTIFICATION_ACCESS), reason = "r")
        FeatureRegistry.of(listOf(launcher))
    }

    @Test
    fun aForgedPermissionWithTheSameIdIsRejected() {
        val forged = FeaturePermission("notification.access", GrantRoute.RUNTIME_PROMPT)
        rejected { FeatureRegistry.of(listOf(launcherDeclaration("f", listOf(forged), reason = "r"))) }
        val unknown = FeaturePermission("camera", GrantRoute.RUNTIME_PROMPT)
        rejected { FeatureRegistry.of(listOf(launcherDeclaration("f", listOf(unknown), reason = "r"))) }
    }

    @Test
    fun anUnknownCapabilityIsRejected() {
        val d = launcherDeclaration("f", capabilities = listOf(FeatureCapability("flux.capacitor")), reason = "r")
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
        rejected { launcherDeclaration("x", reason = " ") }
        rejected { launcherDeclaration("Bad Id", reason = "r") }
        rejected { FeaturePermission("", GrantRoute.RUNTIME_PROMPT) }
        rejected { FeatureCapability("A B") }
        rejected { launcherDeclaration("a".repeat(FeatureRegistry.MAX_ID_LENGTH + 1), reason = "r") }
    }

    @Test
    fun reasonRejectsInvisibleCodePointsIncludingSupplementaryOnes() {
        for (cp in listOf(0x202E, 0x2028, 0x200B, 0xE0020, 0xE0001, 0x1D173, 0xE000)) {
            rejected { launcherDeclaration("x", reason = "a" + u(cp) + "b") }
        }
        rejected { launcherDeclaration("x", reason = "lone\uD800") }
    }

    @Test
    fun reasonIsCappedSingleLineAndFreeOfControlAndBidiCharacters() {
        launcherDeclaration("x", reason = "a".repeat(FeatureRegistry.MAX_REASON_LENGTH))
        rejected { launcherDeclaration("x", reason = "a".repeat(FeatureRegistry.MAX_REASON_LENGTH + 1)) }
        rejected { launcherDeclaration("x", reason = "two\nlines") }
        rejected { launcherDeclaration("x", reason = "tab\there") }
        rejected { launcherDeclaration("x", reason = "nul\u0000") }
        rejected { launcherDeclaration("x", reason = "flip‮me") }
        rejected { launcherDeclaration("x", reason = "isolate⁦x") }
        rejected { launcherDeclaration("x", reason = "mark‏x") }
        rejected { launcherDeclaration("x", reason = "sep x") }
    }

    @Test
    fun countsAreCapped() {
        val ids = (0..FeatureRegistry.MAX_FEATURES).map { launcherDeclaration("f$it", reason = "r") }
        FeatureRegistry.of(ids.take(FeatureRegistry.MAX_FEATURES))
        rejected { FeatureRegistry.of(ids) }
        val many = List(FeatureRegistry.MAX_ITEMS_PER_FEATURE + 1) { FeaturePermissions.LOCATION }
        rejected { launcherDeclaration("x", permissions = many, reason = "r") }
        val manyCaps = List(FeatureRegistry.MAX_ITEMS_PER_FEATURE + 1) { FeatureCapabilities.APP_WIDGETS }
        rejected { launcherDeclaration("x", capabilities = manyCaps, reason = "r") }
    }
}
