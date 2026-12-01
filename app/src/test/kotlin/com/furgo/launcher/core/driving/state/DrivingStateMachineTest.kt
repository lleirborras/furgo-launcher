package com.furgo.launcher.core.driving.state

import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.driving.state.DrivingState.MOVING
import com.furgo.launcher.core.driving.state.DrivingState.PARKED
import com.furgo.launcher.core.driving.state.DrivingState.STOPPED
import com.furgo.launcher.core.driving.state.DrivingState.UNKNOWN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Tags: REQ-SYS-120, REQ-SYS-121, REQ-SYS-122. */
class DrivingStateMachineTest {
    private val clock = FakeClock()
    private val config = DrivingStateConfig(movingThresholdKmh = 5.0, holdMillis = 5_000, inputTimeoutMillis = 10_000)

    private fun machine(policy: UnknownPolicy = UnknownPolicy.AS_MOVING, cfg: DrivingStateConfig = config) =
        DrivingStateMachine(clock, policy, cfg)

    /** Reports speed, lets the hold time pass and reports it again, so that a low reading settles. */
    private fun DrivingStateMachine.settleSpeed(kmh: Double) {
        updateSpeed(kmh)
        clock.advanceMillis(config.holdMillis)
        updateSpeed(kmh)
    }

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

    // REQ-SYS-120
    @Test
    fun zeroSpeedWithGearNotParkIsStopped() {
        val m = machine()
        m.updateGear(Gear.DRIVE)
        m.settleSpeed(0.0)
        assertEquals(STOPPED, m.state())
    }

    // REQ-SYS-120: the first low reading is not trusted before the hold time
    @Test
    fun firstLowSpeedReadingIsUnknownUntilHeld() {
        val m = machine()
        m.updateSpeed(0.0)
        assertEquals(UNKNOWN, m.state())
        clock.advanceMillis(4_999)
        assertEquals(UNKNOWN, m.state())
        clock.advanceMillis(1)
        assertEquals(STOPPED, m.state())
    }

    // REQ-SYS-120
    @Test
    fun gearParkIsParkedWithOrWithoutSpeed() {
        val m = machine()
        m.updateGear(Gear.PARK)
        assertEquals(PARKED, m.state())
        m.settleSpeed(0.0)
        assertEquals(PARKED, m.state())
    }

    // REQ-SYS-120
    @Test
    fun speedBeatsGearPark() {
        val m = machine()
        m.updateGear(Gear.PARK)
        m.updateSpeed(60.0)
        assertEquals(MOVING, m.state())
    }

    // REQ-SYS-120
    @Test
    fun gearKnownNotParkWithoutSpeedIsUnknown() {
        val m = machine()
        m.updateGear(Gear.DRIVE)
        assertEquals(UNKNOWN, m.state())
    }

    // REQ-SYS-120 manual-gearbox rule
    @Test
    fun parkBrakeAndLowSpeedIsParkedForManual() {
        val m = machine()
        m.updateGear(Gear.MANUAL_FORWARD)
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

    // REQ-SYS-120
    @Test
    fun parkBrakeAloneWithoutSpeedIsNotParked() {
        val m = machine()
        m.updateParkBrake(true)
        assertEquals(UNKNOWN, m.state())
    }

    // REQ-SYS-120: the limit is "under 8 km/h"; 8.0 itself is not Parked
    @Test
    fun parkBrakeNeedsSpeedUnderEight() {
        val cfg = config.copy(movingThresholdKmh = 9.0)
        val m = machine(cfg = cfg)
        m.updateParkBrake(true)
        m.settleSpeed(7.99)
        assertEquals(PARKED, m.state())
        m.updateSpeed(8.0)
        assertNotEquals(PARKED, m.state())
        assertEquals(STOPPED, m.state())
    }

    // REQ-SYS-120: an automatic in Drive with the brake set is not Parked
    @Test
    fun parkBrakeWithGearDriveIsStopped() {
        val m = machine()
        m.updateGear(Gear.DRIVE)
        m.updateParkBrake(true)
        m.settleSpeed(0.0)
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

    // REQ-SYS-120: absent is not zero
    @Test
    fun absentSpeedIsNotZero() {
        val m = machine()
        m.updateSpeed(50.0)
        m.updateSpeed(null)
        assertEquals(UNKNOWN, m.state())
    }

    // REQ-SYS-120
    @Test
    fun invalidSpeedCountsAsAbsent() {
        val m = machine()
        for (bad in listOf(Double.NaN, -1.0, Double.POSITIVE_INFINITY)) {
            m.updateSpeed(50.0)
            m.updateSpeed(bad)
            assertEquals(UNKNOWN, m.state())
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

    // REQ-SYS-121: a stale gear does not keep Parked
    @Test
    fun staleGearParkExpires() {
        val m = machine()
        m.updateGear(Gear.PARK)
        clock.advanceMillis(10_001)
        assertEquals(UNKNOWN, m.state())
    }

    // REQ-SYS-121: a stale speed does not keep Stopped
    @Test
    fun staleSpeedFallsBackToUnknownNotStopped() {
        val m = machine()
        m.updateGear(Gear.DRIVE)
        m.settleSpeed(0.0)
        clock.advanceMillis(5_000)
        m.updateGear(Gear.DRIVE)
        clock.advanceMillis(5_001)
        m.updateGear(Gear.DRIVE)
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

    // REQ-SYS-121: the default is the restricted one (HD-10)
    @Test
    fun defaultPolicyIsRestricted() {
        assertEquals(MOVING, DrivingStateMachine(clock).restrictionState())
    }

    // REQ-SYS-122
    @Test
    fun oscillationAroundThresholdWhileStoppedNeverChangesState() {
        val m = machine()
        m.settleSpeed(0.0)
        val seen = mutableListOf<DrivingState>()
        repeat(20) { i ->
            m.updateSpeed(if (i % 2 == 0) 6.0 else 4.0)
            seen += m.state()
            clock.advanceMillis(1_000)
        }
        assertEquals(setOf(STOPPED), seen.toSet())
    }

    // REQ-SYS-122
    @Test
    fun oscillationAroundThresholdWhileMovingNeverChangesState() {
        val m = machine()
        m.updateSpeed(50.0)
        val seen = mutableListOf<DrivingState>()
        repeat(20) { i ->
            m.updateSpeed(if (i % 2 == 0) 4.0 else 6.0)
            seen += m.state()
            clock.advanceMillis(1_000)
        }
        assertEquals(setOf(MOVING), seen.toSet())
    }

    // REQ-SYS-122: at most one change when the oscillation ends on the other side
    @Test
    fun oscillationThenSettlingChangesStateOnce() {
        val m = machine()
        m.settleSpeed(0.0)
        val seen = mutableListOf<DrivingState>()
        repeat(6) { i ->
            m.updateSpeed(if (i % 2 == 0) 6.0 else 4.0)
            seen += m.state()
            clock.advanceMillis(1_000)
        }
        repeat(8) {
            m.updateSpeed(30.0)
            seen += m.state()
            clock.advanceMillis(1_000)
        }
        assertEquals(1, seen.zipWithNext().count { (a, b) -> a != b })
        assertEquals(MOVING, seen.last())
    }

    // REQ-SYS-122: a stop at a light shorter than the hold keeps Moving
    @Test
    fun movingToStoppedNeedsHoldTime() {
        val m = machine()
        m.updateSpeed(50.0)
        m.updateSpeed(0.0)
        clock.advanceMillis(4_999)
        m.updateSpeed(0.0)
        assertEquals(MOVING, m.state())
        clock.advanceMillis(1)
        assertEquals(STOPPED, m.state())
    }

    // REQ-SYS-122
    @Test
    fun stoppedToMovingNeedsHoldTime() {
        val m = machine()
        m.settleSpeed(0.0)
        m.updateSpeed(30.0)
        clock.advanceMillis(4_999)
        m.updateSpeed(30.0)
        assertEquals(STOPPED, m.state())
        clock.advanceMillis(1)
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
        assertEquals(MOVING, m.state())
    }
}
