package com.furgo.launcher.core.system

import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.common.UnitProbeFixture
import com.furgo.launcher.core.common.u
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

/** REQ-SYS-223: the unit check export and the local log export redact the same samples the same way. */
class ExportRedactionSamplesTest {
    @get:Rule val folder = TemporaryFolder()

    private val removed = UnitCheckExport.REDACTED
    private val state = UnitStateValues(true, false, true, true, StartPath.WAKE, BrightnessWriteResult.DENIED)

    private fun unitCheckValue(sample: String): String {
        val registry = UnitCheckRegistry()
        registry.register("s") { UnitCheckSection("Sample", listOf(UnitCheckLine("Value", sample))) }
        val text = UnitCheckExport.text(UnitCapabilityReport.from(UnitProbeFixture().values(), state), registry)
        return text.substringAfter("Value: ").substringBefore('\n')
    }

    private fun logValue(sample: String): String =
        LocalLog(File(folder.root, "diag.log"), FakeClock(1, 2)).exportMessage(sample)

    private fun both(sample: String): String {
        val unit = unitCheckValue(sample)
        assertEquals(sample, unit, logValue(sample))
        return unit
    }

    private val identifiers = listOf(
        "1HGCM82633A004352",
        "1hgcm82633a004352",
        "1HGCM 82633 A004352",
        "1hg" + u(0x0441) + "m82633a004352",
        "1HGCM82633A00" + u(0x0301) + "4352",
        "jane.doe@example.com",
        "jane" + u(0x0301) + "@example.com",
        "+34 612 345 678",
        "+34 " + u(0xFF16, 0xFF11, 0xFF12) + " 345 678",
        "612345678",
    )

    private val coordinates = listOf(
        "48.8566, 2.3522",
        "48.8566,2.3522",
        "-33.8688 151.2093",
        "48" + u(0xB0) + "51'24\"N 2" + u(0xB0) + "21'8\"E",
        "lat 48.8566 lon 2.3522",
    )

    private val ordinary = listOf(
        "46 %",
        "46%",
        "10.0.19.1",
        "v1.2.3",
        "2026-12-02",
        "1024 MB",
        "2400x900",
        "120000 ms",
        "8 cores",
        "count=17",
        "stalledMs=5100",
    )

    // REQ-SYS-223
    @Test fun identifierSamplesAreRedactedByBothExports() {
        for (sample in identifiers) assertEquals(sample, removed, both(sample))
        assertEquals("id $removed end", both("id 1HGCM82633A004352 end"))
    }

    // REQ-SYS-223
    @Test fun coordinateSamplesAreRedactedByBothExports() {
        for (sample in coordinates) {
            val out = both(sample)
            assertTrue("$sample -> $out", out.contains(removed))
            assertFalse("$sample -> $out", out.any { it in '0'..'9' })
        }
    }

    // REQ-SYS-223
    @Test fun ordinaryValuesAreKeptByBothExports() {
        for (sample in ordinary) assertEquals(sample, sample, both(sample))
    }

    // REQ-SYS-223: known limit, a typed counter of seven or more digits looks like a phone number.
    @Test fun aLongTypedCounterInTheLogIsRedactedLikeAPhoneNumber() {
        val log = LocalLog(File(folder.root, "long.log"), FakeClock(1, 1_700_000_000_000L))
        log.recordFreeze(12_345_678)
        val out = ByteArrayOutputStream().also { log.export(it) }.toString(Charsets.US_ASCII.name())
        assertTrue(out, out.contains("\tFREEZE\tstalledMs=$removed\n"))
    }

    // REQ-SYS-052, REQ-SYS-223
    @Test fun theLogExportKeepsTypedEntriesAndRedactsTheRest() {
        val log = LocalLog(File(folder.root, "real.log"), FakeClock(1, 1_700_000_000_000L))
        log.recordFreeze(5_100)
        log.recordCrash(IllegalStateException("1HGCM82633A004352"), attributed = true)
        val out = ByteArrayOutputStream().also { log.export(it) }.toString(Charsets.US_ASCII.name())
        assertTrue(out, out.contains("\tFREEZE\tstalledMs=5100\n"))
        assertTrue(out, out.contains("type=java.lang.IllegalStateException attributed=true frames="))
        assertTrue(out, out.contains("com.furgo.launcher."))
        assertFalse(out, out.contains("1HGCM"))
    }
}
