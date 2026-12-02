package com.furgo.launcher.core.system.privacy

import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.common.UnitProbeFixture
import com.furgo.launcher.core.common.u
import com.furgo.launcher.core.system.log.AutostartRefusalReason
import com.furgo.launcher.core.system.log.LocalLog
import com.furgo.launcher.core.system.start.StartPath
import com.furgo.launcher.core.system.unitcheck.BrightnessWriteResult
import com.furgo.launcher.core.system.unitcheck.UnitCapabilityReport
import com.furgo.launcher.core.system.unitcheck.UnitCheckExport
import com.furgo.launcher.core.system.unitcheck.UnitCheckLine
import com.furgo.launcher.core.system.unitcheck.UnitCheckRegistry
import com.furgo.launcher.core.system.unitcheck.UnitCheckSection
import com.furgo.launcher.core.system.unitcheck.UnitStateValues
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** REQ-SYS-221: default export has no coordinates; the include option adds the rounded position only. */
class LocationPrivacyExportTest {
    @get:Rule val folder = TemporaryFolder()

    private val state = UnitStateValues(
        notificationAccess = true,
        overlayPermission = false,
        multiWindowSupported = true,
        defaultHome = true,
        lastStartPath = StartPath.WAKE,
        brightnessWrite = BrightnessWriteResult.DENIED,
    )
    private val report = UnitCapabilityReport.from(UnitProbeFixture().values(), state)
    private val stored = LocationPrivacy.round(41.38879, 2.15899)!!

    private fun withSection(vararg lines: UnitCheckLine): UnitCheckRegistry =
        UnitCheckRegistry().also { r -> r.register("p") { UnitCheckSection("Plugin", lines.toList()) } }

    @Test
    fun defaultExportContainsNoCoordinates() {
        val text = UnitCheckExport.text(report, UnitCheckRegistry())
        assertFalse(text, text.contains("41.39") || text.contains("2.16") || text.contains(UnitCheckExport.LOCATION_LABEL))
    }

    @Test
    fun withTheIncludeOptionTheRoundedPositionIsInTheExportAndNothingFiner() {
        val text = UnitCheckExport.text(report, UnitCheckRegistry(), includedLocation = stored)
        assertTrue(text, text.contains("${UnitCheckExport.LOCATION_LABEL}: 41.39, 2.16\n"))
        assertFalse(text.contains("41.388"))
        assertFalse(text.contains("2.158"))
    }

    @Test
    fun theIncludeOptionDoesNotLetFreeTextCoordinatesThrough() {
        val text = UnitCheckExport.text(
            report,
            withSection(UnitCheckLine("Where", "41.38879, 2.15899"), UnitCheckLine("Dms", "41${u(0xB0)}23'19\"N")),
            includedLocation = stored,
        )
        assertFalse(text.contains("38879"))
        assertFalse(text.contains("19\""))
        assertTrue(text.contains("Where: ${UnitCheckExport.REDACTED}, ${UnitCheckExport.REDACTED}\n"))
    }

    @Test
    fun aSectionCannotPoseAsTheLocationLine() {
        val text = UnitCheckExport.text(
            report,
            withSection(UnitCheckLine(UnitCheckExport.LOCATION_LABEL, "x")),
            includedLocation = stored,
        )
        assertTrue(text.contains("[section] p: unavailable\n"))
    }

    @Test
    fun theLocalLogExportIsUnchangedForTypedEntriesAndHasNoCoordinates() {
        val log = LocalLog(File(folder.root, "diag.log"), FakeClock(monotonicNanos = 1L, wallMillis = 1_700_000_000_000L))
        log.recordFreeze(5000)
        log.recordAutostartRefusal(AutostartRefusalReason.PLATFORM_REFUSED, 2)
        log.recordCrash(IllegalStateException("41.38879, 2.15899"), attributed = true)
        val out = ByteArrayOutputStream()
        log.export(out)
        val text = out.toString(Charsets.US_ASCII.name())
        assertFalse(text.contains("41.388"))
        assertEquals(0, text.split("\n").count { it.contains(LocationRedactor.REDACTED) })
        assertTrue(text.contains("FREEZE\tstalledMs=5000\n"))
        assertTrue(text.contains("AUTOSTART_REFUSAL\treason=platform_refused position=2\n"))
    }
}
