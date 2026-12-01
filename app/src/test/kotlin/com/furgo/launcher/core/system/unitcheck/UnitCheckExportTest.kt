package com.furgo.launcher.core.system.unitcheck

import com.furgo.launcher.core.common.UnitProbeFixture
import com.furgo.launcher.core.system.start.StartPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-SYS-230 export, REQ-SYS-222 (no identifiers leave the unit). */
class UnitCheckExportTest {
    private val state = UnitStateValues(
        notificationAccess = true,
        overlayPermission = false,
        multiWindowSupported = true,
        defaultHome = true,
        lastStartPath = StartPath.WAKE,
        brightnessWrite = BrightnessWriteResult.DENIED,
    )

    private fun report(fixture: UnitProbeFixture = UnitProbeFixture().features(UnitCapabilityReport.APP_WIDGETS_FEATURE)) =
        UnitCapabilityReport.from(fixture.values(), state)

    @Test
    fun exportHasTheExactTextInStableOrder() {
        val text = UnitCheckExport.text(
            report(UnitProbeFixture().apiLevel(29).lowRam(false).totalMemBytes(2048L * 1024 * 1024).window(1280, 720, 160)),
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
            Multi-window usable: yes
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
            UnitProbeFixture().unavailable(*com.furgo.launcher.core.common.ProbeField.values()).values(),
            UnitStateValues(null, null, null, null, null, null),
        )
        val lines = UnitCheckExport.text(r).lines().drop(1).filter { it.isNotEmpty() }
        assertEquals(13, lines.size)
        assertTrue(lines.all { it.endsWith(": unknown") })
        assertTrue(lines.contains("Android API level (reported): unknown"))
    }

    @Test
    fun registeredSectionsFollowTheCoreReportInRegistrationOrder() {
        val registry = UnitCheckRegistry()
        registry.register("perf") { UnitCheckSection("Performance", listOf(UnitCheckLine("Cores", "4"))) }
        registry.register("media") { UnitCheckSection("Media", listOf(UnitCheckLine("Sessions", "2", reported = true))) }
        val text = UnitCheckExport.text(report(), registry)
        assertTrue(text.endsWith("\nPerformance\nCores: 4\n\nMedia\nSessions (reported): 2\n"))
        assertTrue(text.indexOf("Brightness write") < text.indexOf("Performance"))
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
    fun duplicateOrBlankSectionIdIsRejected() {
        val registry = UnitCheckRegistry()
        registry.register("a") { UnitCheckSection("A", emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { registry.register("a") { UnitCheckSection("B", emptyList()) } }
        assertThrows(IllegalArgumentException::class.java) { registry.register(" ") { UnitCheckSection("C", emptyList()) } }
        assertEquals(1, registry.sections().size)
    }

    @Test
    fun exportRedactsVinLocationAccountPhoneAndPackageNames() {
        val registry = UnitCheckRegistry()
        registry.register("leaky") {
            UnitCheckSection(
                "Owner jane@example.com",
                listOf(
                    UnitCheckLine("VIN", "1HGCM82633A004352"),
                    UnitCheckLine("Last position", "41.38879, 2.15899"),
                    UnitCheckLine("Account", "jane.doe@example.com"),
                    UnitCheckLine("Phone", "+34 612 345 678"),
                    UnitCheckLine("Phone local", "612-345-678"),
                    UnitCheckLine("Player", "com.spotify.music"),
                    UnitCheckLine("Multi\nline", "a\r\nb"),
                ),
            )
        }
        val text = UnitCheckExport.text(report(), registry)
        for (secret in listOf("1HGCM82633A004352", "41.38879", "2.15899", "jane", "example.com", "612", "345", "spotify")) {
            assertFalse("leaked $secret in:\n$text", text.contains(secret))
        }
        assertTrue(text.contains("VIN: ${UnitCheckExport.REDACTED}"))
        assertTrue(text.contains("Multi line: a b"))
    }

    @Test
    fun packageNamesSurviveOnlyOnLinesThatAllowThem() {
        val registry = UnitCheckRegistry()
        registry.register("media") {
            UnitCheckSection("Media", listOf(UnitCheckLine("Session app", "com.spotify.music", allowPackageNames = true)))
        }
        assertTrue(UnitCheckExport.text(report(), registry).contains("Session app: com.spotify.music\n"))
    }

    @Test
    fun theCoreReportNeedsNoRedaction() {
        val text = UnitCheckExport.text(report(UnitProbeFixture().apiLevel(34).totalMemBytes(8L * 1024 * 1024 * 1024).window(1920, 1080, 213)))
        assertFalse(text.contains(UnitCheckExport.REDACTED))
    }
}
