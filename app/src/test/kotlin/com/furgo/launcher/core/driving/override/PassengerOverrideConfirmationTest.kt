package com.furgo.launcher.core.driving.override

import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.driving.override.OverrideTarget.NOT_DRIVING
import com.furgo.launcher.core.driving.override.OverrideTarget.UNLOCK
import com.furgo.launcher.core.driving.override.TapKind.DOUBLE_TAP
import com.furgo.launcher.core.driving.override.TapKind.LONG_PRESS
import com.furgo.launcher.core.driving.override.TapKind.TAP
import com.furgo.launcher.core.driving.policy.DrivingInputs
import com.furgo.launcher.core.driving.policy.DrivingPolicy
import com.furgo.launcher.core.driving.policy.DrivingStateSource
import com.furgo.launcher.core.driving.policy.OverrideRejection
import com.furgo.launcher.core.driving.policy.PassengerOverride
import com.furgo.launcher.core.driving.policy.PolicyDecision
import com.furgo.launcher.core.driving.policy.SetupActions
import com.furgo.launcher.core.driving.state.DrivingState
import com.furgo.launcher.core.driving.state.DrivingState.MOVING
import com.furgo.launcher.core.driving.state.DrivingState.PARKED
import com.furgo.launcher.core.driving.state.DrivingState.STOPPED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Tags: REQ-UX-032, REQ-SYS-124. */
class PassengerOverrideConfirmationTest {
    private val clock = FakeClock()
    private var state = MOVING
    private var epoch = 1L
    private val source = object : DrivingStateSource {
        override fun state(): DrivingState = state

        override fun parkedEpoch(): Long = epoch
    }
    private val inputs = DrivingInputs(source)
    private val override = PassengerOverride(clock, inputs)
    private val flow = OverrideConfirmation(clock, inputs, override)
    private val policy = DrivingPolicy(inputs, override.status)

    private fun lifted() = policy.decide(SetupActions.LAYOUT_EDIT) == PolicyDecision.AllowedByOverride

    private fun requested() {
        assertEquals(OverrideOutcome.ConfirmationRequested, flow.onInput(NOT_DRIVING, TAP))
        assertEquals(OverrideUiState.Confirming, flow.state())
    }

    @Test
    fun firstTapRequestsConfirmationAndKeepsBlocking() { // REQ-UX-032
        assertEquals(OverrideUiState.Idle, flow.state())
        requested()
        assertFalse(lifted())
    }

    @Test
    fun secondTapLiftsBlockingThroughOverride() { // REQ-UX-032
        requested()
        clock.advanceMillis(1_000)
        assertEquals(OverrideOutcome.Lifted, flow.onInput(UNLOCK, TAP))
        assertEquals(OverrideUiState.Idle, flow.state())
        assertEquals(true, lifted())
    }

    @Test
    fun longPressAndDoubleTapDoNothingOnEitherTarget() { // REQ-UX-032
        for (kind in listOf(LONG_PRESS, DOUBLE_TAP)) {
            assertEquals(OverrideOutcome.Ignored, flow.onInput(NOT_DRIVING, kind))
            assertEquals(OverrideUiState.Idle, flow.state())
        }
        requested()
        clock.advanceMillis(1_000)
        for (kind in listOf(LONG_PRESS, DOUBLE_TAP)) {
            assertEquals(OverrideOutcome.Ignored, flow.onInput(UNLOCK, kind))
            assertEquals(OverrideOutcome.Ignored, flow.onInput(NOT_DRIVING, kind))
        }
        assertEquals(OverrideUiState.Confirming, flow.state())
        assertFalse(lifted())
        assertEquals(OverrideOutcome.Lifted, flow.onInput(UNLOCK, TAP))
    }

    @Test
    fun secondTargetWithoutConfirmationIsIgnored() { // REQ-UX-032
        assertEquals(OverrideOutcome.Ignored, flow.onInput(UNLOCK, TAP))
        assertFalse(lifted())
    }

    @Test
    fun leavingCancelsAndLaterConfirmIsIgnored() { // REQ-UX-032
        requested()
        flow.leave()
        assertEquals(OverrideUiState.Idle, flow.state())
        clock.advanceMillis(1_000)
        assertEquals(OverrideOutcome.Ignored, flow.onInput(UNLOCK, TAP))
        assertFalse(lifted())
    }

    @Test
    fun justUnderTenSecondsStillConfirms() { // REQ-UX-032
        requested()
        clock.advanceMillis(9_999)
        assertEquals(OverrideUiState.Confirming, flow.state())
        assertEquals(OverrideOutcome.Lifted, flow.onInput(UNLOCK, TAP))
    }

    @Test
    fun exactlyTenSecondsCancels() { // REQ-UX-032
        requested()
        clock.advanceMillis(10_000)
        assertEquals(OverrideUiState.Idle, flow.state())
        assertEquals(OverrideOutcome.Ignored, flow.onInput(UNLOCK, TAP))
        assertFalse(lifted())
    }

    @Test
    fun confirmAtExactlyTenSecondsWithoutPollingStateIsIgnored() { // REQ-UX-032
        requested()
        clock.advanceMillis(10_000)
        assertEquals(OverrideOutcome.Ignored, flow.onInput(UNLOCK, TAP))
        assertFalse(lifted())
    }

    @Test
    fun clockGoingBackwardsCountsAsExpired() { // REQ-UX-032
        clock.advanceMillis(5_000)
        requested()
        clock.reboot(0L)
        assertEquals(OverrideOutcome.Ignored, flow.onInput(UNLOCK, TAP))
        assertFalse(lifted())
    }

    @Test
    fun repeatFirstTapDoesNotRestartTimer() { // REQ-UX-032
        requested()
        clock.advanceMillis(6_000)
        assertEquals(OverrideOutcome.Ignored, flow.onInput(NOT_DRIVING, TAP))
        clock.advanceMillis(4_000)
        assertEquals(OverrideUiState.Idle, flow.state())
    }

    @Test
    fun firstTapAfterTimeoutStartsAgain() { // REQ-UX-032
        requested()
        clock.advanceMillis(10_000)
        requested()
        clock.advanceMillis(1_000)
        assertEquals(OverrideOutcome.Lifted, flow.onInput(UNLOCK, TAP))
    }

    @Test
    fun stateTurningMovingAfterRequestIgnoresConfirm() { // REQ-UX-032
        state = STOPPED
        requested()
        clock.advanceMillis(1_000)
        state = MOVING
        assertEquals(OverrideOutcome.Ignored, flow.onInput(UNLOCK, TAP))
        assertEquals(OverrideUiState.Idle, flow.state())
        assertFalse(lifted())
    }

    @Test
    fun movingAtRequestStillAllowsConfirm() { // REQ-SYS-124
        state = MOVING
        requested()
        clock.advanceMillis(1_000)
        assertEquals(OverrideOutcome.Lifted, flow.onInput(UNLOCK, TAP))
    }

    @Test
    fun parkedAtRequestIsNotRestricted() { // REQ-UX-032
        state = PARKED
        assertEquals(OverrideOutcome.NotRestricted, flow.onInput(NOT_DRIVING, TAP))
        assertEquals(OverrideUiState.Idle, flow.state())
    }

    @Test
    fun parkedMeanwhileRejectsConfirm() { // REQ-SYS-124
        requested()
        clock.advanceMillis(1_000)
        state = PARKED
        assertEquals(OverrideOutcome.Rejected(OverrideRejection.NOT_RESTRICTED), flow.onInput(UNLOCK, TAP))
        assertEquals(OverrideUiState.Idle, flow.state())
    }

    @Test
    fun tooEarlySecondTapIsRejectedAndClosesConfirmation() { // REQ-UX-032
        requested()
        clock.advanceMillis(100)
        assertEquals(OverrideOutcome.Rejected(OverrideRejection.TOO_EARLY), flow.onInput(UNLOCK, TAP))
        assertEquals(OverrideUiState.Idle, flow.state())
        assertFalse(lifted())
    }

    @Test
    fun secondConfirmAfterLiftIsIgnored() { // REQ-UX-032
        requested()
        clock.advanceMillis(1_000)
        flow.onInput(UNLOCK, TAP)
        assertEquals(OverrideOutcome.Ignored, flow.onInput(UNLOCK, TAP))
    }
}
