package com.furgo.launcher.core.system

import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.common.UnitProbeFixture
import com.furgo.launcher.core.common.u
import com.furgo.launcher.core.system.log.LocalLog
import com.furgo.launcher.core.system.log.LocalLogConfig
import com.furgo.launcher.core.system.log.LogEntryType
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
        LocalLog(File(folder.root, "diag.log"), FakeClock(1, 2)).exportMessage(LogEntryType.CRASH, sample)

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
        "SharedPreferences\$Editor",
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

    private fun exportOf(log: LocalLog) = ByteArrayOutputStream().also { log.export(it) }.toString(Charsets.US_ASCII.name())

    // REQ-SYS-223, D-SYS-02: typed counters are numbers, not phone numbers, in the log; free text still is one.
    @Test fun longTypedCountersSurviveInTheLogButNotInUnitCheckText() {
        val log = LocalLog(File(folder.root, "long.log"), FakeClock(1, 1_700_000_000_000L))
        log.recordFreeze(12_345_678)
        log.recordStartPath(com.furgo.launcher.core.system.start.classifyStart(
            com.furgo.launcher.core.system.start.StartInputs(true, true, 28_800_000L, 120_000L),
        ))
        val out = exportOf(log)
        assertTrue(out, out.contains("\tFREEZE\tstalledMs=12345678\n"))
        assertTrue(out, out.contains("gapMs=28800000"))
        assertEquals(removed, unitCheckValue("12345678"))
    }

    // REQ-SYS-223: a version-like dotted value loses its two decimals on the log path, as on master.
    @Test fun aDottedPrefixBeforeTwoDecimalsIsRemovedOnTheLogPath() {
        val out = LocalLog(File(folder.root, "dot.log"), FakeClock(1, 2)).exportMessage(LogEntryType.CRASH, "v1.48.85")
        assertFalse(out, out.contains("48.85"))
    }

    // REQ-SYS-223: a grammar-valid crash line with an identifier in the type is redacted at export.
    @Test fun aPreloadedCrashLineIsRedactedAtExport() {
        val file = File(folder.root, "pre.log")
        file.writeText("1700000000000\tCRASH\ttype=java.1HGCM82633A004352 attributed=true frames=none\n")
        val log = LocalLog(file, FakeClock(1, 1_700_000_000_000L))
        assertEquals(1, log.entries().size)
        val out = exportOf(log)
        assertTrue(out, out.contains("type=java.$removed attributed=true frames=none"))
        assertFalse(out, out.contains("1HGCM"))
    }

    // REQ-SYS-223: no recorder can carry a marked identifier, so this goes through add(), the seam that runs before the ASCII sanitiser.
    @Test fun aMarkedIdentifierInACrashMessageIsRedactedBeforeTheSanitiser() {
        val file = File(folder.root, "marked.log")
        val log = LocalLog(file, FakeClock(1, 2))
        val samples = listOf(
            "jane" + u(0xFF20) + "example.com",
            "1HGCM82633A00" + u(0x0301) + "4352",
            "1HGCM82633A00" + u(0x200B) + "4352",
        )
        for (sample in samples) {
            // Without the add() pass the sanitiser would leave this readable and the export pass would miss it.
            val sanitised = sample.map { if (it in ' '..'~') it else '?' }.joinToString("")
            assertEquals(sample, sanitised, log.exportMessage(LogEntryType.CRASH, sanitised))
            log.add(LogEntryType.CRASH, "type=java.x $sample attributed=true frames=none")
        }
        val out = exportOf(log)
        assertFalse(out, out.contains("example") || out.contains("1HGCM") || out.contains("4352"))
        val degraded = "type=other attributed=true frames=none"
        assertEquals(List(3) { degraded }, log.entries().map { it.message })
        assertEquals(log.entries(), LocalLog(file, FakeClock(1, 2)).entries())
    }

    // REQ-SYS-223: a clean crash line is stored as is, and the launcher frames survive the export.
    @Test fun aRecordedCrashKeepsItsLauncherFramesInTheExport() {
        val log = LocalLog(File(folder.root, "crash.log"), FakeClock(1, 2))
        val error = RuntimeException()
        error.stackTrace = arrayOf(StackTraceElement("com.furgo.launcher.core.system.Boot", "start", "Boot.kt", 42))
        log.recordCrash(error, attributed = true)
        val out = exportOf(log)
        assertTrue(out, out.contains("frames=com.furgo.launcher."))
        assertFalse(out, out.contains(removed))
    }

    // REQ-SYS-223: a message of a non-crash type that does not match its grammar is not trusted.
    @Test fun aFreezeLineOutsideTheGrammarFailsClosed() {
        val log = LocalLog(File(folder.root, "closed.log"), FakeClock(1, 2))
        val out = log.exportMessage(LogEntryType.FREEZE, "stalledMs=1 +34 600 123 456")
        assertTrue(out, out.contains(removed))
        assertFalse(out, out.contains("600"))
    }

    // REQ-SYS-223
    @Test fun theEntryLengthCannotExceedTheRedactionWindow() {
        assertTrue(runCatching { LocalLogConfig(maxBytes = 100_000, maxEntryChars = UnitCheckExport.SCAN_CHARS + 1) }.isFailure)
        LocalLogConfig(maxBytes = 100_000, maxEntryChars = UnitCheckExport.SCAN_CHARS)
    }

    // REQ-SYS-223: a stack overflow in the regex engine never leaves a partial identifier.
    @Test fun aTinyStackGivesTheRedactedMarkOrTheExactCleanedValue() {
        val input = "x " + "1 ".repeat(400) + "1HGCM82633A004352"
        val expected = UnitCheckExport.redactFreeText(input, allowPackageNames = true, maxChars = 1024)
        var result: String? = null
        var failure: Throwable? = null
        val t = Thread(null, {
            try {
                result = UnitCheckExport.redactFreeText(input, allowPackageNames = true, maxChars = 1024)
            } catch (e: Throwable) {
                failure = e
            }
        }, "tiny", 16_384)
        t.start()
        t.join()
        assertEquals(null, failure)
        assertTrue(result, result == removed || result == expected)
        assertFalse(result, result!!.contains("1HGCM"))
    }
}
