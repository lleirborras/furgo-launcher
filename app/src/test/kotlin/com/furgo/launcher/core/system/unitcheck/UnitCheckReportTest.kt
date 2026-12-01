package com.furgo.launcher.core.system.unitcheck

import com.furgo.launcher.core.common.ProbeField
import com.furgo.launcher.core.common.UnitProbeFixture
import com.furgo.launcher.core.system.start.StartPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-SYS-230. */
class UnitCheckReportTest {
    private class FakeState(private val values: UnitStateValues) : UnitStateProbe {
        override fun read(): UnitStateValues = values
    }

    private fun state(
        notification: Boolean? = true,
        overlay: Boolean? = true,
        multiWindow: Boolean? = true,
        home: Boolean? = true,
        start: StartPath? = StartPath.BOOT,
        brightness: BrightnessWriteResult? = BrightnessWriteResult.WRITTEN,
    ) = UnitStateValues(notification, overlay, multiWindow, home, start, brightness)

    private fun report(fixture: UnitProbeFixture = UnitProbeFixture(), state: UnitStateValues = state()) =
        UnitCapabilityReport.from(fixture.values(), state)

    private fun lineMap(r: UnitCapabilityReport) = r.lines().associateBy { it.label }

    @Test
    fun everyFieldOfTheSpecIsFilledFromTheProbes() {
        val fixture = UnitProbeFixture().apiLevel(34).lowRam(false).totalMemBytes(4L * 1024 * 1024 * 1024)
            .features(UnitCapabilityReport.APP_WIDGETS_FEATURE).window(1920, 720, 213)
        val r = UnitCapabilityReport.build(fixture.build(), FakeState(state(notification = false)))
        assertEquals(Reading.Known(34), r.apiLevel)
        assertEquals(Reading.Known(false), r.lowRam)
        assertEquals(Reading.Known(4L * 1024 * 1024 * 1024), r.totalMemBytes)
        assertEquals(Reading.Known(true), r.appWidgetFeature)
        assertEquals(Reading.Known(false), r.notificationAccess)
        assertEquals(Reading.Known(true), r.overlayPermission)
        assertEquals(Reading.Known(true), r.multiWindowSupported)
        assertEquals(Reading.Known(WindowSize(1920, 720)), r.windowSize)
        assertEquals(Reading.Known(213), r.densityDpi)
        assertEquals(Reading.Known(true), r.defaultHome)
        assertEquals(Reading.Known(StartPath.BOOT), r.lastStartPath)
        assertEquals(Reading.Known(BrightnessWriteResult.WRITTEN), r.brightnessWrite)
    }

    @Test
    fun appWidgetFeatureIsNoWhenTheFeatureSetLacksIt() {
        assertEquals(Reading.Known(false), report(UnitProbeFixture().features("android.hardware.wifi")).appWidgetFeature)
    }

    @Test
    fun everyFieldCanBeUnknown() {
        val r = UnitCapabilityReport.from(
            UnitProbeFixture().unavailable(*ProbeField.values()).values(),
            UnitStateValues(null, null, null, null, null, null),
        )
        for (line in r.lines()) assertEquals(line.label, UnitCapabilityReport.UNKNOWN_TEXT, line.value)
    }

    @Test
    fun windowSizeIsUnknownWhenOnlyOneSideAnswers() {
        assertEquals(Reading.Unknown, report(UnitProbeFixture().unavailable(ProbeField.WINDOW_WIDTH)).windowSize)
        assertEquals(Reading.Unknown, report(UnitProbeFixture().unavailable(ProbeField.WINDOW_HEIGHT)).windowSize)
    }

    @Test
    fun falsifiableFieldsAreMarkedReportedAndStateFieldsAreNot() {
        val reported = lineMap(report()).filterValues { it.reported }.keys
        assertEquals(
            setOf(
                "Android API level", "Low-RAM flag", "Total memory", "App widgets",
                "Multi-window supported", "Window size", "Density",
            ),
            reported,
        )
    }

    @Test
    fun multiWindowUsableIsFalseOnLowRam() {
        assertEquals(Reading.Known(false), report(UnitProbeFixture().lowRam(true), state(multiWindow = true)).multiWindowUsable)
    }

    @Test
    fun multiWindowUsableIsFalseWhenUnsupported() {
        assertEquals(Reading.Known(false), report(UnitProbeFixture().lowRam(false), state(multiWindow = false)).multiWindowUsable)
    }

    @Test
    fun multiWindowUsableIsFalseOnLowRamEvenWhenSupportIsUnknown() {
        assertEquals(Reading.Known(false), report(UnitProbeFixture().lowRam(true), state(multiWindow = null)).multiWindowUsable)
    }

    @Test
    fun multiWindowUsableIsTrueOnlyWhenBothAllowIt() {
        assertEquals(Reading.Known(true), report(UnitProbeFixture().lowRam(false), state(multiWindow = true)).multiWindowUsable)
    }

    @Test
    fun multiWindowUsableIsUnknownWhenAnInputIsMissingAndNothingForbids() {
        assertEquals(Reading.Unknown, report(UnitProbeFixture().unavailable(ProbeField.LOW_RAM_FLAG), state(multiWindow = true)).multiWindowUsable)
        assertEquals(Reading.Unknown, report(UnitProbeFixture().lowRam(false), state(multiWindow = null)).multiWindowUsable)
    }

    @Test
    fun linesComeInTheSpecOrder() {
        assertEquals(
            listOf(
                "Android API level", "Low-RAM flag", "Total memory", "App widgets", "Notification access",
                "Overlay permission", "Multi-window supported", "Multi-window usable (derived from reported values)",
                "Window size", "Density",
                "Default home", "Last start", "Brightness write",
            ),
            report().lines().map { it.label },
        )
    }

    @Test
    fun totalMemoryIsShownInWholeMegabytes() {
        assertEquals("1536 MB", lineMap(report(UnitProbeFixture().totalMemBytes(1536L * 1024 * 1024)))["Total memory"]?.value)
        assertTrue(report().lines().all { it.value.isNotBlank() })
    }

    @Test
    fun multiWindowUsableIsFalseWhenUnsupportedEvenWithLowRamUnknown() {
        val r = report(UnitProbeFixture().unavailable(ProbeField.LOW_RAM_FLAG), state(multiWindow = false))
        assertEquals(Reading.Known(false), r.multiWindowUsable)
    }
}
