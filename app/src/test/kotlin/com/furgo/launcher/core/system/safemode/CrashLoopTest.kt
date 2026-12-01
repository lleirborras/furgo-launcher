package com.furgo.launcher.core.system.safemode

import com.furgo.launcher.core.common.FakeClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeStore(var state: CrashLoopState = CrashLoopState()) : CrashLoopStore {
    override fun load() = state
    override fun save(state: CrashLoopState) {
        this.state = state
    }
}

class CrashLoopTest {
    private val clock = FakeClock(monotonicNanos = 1_000_000_000_000L)
    private val store = FakeStore()
    private val config = CrashLoopConfig(maxCrashes = 3, windowMillis = 60_000L)
    private val detector = CrashLoopDetector(store, clock, config)

    /** Start, then crash [afterMillis] later. Returns the decision for that start. */
    private fun startAndCrash(afterMillis: Long, component: String? = null): SafeModeDecision {
        val decision = detector.onStart()
        clock.advanceMillis(afterMillis)
        detector.recordCrash(component)
        return decision
    }

    // REQ-SYS-050
    @Test fun defaultsAreThreeCrashesInSixtySeconds() {
        val c = CrashLoopConfig()
        assertEquals(3, c.maxCrashes)
        assertEquals(60_000L, c.windowMillis)
    }

    // REQ-SYS-050
    @Test fun nCrashesWithinWindowTriggerSafeModeOnNextStart() {
        repeat(3) { assertEquals(SafeModeDecision.Normal, startAndCrash(5_000)) }
        assertEquals(SafeModeDecision.SuspendAll, detector.onStart())
    }

    // REQ-SYS-050
    @Test fun oneCrashFewerThanNStaysNormal() {
        repeat(2) { startAndCrash(5_000) }
        assertEquals(SafeModeDecision.Normal, detector.onStart())
    }

    // REQ-SYS-050
    @Test fun crashAtExactlyWindowCounts() {
        repeat(2) { startAndCrash(5_000) }
        startAndCrash(60_000)
        assertTrue(detector.onStart().isSafeMode)
    }

    // REQ-SYS-050
    @Test fun crashOneMillisecondPastWindowDoesNotCount() {
        repeat(2) { startAndCrash(5_000) }
        startAndCrash(60_001)
        assertFalse(detector.onStart().isSafeMode)
    }

    // REQ-SYS-050
    @Test fun crashesSpreadBeyondWindowNeverTrigger() {
        repeat(10) { assertEquals(SafeModeDecision.Normal, startAndCrash(90_000)) }
        assertEquals(SafeModeDecision.Normal, detector.onStart())
    }

    // REQ-SYS-050
    @Test fun lateCrashResetsTheCount() {
        repeat(2) { startAndCrash(5_000) }
        startAndCrash(120_000)
        startAndCrash(5_000)
        assertEquals(SafeModeDecision.Normal, detector.onStart())
    }

    // REQ-SYS-050
    @Test fun stableRunPastWindowResetsTheCount() {
        repeat(2) { startAndCrash(5_000) }
        detector.onStart()
        clock.advanceMillis(30_000)
        assertFalse(detector.checkStable())
        assertEquals(2, store.state.crashes.size)
        clock.advanceMillis(30_001)
        assertTrue(detector.checkStable())
        assertTrue(store.state.crashes.isEmpty())
        startAndCrash(5_000)
        assertEquals(SafeModeDecision.Normal, detector.onStart())
    }

    // REQ-SYS-050
    @Test fun safeModeStartConsumesTheCrashes() {
        repeat(3) { startAndCrash(1_000) }
        assertTrue(detector.onStart().isSafeMode)
        assertTrue(store.state.crashes.isEmpty())
        assertEquals(SafeModeDecision.Normal, detector.onStart())
    }

    // REQ-SYS-050
    @Test fun crashAfterRebootWithStaleStampIsNotCounted() {
        repeat(2) { startAndCrash(5_000) }
        detector.onStart()
        clock.reboot(1_000L)
        detector.recordCrash()
        assertTrue(store.state.crashes.isEmpty())
    }

    // REQ-SYS-050
    @Test fun crashBeforeAnyStartIsNotCounted() {
        detector.recordCrash("a")
        assertTrue(store.state.crashes.isEmpty())
    }

    // REQ-SYS-050
    @Test fun nAndWindowAreInjected() {
        val d = CrashLoopDetector(FakeStore(), clock, CrashLoopConfig(maxCrashes = 1, windowMillis = 1_000L))
        d.onStart()
        clock.advanceMillis(1_000)
        d.recordCrash()
        assertEquals(SafeModeDecision.SuspendAll, d.onStart())
    }

    // REQ-SYS-050
    @Test fun invalidConfigIsRejected() {
        assertTrue(runCatching { CrashLoopConfig(maxCrashes = 0) }.isFailure)
        assertTrue(runCatching { CrashLoopConfig(windowMillis = -1) }.isFailure)
    }

    // REQ-SYS-051
    @Test fun attributedCrashesSuspendOnlyThatComponent() {
        repeat(3) { startAndCrash(2_000, "plugin.bad") }
        assertEquals(SafeModeDecision.SuspendComponents(setOf("plugin.bad")), detector.onStart())
    }

    // REQ-SYS-051
    @Test fun attributionToTwoComponentsSuspendsBothOnly() {
        startAndCrash(2_000, "a")
        startAndCrash(2_000, "b")
        startAndCrash(2_000, "a")
        assertEquals(SafeModeDecision.SuspendComponents(setOf("a", "b")), detector.onStart())
    }

    // REQ-SYS-051
    @Test fun anyUnattributedCrashSuspendsEverything() {
        startAndCrash(2_000, "a")
        startAndCrash(2_000, null)
        startAndCrash(2_000, "a")
        assertEquals(SafeModeDecision.SuspendAll, detector.onStart())
    }

    // REQ-SYS-050, REQ-SYS-051
    @Test fun suspendAllNamesThirdPartyItemsAutostartAndReturnToHome() {
        assertEquals(
            setOf(
                SuspendedKind.THIRD_PARTY_ITEMS,
                SuspendedKind.AUTOSTART_CHAIN,
                SuspendedKind.RETURN_TO_HOME,
            ),
            SafeModeDecision.SuspendAll.kinds,
        )
    }

    // REQ-SYS-050: safe mode never suspends the driving-state gate or the reverse camera path.
    @Test fun suspendableKindsNeverIncludeDrivingGateOrCamera() {
        assertEquals(
            listOf("THIRD_PARTY_ITEMS", "AUTOSTART_CHAIN", "RETURN_TO_HOME"),
            SuspendedKind.entries.map { it.name },
        )
    }

    // REQ-SYS-050
    @Test fun emptyComponentSuspensionIsRejected() {
        assertTrue(runCatching { SafeModeDecision.SuspendComponents(emptySet()) }.isFailure)
    }
}
