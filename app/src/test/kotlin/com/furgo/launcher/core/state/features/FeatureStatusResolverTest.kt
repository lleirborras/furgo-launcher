package com.furgo.launcher.core.state.features

import com.furgo.launcher.core.system.unitcheck.Reading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-CORE-041, REQ-CORE-045, REQ-CORE-053. */
class FeatureStatusResolverTest {
    private val media = launcherDeclaration(
        id = "media.now_playing",
        permissions = listOf(FeaturePermissions.NOTIFICATION_ACCESS),
        reason = "Shows and controls your music.",
    )
    private val speed = launcherDeclaration(
        id = "speed",
        permissions = listOf(FeaturePermissions.LOCATION),
        reason = "Used for speed.",
    )
    private val widgets = launcherDeclaration(
        id = "widgets",
        capabilities = listOf(FeatureCapabilities.APP_WIDGETS),
        reason = "Hosts widgets.",
    )
    private val registry = FeatureRegistry.of(listOf(media, speed, widgets))
    private val resolver = FeatureStatusResolver(registry)

    private fun inputs(
        api: Reading<Int> = Reading.Known(34),
        lowRam: Reading<Boolean> = Reading.Known(false),
        capabilities: Map<String, Reading<Boolean>> = emptyMap(),
        granted: Map<String, Reading<Boolean>> = emptyMap(),
        enabled: Set<String> = setOf(media.id),
        returned: Set<String> = emptySet(),
    ) = FeatureStatusInputs(api, lowRam, capabilities, granted, enabled, returned)

    private fun statusOf(i: FeatureStatusInputs, feature: FeatureDeclaration = media) =
        resolver.resolve(i).single { it.feature == feature }.status

    private fun notification(granted: Reading<Boolean>) = mapOf(FeaturePermissions.NOTIFICATION_ACCESS.id to granted)

    private val needsOpen = FeatureStatus.NeedsPermission(FeaturePermissions.NOTIFICATION_ACCESS, PermissionFix.OPEN_SYSTEM_SCREEN)

    @Test
    fun notificationAccessGrantedIsWorking() {
        assertEquals(FeatureStatus.Working, statusOf(inputs(granted = notification(Reading.Known(true)))))
    }

    @Test
    fun lowRamOnApi29WinsOverAGrant() {
        val i = inputs(api = Reading.Known(29), lowRam = Reading.Known(true), granted = notification(Reading.Known(true)))
        assertEquals(FeatureStatus.Unsupported(UnsupportedReason.LOW_RAM_NOTIFICATION_ACCESS), statusOf(i))
    }

    @Test
    fun lowRamOnApi28IsUnsupportedToo() {
        val i = inputs(api = Reading.Known(28), lowRam = Reading.Known(true), granted = notification(Reading.Known(false)))
        assertEquals(FeatureStatus.Unsupported(UnsupportedReason.LOW_RAM_NOTIFICATION_ACCESS), statusOf(i))
    }

    @Test
    fun unsupportedIsDecidedBeforeAnyMissingGrantOfTheSameFeature() {
        val both = launcherDeclaration(
            id = "both",
            permissions = listOf(FeaturePermissions.LOCATION, FeaturePermissions.NOTIFICATION_ACCESS),
            reason = "Both.",
        )
        val r = FeatureStatusResolver(FeatureRegistry.of(listOf(both)))
        val i = inputs(
            api = Reading.Known(29),
            lowRam = Reading.Known(true),
            enabled = setOf("both"),
            granted = mapOf(FeaturePermissions.LOCATION.id to Reading.Known(false)),
        )
        assertEquals(FeatureStatus.Unsupported(UnsupportedReason.LOW_RAM_NOTIFICATION_ACCESS), r.resolve(i).single().status)
    }

    @Test
    fun nonCandidateSystemScreenPermissionGetsNoRestrictedGuidance() {
        val overlay = launcherDeclaration("overlay.feature", listOf(FeaturePermissions.OVERLAY), reason = "Draws over apps.")
        val r = FeatureStatusResolver(FeatureRegistry.of(listOf(overlay)))
        val i = inputs(
            api = Reading.Known(33),
            enabled = setOf(overlay.id),
            granted = mapOf(FeaturePermissions.OVERLAY.id to Reading.Known(false)),
            returned = setOf(FeaturePermissions.OVERLAY.id),
        )
        assertEquals(
            FeatureStatus.NeedsPermission(FeaturePermissions.OVERLAY, PermissionFix.OPEN_SYSTEM_SCREEN),
            r.resolve(i).single().status,
        )
    }

    @Test
    fun anotherPermissionInTheReturnedSetDoesNotTriggerGuidance() {
        val i = inputs(
            api = Reading.Known(34),
            granted = notification(Reading.Known(false)),
            returned = setOf(FeaturePermissions.OVERLAY.id),
        )
        assertEquals(needsOpen, statusOf(i))
    }

    @Test
    fun grantReadingsAreKeyedByIdNotByAttributes() {
        // A grant filed under another id (even a near one) never counts for this permission.
        val i = inputs(granted = mapOf("notification.accessx" to Reading.Known(true)))
        assertEquals(needsOpen, statusOf(i))
    }

    @Test
    fun notificationAccessNotGrantedAsksToOpenSystemScreen() {
        assertEquals(needsOpen, statusOf(inputs(granted = notification(Reading.Known(false)))))
    }

    @Test
    fun lowRamOnApi29IsUnsupportedWithNoFix() {
        val i = inputs(api = Reading.Known(29), lowRam = Reading.Known(true), granted = notification(Reading.Known(false)))
        assertEquals(FeatureStatus.Unsupported(UnsupportedReason.LOW_RAM_NOTIFICATION_ACCESS), statusOf(i))
    }

    @Test
    fun lowRamOnApi30IsNotUnsupported() {
        val i = inputs(api = Reading.Known(30), lowRam = Reading.Known(true), granted = notification(Reading.Known(false)))
        assertEquals(needsOpen, statusOf(i))
    }

    @Test
    fun api29WithoutLowRamIsNotUnsupported() {
        val i = inputs(api = Reading.Known(29), lowRam = Reading.Known(false), granted = notification(Reading.Known(false)))
        assertEquals(needsOpen, statusOf(i))
    }

    @Test
    fun hypothesisRestrictedSettingsGuidanceOnApi33AfterReturnWithoutGrant() {
        val i = inputs(
            api = Reading.Known(33),
            granted = notification(Reading.Known(false)),
            returned = setOf(FeaturePermissions.NOTIFICATION_ACCESS.id),
        )
        assertEquals(
            FeatureStatus.NeedsPermission(FeaturePermissions.NOTIFICATION_ACCESS, PermissionFix.SHOW_RESTRICTED_SETTINGS_GUIDANCE),
            statusOf(i),
        )
    }

    @Test
    fun api33NotGrantedBeforeReturnStillOpensSystemScreen() {
        assertEquals(needsOpen, statusOf(inputs(api = Reading.Known(33), granted = notification(Reading.Known(false)))))
    }

    @Test
    fun api32AfterReturnDoesNotShowRestrictedGuidance() {
        val i = inputs(
            api = Reading.Known(32),
            granted = notification(Reading.Known(false)),
            returned = setOf(FeaturePermissions.NOTIFICATION_ACCESS.id),
        )
        assertEquals(needsOpen, statusOf(i))
    }

    @Test
    fun returnedButGrantedIsWorkingNotGuidance() {
        val i = inputs(
            api = Reading.Known(34),
            granted = notification(Reading.Known(true)),
            returned = setOf(FeaturePermissions.NOTIFICATION_ACCESS.id),
        )
        assertEquals(FeatureStatus.Working, statusOf(i))
    }

    @Test
    fun unknownGrantNeverReadsAsWorking() {
        assertEquals(needsOpen, statusOf(inputs(granted = notification(Reading.Unknown))))
        assertEquals(needsOpen, statusOf(inputs(granted = emptyMap())))
    }

    @Test
    fun unknownApiLevelNeverSelectsRestrictedOrUnsupportedBranch() {
        val i = inputs(
            api = Reading.Unknown,
            lowRam = Reading.Known(true),
            granted = notification(Reading.Known(false)),
            returned = setOf(FeaturePermissions.NOTIFICATION_ACCESS.id),
        )
        assertEquals(needsOpen, statusOf(i))
    }

    @Test
    fun unknownLowRamNeverSelectsUnsupportedBranch() {
        val i = inputs(api = Reading.Known(29), lowRam = Reading.Unknown, granted = notification(Reading.Known(false)))
        assertEquals(needsOpen, statusOf(i))
    }

    @Test
    fun permissionRevokedAtRuntimeFlipsWorkingToNeedsPermission() {
        val before = inputs(granted = notification(Reading.Known(true)))
        val after = inputs(granted = notification(Reading.Known(false)))
        assertEquals(FeatureStatus.Working, statusOf(before))
        assertEquals(needsOpen, statusOf(after))
    }

    @Test
    fun runtimePermissionNotGrantedAsksForRequest() {
        val i = inputs(enabled = setOf(speed.id), granted = mapOf(FeaturePermissions.LOCATION.id to Reading.Known(false)))
        assertEquals(
            FeatureStatus.NeedsPermission(FeaturePermissions.LOCATION, PermissionFix.REQUEST_PERMISSION),
            statusOf(i, speed),
        )
    }

    @Test
    fun missingCapabilityIsUnsupported() {
        val i = inputs(enabled = setOf(widgets.id), capabilities = mapOf(FeatureCapabilities.APP_WIDGETS.id to Reading.Known(false)))
        assertEquals(
            FeatureStatus.Unsupported(UnsupportedReason.CAPABILITY_MISSING, FeatureCapabilities.APP_WIDGETS),
            statusOf(i, widgets),
        )
    }

    @Test
    fun unknownCapabilityIsNotAvailable() {
        val i = inputs(enabled = setOf(widgets.id), capabilities = mapOf(FeatureCapabilities.APP_WIDGETS.id to Reading.Unknown))
        assertEquals(
            FeatureStatus.Unsupported(UnsupportedReason.CAPABILITY_UNKNOWN, FeatureCapabilities.APP_WIDGETS),
            statusOf(i, widgets),
        )
        val absent = inputs(enabled = setOf(widgets.id))
        assertTrue(statusOf(absent, widgets) is FeatureStatus.Unsupported)
    }

    @Test
    fun presentCapabilityIsWorking() {
        val i = inputs(enabled = setOf(widgets.id), capabilities = mapOf(FeatureCapabilities.APP_WIDGETS.id to Reading.Known(true)))
        assertEquals(FeatureStatus.Working, statusOf(i, widgets))
    }

    @Test
    fun disabledFeaturesAreNotResolved() {
        val i = inputs(enabled = setOf(speed.id), granted = mapOf(FeaturePermissions.LOCATION.id to Reading.Known(true)))
        assertEquals(listOf(speed), resolver.resolve(i).map { it.feature })
        assertTrue(resolver.resolve(inputs(enabled = emptySet())).isEmpty())
    }

    @Test
    fun unregisteredEnabledIdIsIgnored() {
        assertTrue(resolver.resolve(inputs(enabled = setOf("ghost"))).isEmpty())
    }

    @Test
    fun notWorkingListsOnlyFailingEnabledFeatures() {
        val i = inputs(
            enabled = setOf(media.id, speed.id),
            granted = notification(Reading.Known(true)) + (FeaturePermissions.LOCATION.id to Reading.Known(false)),
        )
        assertEquals(listOf(speed), resolver.notWorking(i).map { it.feature })
    }

    @Test
    fun missingCapabilityWinsOverMissingPermission() {
        val both = launcherDeclaration(
            id = "both",
            permissions = listOf(FeaturePermissions.LOCATION),
            capabilities = listOf(FeatureCapabilities.MULTI_WINDOW),
            reason = "Both.",
        )
        val r = FeatureStatusResolver(FeatureRegistry.of(listOf(both)))
        val i = inputs(enabled = setOf("both"), capabilities = mapOf(FeatureCapabilities.MULTI_WINDOW.id to Reading.Known(false)))
        assertEquals(
            FeatureStatus.Unsupported(UnsupportedReason.CAPABILITY_MISSING, FeatureCapabilities.MULTI_WINDOW),
            r.resolve(i).single().status,
        )
    }
}
