package com.furgo.launcher.core.state.setup

import com.furgo.launcher.core.common.ProbeField
import com.furgo.launcher.core.common.UnitProbeFixture
import com.furgo.launcher.core.state.features.FeatureCapabilities
import com.furgo.launcher.core.state.features.FeaturePermissions
import com.furgo.launcher.core.state.features.FeatureRegistry
import com.furgo.launcher.core.state.features.launcherDeclaration
import com.furgo.launcher.core.system.unitcheck.PerfProbeValues
import com.furgo.launcher.core.system.unitcheck.Reading
import com.furgo.launcher.core.system.unitcheck.UnitCapabilityReport
import com.furgo.launcher.core.system.unitcheck.UnitStateValues
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-CORE-046, REQ-CORE-034. */
class UnitSummaryTest {
    private val gb = 1024L * 1024 * 1024
    private val media = launcherDeclaration(
        "media.now_playing",
        permissions = listOf(FeaturePermissions.NOTIFICATION_ACCESS),
        reason = "Shows your music.",
    )
    private val notifications = launcherDeclaration(
        "notifications",
        permissions = listOf(FeaturePermissions.NOTIFICATION_ACCESS),
        reason = "Shows notifications.",
    )
    private val widgets = launcherDeclaration("widgets", capabilities = listOf(FeatureCapabilities.APP_WIDGETS), reason = "Widgets.")
    private val split = launcherDeclaration("split", capabilities = listOf(FeatureCapabilities.MULTI_WINDOW), reason = "Two apps.")
    private val registry = FeatureRegistry.of(listOf(media, notifications, widgets, split))

    private fun report(
        fixture: UnitProbeFixture = UnitProbeFixture(),
        notification: Boolean? = true,
        multiWindow: Boolean? = true,
    ) = UnitCapabilityReport.from(
        fixture.values(),
        UnitStateValues(notification, true, multiWindow, true, null, null),
    )

    private fun perf(processors: Int? = 8, memoryClass: Int? = 512) = PerfProbeValues(29, memoryClass, processors, null, null)

    private fun stateOf(s: UnitSummary, id: String) = s.features.single { it.featureId == id }.state

    private val blocked = UnitFeatureState.Unavailable(UnitReasonId.NOTIFICATION_ACCESS_BLOCKED)

    @Test
    fun lowRamApi29ListsEveryNotificationFeatureAsBlocked() {
        val s = UnitSummary.of(report(UnitProbeFixture().apiLevel(29).lowRam(true)), registry, true)
        assertEquals(blocked, stateOf(s, media.id))
        assertEquals(blocked, stateOf(s, notifications.id))
    }

    @Test
    fun lowRamBlockHoldsEvenWhenGrantFlagSaysGranted() {
        val s = UnitSummary.of(report(UnitProbeFixture().apiLevel(29).lowRam(true), notification = true), registry, true)
        assertEquals(blocked, stateOf(s, media.id))
    }

    @Test
    fun api33ReportDoesNotBlockNotificationFeatures() {
        val s = UnitSummary.of(report(UnitProbeFixture().apiLevel(33).lowRam(false)), registry, true)
        assertEquals(UnitFeatureState.Working, stateOf(s, media.id))
        assertEquals(UnitFeatureState.Working, stateOf(s, notifications.id))
        assertTrue(s.features.none { it.state == blocked })
    }

    @Test
    fun api33LowRamIsNotBlockedAndNotGrantedNeedsPermission() {
        val s = UnitSummary.of(report(UnitProbeFixture().apiLevel(33).lowRam(true), notification = false), registry, true)
        assertEquals(UnitFeatureState.NeedsPermission("notification.access"), stateOf(s, media.id))
    }

    @Test
    fun unknownGrantNeverReadsAsWorking() {
        val s = UnitSummary.of(report(UnitProbeFixture().apiLevel(33), notification = null), registry, true)
        assertEquals(UnitFeatureState.NeedsPermission("notification.access"), stateOf(s, media.id))
    }

    @Test
    fun unknownCapabilityIsUnavailableNotWorking() {
        val fixture = UnitProbeFixture().unavailable(ProbeField.FEATURES)
        val s = UnitSummary.of(report(fixture, multiWindow = null), registry, true)
        assertEquals(UnitFeatureState.Unavailable(UnitReasonId.APP_WIDGETS_UNKNOWN), stateOf(s, widgets.id))
        assertEquals(UnitFeatureState.Unavailable(UnitReasonId.MULTI_WINDOW_UNKNOWN), stateOf(s, split.id))
    }

    @Test
    fun missingCapabilityNamesItsReason() {
        val s = UnitSummary.of(report(UnitProbeFixture().lowRam(false), multiWindow = false), registry, true)
        assertEquals(UnitFeatureState.Unavailable(UnitReasonId.APP_WIDGETS_MISSING), stateOf(s, widgets.id))
        assertEquals(UnitFeatureState.Unavailable(UnitReasonId.MULTI_WINDOW_MISSING), stateOf(s, split.id))
    }

    @Test
    fun shortcutsAreRecordedAndUnknownStaysUnknown() {
        assertEquals(Reading.Known(true), UnitSummary.of(report(), registry, true).shortcutsAvailable)
        assertEquals(Reading.Known(false), UnitSummary.of(report(), registry, false).shortcutsAvailable)
        assertEquals(Reading.Unknown, UnitSummary.of(report(), registry, null).shortcutsAvailable)
    }

    @Test
    fun everyReasonIdHasAPlainLanguageString() {
        val xml = File("src/main/res/values/strings.xml").readText()
        for (reason in UnitReasonId.entries) {
            assertTrue(reason.stringName, xml.contains("name=\"${reason.stringName}\">"))
        }
        assertEquals(UnitReasonId.entries.size, UnitReasonId.entries.map { it.id }.toSet().size)
    }

    @Test
    fun referenceUnitReadsAsNoLimitReported() {
        val r = report(UnitProbeFixture().apiLevel(29).lowRam(false).totalMemBytes(12 * gb).window(2400, 900, 240))
        assertEquals(ReportedHardware.NO_LIMIT_REPORTED, UnitSummary.of(r, registry, true, perf()).hardware)
    }

    @Test
    fun missingPerfInputsNeverImproveTheVerdict() {
        val r = report(UnitProbeFixture().lowRam(false).totalMemBytes(12 * gb))
        assertEquals(ReportedHardware.UNKNOWN, UnitSummary.of(r, registry, true, null).hardware)
        assertEquals(ReportedHardware.UNKNOWN, UnitSummary.of(r, registry, true, perf(processors = null)).hardware)
        assertEquals(ReportedHardware.UNKNOWN, UnitSummary.of(r, registry, true, perf(memoryClass = null)).hardware)
        val noMem = report(UnitProbeFixture().lowRam(false).unavailable(ProbeField.TOTAL_MEM))
        assertEquals(ReportedHardware.UNKNOWN, UnitSummary.of(noMem, registry, true, perf()).hardware)
        val noLow = report(UnitProbeFixture().totalMemBytes(12 * gb).unavailable(ProbeField.LOW_RAM_FLAG))
        assertEquals(ReportedHardware.UNKNOWN, UnitSummary.of(noLow, registry, true, perf()).hardware)
    }

    @Test
    fun implausibleValuesReadAsUnknown() {
        val huge = report(UnitProbeFixture().lowRam(false).totalMemBytes(Long.MAX_VALUE))
        assertEquals(ReportedHardware.UNKNOWN, UnitSummary.of(huge, registry, true, perf()).hardware)
        val tiny = report(UnitProbeFixture().lowRam(false).totalMemBytes(1))
        assertEquals(ReportedHardware.UNKNOWN, UnitSummary.of(tiny, registry, true, perf()).hardware)
        val ok = report(UnitProbeFixture().lowRam(false).totalMemBytes(12 * gb))
        assertEquals(ReportedHardware.UNKNOWN, UnitSummary.of(ok, registry, true, perf(processors = 10_000)).hardware)
        assertEquals(ReportedHardware.UNKNOWN, UnitSummary.of(ok, registry, true, perf(memoryClass = -1)).hardware)
        assertEquals(ReportedHardware.UNKNOWN, UnitSummary.of(ok, registry, true, perf(memoryClass = Int.MAX_VALUE)).hardware)
    }

    @Test
    fun anyKnownWeakValueGivesLimitedEvenWithOthersMissing() {
        val lowRam = report(UnitProbeFixture().lowRam(true).unavailable(ProbeField.TOTAL_MEM))
        assertEquals(ReportedHardware.LIMITED, UnitSummary.of(lowRam, registry, true, null).hardware)
        val small = report(UnitProbeFixture().lowRam(false).totalMemBytes(2 * gb))
        assertEquals(ReportedHardware.LIMITED, UnitSummary.of(small, registry, true, perf()).hardware)
        val big = report(UnitProbeFixture().lowRam(false).totalMemBytes(12 * gb))
        assertEquals(ReportedHardware.LIMITED, UnitSummary.of(big, registry, true, perf(processors = 2)).hardware)
        assertEquals(ReportedHardware.LIMITED, UnitSummary.of(big, registry, true, perf(memoryClass = 64)).hardware)
    }

    @Test
    fun thresholdBoundariesAreInclusiveForNoLimit() {
        val atMem = report(UnitProbeFixture().lowRam(false).totalMemBytes(UnitSummary.MIN_TOTAL_MEM_BYTES))
        val p = perf(UnitSummary.MIN_PROCESSORS_FOR_NO_LIMIT, UnitSummary.MIN_MEMORY_CLASS_MB_FOR_NO_LIMIT)
        assertEquals(ReportedHardware.NO_LIMIT_REPORTED, UnitSummary.of(atMem, registry, true, p).hardware)
        val below = report(UnitProbeFixture().lowRam(false).totalMemBytes(UnitSummary.MIN_TOTAL_MEM_BYTES - 1))
        assertEquals(ReportedHardware.LIMITED, UnitSummary.of(below, registry, true, p).hardware)
    }

    @Test
    fun summaryIsDeterministicBoundedAndHoldsNoFreeText() {
        val r = report(UnitProbeFixture().apiLevel(29).lowRam(true))
        val a = UnitSummary.of(r, registry, true, perf())
        assertEquals(a, UnitSummary.of(r, registry, true, perf()))
        assertTrue(a.features.size <= UnitSummary.MAX_ITEMS)
        assertEquals(registry.features.map { it.id }, a.features.map { it.featureId })
        // Declaration reason text never reaches the summary.
        assertFalse(a.toString().contains("Shows your music"))
        assertEquals(4, a.unavailable.size)
    }
}
