package com.furgo.launcher.apksize

import java.io.File
import java.nio.file.Files
import java.util.Random
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers REQ-ENG-028 (NFR-PERF-008).
 *
 * The real build-logic script runs in one nested Gradle build over planted APK directories. The planted APKs are
 * zips written here with fixed entry times and seeded data, so sizes are byte-exact on every machine. What the real
 * task measures is the length of the single .apk file AGP packages (unsigned today; a signature would add a few KB,
 * far inside the margin of the 15 MB budget), not an entry sum, so compression level and R8 settings are already
 * baked into the number and the planted cases do not depend on them. Limit: a highly compressible asset adds little
 * to the file, which is what installs download, so it is correctly cheap.
 */
class ApkSizeCheckTest {
    /** [reports] is keyed "project/task"; [again] is the output of running `:small:checkApkSize` a second time on the same tree. */
    class Run(val output: String, val reports: Map<String, String>, val again: String) {
        private val failures: Map<String, String> = Regex("""(?:Execution failed for|problem was found with the configuration of) task ':(\w+):checkApkSize'""")
            .findAll(output).associate { m ->
                val next = output.indexOf("\n* ", m.range.first + 1).let { if (it < 0) output.length else it }
                m.groupValues[1] to output.substring(m.range.first, next)
            }
        fun failed(name: String) = failures.containsKey(name)
        fun message(name: String) = failures[name].orEmpty()
        fun passed(name: String) = !failed(name) && output.contains("> Task :$name:checkApkSize")
        fun report(name: String, task: String = "checkApkSize") = reports["$name/$task"]
    }

    private fun assertFails(name: String, vararg parts: String) {
        val r = run
        assertTrue("$name must fail.\n${r.output}", r.failed(name))
        parts.forEach { assertTrue("$name message lacks '$it':\n${r.message(name)}", r.message(name).contains(it)) }
    }

    private fun assertPasses(name: String): String {
        assertTrue("$name must pass.\n${run.output}", run.passed(name))
        return run.report(name) ?: error("$name wrote no report")
    }

    @Test fun smallApkPassesAndPrintsSize() {
        val report = assertPasses("small")
        assertTrue(report, report.startsWith("APK size: ${smallSize} bytes") && report.contains("of budget $BUDGET bytes"))
        assertTrue(run.output, run.output.contains("APK size: $smallSize bytes"))
    }

    @Test fun exactlyAtBudgetPasses() = assertPasses("at_budget").let { assertTrue(it, it.startsWith("APK size: $BUDGET bytes")) }

    @Test fun oneByteOverBudgetFails() = assertFails("over_by_one", "APK size: ${BUDGET + 1} bytes", "over budget by 1 bytes")

    @Test fun largeUnusedAssetFails() = assertFails("big_asset", "over budget by", "NFR-PERF-008")

    @Test fun missingApkDirectoryFails() = assertFails("no_dir", "APK directory missing")

    @Test fun emptyApkDirectoryFails() = assertFails("empty_dir", "found 0")

    @Test fun metadataWithoutApkFails() = assertFails("metadata_only", "found 0")

    @Test fun twoApksFail() = assertFails("two_apks", "found 2")

    @Test fun apkInSubdirectoryIsFoundAndStaleSecondOneFails() = assertFails("nested_two", "found 2")

    @Test fun garbageFileFails() = assertFails("garbage", "not a readable zip")

    @Test fun emptyFileFails() = assertFails("empty_file", "not a readable zip")

    @Test fun zipWithoutManifestFails() = assertFails("no_manifest", "no AndroidManifest.xml")

    @Test fun missingBudgetFileFails() = assertFails("budget_missing", "budgetFile", "does not exist")

    @Test fun malformedBudgetsFail() {
        listOf(
            "budget_empty", "budget_comment_only", "budget_text", "budget_two_entries", "budget_other_key", "budget_hex",
            "budget_negative", "budget_decimal", "budget_huge", "budget_spaces_in_value", "budget_wrong_case",
        ).forEach { assertFails(it, "Invalid budget file") }
        assertFails("budget_zero", "must be positive")
    }

    @Test fun budgetWithSurroundingWhitespaceAndCommentsIsAccepted() {
        assertPasses("budget_whitespace")
    }

    @Test fun realBudgetAcceptsSmallApkAndRejectsOversizeAsset() {
        assertPasses("real_budget_small")
        assertFails("real_budget_big", "of budget $realBudget bytes")
    }

    @Test fun budgetFileMatchesNfrPerf008() {
        // property to the index of the Target column in its table row
        listOf("apksize.nfr" to 2, "apksize.arch" to 1).forEach { (prop, column) ->
            assertEquals(
                "apk-size-budget.properties and NFR-PERF-008 ($prop) must change together",
                budgetMb(File(prop(prop)).readText(), column) * 1_000_000, realBudget,
            )
        }
    }

    private val goodRow = "| NFR-PERF-008 | Base APK size | Proposed: launcher APK at most 15 MB (separate plugin APKs) | Build check |"

    private fun assertRejected(why: String, text: String, column: Int = 2) {
        val e = runCatching { budgetMb(text, column) }.exceptionOrNull()
        assertTrue("$why must be rejected with IllegalStateException, got $e", e is IllegalStateException)
    }

    @Test fun nfrParserAcceptsPlainRowsAndEscapedPipes() {
        assertEquals(15L, budgetMb("# t\n$goodRow\n", 2))
        assertEquals(15L, budgetMb(goodRow.removePrefix("| ").removeSuffix(" |"), 2))
        assertEquals(15L, budgetMb("| NFR-PERF-008 | a \\| b | at most 15 MB | m |", 2))
    }

    @Test fun nfrParserRejectsRowsThatCouldHideAnotherBudget() {
        val fake = goodRow.replace("15 MB", "50 MB")
        assertRejected("fake row in an HTML comment", "$goodRow\n<!--\n$fake\n-->\n")
        assertRejected("fake row in a code fence", "$goodRow\n```\n$fake\n```\n")
        assertRejected("second row without a leading pipe", "$goodRow\n${fake.removePrefix("| ")}\n")
        assertRejected("two budgets in the target cell via an escaped pipe", "| NFR-PERF-008 | n | at most 15 MB \\| at most 50 MB | m |")
        assertRejected("draft text in the target cell", goodRow.replace("15 MB", "15 MB (draft said at most 50 MB)"))
        assertRejected("real row only inside a comment", "<!--\n$goodRow\n-->\n")
        assertRejected("no row", "nothing here")
        listOf("&#52;", "<b>", "[x](y)", "\"", "'", "`", "١").forEach {
            assertRejected("'$it' in the target cell", goodRow.replace("(separate", "$it (separate"))
        }
    }

    @Test fun eachScriptApplicationMeasuresItsOwnApk() {
        val a = assertPasses("multi")
        val b = run.report("multi", "checkSecondApkSize") ?: error("second task wrote no report")
        assertTrue(a, a.startsWith("APK size: $firstSize bytes") && a.endsWith("for first.apk\n"))
        assertTrue(b, b.startsWith("APK size: $secondSize bytes") && b.endsWith("for second.apk\n"))
        assertTrue("sizes must differ for this test to mean anything", firstSize != secondSize)
    }

    @Test fun taskAlwaysRunsAndPrintsOnASecondInvocation() {
        assertPasses("small")
        val again = run.again
        assertTrue(again, again.contains("> Task :small:checkApkSize") && !again.contains(":small:checkApkSize UP-TO-DATE") && !again.contains(":small:checkApkSize FROM-CACHE"))
        assertTrue(again, again.contains("APK size: $smallSize bytes"))
    }

    @Test fun budgetFileHasOneEntry() {
        val entries = File(prop("apksize.budget")).readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        assertEquals(listOf("apk.maxBytes=$realBudget"), entries)
    }

    @Test fun realCheckTasksAreWiredAsExpectedAgainstAccidentalBreakage() {
        val wiring = prop("apksize.wiring")
        val tasks = wiring.split("@@").filter { it.isNotBlank() }.map { entry ->
            entry.split("##").associate { it.substringBefore('=') to it.substringAfter('=') }
        }
        assertTrue("no check*ApkSize task in: $wiring", tasks.isNotEmpty())
        assertTrue("a non-debug variant must have a check: $wiring", tasks.any { it.getValue("name") != "checkDebugApkSize" })
        tasks.forEach { t ->
            val name = t.getValue("name")
            val variant = name.removePrefix("check").removeSuffix("ApkSize")
            // Reachable from every way to build the APK.
            listOf("assemble", "package", "check").forEach { assertEquals("$name $it: $t", "true", t.getValue(it)) }
            // These assertions catch ACCIDENTAL breakage of the wiring (a task that is disabled, skipped, re-pointed or
            // no longer reached). They do NOT stop tampering: an edit to a build file, build-logic, settings.gradle.kts or an
            // init script can forge every value read here (a doLast that writes the report text, an action that
            // describes itself as "Execute check", a copy of the script, an abbreviated -x name, a decoy outputs/apk
            // directory). Only human review of build-file diffs and an independent CI size measurement close that.
            assertEquals("$name enabled", "true", t.getValue("enabled"))
            assertEquals("$name onlyIf", "true", t.getValue("runs"))
            assertEquals("$name actions", "Execute check", t.getValue("actions"))
            assertTrue("$name class: ${t.getValue("class")}", Regex("""Apk_size_check_gradle[$]ApkSizeCheck(_Decorated)?""").matches(t.getValue("class")))
            // Not a defence against -x on the command line (invisible here) or an abbreviated name set elsewhere.
            assertEquals("$name: no task may be excluded in the test build", "", t.getValue("excluded"))
            val inputs = t.getValue("inputs").split("|")
            val dirs = inputs.filter { "/outputs/apk/" in it }
            assertEquals("$name must have exactly one APK dir: $inputs", 1, dirs.size)
            assertEquals("$name must read exactly the real budget file and nothing else", listOf("build-logic/apk-size-budget.properties"), inputs - dirs.toSet())
            // app/build/outputs/apk/<flavor...>/<buildType> concatenated is the variant name (the AGP layout for this variant).
            val segments = dirs[0].removePrefix("app/build/outputs/apk/").split("/").filter { it.isNotEmpty() }
            assertTrue("${dirs[0]} must start with app/build/outputs/apk/", dirs[0].startsWith("app/build/outputs/apk/"))
            assertEquals(dirs[0], variant.lowercase(), segments.joinToString("").lowercase())
        }
    }

    companion object {
        private fun prop(name: String): String =
            checkNotNull(System.getProperty(name)) { "system property $name is missing: Gradle passes it to the unit-test task" }

        /**
         * The MB figure in the Target cell of the one NFR-PERF-008 table row. Fails closed (IllegalStateException) unless
         * the raw text has exactly one such row and, after HTML comments and fenced code blocks are removed, still exactly
         * one, and the cell has exactly one "at most N MB". Cells split on unescaped pipes only; a leading pipe is optional.
         */
        private fun budgetMb(text: String, column: Int): Long {
            val unescapedPipe = Regex("""(?<!\\)\|""")
            fun rows(t: String) = t.lines().map { it.trim().removePrefix("|") }
                .filter { it.contains(unescapedPipe) }
                .map { line -> line.trim().let { if (it.endsWith("|") && !it.endsWith("\\|")) it.dropLast(1) else it }.split(unescapedPipe).map { c -> c.trim().replace("\\|", "|") } }
                .filter { it.first().startsWith("NFR-PERF-008") }
            val raw = rows(text)
            val stripped = rows(text.replace(Regex("(?s)<!--.*?-->"), "").replace(Regex("(?s)(```|~~~).*?\\1"), ""))
            check(raw.size == 1 && stripped.size == 1) { "expected exactly one NFR-PERF-008 row, found ${raw.size} raw and ${stripped.size} visible" }
            val cell = stripped[0].getOrNull(column) ?: error("row has no column $column: ${stripped[0]}")
            // Markup or look-alike characters in the target cell could make the rendered number differ from the parsed one.
            check(cell.none { it == '&' || it == '<' || it == '"' || it == '\'' || it == '`' || it.code > 127 } && !cell.contains("](")) {
                "target cell has markup, quotes or non-ASCII characters: $cell"
            }
            val matches = Regex("""at most (\d+) MB""").findAll(cell).toList()
            check(matches.size == 1) { "expected exactly one 'at most N MB' in: $cell" }
            return matches[0].groupValues[1].toLong()
        }

        private val realBudget: Long = File(prop("apksize.budget"))
            .readLines().single { it.startsWith("apk.maxBytes=") }.substringAfter('=').toLong()

        /** Small budget for the byte-exact cases: fast, and independent of the real number. */
        private const val BUDGET = 200_000L
        private const val FIXED_TIME = 315532800000L // 1980-01-01 UTC, the zip epoch: no machine-dependent bytes

        private var smallSize = 0L
        private var firstSize = 0L
        private var secondSize = 0L

        private fun path(f: File) = f.path.replace('\\', '/')

        private fun zip(file: File, assetBytes: Int = 0, deflate: Boolean = false, manifest: Boolean = true) {
            requireNotNull(file.parentFile).mkdirs()
            ZipOutputStream(file.outputStream().buffered()).use { z ->
                fun put(name: String, data: ByteArray, compress: Boolean) {
                    val e = ZipEntry(name).apply { time = FIXED_TIME }
                    if (!compress) {
                        e.method = ZipEntry.STORED
                        e.size = data.size.toLong()
                        e.compressedSize = data.size.toLong()
                        e.crc = CRC32().apply { update(data) }.value
                    }
                    z.putNextEntry(e)
                    z.write(data)
                    z.closeEntry()
                }
                if (manifest) put("AndroidManifest.xml", ByteArray(64) { it.toByte() }, false)
                if (assetBytes > 0) put("assets/unused.bin", ByteArray(assetBytes).also { Random(7).nextBytes(it) }, deflate)
            }
        }

        /** A stored-asset zip whose total file length is exactly [target] bytes. */
        private fun zipOfSize(file: File, target: Long) {
            zip(file, 1000)
            val overhead = file.length() - 1000
            zip(file, (target - overhead).toInt())
            check(file.length() == target) { "could not build a zip of $target bytes, got ${file.length()}" }
        }

        private class P(val name: String, val budget: String? = DEFAULT, val apk: ((File) -> Unit)? = { zip(File(it, "app-release-unsigned.apk")) })

        private const val DEFAULT = "<default small budget>"
        private const val REAL = "<real budget file>"
        private const val MISSING = "<missing>"
        private fun budget(text: String) = "apk.maxBytes=$text\n"

        private val projects = listOf(
            P("small"),
            P("at_budget") { zipOfSize(File(it, "a.apk"), BUDGET) },
            P("over_by_one") { zipOfSize(File(it, "a.apk"), BUDGET + 1) },
            P("big_asset", REAL) { zip(File(it, "a.apk"), (realBudget + 500_000).toInt(), deflate = true) },
            P("no_dir", apk = null),
            P("empty_dir") { it.mkdirs() },
            P("metadata_only") { File(it, "output-metadata.json").apply { requireNotNull(parentFile).mkdirs() }.writeText("{}") },
            P("two_apks") { zip(File(it, "a.apk")); zip(File(it, "b.apk")) },
            P("nested_two") { zip(File(it, "a.apk")); zip(File(it, "old/b.apk")) },
            P("garbage") { File(it, "a.apk").apply { requireNotNull(parentFile).mkdirs() }.writeText("not a zip at all") },
            P("empty_file") { File(it, "a.apk").apply { requireNotNull(parentFile).mkdirs() }.writeBytes(ByteArray(0)) },
            P("no_manifest") { zip(File(it, "a.apk"), 100, manifest = false) },
            P("budget_missing", MISSING),
            P("budget_empty", ""),
            P("budget_comment_only", "# apk.maxBytes=1000000\n"),
            P("budget_text", budget("lots")),
            P("budget_two_entries", budget("1000000") + budget("2000000")),
            P("budget_other_key", "apk.max=1000000\n"),
            P("budget_hex", budget("0x7fffff")),
            P("budget_negative", budget("-5")),
            P("budget_decimal", budget("1e7")),
            P("budget_huge", budget("99999999999999999999")),
            P("budget_spaces_in_value", "apk.maxBytes=1 000 000\n"),
            P("budget_wrong_case", "APK.MAXBYTES=1000000\n"),
            P("budget_zero", budget("0")),
            P("budget_whitespace", "# comment\n\n  apk.maxBytes=$BUDGET  \n\n"),
            P("real_budget_small", REAL),
        ).let { it + P("real_budget_big", REAL) { dir -> zip(File(dir, "a.apk"), (realBudget + 1_000_000).toInt()) } }

        private val script: String get() = prop("apksize.script")
        private val realBudgetFile: String get() = prop("apksize.budget")

        private fun writeBuild(dir: File): File {
            val root = File(dir, "build").also { it.mkdirs() }
            File(root, "settings.gradle.kts").writeText(
                "rootProject.name = \"fx\"\ninclude(${(projects.map { it.name } + "multi").joinToString { "\":$it\"" }})\n",
            )
            File(root, "build.gradle.kts").writeText("")
            val lists = File(dir, "lists").also { it.mkdirs() }
            projects.forEach { p ->
                val apkDir = File(dir, "apks/${p.name}")
                p.apk?.invoke(apkDir)
                val budget = when (p.budget) {
                    REAL -> File(realBudgetFile)
                    MISSING -> File(lists, "${p.name}-does-not-exist.properties")
                    DEFAULT -> File(lists, "${p.name}.properties").also { it.writeText(budget(BUDGET.toString())) }
                    else -> File(lists, "${p.name}.properties").also { it.writeText(p.budget!!, Charsets.UTF_8) }
                }
                File(root, p.name).mkdirs()
                File(root, "${p.name}/build.gradle.kts").writeText(
                    """
                    extra["apkSizeBudgetFile"] = file("${path(budget)}")
                    extra["apkSizeApkDir"] = file("${path(apkDir)}")
                    extra["apkSizeTaskName"] = "checkApkSize"
                    apply(from = file("${path(File(script))}"))
                    """.trimIndent(),
                )
            }
            // One project applies the script twice with different APK directories, as the real build does per variant.
            val first = File(dir, "apks/multi/a").also { zip(File(it, "first.apk"), 100) }
            val second = File(dir, "apks/multi/b").also { zip(File(it, "second.apk"), 5000) }
            val small = File(lists, "multi.properties").also { it.writeText(budget(BUDGET.toString())) }
            File(root, "multi").mkdirs()
            File(root, "multi/build.gradle.kts").writeText(
                listOf("checkApkSize" to first, "checkSecondApkSize" to second).joinToString("\n") { (task, apk) ->
                    """
                    extra["apkSizeBudgetFile"] = file("${path(small)}")
                    extra["apkSizeApkDir"] = file("${path(apk)}")
                    extra["apkSizeTaskName"] = "$task"
                    apply(from = file("${path(File(script))}"))
                    """.trimIndent()
                },
            )
            smallSize = File(dir, "apks/small/app-release-unsigned.apk").length()
            firstSize = File(first, "first.apk").length()
            secondSize = File(second, "second.apk").length()
            return root
        }

        private fun gradleHome(): File {
            val home = System.getProperty("apksize.gradleHome").orEmpty()
            check(home.isNotBlank()) { "Gradle distribution directory is unknown (gradle.gradleHomeDir is null); the nested build cannot start" }
            return File(home)
        }

        private fun runGradle(scratch: File, root: File): Run {
            val first = gradle(scratch, root, "first", "checkApkSize", "checkSecondApkSize")
            val again = gradle(scratch, root, "again", ":small:checkApkSize")
            val reports = (projects.map { it.name } + "multi").flatMap { pr ->
                listOf("checkApkSize", "checkSecondApkSize").mapNotNull { task ->
                    File(root, "$pr/build/reports/apk-size/$task.txt").takeIf { it.isFile }?.let { "$pr/$task" to it.readText() }
                }
            }.toMap()
            return Run(first, reports, again)
        }

        /** Unit tests compile against the Android API view, which lacks ProcessHandle, so it is reached by reflection (JDK 21 at run time). */
        private fun killTree(p: Process) {
            val handle = Process::class.java.getMethod("toHandle").invoke(p)
            val handleClass = Class.forName("java.lang.ProcessHandle")
            val descendants = handleClass.getMethod("descendants").invoke(handle) as java.util.stream.Stream<*>
            descendants.forEach { handleClass.getMethod("destroyForcibly").invoke(it) }
            p.destroyForcibly()
        }

        private fun gradle(scratch: File, root: File, label: String, vararg tasks: String): String {
            val windows = prop("os.name").lowercase().startsWith("windows")
            val launcher = File(gradleHome(), if (windows) "bin/gradle.bat" else "bin/gradle")
            check(launcher.isFile) { "Gradle launcher not found: $launcher" }
            val tmp = File(prop("apksize.tmpDir").ifBlank { scratch.path }).also { it.mkdirs() }
            val pb = ProcessBuilder(
                launcher.path, "--no-daemon", "--offline", "--console=plain", "--continue", "--no-build-cache",
                "--gradle-user-home", File(tmp, "gradle-user-home").path,
                "-p", root.path, *tasks,
            ).redirectErrorStream(true)
            // Minimal environment: nothing from the developer's or CI's shell leaks into the nested build.
            pb.environment().clear()
            pb.environment()["JAVA_HOME"] = prop("java.home")
            System.getenv("PATH")?.let { pb.environment()["PATH"] = it }
            System.getenv("SystemRoot")?.let { pb.environment()["SystemRoot"] = it }
            val log = File(scratch, "nested-$label.log")
            pb.redirectOutput(log)
            val p = pb.start()
            if (!p.waitFor(10, TimeUnit.MINUTES)) {
                // The Gradle launcher forks a daemon; killing only the launcher would orphan it.
                killTree(p)
                error("nested Gradle timed out:\n${log.readText()}")
            }
            return log.readText()
        }

        // A failure (a timeout, say) is kept and rethrown, so one broken nested build is not restarted for every test.
        private val runResult: Result<Run> by lazy {
            runCatching {
                val dir = Files.createTempDirectory("apksize-main").toFile()
                try {
                    runGradle(dir, writeBuild(dir))
                } finally {
                    dir.deleteRecursively()
                }
            }
        }
        val run: Run get() = runResult.getOrThrow()
    }
}
