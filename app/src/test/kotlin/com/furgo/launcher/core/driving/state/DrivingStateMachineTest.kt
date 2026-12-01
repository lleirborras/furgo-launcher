package com.furgo.launcher.core.driving.state

import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.driving.state.DrivingState.MOVING
import com.furgo.launcher.core.driving.state.DrivingState.PARKED
import com.furgo.launcher.core.driving.state.DrivingState.STOPPED
import com.furgo.launcher.core.driving.state.DrivingState.UNKNOWN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tags: REQ-SYS-120, REQ-SYS-121, REQ-SYS-122. */
class DrivingStateMachineTest {
    private val clock = FakeClock()
    private val config = DrivingStateConfig(movingThresholdKmh = 5.0, holdMillis = 5_000, inputTimeoutMillis = 10_000)

    private fun machine(policy: UnknownPolicy = UnknownPolicy.AS_MOVING, cfg: DrivingStateConfig = config) =
        DrivingStateMachine(clock, policy, cfg)

    /** Reports a speed, waits the hold time and reports it again, so that a low reading settles. */
    private fun DrivingStateMachine.settleSpeed(kmh: Double) {
        updateSpeed(kmh)
        clock.advanceMillis(config.holdMillis)
        updateSpeed(kmh)
    }

    /** Reports [kmh] once a second for [seconds] seconds and returns the state seen after each report. */
    private fun DrivingStateMachine.feed(seconds: Int, kmh: (Int) -> Double): List<DrivingState> =
        (0 until seconds).map { i ->
            updateSpeed(kmh(i))
            state().also { clock.advanceMillis(1_000) }
        }

    private fun List<DrivingState>.changes() = zipWithNext().count { (a, b) -> a != b }

    // REQ-SYS-120
    @Test
    fun noInputIsUnknown() {
        assertEquals(UNKNOWN, machine().state())
    }

    // REQ-SYS-120
    @Test
    fun speedAboveThresholdIsMovingAtOnce() {
        val m = machine()
        m.updateSpeed(50.0)
        assertEquals(MOVING, m.state())
    }

    // REQ-SYS-120: "at or above" the threshold
    @Test
    fun speedExactlyAtThresholdIsMoving() {
        val m = machine()
        m.updateSpeed(5.0)
        assertEquals(MOVING, m.state())
        val n = machine()
        n.updateSpeed(4.99)
        assertFalse(n.state() == MOVING)
    }

    // REQ-SYS-120
    @Test
    fun zeroSpeedWithGearNotParkIsStopped() {
        val m = machine()
        m.updateGearPark(false)
        m.settleSpeed(0.0)
        assertEquals(STOPPED, m.state())
    }

    // REQ-SYS-120: the first low reading is not trusted before the hold time, and time alone never commits
    @Test
    fun firstLowSpeedReadingIsUnknownUntilAHeldSampleArrives() {
        val m = machine()
        m.updateSpeed(0.0)
        assertEquals(UNKNOWN, m.state())
        clock.advanceMillis(4_999)
        m.updateSpeed(0.0)
        assertEquals(UNKNOWN, m.state())
        clock.advanceMillis(1)
        assertEquals(UNKNOWN, m.state())
        m.updateSpeed(0.0)
        assertEquals(STOPPED, m.state())
    }

    // REQ-SYS-120
    @Test
    fun gearParkWithLowSpeedIsParked() {
        val m = machine()
        m.updateGearPark(true)
        m.settleSpeed(0.0)
        assertEquals(PARKED, m.state())
    }

    // REQ-SYS-120: no UNKNOWN flicker on the first speed sample while parked
    @Test
    fun gearParkFirstSpeedSampleIsParkedNotUnknown() {
        val m = machine()
        m.updateGearPark(true)
        m.updateSpeed(0.0)
        assertEquals(PARKED, m.state())
    }

    // REQ-SYS-120
    @Test
    fun speedBeatsGearPark() {
        val m = machine()
        m.updateGearPark(true)
        m.settleSpeed(0.0)
        assertEquals(PARKED, m.state())
        m.updateSpeed(60.0)
        assertEquals(MOVING, m.state())
    }

    // Security: gear PARK must not give PARKED while a Moving change waits out its hold
    @Test
    fun gearParkNeverParkedWhileMovingChangePending() {
        val m = machine()
        m.updateGearPark(true)
        m.settleSpeed(0.0)
        m.updateSpeed(6.0)
        assertEquals(STOPPED, m.state())
        clock.advanceMillis(500)
        m.updateSpeed(6.0)
        assertEquals(STOPPED, m.state())
    }

    // Security: jitter keeps resetting the pending change; never PARKED once speed is moving-class
    @Test
    fun gearParkJitterNeverParked() {
        val m = machine()
        m.updateGearPark(true)
        m.settleSpeed(0.0)
        val seen = m.feed(12) { if (it % 2 == 0) 6.0 else 4.0 }
        assertFalse(seen.contains(PARKED))
        assertEquals(MOVING, seen.last())
    }

    // Security: gear PARK reported at a speed over the parked limit is not PARKED
    @Test
    fun gearParkAtSpeedOverLimitIsNotParked() {
        val m = machine()
        m.updateGearPark(true)
        m.settleSpeed(0.0)
        m.updateSpeed(9.0)
        assertFalse(m.state() == PARKED)
    }

    // REQ-SYS-120
    @Test
    fun gearKnownNotParkWithoutSpeedIsUnknown() {
        val m = machine()
        m.updateGearPark(false)
        assertEquals(UNKNOWN, m.state())
    }

    // REQ-SYS-120: gear or brake alone without speed is not enough; both together are
    @Test
    fun parkWithoutSpeedNeedsBrakeConfirmed() {
        val a = machine()
        a.updateGearPark(true)
        assertEquals(UNKNOWN, a.state())
        val b = machine()
        b.updateParkBrake(true)
        assertEquals(UNKNOWN, b.state())
        val c = machine()
        c.updateGearPark(true)
        c.updateParkBrake(true)
        assertEquals(PARKED, c.state())
    }

    // REQ-SYS-120: park brake set and speed under 8 km/h when both inputs exist
    @Test
    fun parkBrakeAndLowSpeedIsParked() {
        val m = machine()
        m.updateGearPark(false)
        m.updateParkBrake(true)
        m.settleSpeed(0.0)
        assertEquals(PARKED, m.state())
    }

    // REQ-SYS-120
    @Test
    fun parkBrakeWithGearAbsentIsParked() {
        val m = machine()
        m.updateParkBrake(true)
        m.settleSpeed(0.0)
        assertEquals(PARKED, m.state())
    }

    // REQ-SYS-120
    @Test
    fun parkBrakeReleasedIsStopped() {
        val m = machine()
        m.updateParkBrake(false)
        m.settleSpeed(0.0)
        assertEquals(STOPPED, m.state())
    }

    // REQ-SYS-120: the limit is "under 8 km/h"; 8.0 itself is not Parked
    @Test
    fun parkBrakeNeedsSpeedUnderEight() {
        val m = machine(cfg = config.copy(movingThresholdKmh = 9.0))
        m.updateParkBrake(true)
        m.settleSpeed(7.99)
        assertEquals(PARKED, m.state())
        m.updateSpeed(8.0)
        assertEquals(STOPPED, m.state())
    }

    // REQ-SYS-120
    @Test
    fun movingBeatsParkBrake() {
        val m = machine()
        m.updateParkBrake(true)
        m.updateSpeed(40.0)
        assertEquals(MOVING, m.state())
    }

    // REQ-SYS-121: a park brake not refreshed within the timeout no longer counts
    @Test
    fun staleParkBrakeDoesNotGiveParked() {
        val m = machine()
        m.updateParkBrake(true)
        m.settleSpeed(0.0)
        assertEquals(PARKED, m.state())
        repeat(5) {
            clock.advanceMillis(2_500)
            m.updateSpeed(0.0)
        }
        assertEquals(STOPPED, m.state())
    }

    // REQ-SYS-120, REQ-SYS-121: one absent sample does not drop MOVING; the timeout does
    @Test
    fun absentSpeedKeepsMovingUntilTimeout() {
        val m = machine()
        m.updateSpeed(50.0)
        m.updateSpeed(null)
        assertEquals(MOVING, m.state())
        clock.advanceMillis(10_000)
        assertEquals(MOVING, m.state())
        clock.advanceMillis(1)
        assertEquals(UNKNOWN, m.state())
    }

    // REQ-SYS-120: absent is never zero; outside MOVING it gives UNKNOWN at once
    @Test
    fun absentSpeedWhileStoppedIsUnknown() {
        val m = machine()
        m.settleSpeed(0.0)
        assertEquals(STOPPED, m.state())
        m.updateSpeed(null)
        assertEquals(UNKNOWN, m.state())
    }

    // REQ-SYS-120
    @Test
    fun invalidSpeedCountsAsAbsent() {
        for (bad in listOf(Double.NaN, -1.0, Double.POSITIVE_INFINITY)) {
            val m = machine()
            m.updateSpeed(50.0)
            m.updateSpeed(bad)
            assertEquals(MOVING, m.state())
            val n = machine()
            n.settleSpeed(0.0)
            n.updateSpeed(bad)
            assertEquals(UNKNOWN, n.state())
        }
    }

    // REQ-SYS-121
    @Test
    fun noInputForLongerThanTimeoutIsUnknown() {
        val m = machine()
        m.updateSpeed(50.0)
        clock.advanceMillis(10_000)
        assertEquals(MOVING, m.state())
        clock.advanceMillis(1)
        assertEquals(UNKNOWN, m.state())
    }

    // REQ-SYS-121: stale gear-park and brake flags do not keep Parked
    @Test
    fun staleParkFlagsExpire() {
        val m = machine()
        m.updateGearPark(true)
        m.updateParkBrake(true)
        clock.advanceMillis(10_001)
        assertEquals(UNKNOWN, m.state())
    }

    // REQ-SYS-121: a stale speed does not keep Stopped
    @Test
    fun staleSpeedFallsBackToUnknownNotStopped() {
        val m = machine()
        m.updateGearPark(false)
        m.settleSpeed(0.0)
        clock.advanceMillis(10_001)
        assertEquals(UNKNOWN, m.state())
    }

    // REQ-SYS-121: after a loss the old committed state is gone
    @Test
    fun afterLossFirstLowReadingWaitsAgain() {
        val m = machine()
        m.settleSpeed(0.0)
        clock.advanceMillis(10_001)
        assertEquals(UNKNOWN, m.state())
        m.updateSpeed(0.0)
        assertEquals(UNKNOWN, m.state())
    }

    // REQ-SYS-122: MOVING, one low sample, then silence is never STOPPED or PARKED
    @Test
    fun glitchThenSilenceNeverStoppedOrParked() {
        val m = machine()
        m.updateGearPark(true)
        m.updateParkBrake(true)
        m.updateSpeed(50.0)
        clock.advanceMillis(1_000)
        m.updateSpeed(0.0)
        repeat(10) {
            clock.advanceMillis(1_000)
            assertEquals(MOVING, m.state())
        }
        clock.advanceMillis(1)
        assertEquals(UNKNOWN, m.state())
    }

    // REQ-SYS-121
    @Test
    fun unknownPolicyAsMovingMapsToMoving() {
        val m = machine(UnknownPolicy.AS_MOVING)
        assertEquals(UNKNOWN, m.state())
        assertEquals(MOVING, m.restrictionState())
    }

    // REQ-SYS-121
    @Test
    fun unknownPolicyAsParkedMapsToParked() {
        val m = machine(UnknownPolicy.AS_PARKED)
        assertEquals(UNKNOWN, m.state())
        assertEquals(PARKED, m.restrictionState())
    }

    // REQ-SYS-121: known states pass through under both policies
    @Test
    fun policyDoesNotChangeKnownStates() {
        for (policy in UnknownPolicy.values()) {
            for (s in listOf(PARKED, STOPPED, MOVING)) {
                assertEquals(s, DrivingStateMachine.restrictionState(s, policy))
            }
        }
    }

    // REQ-SYS-121: interim default pending T-023, the restricted one
    @Test
    fun defaultPolicyIsRestricted() {
        assertEquals(MOVING, DrivingStateMachine(clock).restrictionState())
    }

    // REQ-SYS-122: jitter around the threshold while stopped changes state at most once
    @Test
    fun oscillationWhileStoppedChangesAtMostOnce() {
        val m = machine()
        m.settleSpeed(0.0)
        val seen = m.feed(20) { if (it % 2 == 0) 6.0 else 4.0 }
        assertTrue(seen.changes() <= 1)
    }

    // REQ-SYS-122: jitter while moving never reaches STOPPED
    @Test
    fun oscillationWhileMovingNeverChangesState() {
        val m = machine()
        m.updateSpeed(50.0)
        val seen = m.feed(20) { if (it % 2 == 0) 4.0 else 6.0 }
        assertEquals(setOf(MOVING), seen.toSet())
    }

    // Security: jitter must not hold STOPPED while the vehicle is moving
    @Test
    fun jitterDoesNotHoldStoppedWhileMoving() {
        val m = machine()
        m.settleSpeed(0.0)
        val seen = m.feed(12) { if (it % 3 == 2) 4.0 else 6.0 }
        assertEquals(MOVING, seen.last())
        assertTrue(seen.changes() <= 1)
    }

    // REQ-SYS-122: speed at twice the threshold is MOVING at once
    @Test
    fun fastSpeedCommitsMovingAtOnce() {
        val m = machine()
        m.settleSpeed(0.0)
        m.updateSpeed(10.0)
        assertEquals(MOVING, m.state())
    }

    // REQ-SYS-122: a sample just above the threshold waits the short hold (1 s)
    @Test
    fun slowRiseCommitsAfterShortHold() {
        val m = machine()
        m.settleSpeed(0.0)
        m.updateSpeed(6.0)
        assertEquals(STOPPED, m.state())
        clock.advanceMillis(999)
        m.updateSpeed(6.0)
        assertEquals(STOPPED, m.state())
        clock.advanceMillis(1)
        m.updateSpeed(6.0)
        assertEquals(MOVING, m.state())
    }

    // REQ-SYS-122: a low dip shorter than the hold does not cancel a pending MOVING
    @Test
    fun shortLowDipKeepsPendingMoving() {
        val m = machine()
        m.settleSpeed(0.0)
        m.updateSpeed(6.0)
        clock.advanceMillis(500)
        m.updateSpeed(4.0)
        clock.advanceMillis(600)
        m.updateSpeed(6.0)
        assertEquals(MOVING, m.state())
    }

    // REQ-SYS-122: low samples sustained for the full hold cancel the pending MOVING
    @Test
    fun sustainedLowCancelsPendingMoving() {
        val m = machine()
        m.settleSpeed(0.0)
        m.updateSpeed(6.0)
        m.updateSpeed(4.0)
        clock.advanceMillis(5_000)
        m.updateSpeed(4.0)
        clock.advanceMillis(2_000)
        m.updateSpeed(6.0)
        assertEquals(STOPPED, m.state())
    }

    // REQ-SYS-122: a stop at a light shorter than the hold keeps MOVING; time alone never commits
    @Test
    fun movingToStoppedNeedsHeldSample() {
        val m = machine()
        m.updateSpeed(50.0)
        m.updateSpeed(0.0)
        clock.advanceMillis(4_999)
        m.updateSpeed(0.0)
        assertEquals(MOVING, m.state())
        clock.advanceMillis(1)
        assertEquals(MOVING, m.state())
        m.updateSpeed(0.0)
        assertEquals(STOPPED, m.state())
    }

    // REQ-SYS-122: a high sample during the stop hold restarts it
    @Test
    fun highSampleRestartsStopHold() {
        val m = machine()
        m.updateSpeed(50.0)
        m.updateSpeed(0.0)
        clock.advanceMillis(3_000)
        m.updateSpeed(6.0)
        clock.advanceMillis(3_000)
        m.updateSpeed(0.0)
        assertEquals(MOVING, m.state())
    }

    // REQ-SYS-122
    @Test
    fun zeroHoldSwitchesAtOnce() {
        val m = machine(cfg = config.copy(holdMillis = 0))
        m.updateSpeed(0.0)
        assertEquals(STOPPED, m.state())
        m.updateSpeed(30.0)
        assertEquals(MOVING, m.state())
    }

    // REQ-SYS-122: the hold uses the monotonic clock, not the wall clock
    @Test
    fun wallClockJumpDoesNotMoveHold() {
        val m = machine()
        m.updateSpeed(50.0)
        m.updateSpeed(0.0)
        clock.jumpWallMillis(3_600_000)
        m.updateSpeed(0.0)
        assertEquals(MOVING, m.state())
    }

    @Test
    fun configValidation() {
        assertThrows(IllegalArgumentException::class.java) { DrivingStateConfig(movingThresholdKmh = Double.NaN) }
        assertThrows(IllegalArgumentException::class.java) {
            DrivingStateConfig(movingThresholdKmh = Double.POSITIVE_INFINITY)
        }
        assertThrows(IllegalArgumentException::class.java) { DrivingStateConfig(parkedMaxSpeedKmh = Double.NaN) }
        assertThrows(IllegalArgumentException::class.java) { DrivingStateConfig(holdMillis = 60_001) }
        assertThrows(IllegalArgumentException::class.java) { DrivingStateConfig(holdMillis = -1) }
        assertThrows(IllegalArgumentException::class.java) { DrivingStateConfig(inputTimeoutMillis = 600_001) }
        assertThrows(IllegalArgumentException::class.java) {
            DrivingStateConfig(holdMillis = 10_000, inputTimeoutMillis = 10_000)
        }
        DrivingStateConfig(holdMillis = 60_000, inputTimeoutMillis = 600_000)
    }
}
