package com.furgo.launcher.provenance

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Covers REQ-ENG-013. */
class FixtureProvenanceTest {
    private lateinit var root: File

    @Before fun setUp() { root = Files.createTempDirectory("prov").toFile() }
    @After fun tearDown() { root.deleteRecursively() }

    private fun write(path: String, vararg lines: String): File =
        File(root, path).also { it.parentFile?.mkdirs(); it.writeText(lines.joinToString("\n") + "\n") }

    private fun problems() = FixtureProvenance.scan(root).map { it.file to it.problem }

    @Test fun repositoryFixturesAllCarryProvenance() {
        val violations = FixtureProvenance.scan(FixtureProvenance.repositoryRoot())
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }

    @Test fun emptyRepositoryPasses() {
        assertTrue(problems().isEmpty())
    }

    @Test fun fixturesDirWithoutFilesPasses() {
        File(root, "a/fixtures").mkdirs()
        assertTrue(problems().isEmpty())
    }

    @Test fun missingHeaderFails() {
        write("app/src/test/fixtures/a.txt", "hello")
        assertEquals(listOf("app/src/test/fixtures/a.txt" to "missing provenance header"), problems())
    }

    @Test fun unknownKindFails() {
        write("x/fixtures/a.txt", "# provenance: handmade")
        val p = problems()
        assertEquals(1, p.size)
        assertTrue(p[0].second, p[0].second.contains("'handmade'"))
    }

    @Test fun nestedFilesUnderFixturesAreScanned() {
        write("x/fixtures/deep/er/a.txt", "nothing")
        assertEquals(1, problems().size)
    }

    @Test fun filesOutsideFixturesAreIgnored() {
        write("x/other/a.txt", "nothing")
        assertTrue(problems().isEmpty())
    }

    @Test fun everyFileUnderToolsAvdIsScanned() {
        write("tools/avd/mdpi.ini", "density=160")
        write("tools/avd/hdpi.ini", "# provenance: synthetic", "# finding: gap-check density")
        assertEquals(listOf("tools/avd/mdpi.ini" to "missing provenance header"), problems())
    }

    @Test fun skippedDirsAreIgnored() {
        write("app/build/fixtures/a.txt", "nothing")
        write(".git/fixtures/a.txt", "nothing")
        assertTrue(problems().isEmpty())
    }

    @Test fun syntheticNeedsFinding() {
        write("f/fixtures/a", "# provenance: synthetic")
        assertEquals(listOf("f/fixtures/a" to "synthetic needs 'finding'"), problems())
        write("f/fixtures/a", "// provenance: synthetic", "// finding: obd2 6 risk 7")
        assertTrue(problems().isEmpty())
    }

    @Test fun capturedNeedsProfileAndDate() {
        write("f/fixtures/a", "# provenance: captured")
        assertEquals(
            listOf("f/fixtures/a" to "captured needs 'emulator-profile'", "f/fixtures/a" to "captured needs 'date'"),
            problems(),
        )
        write("f/fixtures/a", "# provenance: captured", "# emulator-profile: hu-1024x600")
        assertEquals(listOf("f/fixtures/a" to "captured needs 'date'"), problems())
        write("f/fixtures/a", "# provenance: captured", "# date: 2026-12-01")
        assertEquals(listOf("f/fixtures/a" to "captured needs 'emulator-profile'"), problems())
        write("f/fixtures/a", "# provenance: captured", "# emulator-profile: hu-1024x600", "# date: 2026-12-01")
        assertTrue(problems().isEmpty())
    }

    @Test fun recordedNeedsModelSourceOrAdapterAndDate() {
        write("f/fixtures/a", "# provenance: recorded")
        assertEquals(
            listOf(
                "f/fixtures/a" to "recorded needs 'unit-model'",
                "f/fixtures/a" to "recorded needs 'adapter' or 'source'",
                "f/fixtures/a" to "recorded needs 'date'",
            ),
            problems(),
        )
        write("f/fixtures/a", "# provenance: recorded", "# unit-model: X1", "# adapter: elm-clone", "# date: 2026-12-01")
        assertTrue(problems().isEmpty())
        write("f/fixtures/a", "# provenance: recorded", "# unit-model: X1", "# source: dealer log", "# date: 2026-12-01")
        assertTrue(problems().isEmpty())
        write("f/fixtures/a", "# provenance: recorded", "# adapter: elm-clone", "# date: 2026-12-01")
        assertEquals(listOf("f/fixtures/a" to "recorded needs 'unit-model'"), problems())
    }

    @Test fun badDateFails() {
        write("f/fixtures/a", "# provenance: captured", "# emulator-profile: p", "# date: yesterday")
        assertEquals(listOf("f/fixtures/a" to "'date' must be yyyy-MM-dd, was 'yesterday'"), problems())
    }

    @Test fun blankFieldValueCountsAsMissing() {
        write("f/fixtures/a", "# provenance: captured", "# emulator-profile:", "# date: 2026-12-01")
        assertEquals(listOf("f/fixtures/a" to "captured needs 'emulator-profile'"), problems())
    }

    @Test fun headerBeyondTwentyLinesIsNotSeen() {
        write("f/fixtures/a", *Array(FixtureProvenance.HEADER_LINES) { "x" }, "# provenance: synthetic", "# finding: f")
        assertEquals(listOf("f/fixtures/a" to "missing provenance header"), problems())
    }

    @Test fun commentStylesAreAccepted() {
        for (prefix in listOf("#", "//", "--", ";", "*", "/*")) {
            write("f/fixtures/a", "$prefix provenance: synthetic", "$prefix finding: f")
            assertTrue(prefix, problems().isEmpty())
        }
    }

    @Test fun binaryFileWithoutHeaderFails() {
        File(root, "f/fixtures").mkdirs()
        File(root, "f/fixtures/a.bin").writeBytes(byteArrayOf(0, -1, -2, 0x80.toByte(), 10, 0))
        assertEquals(1, problems().size)
    }
}
