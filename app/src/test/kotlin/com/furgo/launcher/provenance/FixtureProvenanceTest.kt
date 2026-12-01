package com.furgo.launcher.provenance

import java.io.File
import java.io.InputStream
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private val good = arrayOf("# provenance: synthetic", "# finding: gap-check")
    private val missing = "missing provenance header"

    @Test fun repositoryRootIsFoundFromNestedDirectory() {
        File(root, "settings.gradle.kts").writeText("")
        val nested = File(root, "a/b/c").also { it.mkdirs() }
        assertEquals(root, FixtureProvenance.repositoryRoot(nested))
    }

    @Test fun repositoryFixturesAllCarryProvenance() {
        val repo = FixtureProvenance.repositoryRoot()
        assertTrue("scan root must be the repository", File(repo, "app/src").isDirectory)
        val violations = FixtureProvenance.scan(repo)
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
        assertEquals(listOf("app/src/test/fixtures/a.txt" to missing), problems())
    }

    @Test fun unknownKindFailsWithoutEchoingValue() {
        write("x/fixtures/a.txt", "# provenance: handmade")
        val p = problems()
        assertEquals(1, p.size)
        assertFalse(p[0].second, p[0].second.contains("handmade"))
        assertTrue(p[0].second, p[0].second.startsWith("provenance value is not one of"))
    }

    @Test fun nestedFilesUnderFixturesAreScanned() {
        write("x/fixtures/deep/er/a.txt", "nothing")
        assertEquals(1, problems().size)
    }

    @Test fun filesOutsideFixturesAreIgnored() {
        write("x/other/a.txt", "nothing")
        assertTrue(problems().isEmpty())
    }

    @Test fun fixtureDirNamesAreCaseInsensitive() {
        for (name in listOf("Fixtures", "FIXTURES", "fixture", "Fixture", "testFixtures")) {
            File(root, "m").deleteRecursively()
            write("m/$name/a.txt", "nothing")
            assertEquals(name, 1, problems().size)
        }
    }

    @Test fun otherDirNamesAreNotFixtures() {
        write("m/myfixtures/a.txt", "nothing")
        write("m/fixtures2/a.txt", "nothing")
        assertTrue(problems().isEmpty())
    }

    @Test fun buildDirsSkippedOnlyAtRootOrModuleLevel() {
        write("build/fixtures/a.txt", "nothing")
        write("app/build/fixtures/a.txt", "nothing")
        write(".git/fixtures/a.txt", "nothing")
        write("node_modules/fixtures/a.txt", "nothing")
        assertTrue(problems().isEmpty())
        write("app/src/build/fixtures/a.txt", "nothing")
        assertEquals(listOf("app/src/build/fixtures/a.txt" to missing), problems())
    }

    @Test fun skippedDirNamesInsideFixturesAreScanned() {
        write("f/fixtures/build/a.txt", "nothing")
        write("f/fixtures/.git/a.txt", "nothing")
        assertEquals(2, problems().size)
    }

    @Test fun gitkeepAndDsStoreAreExemptOtherDotfilesAreNot() {
        write("f/fixtures/.gitkeep", "")
        write("f/fixtures/.DS_Store", "x")
        assertTrue(problems().isEmpty())
        write("f/fixtures/.hidden", "x")
        assertEquals(listOf("f/fixtures/.hidden" to missing), problems())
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
            listOf("f/fixtures/a" to "captured needs 'date'", "f/fixtures/a" to "captured needs 'emulator-profile'"),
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
                "f/fixtures/a" to "recorded needs 'adapter' or 'source'",
                "f/fixtures/a" to "recorded needs 'date'",
                "f/fixtures/a" to "recorded needs 'unit-model'",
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

    @Test fun badDateFailsWithoutEchoingValue() {
        write("f/fixtures/a", "# provenance: captured", "# emulator-profile: p", "# date: yesterday")
        assertEquals(listOf("f/fixtures/a" to "'date' must be yyyy-MM-dd"), problems())
    }

    @Test fun blankFieldValueCountsAsMissing() {
        write("f/fixtures/a", "# provenance: captured", "# emulator-profile:", "# date: 2026-12-01")
        assertEquals(listOf("f/fixtures/a" to "captured needs 'emulator-profile'"), problems())
    }

    @Test fun headerBeyondTwentyLinesIsNotSeen() {
        write("f/fixtures/a", *Array(FixtureProvenance.HEADER_LINES) { "x" }, *good)
        assertEquals(listOf("f/fixtures/a" to missing), problems())
    }

    @Test fun commentStylesAreAccepted() {
        for (prefix in listOf("#", "//", "--", ";", "*", "/*")) {
            write("f/fixtures/a", "$prefix provenance: synthetic", "$prefix finding: f")
            assertTrue(prefix, problems().isEmpty())
        }
        write("f/fixtures/a", "<!-- provenance: synthetic -->", "<!-- finding: f -->")
        assertTrue(problems().isEmpty())
        write("f/fixtures/a", "/* provenance: synthetic */", "/* finding: f */")
        assertTrue(problems().isEmpty())
    }

    @Test fun lineWithoutCommentPrefixDoesNotCount() {
        write("f/fixtures/a.csv", "provenance: synthetic", "finding: x")
        assertEquals(listOf("f/fixtures/a.csv" to missing), problems())
        write("f/fixtures/a.csv", "provenance=synthetic,finding=x", "synthetic,1,2")
        assertEquals(listOf("f/fixtures/a.csv" to missing), problems())
    }

    @Test fun duplicateKnownKeysFail() {
        write("f/fixtures/a", "# provenance: synthetic", "# provenance: recorded", "# finding: f")
        assertEquals(listOf("f/fixtures/a" to "duplicate field 'provenance'"), problems())
        write("f/fixtures/a", "# provenance: synthetic", "# finding: f", "# finding: g")
        assertEquals(listOf("f/fixtures/a" to "duplicate field 'finding'"), problems())
    }

    @Test fun binaryFileWithoutHeaderFails() {
        File(root, "f/fixtures").mkdirs()
        File(root, "f/fixtures/a.bin").writeBytes(byteArrayOf(0, -1, -2, 0x80.toByte(), 10, 0))
        assertEquals(1, problems().size)
    }

    @Test fun utf8ByteOrderMarkIsStripped() {
        File(root, "f/fixtures").mkdirs()
        File(root, "f/fixtures/a").writeBytes("﻿# provenance: synthetic\n# finding: f\n".toByteArray())
        assertTrue(problems().isEmpty())
    }

    // Sidecars

    @Test fun sidecarCarriesHeaderForBinaryFixture() {
        File(root, "f/fixtures").mkdirs()
        File(root, "f/fixtures/a.bin").writeBytes(byteArrayOf(1, 2, 3))
        write("f/fixtures/a.bin.provenance", *good)
        assertTrue(problems().isEmpty())
    }

    @Test fun sidecarWithoutFixtureFails() {
        write("f/fixtures/a.bin.provenance", *good)
        assertEquals(listOf("f/fixtures/a.bin.provenance" to "sidecar has no matching fixture"), problems())
    }

    @Test fun invalidSidecarFailsTheFixtureEvenWithValidInlineHeader() {
        write("f/fixtures/a.txt", *good)
        write("f/fixtures/a.txt.provenance", "# provenance: captured")
        assertEquals(2, problems().size)
        assertTrue(problems().all { it.first == "f/fixtures/a.txt" })
    }

    @Test fun fixtureWithSidecarNeedsNoInlineHeader() {
        write("f/fixtures/a.txt", "no header here")
        write("f/fixtures/a.txt.provenance", *good)
        assertTrue(problems().isEmpty())
    }

    // Profiles under tools/avd

    @Test fun avdScriptsAndReadmesAreNotScanned() {
        write("tools/avd/README.md", "text")
        write("tools/avd/hu-avd.sh", "echo")
        assertTrue(problems().isEmpty())
    }

    @Test fun avdProfileNeedsProvenanceField() {
        write("tools/avd/hu-1024x600-a.profile", "density=160")
        assertEquals(listOf("tools/avd/hu-1024x600-a.profile" to missing), problems())
    }

    @Test fun avdProfileAcceptsBareHypothesisAndMeasured() {
        write("tools/avd/a.profile", "density=160", "provenance=hypothesis")
        write("tools/avd/b.profile", "provenance: hypothesis")
        write("tools/avd/sub/c.profile", "provenance: measured:HU-X1")
        write("tools/avd/d.profile", "# provenance: hypothesis")
        assertTrue(problems().toString(), problems().isEmpty())
    }

    @Test fun avdProfileRejectsEmptyMeasuredAndUnknownKinds() {
        write("tools/avd/a.profile", "provenance: measured:")
        write("tools/avd/b.profile", "provenance: guess")
        assertEquals(
            listOf("tools/avd/a.profile" to "measured needs a unit model"),
            problems().filter { it.first.endsWith("a.profile") },
        )
        assertTrue(problems().any { it.first.endsWith("b.profile") })
    }

    @Test fun avdProfileKeepsReq013KindRules() {
        write("tools/avd/a.profile", "provenance: synthetic")
        assertEquals(listOf("tools/avd/a.profile" to "synthetic needs 'finding'"), problems())
    }

    @Test fun avdDirNameIsCaseInsensitive() {
        write("tools/AVD/a.profile", "density=1")
        assertEquals(1, problems().size)
    }

    @Test fun hypothesisAndMeasuredAreNotAcceptedInFixtures() {
        write("f/fixtures/a", "# provenance: hypothesis")
        assertEquals(1, problems().size)
        write("f/fixtures/a", "# provenance: measured:HU-X1")
        assertEquals(1, problems().size)
    }

    @Test fun skippedDirNamesInsideMixedCaseFixturesAreScanned() {
        write("Fixtures/build/a.txt", "nothing")
        assertEquals(1, problems().size)
    }

    // Privacy

    @Test fun unmaskedVinFailsWithoutEchoingIt() {
        write("f/fixtures/a", *good, "# vehicle: WVWZZZ1JZ3W386752")
        val p = problems()
        assertEquals(listOf("f/fixtures/a" to "header contains an unmasked VIN"), p)
        assertFalse(p.toString().contains("WVWZZZ1JZ3W386752"))
    }

    @Test fun maskedVinAndMakeModelYearPass() {
        write("f/fixtures/a", *good, "# vehicle: VW Golf 2019", "# note: WVWZZZ1JZ3W******")
        assertTrue(problems().isEmpty())
    }

    @Test fun coordinatesFailWithoutEchoingThem() {
        write("f/fixtures/a", *good, "# source: 41.385064, 2.173404")
        val p = problems()
        assertEquals(listOf("f/fixtures/a" to "header contains coordinates"), p)
        assertFalse(p.toString().contains("41.385064"))
    }

    @Test fun versionNumbersAreNotCoordinates() {
        write("f/fixtures/a", *good, "# note: firmware 1.2.3 build 4")
        assertTrue(problems().isEmpty())
    }

    // Robustness

    @Test(timeout = 10_000) fun pathologicalLineDoesNotBacktrack() {
        write("f/fixtures/a", "# a:" + " ".repeat(4000) + "\u0085", *good)
        assertTrue(problems().isEmpty())
    }

    @Test(timeout = 10_000) fun overlongLineIsCappedBeforeMatching() {
        write("f/fixtures/a", "# provenance: synthetic" + " ".repeat(1000) + "x", "# finding: f")
        assertTrue(problems().isEmpty())
    }

    @Test fun readsAtMostTheByteCap() {
        val stream = object : InputStream() {
            var served = 0L
            private var left = 64L * 1024 * 1024
            override fun read(): Int = if (left-- > 0) { served++; 'x'.code } else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (left <= 0) return -1
                val n = minOf(len.toLong(), left).toInt()
                left -= n
                served += n
                return n
            }
        }
        FixtureProvenance.readHeaderLines(stream)
        assertTrue("read ${stream.served}", stream.served <= FixtureProvenance.MAX_READ_BYTES)
    }

    @Test fun symlinkedFileUnderFixturesFailsAndIsNotRead() {
        val outside = Files.createTempFile("outside", ".txt").toFile()
        try {
            outside.writeText(good.joinToString("\n"))
            File(root, "f/fixtures").mkdirs()
            Files.createSymbolicLink(File(root, "f/fixtures/a").toPath(), outside.toPath())
            assertEquals(listOf("f/fixtures/a" to "symlink is not followed"), problems())
        } finally {
            outside.delete()
        }
    }

    @Test fun brokenSymlinkUnderFixturesFails() {
        File(root, "f/fixtures").mkdirs()
        Files.createSymbolicLink(File(root, "f/fixtures/a").toPath(), File(root, "nowhere").toPath())
        assertEquals(listOf("f/fixtures/a" to "symlink is not followed"), problems())
    }

    @Test(timeout = 10_000) fun symlinkLoopDoesNotHang() {
        File(root, "f/fixtures").mkdirs()
        Files.createSymbolicLink(File(root, "f/fixtures/loop").toPath(), File(root, "f").toPath())
        assertEquals(listOf("f/fixtures/loop" to "symlink is not followed"), problems())
    }

    @Test fun symlinkedFixturesDirIsReportedNotEntered() {
        val outside = Files.createTempDirectory("outsidedir").toFile()
        try {
            File(outside, "a.txt").writeText("x")
            File(root, "m").mkdirs()
            Files.createSymbolicLink(File(root, "m/fixtures").toPath(), outside.toPath())
            assertEquals(listOf("m/fixtures" to "symlink is not followed"), problems())
        } finally {
            outside.deleteRecursively()
        }
    }

    @Test fun symlinkOutsideFixturesIsIgnored() {
        File(root, "m").mkdirs()
        Files.createSymbolicLink(File(root, "m/link").toPath(), File(root, "nowhere").toPath())
        assertTrue(problems().isEmpty())
    }

    @Test fun unreadableFileAndDirectoryAreViolationsNotExceptions() {
        write("f/fixtures/secret", *good)
        write("f/fixtures/locked/a", *good)
        val file = File(root, "f/fixtures/secret")
        val dir = File(root, "f/fixtures/locked")
        file.setReadable(false)
        dir.setReadable(false)
        dir.setExecutable(false)
        try {
            // A superuser can read anything; the scenario cannot be built there.
            org.junit.Assume.assumeFalse(file.canRead() || dir.canRead())
            val p = problems()
            assertEquals(2, p.size)
            assertTrue(p.toString(), p.all { it.second.startsWith("unreadable: ") })
        } finally {
            dir.setReadable(true)
            dir.setExecutable(true)
        }
    }

    @Test(timeout = 10_000) fun fifoUnderFixturesIsSkippedNotOpened() {
        File(root, "f/fixtures").mkdirs()
        val made = ProcessBuilder("mkfifo", File(root, "f/fixtures/pipe").path).start().waitFor()
        assertEquals(0, made)
        assertTrue(problems().isEmpty())
    }
}
