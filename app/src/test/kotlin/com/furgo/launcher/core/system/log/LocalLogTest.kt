package com.furgo.launcher.core.system.log

import com.furgo.launcher.core.common.Clock
import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.system.start.StartInputs
import com.furgo.launcher.core.system.start.classifyStart
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalLogTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = FakeClock(monotonicNanos = 1_000_000_000L, wallMillis = 1_700_000_000_000L)
    private val file by lazy { File(folder.root, "diag.log") }
    private fun log(config: LocalLogConfig = LocalLogConfig()) = LocalLog(file, clock, config)

    private fun exported(log: LocalLog): String {
        val out = ByteArrayOutputStream()
        log.export(out)
        return out.toString(Charsets.US_ASCII.name())
    }

    // REQ-SYS-052
    @Test fun everyEntryTypeIsRecordedOnceWithTheWallStamp() {
        val log = log()
        log.recordCrash(IllegalStateException("boom"), attributed = false)
        clock.advanceMillis(10)
        log.recordFreeze(5_400)
        log.recordStartPath(classifyStart(StartInputs(true, true, 1_234L, 120_000L)))
        log.recordAutostartRefusal(AutostartRefusalReason.SAFE_MODE)
        log.recordStateFallback(StateFileType.LAYOUT, StateFallbackSource.LAST_GOOD_BACKUP)
        val entries = log.entries()
        assertEquals(LogEntryType.entries.toList(), entries.map { it.type })
        assertEquals(1_700_000_000_000L, entries[0].wallMillis)
        assertEquals(1_700_000_000_010L, entries[1].wallMillis)
        assertEquals("stalledMs=5400", entries[1].message)
        assertEquals("start path=boot fresh=true boot=true gapMs=1234 thresholdMs=120000", entries[2].message)
        assertEquals("reason=safe_mode", entries[3].message)
        assertEquals("file=layout used=bak", entries[4].message)
        assertTrue(entries[0].message.startsWith("type=java.lang.IllegalStateException attributed=false frames="))
    }

    // REQ-SYS-052
    @Test fun entriesSurviveARestart() {
        val first = log()
        first.recordFreeze(6_000)
        first.recordAutostartRefusal(AutostartRefusalReason.PLATFORM_REFUSED, 2)
        assertEquals(first.entries(), log().entries())
    }

    // REQ-SYS-052
    @Test fun entryCountCapDropsTheOldestFirst() {
        val log = log(LocalLogConfig(maxEntries = 3))
        for (i in 1..5) log.recordFreeze(i * 1000L)
        assertEquals(listOf("stalledMs=3000", "stalledMs=4000", "stalledMs=5000"), log.entries().map { it.message })
        assertEquals(3, log().entries().size)
    }

    // REQ-SYS-052
    @Test fun byteCapHoldsForTheFileAndTheEntriesAfterEveryRecord() {
        val config = LocalLogConfig(maxBytes = 600, maxEntries = 1_000, maxEntryChars = 200)
        val log = log(config)
        repeat(200) {
            log.recordFreeze(it.toLong())
            assertTrue("file ${file.length()}", file.length() <= config.maxBytes)
        }
        val kept = log.entries()
        assertTrue(kept.size in 2 until 200)
        assertEquals("stalledMs=199", kept.last().message)
        assertEquals(kept.map { it.message }, kept.map { it.message }.sortedBy { it.substringAfter('=').toInt() })
        assertEquals("stalledMs=${199 - kept.size + 1}", kept.first().message)
    }

    // REQ-SYS-052
    @Test fun entryLengthIsCappedAndAlwaysFitsTheByteCap() {
        val config = LocalLogConfig(maxBytes = LocalLogConfig.LINE_OVERHEAD + 200, maxEntryChars = 200)
        val log = log(config)
        log.recordCrash(RuntimeException(), attributed = true)
        log.recordFreeze(Long.MAX_VALUE)
        assertTrue(log.entries().all { it.message.length <= 200 })
        assertEquals(log.entries(), log().entries())
        assertTrue(file.length() <= config.maxBytes)
        assertTrue(log.entries().isNotEmpty())
    }

    // REQ-SYS-052
    @Test fun configRejectsCapsThatCannotHoldOneEntry() {
        val bad = runCatching { LocalLogConfig(maxBytes = 100, maxEntryChars = 100) }
        assertTrue(bad.exceptionOrNull() is IllegalArgumentException)
    }

    // REQ-SYS-052
    @Test fun anOversizedFileIsCutToTheCapOnLoad() {
        val big = log(LocalLogConfig(maxBytes = 100_000, maxEntries = 10_000))
        repeat(300) { big.recordFreeze(it.toLong()) }
        val small = LocalLogConfig(maxBytes = 500, maxEntries = 10_000, maxEntryChars = 200)
        val loaded = log(small)
        assertTrue(file.length() <= small.maxBytes)
        assertEquals("stalledMs=299", loaded.entries().last().message)
        assertTrue(loaded.entries().size < 300)
    }

    // REQ-SYS-052
    @Test fun malformedAndNonAsciiLinesAreDroppedOnLoad() {
        file.writeText(
            "garbage\n" +
                "1\tFREEZE\tstalledMs=7000\n" +
                "x\tFREEZE\tbad stamp\n" +
                "2\tNOT_A_TYPE\tm\n" +
                "3\tFREEZE\tcaf\u00e9\n" +
                "4\tFREEZE\tstalledMs=abc\n" +
                "5\tCRASH\ttype=org.evil.Widget attributed=true frames=none\n" +
                "6\tCRASH\ttype=java.lang.Error attributed=true frames=org.evil.Widget.run:3\n" +
                "7\tAUTOSTART_REFUSAL\treason=platform_refused position=9\n" +
                "8\tSTATE_FALLBACK\tfile=/sdcard/x used=bak\n" +
                "9\tSTART_PATH\tstart path=boot fresh=true boot=true gapMs=12 thresholdMs=1 extra=com.other.app\n",
            Charsets.UTF_8,
        )
        val log = log()
        assertEquals(listOf(LogEntry(1, LogEntryType.FREEZE, "stalledMs=7000")), log.entries())
        assertEquals("1\tFREEZE\tstalledMs=7000\n", file.readText())
    }

    // REQ-SYS-052, REQ-SYS-222
    @Test fun exportWritesAllEntriesOnlyWhenCalledAndLeavesTheStreamOpen() {
        val log = log()
        log.recordFreeze(5_100)
        log.recordAutostartRefusal(AutostartRefusalReason.START_PATH_NOT_ELIGIBLE)
        val out = object : ByteArrayOutputStream() {
            var closed = false
            override fun close() {
                closed = true
            }
        }
        assertEquals(0, out.size())
        assertEquals(2, log.export(out))
        assertFalse(out.closed)
        assertEquals(
            "furgo launcher local log v1\nentries=2\n" +
                "1700000000000\tFREEZE\tstalledMs=5100\n" +
                "1700000000000\tAUTOSTART_REFUSAL\treason=start_path_not_eligible\n",
            out.toString(Charsets.US_ASCII.name()),
        )
    }

    // REQ-SYS-052, REQ-SYS-222
    @Test fun exportErrorReachesTheCallerAndLeavesTheLogIntact() {
        val log = log()
        log.recordFreeze(5_100)
        val broken = object : OutputStream() {
            override fun write(b: Int) = throw IOException("full")
        }
        val failed = runCatching { log.export(broken) }
        assertTrue(failed.exceptionOrNull() is IOException)
        assertEquals(1, log.entries().size)
    }

    // REQ-SYS-052
    @Test fun aFileThatCannotBeWrittenDoesNotThrowAndTheEntryStaysInMemory() {
        val blocker = folder.newFile("blocked")
        val log = LocalLog(File(blocker, "diag.log"), clock)
        log.recordFreeze(5_100)
        assertEquals(1, log.entries().size)
    }

    // REQ-SYS-052
    @Test fun aFailedWriteIsRepairedByTheNextRecord() {
        val dir = File(folder.root, "later")
        val log = LocalLog(File(dir, "diag.log"), clock)
        log.recordFreeze(1)
        dir.mkdirs()
        log.recordFreeze(2)
        assertEquals(
            "1700000000000\tFREEZE\tstalledMs=1\n1700000000000\tFREEZE\tstalledMs=2\n",
            File(dir, "diag.log").readText(),
        )
    }

    // REQ-SYS-221, REQ-SYS-052
    @Test fun crashEntryHasNeitherTheExceptionMessageNorOtherAppsClassNames() {
        val secrets = "VIN WVWZZZ1JZXW000001 lat=41.38879 lon=2.15899 user@example.com +34 600 123 456"
        val error = IllegalArgumentException(secrets, RuntimeException(secrets))
        error.stackTrace = arrayOf(
            StackTraceElement("org.thirdparty.widget.Evil", "draw", "Evil.kt", 10),
            StackTraceElement("com.furgo.launcher.core.system.Boot", "start", "Boot.kt", 42),
            StackTraceElement("java.lang.Thread", "run", "Thread.java", -2),
        )
        val log = log()
        log.recordCrash(error, attributed = true)
        val text = exported(log)
        for (secret in listOf("WVWZZZ", "41.38", "2.15", "example.com", "600", "thirdparty", "Evil")) {
            assertFalse("leaked $secret", text.contains(secret))
        }
        assertEquals(
            "type=java.lang.IllegalArgumentException attributed=true " +
                "frames=com.furgo.launcher.core.system.Boot.start:42 java.lang.Thread.run:0",
            log.entries().single().message,
        )
    }

    // REQ-SYS-221, REQ-SYS-052
    @Test fun anExceptionClassOfAnotherAppIsLoggedAsOther() {
        assertEquals("other", LogMessages.typeName("org.thirdparty.widget.EvilException"))
        assertEquals("other", LogMessages.typeName("comfurgo.launcher.X"))
        assertEquals("other", LogMessages.typeName("com.furgo.launcherx.X"))
        assertEquals("other", LogMessages.typeName("java.lang.Bad Name"))
        assertEquals("java.io.IOException", LogMessages.typeName("java.io.IOException"))
        assertEquals("com.furgo.launcher.core.Oops", LogMessages.typeName("com.furgo.launcher.core.Oops"))
    }

    // REQ-SYS-221, REQ-SYS-052
    @Test fun stateFallbackNamesComeFromTheClosedAdr0011Set() {
        assertEquals(
            listOf("layout", "settings", "widgets", "plugin-grants", "media-last", "autostart", "recovery"),
            StateFileType.entries.map { it.logName },
        )
        val log = log()
        log.recordStateFallback(StateFileType.PLUGIN_GRANTS, StateFallbackSource.DEFAULTS)
        assertEquals("file=plugin-grants used=defaults", log.entries().single().message)
        assertEquals(log.entries(), log().entries())
    }

    // REQ-SYS-021, REQ-SYS-052
    @Test fun platformRefusedEntryCarriesAPositionNotAPackageName() {
        val log = log()
        log.recordAutostartRefusal(AutostartRefusalReason.PLATFORM_REFUSED, 2)
        log.recordAutostartRefusal(AutostartRefusalReason.PLATFORM_REFUSED, 5)
        log.recordAutostartRefusal(AutostartRefusalReason.PLATFORM_REFUSED, -1)
        log.recordAutostartRefusal(AutostartRefusalReason.PLATFORM_REFUSED)
        log.recordAutostartRefusal(AutostartRefusalReason.SAFE_MODE)
        assertEquals(
            listOf(
                "reason=platform_refused position=2", "reason=platform_refused", "reason=platform_refused",
                "reason=platform_refused", "reason=safe_mode",
            ),
            log.entries().map { it.message },
        )
        assertEquals(log.entries(), log().entries())
    }

    // REQ-SYS-052
    @Test fun aTornLastLineIsDroppedAndTheFileIsRepairedOnLoad() {
        file.writeText("1\tFREEZE\tstalledMs=7000\n2\tFREEZE\tstalledMs=51")
        val log = log()
        assertEquals(listOf(LogEntry(1, LogEntryType.FREEZE, "stalledMs=7000")), log.entries())
        assertEquals("1\tFREEZE\tstalledMs=7000\n", file.readText())
        log.recordFreeze(5_100)
        assertEquals(serialized(log), file.readText())
        assertEquals(log.entries(), log().entries())
        assertEquals(listOf("stalledMs=7000", "stalledMs=5100"), log().entries().map { it.message })
    }

    // REQ-SYS-052
    @Test fun aFileWithOnlyATornLineLoadsEmpty() {
        file.writeText("1\tFREEZE\tstalledMs=5")
        assertTrue(log().entries().isEmpty())
        assertEquals("", file.readText())
    }

    // REQ-SYS-052
    @Test fun aHugeFileWithoutNewlinesCostsABoundedReadAndLoadsEmpty() {
        file.writeText("x".repeat(2_000_000))
        val config = LocalLogConfig()
        val log = log(config)
        assertTrue(log.entries().isEmpty())
        assertTrue(file.length() <= config.maxBytes)
    }

    // REQ-SYS-052
    @Test fun loadAppliesSmallerEntryAndLengthCapsThanTheFileWasWrittenWith() {
        val first = log()
        repeat(10) { first.recordFreeze(it.toLong()) }
        val error = RuntimeException()
        error.stackTrace = Array(8) { StackTraceElement("com.furgo.launcher.core.Deep$it", "call", "Deep.kt", it) }
        first.recordCrash(error, attributed = false)
        assertTrue(first.entries().last().message.length > 200)
        val small = LocalLogConfig(maxEntries = 4, maxEntryChars = 200)
        val loaded = log(small)
        assertTrue(loaded.entries().none { it.type == LogEntryType.CRASH })
        assertTrue(loaded.entries().size in 1..4)
        assertEquals("stalledMs=9", loaded.entries().last().message)
        assertEquals(serialized(loaded), file.readText())
    }

    // REQ-SYS-052
    @Test fun afterACapTriggeredRewriteTheFileEqualsTheSerializedEntries() {
        val log = log(LocalLogConfig(maxEntries = 8))
        repeat(30) {
            log.recordFreeze(it.toLong())
            assertEquals(serialized(log), file.readText())
        }
    }

    // REQ-SYS-052
    @Test fun atTheCapMostRecordsAppendAndFullRewritesAreRare() {
        val log = log(LocalLogConfig(maxEntries = 100))
        repeat(1_000) { log.recordFreeze(it.toLong()) }
        assertTrue("rewrites ${log.rewriteCount}", log.rewriteCount in 1..60)
        assertTrue(log.entries().size in 75..100)
        assertEquals("stalledMs=999", log.entries().last().message)
        assertEquals(serialized(log), file.readText())
    }

    // REQ-SYS-052
    @Test fun aNestedCrashRecordOnTheSameThreadIsSkipped() {
        lateinit var log: LocalLog
        var calls = 0
        val reentrant = object : Clock {
            override fun monotonicNanos() = 0L
            override fun wallMillis(): Long {
                if (++calls == 1) log.recordCrash(RuntimeException(), attributed = false)
                return 5L
            }
        }
        log = LocalLog(file, reentrant)
        log.recordCrash(IllegalStateException(), attributed = true)
        assertEquals(1, log.entries().size)
        log.recordCrash(IllegalStateException(), attributed = true)
        assertEquals(2, log.entries().size)
    }

    // REQ-SYS-052
    @Test fun defaultCapsArePinned() {
        val c = LocalLogConfig()
        assertEquals(64 * 1024, c.maxBytes)
        assertEquals(500, c.maxEntries)
        assertEquals(400, c.maxEntryChars)
    }

    private fun serialized(log: LocalLog) =
        log.entries().joinToString("") { "${it.wallMillis}\t${it.type.name}\t${it.message}\n" }

    // REQ-SYS-221, REQ-SYS-052
    @Test fun noRecordedEntryCarriesControlOrNonAsciiCharacters() {
        val log = log()
        log.recordFreeze(-5)
        log.recordCrash(RuntimeException("line\nbreak\ttab é"), attributed = false)
        assertEquals("stalledMs=0", log.entries().first().message)
        assertTrue(file.readText(Charsets.US_ASCII).lines().dropLast(1).all { it.count { c -> c == '\t' } == 2 })
        assertTrue(log.entries().all { e -> e.message.all { it in ' '..'~' } })
    }

    // REQ-SYS-052
    @Test fun aLongStackIsBoundedByFramesAndEntryLength() {
        val error = RuntimeException()
        error.stackTrace = Array(500) { StackTraceElement("com.furgo.launcher.core.Deep$it", "call", "Deep.kt", it) }
        val log = log()
        log.recordCrash(error, attributed = false)
        val message = log.entries().single().message
        assertTrue(message.length <= LocalLogConfig().maxEntryChars)
        assertEquals(8, message.substringAfter("frames=").split(' ').size)
        assertEquals(log.entries(), log().entries())
    }
}
