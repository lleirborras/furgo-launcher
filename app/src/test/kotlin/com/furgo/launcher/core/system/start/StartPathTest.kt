package com.furgo.launcher.core.system.start

import com.furgo.launcher.core.common.FakeClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeSource(
    var fresh: Boolean = true,
    var boot: Boolean = false,
    var lastVisible: Long? = null,
) : StartSignalSource {
    override fun isFreshProcess() = fresh
    override fun bootSeen() = boot
    override fun lastVisibleMonotonicNanos() = lastVisible
}

class StartPathTest {
    private val threshold = 60_000L
    private val clock = FakeClock(monotonicNanos = 1_000_000_000_000L)
    private val source = FakeSource()
    private val classifier = StartPathClassifier(source, clock, threshold)

    private fun nanosAgo(millis: Long) = clock.monotonicNanos() - millis * 1_000_000L

    // REQ-SYS-002
    @Test fun freshProcessWithBootSeenIsBoot() {
        source.boot = true
        source.lastVisible = nanosAgo(5)
        assertEquals(StartPath.BOOT, classifier.classify().path)
    }

    // REQ-SYS-002
    @Test fun freshProcessWithoutBootAndGapAboveThresholdIsWake() {
        source.lastVisible = nanosAgo(threshold + 1)
        assertEquals(StartPath.WAKE, classifier.classify().path)
    }

    // REQ-SYS-002
    @Test fun freshProcessWithoutBootAndGapBelowThresholdIsProcessRestart() {
        source.lastVisible = nanosAgo(threshold - 1)
        assertEquals(StartPath.PROCESS_RESTART, classifier.classify().path)
    }

    // REQ-SYS-002
    @Test fun gapExactlyAtThresholdIsNotAbove() {
        source.lastVisible = nanosAgo(threshold)
        assertEquals(StartPath.PROCESS_RESTART, classifier.classify().path)
    }

    // REQ-SYS-002
    @Test fun existingProcessIsResumeWhateverElse() {
        source.fresh = false
        source.boot = true
        source.lastVisible = nanosAgo(threshold * 10)
        assertEquals(StartPath.RESUME, classifier.classify().path)
    }

    // REQ-SYS-002
    @Test fun bootWinsOverLongGap() {
        source.boot = true
        source.lastVisible = nanosAgo(threshold * 10)
        assertEquals(StartPath.BOOT, classifier.classify().path)
    }

    // REQ-SYS-002
    @Test fun unknownGapWithoutBootIsProcessRestart() {
        source.lastVisible = null
        val c = classifier.classify()
        assertEquals(StartPath.PROCESS_RESTART, c.path)
        assertNull(c.inputs.gapMillis)
    }

    // REQ-SYS-002
    @Test fun stampAheadOfClockAfterRebootGivesUnknownGap() {
        source.lastVisible = clock.monotonicNanos() + 5_000_000_000L
        val c = classifier.classify()
        assertNull(c.inputs.gapMillis)
        assertEquals(StartPath.PROCESS_RESTART, c.path)
    }

    // REQ-SYS-002
    @Test fun gapFollowsTheFakeClock() {
        source.lastVisible = clock.monotonicNanos()
        assertEquals(StartPath.PROCESS_RESTART, classifier.classify().path)
        clock.advanceMillis(threshold + 1)
        assertEquals(StartPath.WAKE, classifier.classify().path)
    }

    // REQ-SYS-020
    @Test fun onlyBootAndWakeAreAutostartEligible() {
        val eligible = StartPath.values().associateWith {
            StartClassification(it, StartInputs(true, false, 0L, threshold)).autostartEligible
        }
        assertEquals(
            mapOf(
                StartPath.BOOT to true,
                StartPath.WAKE to true,
                StartPath.PROCESS_RESTART to false,
                StartPath.RESUME to false,
            ),
            eligible,
        )
    }

    // REQ-SYS-020
    @Test fun classifiedPathsFollowEligibility() {
        source.fresh = false
        assertFalse(classifier.classify().autostartEligible)
        source.fresh = true
        source.lastVisible = nanosAgo(1)
        assertFalse(classifier.classify().autostartEligible)
        source.lastVisible = nanosAgo(threshold + 1)
        assertTrue(classifier.classify().autostartEligible)
        source.boot = true
        assertTrue(classifier.classify().autostartEligible)
    }

    // REQ-SYS-052
    @Test fun classificationExposesInputsAndLogLine() {
        source.lastVisible = nanosAgo(90_000)
        val c = classifier.classify()
        assertEquals(
            StartInputs(freshProcess = true, bootSeen = false, gapMillis = 90_000L, thresholdMillis = threshold),
            c.inputs,
        )
        assertEquals("start path=wake fresh=true boot=false gapMs=90000 thresholdMs=60000", c.toLogLine())
    }

    // REQ-SYS-052
    @Test fun logLineShowsUnknownGap() {
        assertEquals(
            "start path=process_restart fresh=true boot=false gapMs=unknown thresholdMs=60000",
            classifier.classify().toLogLine(),
        )
    }

    // REQ-SYS-002
    @Test fun defaultThresholdIsTheNamedProposal() {
        val c = StartPathClassifier(source, clock).classify()
        assertEquals(WAKE_GAP_THRESHOLD_PROPOSAL_MILLIS, c.inputs.thresholdMillis)
    }

    // REQ-SYS-002
    @Test fun extremeAndNegativeStampsGiveUnknownGap() {
        for (stamp in listOf(Long.MIN_VALUE, Long.MAX_VALUE, -1L, -5_000_000_000L)) {
            source.lastVisible = stamp
            val c = classifier.classify()
            assertNull("stamp $stamp", c.inputs.gapMillis)
            assertEquals(StartPath.PROCESS_RESTART, c.path)
        }
    }

    // REQ-SYS-002
    @Test fun bootSeenWithUnknownGapIsBoot() {
        source.boot = true
        source.lastVisible = null
        assertEquals(StartPath.BOOT, classifier.classify().path)
    }

    // REQ-SYS-052
    @Test fun inputsRejectInvalidValuesSoDirectCallsAreSafe() {
        assertThrows { StartInputs(true, false, -1L, threshold) }
        assertThrows { StartInputs(true, false, 0L, -1L) }
        assertEquals(StartPath.WAKE, classifyStart(StartInputs(true, false, threshold + 1, threshold)).path)
    }

    private fun assertThrows(block: () -> Unit) {
        try {
            block()
        } catch (e: IllegalArgumentException) {
            return
        }
        org.junit.Assert.fail("expected IllegalArgumentException")
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeThresholdIsRejected() {
        StartPathClassifier(source, clock, -1L)
    }
}
