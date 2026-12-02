package com.furgo.launcher.core.system.log

import com.furgo.launcher.core.common.FakeClock
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalLogFreezeWatchdogTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = FakeClock(monotonicNanos = 5_000_000_000L, wallMillis = 1_700_000_000_000L)
    private val reports = mutableListOf<Long>()
    private fun watchdog(threshold: Long = 5_000L) =
        FreezeWatchdog(clock, FreezeListener { reports += it }, threshold)

    // REQ-SYS-052
    @Test fun defaultThresholdIsFiveSeconds() {
        assertEquals(5_000L, FREEZE_THRESHOLD_MILLIS_PROPOSAL)
        assertEquals(5_000L, FreezeWatchdog(clock, FreezeListener { }).thresholdMillis)
    }

    // REQ-SYS-052
    @Test fun noFreezeAtOrBelowTheThreshold() {
        val dog = watchdog()
        clock.advanceMillis(5_000)
        assertNull(dog.check())
        assertTrue(reports.isEmpty())
    }

    // REQ-SYS-052
    @Test fun freezeIsReportedOnceWhenTheClockPassesTheThresholdWithoutAHeartbeat() {
        val dog = watchdog()
        clock.advanceMillis(5_001)
        assertEquals(5_001L, dog.check())
        clock.advanceMillis(10_000)
        assertNull(dog.check())
        assertEquals(listOf(5_001L), reports)
    }

    // REQ-SYS-052
    @Test fun aHeartbeatKeepsTheMainThreadAlive() {
        val dog = watchdog()
        repeat(10) {
            clock.advanceMillis(4_000)
            dog.heartbeat()
            assertNull(dog.check())
        }
        assertTrue(reports.isEmpty())
    }

    // REQ-SYS-052
    @Test fun aNewStallAfterARecoveryIsReportedAgain() {
        val dog = watchdog()
        clock.advanceMillis(6_000)
        dog.check()
        dog.heartbeat()
        clock.advanceMillis(7_000)
        assertEquals(7_000L, dog.check())
        assertEquals(listOf(6_000L, 7_000L), reports)
    }

    // REQ-SYS-052
    @Test fun theThresholdIsInjected() {
        val dog = watchdog(threshold = 8_000L)
        clock.advanceMillis(7_999)
        assertNull(dog.check())
        clock.advanceMillis(2)
        assertEquals(8_001L, dog.check())
    }

    // REQ-SYS-052
    @Test fun aClockThatRestartsDoesNotReportAFreeze() {
        val dog = watchdog()
        clock.reboot(monotonicNanos = 0L)
        assertNull(dog.check())
        assertTrue(reports.isEmpty())
    }

    // REQ-SYS-052
    @Test fun negativeThresholdIsRejected() {
        val bad = runCatching { watchdog(threshold = -1L) }
        assertTrue(bad.exceptionOrNull() is IllegalArgumentException)
    }

    // REQ-SYS-052
    @Test fun aSimulatedFreezeProducesExactlyOneLogEntry() {
        val log = LocalLog(File(folder.root, "diag.log"), clock)
        val dog = FreezeWatchdog(clock, FreezeListener(log::recordFreeze))
        clock.advanceMillis(5_200)
        dog.check()
        dog.check()
        assertEquals(listOf(LogEntry(1_700_000_005_200L, LogEntryType.FREEZE, "stalledMs=5200")), log.entries())
    }
}
