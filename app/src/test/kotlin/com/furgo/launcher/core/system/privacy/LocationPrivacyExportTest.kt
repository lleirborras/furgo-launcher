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
    fun reportedMarkersCannotReassembleACoordinateInALabelOrTitle() {
        val registry = UnitCheckRegistry()
        registry.register("p") {
            UnitCheckSection(
                "48.8(reported)566",
                listOf(UnitCheckLine("48.8( reported )566,2.3(reported)522", "x"), UnitCheckLine("Q(rep(reported)orted)", "y")),
            )
        }
        val text = UnitCheckExport.text(report, registry)
        for (leak in listOf("8566", "566", "3522", "522")) assertFalse("$leak in:\n$text", text.contains(leak))
        assertTrue(text, text.contains(UnitCheckExport.REDACTED))
    }

    @Test
    fun invisibleFillersCannotHideACoordinateInAValue() {
        val text = UnitCheckExport.text(
            report,
            withSection(UnitCheckLine("A", "48.${u(0xFE0F)}8566"), UnitCheckLine("B", "48.${u(0x3164)}8566"), UnitCheckLine("C", "48.${u(0x2800)}8566")),
        )
        assertFalse(text, text.contains("8566"))
    }

    @Test
    fun reservedLabelCannotBeSpoofedByFormOrLookalike() {
        val spoofs = listOf(
            "Last  location (rounded)", "Lastlocation(rounded)", "Last location (rounded):", "LAST LOCATION (ROUNDED)",
            "Last l${u(0x043E)}cation (rounded)", "Last-location (rounded)", "Last l0cation (rounded)",
            "Last locat1on (rounded)", "Iast location (rounded)",
        )
        for (label in spoofs) {
            val text = UnitCheckExport.text(report, withSection(UnitCheckLine(label, "41.39, 2.16")), includedLocation = stored)
            assertTrue(label, text.contains("[section] p: unavailable\n"))
            assertEquals(label, 1, Regex("rounded", RegexOption.IGNORE_CASE).findAll(text).count())
        }
    }

    @Test
    fun aLabelMentioningLocationDropsOnlyThatLine() {
        val text = UnitCheckExport.text(report, withSection(UnitCheckLine("Location", "x"), UnitCheckLine("Keep", "y"), UnitCheckLine("Geo-l0cation", "z")), includedLocation = stored)
        assertTrue(text, text.contains("Keep: y\n"))
        assertFalse(text, text.contains("Location: "))
        assertFalse(text, text.contains("Geo-l0cation"))
        assertFalse(text, text.contains("[section] p: unavailable"))
    }

    @Test
    fun deepReportedNestingCannotSurvive() {
        val nested = "Q(rep(rep(rep(rep(reported)orted)orted)orted)orted)"
        val text = UnitCheckExport.text(report, withSection(UnitCheckLine(nested, "y")))
        assertTrue(text, text.contains("\nQ: y\n"))
        assertFalse(text, text.substringAfter("[section]").contains("orted)"))
    }

    @Test
    fun superscriptZeroDoesNotHideAVinOrPhone() {
        val text = UnitCheckExport.text(
            report,
            withSection(UnitCheckLine("Vin", "1HGCM82633A${u(0x2070)}04352"), UnitCheckLine("Tel", "06112${u(0x2070)}3344")),
        )
        assertFalse(text, text.contains("82633") || text.contains("3344") || text.contains("0611"))
    }

    @Test
    fun marksAndFillersInsideAVinOrEmailDoNotHideIt() {
        val vins = listOf(
            "1HG${u(0x0334)}CM82633A004352", "1HG${u(0xFE0F)}CM82633A004352", "1HG${u(0x034F)}CM82633A004352",
            "WVWZZ${u(0x0332)}Z1JZXW000001", "1HGH${u(0x0301)}M82633A004352", "1HG${u(0xE0100)}CM82633A004352",
        )
        for (v in vins) {
            val text = UnitCheckExport.text(report, withSection(UnitCheckLine("V", v)))
            assertFalse(v + " in:\n" + text, text.contains("82633") || text.contains("000001"))
        }
        val mail = UnitCheckExport.text(report, withSection(UnitCheckLine("M", "jo${u(0x0334)}hn.doe@example.com")))
        assertFalse(mail, mail.contains("doe") || mail.contains("example"))
    }

    @Test
    fun composedAccentsInsideAVinAreRedacted() {
        val vins = listOf(
            "1H${u(0x01F4)}CM82633A004352", "1HG${u(0x0106)}M82633A004352",
            "1HG${u(0x0043, 0x0301)}M82633A004352", "1HGCM82633${u(0x0041, 0x0308)}004352", "1H${u(0x0047, 0x0301)}CM82633A004352",
            "1HGCM82633${u(0x0301)}A004352", "1HGCM8${u(0x0308)}2633A004352",
            "1HGCM82633${u(0x0410)}004352", "1HGCM${u(0x0668)}2633A004352", "1HG${u(0x0421)}M82633A004352", "1HGCM82633A00${u(0xFF14)}352",
            "1HGCM82633A${u(0x041E)}04352", "1HGCM82633A${u(0x0585)}04352",
            "1HGC${u(0x039C)}82633A004352", "1HGC${u(0x03BC)}82633A004352", "1${u(0x04BB)}GCM82633A004352",
        )
        for (v in vins) {
            val text = UnitCheckExport.text(report, withSection(UnitCheckLine("V", v)))
            assertFalse(v + " in:\n" + text, text.contains("82633") || text.contains("004352") || text.contains("2633"))
            assertTrue(text, text.contains("V: ${UnitCheckExport.REDACTED}"))
        }
    }

    @Test
    fun emailAndPhoneWithMarksOrLookAlikesAreRedacted() {
        val values = listOf(
            "jo${u(0x0065, 0x0301)}hn.doe@example.com", "john.doe@ex${u(0x0061, 0x0308)}mple.com", "j${u(0x043E)}hn.doe@example.com",
            "0611${u(0x0301)}23344", "06112${u(0x0308)}3344", "+33 6 11 2${u(0x0301)}3 34 4", "${u(0x0660, 0x0666, 0x0661, 0x0661)}233 44",
        )
        for (v in values) {
            val text = UnitCheckExport.text(report, withSection(UnitCheckLine("P", v)))
            assertTrue(v + " in:\n" + text, text.contains("P: ${UnitCheckExport.REDACTED}\n"))
            assertFalse(v + " in:\n" + text, text.contains("john") || text.contains("0611") || text.contains("+33 6 11") || text.contains("doe"))
        }
    }

    @Test
    fun coordinatesThatMasterRemovedWholeAreStillRemovedWhole() {
        val values = listOf(
            "48 51 23,4567891 N", "48:51:23.4567891N", "48${u(0x00B0)}51'23,4567891\"N", "48${u(0x00B0)} 51,4567891' N",
            "48,8566123 N", "48,1234567S 002,1234567W", "lat 48,8566123",
        )
        for (v in values) {
            val text = UnitCheckExport.text(report, withSection(UnitCheckLine("C", v)))
            val line = text.lines().first { it.startsWith("C: ") }
            assertFalse(v + " -> " + line, line.any { it in '0'..'9' })
        }
    }

    @Test
    fun aPhoneNumberPartlyOverlappingAPositionRuleIsRemovedWhole() {
        val values = listOf(
            "lon 06.11.22.33.44", "Long: 06.11.22.33.44", "lat=06,11 22 33 44", "lat +33.6.11.22.33.44", "lon 06.11.22.33.44.55",
            "lng 1.2024-01-15", "E 0611.22 33 44", "+33 6 11 22 33 44 N", "06 11 22 33 44 E", "N 06.11.22.33.44",
        )
        for (v in values) {
            val text = UnitCheckExport.text(report, withSection(UnitCheckLine("C", v)))
            val line = text.lines().first { it.startsWith("C: ") }
            assertFalse(v + " -> " + line, line.any { it in '0'..'9' })
        }
    }

    @Test
    fun wordFormsDoNotCutAOneDecimalPairInHalf() {
        val values = listOf(
            "lat 48.8, 2.3", "lat 5.6 39.7", "Lat: 48.8 / 2.3", "latitude 48.8;2.3", "lon 2.3, 48.8", "lat 48.8,2.3", "lat 48.8 2.3",
            "lat 48.8 123.4", "Lat: 35.7 139.7", "lat -33.9 151.2", "lon 139.7 35.7", "W 00597.5  8.5", "Latitude: 847.0  17.5",
            "lat 48,8566123", "lat 48.9 lon 2.4",
        )
        for (v in values) {
            val line = UnitCheckExport.text(report, withSection(UnitCheckLine("C", v))).lines().first { it.startsWith("C: ") }
            assertFalse(v + " -> " + line, line.any { it in '0'..'9' })
            val logged = LocationRedactor.redact(v)
            assertFalse(v + " -> " + logged, logged.any { it in '0'..'9' })
        }
    }

    @Test
    fun aVinMatchAlsoTakesTheOverlappingPosition() {
        val v = "x 6496560${u(0x0301)}0199413 E 2.3522"
        val line = UnitCheckExport.text(report, withSection(UnitCheckLine("C", v))).lines().first { it.startsWith("C: ") }
        assertFalse(line, line.contains("3522") || line.contains("6496"))
    }

    @Test
    fun iAndOAndQStandInForDigitsInAVinOnly() {
        val vins = listOf("IHGCM82633A004352", "1HGCM82633A${u(0xFF2F)}04352", "1HGCM82633AQ04352", "1HGCM82633A${u(0x03BC)}04352")
        for (v in vins) {
            val text = UnitCheckExport.text(report, withSection(UnitCheckLine("V", v)))
            assertFalse(v + " in:\n" + text, text.contains("82633") || text.contains("04352"))
            assertTrue(v + " in:\n" + text, text.contains("V: ${UnitCheckExport.REDACTED}\n"))
        }
        val m = UnitCheckExport.text(report, withSection(UnitCheckLine("V", "1HGCM82633A${u(0x1D0D)}04352")))
        assertTrue(m, m.contains("V: ${UnitCheckExport.REDACTED}\n"))
    }

    @Test
    fun identifierFoldingFinishesOnHostile4096CharInputs() {
        val inputs = listOf(
            u(0x2487).repeat(1024), u(0xFDFA).repeat(1024), u(0x2473).repeat(1024),
            "A${u(0x0301)}".repeat(2048), "1${u(0x0301)}".repeat(2048), "a.b@".repeat(1024), "${u(0x0410)}1".repeat(2048),
            "+1 ".repeat(1400), u(0x0301).repeat(4096),
        )
        for (v in inputs) {
            val start = System.nanoTime()
            val text = UnitCheckExport.text(report, withSection(UnitCheckLine("H", v)))
            val ms = (System.nanoTime() - start) / 1_000_000
            assertTrue(text, text.startsWith(UnitCheckExport.HEADER))
            assertTrue("took $ms ms", ms < 2000)
        }
        for (v in listOf(u(0x2473).repeat(1024), u(0xFDFA).repeat(1024))) {
            val text = UnitCheckExport.text(report, withSection(UnitCheckLine("H", v)))
            assertTrue(text, text.contains("H: ${UnitCheckExport.REDACTED}\n") || text.contains("unavailable"))
        }
    }

    @Test
    fun harmlessValuesNearTheNewPatternsStayUnchanged() {
        for (v in listOf("plateau 12.5", "long press 1.5", "Salon 2.5", "1800 MHz", "10.0.19.1", "1.0.23", "Rockchip RK3566 4GB", "Qualcomm SM8155 Pro", "version 1234 build 7", "CPU 10 max frequency")) {
            val text = UnitCheckExport.text(report, withSection(UnitCheckLine("K", v)))
            assertTrue(v + " in:\n" + text, text.contains("K: $v\n"))
        }
    }

    @Test
    fun aLabelWithTheLocationLetterRunInsideAWordIsAlsoDropped() {
        val text = UnitCheckExport.text(report, withSection(UnitCheckLine("Allocation", "x"), UnitCheckLine("Keep", "y")))
        assertFalse(text, text.contains("Allocation"))
        assertTrue(text, text.contains("Keep: y\n"))
    }

    @Test
    fun hostileLongCoreAndSectionValuesFinish() {
        val text = UnitCheckExport.text(
            report,
            withSection(UnitCheckLine("A", "1 ".repeat(600)), UnitCheckLine("B", "a.b".repeat(300)), UnitCheckLine("C", "+1".repeat(500))),
        )
        assertTrue(text, text.startsWith(UnitCheckExport.HEADER))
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
