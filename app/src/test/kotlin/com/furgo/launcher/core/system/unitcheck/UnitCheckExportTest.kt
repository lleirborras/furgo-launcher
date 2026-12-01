package com.furgo.launcher.core.system.unitcheck

import com.furgo.launcher.core.common.ProbeField
import com.furgo.launcher.core.common.UnitProbeFixture
import com.furgo.launcher.core.system.start.StartPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-SYS-230 export; REQ-SYS-221 (no location leaves the unit). */
class UnitCheckExportTest {
    private val state = UnitStateValues(
        notificationAccess = true,
        overlayPermission = false,
        multiWindowSupported = true,
        defaultHome = true,
        lastStartPath = StartPath.WAKE,
        brightnessWrite = BrightnessWriteResult.DENIED,
    )

    private fun report(fixture: UnitProbeFixture = UnitProbeFixture()) = UnitCapabilityReport.from(fixture.values(), state)

    private fun export(registry: UnitCheckRegistry, allowPackages: Boolean = false, vararg lines: UnitCheckLine): String {
        registry.register("p", allowPackages) { UnitCheckSection("Plugin", lines.toList()) }
        return UnitCheckExport.text(report(), registry)
    }

    private fun exportOf(vararg lines: UnitCheckLine, allowPackages: Boolean = false) =
        export(UnitCheckRegistry(), allowPackages, *lines)

    private fun exportValue(value: String, allowPackages: Boolean = false) =
        exportOf(UnitCheckLine("Value", value), allowPackages = allowPackages)

    @Test
    fun exportHasTheExactTextInStableOrder() {
        val text = UnitCheckExport.text(
            report(UnitProbeFixture().apiLevel(29).lowRam(false).totalMemBytes(2048L * 1024 * 1024).window(1280, 720, 160)),
            UnitCheckRegistry(),
        )
        val expected = """
            Unit check
            Android API level (reported): 29
            Low-RAM flag (reported): no
            Total memory (reported): 2048 MB
            App widgets (reported): no
            Notification access: granted
            Overlay permission: not granted
            Multi-window supported (reported): yes
            Multi-window usable (derived from reported values): yes
            Window size (reported): 1280x720 px
            Density (reported): 160 dpi
            Default home: yes
            Last start: wake
            Brightness write: denied

        """.trimIndent()
        assertEquals(expected, text)
    }

    @Test
    fun unknownFieldsPrintUnknown() {
        val r = UnitCapabilityReport.from(
            UnitProbeFixture().unavailable(*ProbeField.values()).values(),
            UnitStateValues(null, null, null, null, null, null),
        )
        val lines = UnitCheckExport.text(r, UnitCheckRegistry()).lines().drop(1).filter { it.isNotEmpty() }
        assertEquals(13, lines.size)
        assertTrue(lines.all { it.endsWith(": unknown") })
        assertTrue(lines.contains("Android API level (reported): unknown"))
    }

    @Test
    fun registeredSectionsFollowTheCoreReportUnderAFixedPrefix() {
        val registry = UnitCheckRegistry()
        registry.register("perf") { UnitCheckSection("Performance", listOf(UnitCheckLine("Cores", "4"))) }
        registry.register("media") { UnitCheckSection("Media", listOf(UnitCheckLine("Sessions", "2", reported = true))) }
        val text = UnitCheckExport.text(report(), registry)
        assertTrue(text.endsWith("\n[section] Performance\nCores: 4\n\n[section] Media\nSessions (reported): 2\n"))
    }

    @Test
    fun aSectionIsBuiltOnEachExport() {
        val registry = UnitCheckRegistry()
        var n = 0
        registry.register("count") { UnitCheckSection("Count", listOf(UnitCheckLine("n", "${++n}"))) }
        assertTrue(UnitCheckExport.text(report(), registry).contains("n: 1\n"))
        assertTrue(UnitCheckExport.text(report(), registry).contains("n: 2\n"))
    }

    @Test
    fun badDuplicateOrOverNumerousSectionIdsAreRejected() {
        val registry = UnitCheckRegistry()
        registry.register("a") { UnitCheckSection("A", emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { registry.register("a") { UnitCheckSection("B", emptyList()) } }
        assertThrows(IllegalArgumentException::class.java) { registry.register(" ") { UnitCheckSection("C", emptyList()) } }
        assertThrows(IllegalArgumentException::class.java) { registry.register("x\ny") { UnitCheckSection("C", emptyList()) } }
        for (i in 2..UnitCheckExport.MAX_SECTIONS) registry.register("s$i") { UnitCheckSection("S", emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { registry.register("over") { UnitCheckSection("S", emptyList()) } }
    }

    @Test
    fun exportRedactsVinLocationAccountPhoneAndPackageNames() {
        val text = exportOf(
            UnitCheckLine("VIN", "1HGCM82633A004352"),
            UnitCheckLine("Last position", "41.38879, 2.15899"),
            UnitCheckLine("Account", "jane.doe@example.com"),
            UnitCheckLine("Phone", "+34 612 345 678"),
            UnitCheckLine("Phone local", "612-345-678"),
            UnitCheckLine("Player", "com.spotify.music"),
            UnitCheckLine("Multi\nline", "a\r\nb"),
        )
        for (secret in listOf("1HGCM82633A004352", "41.38879", "2.15899", "jane", "example.com", "612", "345", "spotify")) {
            assertFalse("leaked $secret in:\n$text", text.contains(secret))
        }
        assertTrue(text.contains("VIN: ${UnitCheckExport.REDACTED}"))
        assertTrue(text.contains("Multi line: a b"))
    }

    @Test
    fun vinIsRedactedInAnyCaseAndWithSeparators() {
        for (v in listOf("1hgcm82633a004352", "1HGCM 82633 A004352", "1HGCM-82633-A004352", "VIN:1HGCM82633A004352.")) {
            val text = exportValue(v)
            assertFalse(v, text.contains("82633"))
        }
    }

    private fun valueLine(text: String) = text.lines().first { it.startsWith("Value: ") }

    @Test
    fun phoneLikeDigitRunsAreRedactedWhateverTheSeparators() {
        val inputs = listOf(
            "004915112345678", "(0049) 151 1234 5678", "490154 123456 7", "35-209900-176148-1", "123.456.789",
            "+34.612.345.678", "06.12.34.56.78",
        )
        for (v in inputs) {
            val line = valueLine(exportValue(v))
            assertTrue(v, line.contains(UnitCheckExport.REDACTED))
            assertFalse("$v leaves $line", Regex("[0-9]{3,}").containsMatchIn(line))
            assertFalse("$v leaves $line", Regex("[0-9]\\.[0-9]").containsMatchIn(line))
        }
    }

    @Test
    fun datesAndShortDottedVersionsAreNotTakenForPhones() {
        assertTrue(exportValue("2026-12-01").contains("Value: 2026-12-01\n"))
        assertTrue(exportValue("10.12.34.56").contains("Value: 10.12.34.56\n"))
    }

    @Test
    fun digitRunsDirectlyBeforeAUnitSurvive() {
        for (v in listOf("1800000 kHz", "1800000kHz", "2400000 MHz", "12345678 MB", "1234567 ms", "10000000%")) {
            assertTrue(v, exportValue(v).contains("Value: $v\n"))
        }
        assertFalse(exportValue("1234567 kHzfoo").contains("1234567"))
        assertFalse(exportValue("1234567 people").contains("1234567"))
    }

    @Test
    fun coordinatesInCommaDotAndDmsFormsAreRedacted() {
        for (v in listOf("41,38879 2,15899", "41.389", "41°23'19.6\"N 2°9'32\"E", "41 ° 23 ′ 19.6 ″ N")) {
            val text = exportValue(v)
            assertTrue(v, text.contains("Value: ") && text.contains(UnitCheckExport.REDACTED))
            assertFalse(v, text.contains("°"))
            assertFalse(v, text.contains("389"))
        }
    }

    @Test
    fun obfuscatedEmailsAreRedactedExactly() {
        val inputs = listOf(
            "jos\u00e9@exam\u00e4ple.com", "jane\uFF20example.com", "j\u200Bane@example.com",
            "\uFF4A\uFF41\uFF4E\uFF45@example.com", "jane@example",
        )
        for (v in inputs) assertTrue(v, exportValue(v).contains("Value: ${UnitCheckExport.REDACTED}\n"))
    }

    @Test
    fun aLabelStartingWithTheSectionPrefixIsRejected() {
        val registry = UnitCheckRegistry()
        registry.register("p") { UnitCheckSection("Fine", listOf(UnitCheckLine("[section] Core", "x"))) }
        assertTrue(UnitCheckExport.text(report(), registry).contains("[section] p: unavailable\n"))
    }

    @Test
    fun anIdentifierStraddlingTheFieldCapLeavesNoPrefix() {
        val vin = "1HGCM82633A004352"
        val text = exportValue("x".repeat(UnitCheckExport.MAX_FIELD_CHARS - 9) + " " + vin)
        assertFalse(text.contains("1HGCM"))
    }

    @Test
    fun invisibleAndLineBreakCharactersAreNormalisedBeforeRedaction() {
        // zero-width space and bidi override inside the VIN, NEL and LINE SEPARATOR as breaks
        val text = exportValue("1HGCM​82633‮A004352\u0085x y z")
        assertFalse(text.contains("82633"))
        assertTrue(text.contains("x y z"))
        assertFalse(text.contains("\u0085") || text.contains(" ") || text.contains(" ") || text.contains("‮"))
    }

    @Test
    fun packageNamesNeedAnAllowListedSection() {
        assertFalse(exportValue("com.spotify.music").contains("spotify"))
        assertFalse(exportValue("example.com").contains("example"))
        assertTrue(exportValue("com.spotify.music", allowPackages = true).contains("Value: com.spotify.music\n"))
    }

    @Test
    fun aLineCannotAllowPackageNamesItself() {
        val registry = UnitCheckRegistry()
        registry.register("p") { UnitCheckSection("Media", listOf(UnitCheckLine("App", "com.spotify.music"))) }
        assertFalse(UnitCheckExport.text(report(), registry).contains("spotify"))
        // package names in titles and labels never pass, even in an allow-listed section
        val allowed = UnitCheckRegistry()
        allowed.register("p", allowPackageNames = true) { UnitCheckSection("com.spotify.music", listOf(UnitCheckLine("a.b.c", "x"))) }
        assertFalse(UnitCheckExport.text(report(), allowed).contains("spotify"))
    }

    @Test
    fun aPluginSectionCannotPoseAsCore() {
        val registry = UnitCheckRegistry()
        registry.register("blank") { UnitCheckSection("  ", emptyList()) }
        registry.register("header") { UnitCheckSection("unit CHECK", emptyList()) }
        registry.register("label") { UnitCheckSection("Fake", listOf(UnitCheckLine("android api level", "99"))) }
        registry.register("colon") {
            UnitCheckSection("Android API level: 99", listOf(UnitCheckLine("Density (reported): 1 dpi\nx", "1", reported = true)))
        }
        val text = UnitCheckExport.text(report(), registry)
        assertTrue(text.contains("[section] blank: unavailable\n"))
        assertTrue(text.contains("[section] header: unavailable\n"))
        assertTrue(text.contains("[section] label: unavailable\n"))
        assertFalse(text.contains("android api level: 99"))
        assertTrue(text.contains("[section] Android API level- 99\n"))
        assertTrue(text.contains("Density - 1 dpi x (reported): 1\n"))
        assertEquals(1, Regex("(?m)^Density \\(reported\\)").findAll(text).count())
    }

    @Test
    fun aThrowingProviderDoesNotBreakTheExport() {
        val registry = UnitCheckRegistry()
        registry.register("boom") { error("nope") }
        registry.register("ok") { UnitCheckSection("Fine", listOf(UnitCheckLine("k", "v"))) }
        val text = UnitCheckExport.text(report(), registry)
        assertTrue(text.contains("\n[section] boom: unavailable\n"))
        assertTrue(text.endsWith("[section] Fine\nk: v\n"))
    }

    @Test
    fun aProviderMayRegisterWithoutDeadlock() {
        val registry = UnitCheckRegistry()
        registry.register("re") {
            registry.register("late") { UnitCheckSection("Late", emptyList()) }
            UnitCheckSection("Re", emptyList())
        }
        assertTrue(UnitCheckExport.text(report(), registry).contains("[section] Re\n"))
    }

    @Test
    fun hugeInputIsBoundedBeforeAnyPattern() {
        val big = 100_000
        val hostile = listOf(
            "a".repeat(big), "+0".repeat(big / 2), "a@".repeat(big / 2), "1".repeat(big), "1 ".repeat(big / 2),
            "-".repeat(big), "​".repeat(big), "a.".repeat(big / 2), "1HGCM ".repeat(big / 6),
        )
        val registry = UnitCheckRegistry()
        for (i in 0 until UnitCheckExport.MAX_SECTIONS) {
            registry.register("s$i") {
                UnitCheckSection(
                    hostile[i % hostile.size],
                    List(1000) { UnitCheckLine(hostile[it % hostile.size], hostile[(it + i) % hostile.size]) },
                )
            }
        }
        val text = UnitCheckExport.text(report(), registry)
        val maxLine = UnitCheckExport.MAX_FIELD_CHARS * 2 + 32
        assertTrue(text.lines().all { it.length <= maxLine })
        assertTrue(text.length < UnitCheckExport.MAX_SECTIONS * (UnitCheckExport.MAX_LINES + 2) * maxLine + 4096)
    }

    @Test
    fun theCoreReportNeedsNoRedaction() {
        val text = UnitCheckExport.text(
            report(UnitProbeFixture().apiLevel(34).totalMemBytes(8L * 1024 * 1024 * 1024).window(1920, 1080, 213)),
            UnitCheckRegistry(),
        )
        assertFalse(text.contains(UnitCheckExport.REDACTED))
    }
}
