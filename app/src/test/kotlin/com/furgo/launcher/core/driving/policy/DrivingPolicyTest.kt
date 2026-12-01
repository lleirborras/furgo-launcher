package com.furgo.launcher.core.driving.policy

import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.driving.state.DrivingState.MOVING
import com.furgo.launcher.core.driving.state.DrivingState.PARKED
import com.furgo.launcher.core.driving.state.DrivingState.STOPPED
import com.furgo.launcher.core.driving.state.DrivingState.UNKNOWN
import com.furgo.launcher.core.driving.state.DrivingStateMachine
import com.furgo.launcher.core.driving.state.UnknownPolicy
import com.furgo.launcher.core.system.start.StartPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tags: REQ-SYS-123, REQ-SYS-124, REQ-SYS-121. */
class DrivingPolicyTest {
    private val clock = FakeClock()
    private var state = PARKED
    private var failing = false
    private val source = DrivingStateSource {
        if (failing) error("source down")
        state
    }
    private val override = PassengerOverride(clock, source)

    private fun policy(unknown: UnknownPolicy = UnknownPolicy.AS_MOVING) =
        DrivingPolicy(source, override, unknown)

    private fun grant(): OverrideConfirmResult {
        val started = override.request() as OverrideRequestResult.Started
        clock.advanceMillis(1_000)
        return override.confirm(started.challenge)
    }

    private fun rejection(r: OverrideConfirmResult) = (r as OverrideConfirmResult.Rejected).reason

    // REQ-SYS-123: every setup action allowed in Parked
    @Test
    fun everyListedActionIsAllowedInParked() {
        val p = policy()
        state = PARKED
        for (a in SetupActions.ALL) assertEquals(a.id, PolicyDecision.Allowed, p.decide(a))
    }

    // REQ-SYS-123: every setup action blocked in Moving, and the list is the spec's list
    @Test
    fun everyListedActionIsBlockedInMoving() {
        val p = policy()
        state = MOVING
        for (a in SetupActions.ALL) {
            assertEquals(a.id, PolicyDecision.Blocked(BlockReason.MOVING), p.decide(a))
        }
        assertEquals(
            setOf("layout.edit", "widget.picker", "plugin.install", "plugin.permissions", "autostart.editor", "settings.non_driving"),
            SetupActions.ALL.map { it.id }.toSet(),
        )
    }

    // REQ-SYS-123: T-023 pending, Stopped row follows Moving
    @Test
    fun stoppedRowIsBlockedUntilT023Decides() {
        val p = policy()
        state = STOPPED
        for (a in SetupActions.ALL) {
            assertEquals(a.id, PolicyDecision.Blocked(BlockReason.STOPPED), p.decide(a))
        }
    }

    // REQ-SYS-121, fail closed: unknown restricts by default
    @Test
    fun unknownBlocksByDefault() {
        val p = policy()
        state = UNKNOWN
        assertEquals(PolicyDecision.Blocked(BlockReason.UNKNOWN), p.decide(SetupActions.LAYOUT_EDIT))
    }

    // REQ-SYS-121: both settings, documented mapping
    @Test
    fun unknownFollowsTheSetting() {
        state = UNKNOWN
        assertEquals(
            PolicyDecision.Blocked(BlockReason.UNKNOWN),
            policy(UnknownPolicy.AS_MOVING).decide(SetupActions.WIDGET_PICKER),
        )
        assertEquals(PolicyDecision.Allowed, policy(UnknownPolicy.AS_PARKED).decide(SetupActions.WIDGET_PICKER))
    }

    // REQ-SYS-123, fail closed: a throwing source never allows
    @Test
    fun throwingSourceBlocks() {
        val p = policy()
        failing = true
        assertEquals(PolicyDecision.Blocked(BlockReason.UNKNOWN), p.decide(SetupActions.PLUGIN_INSTALL))
    }

    // REQ-SYS-123, fail closed: the real machine with no input blocks
    @Test
    fun machineWithNoInputBlocks() {
        val machine = DrivingStateMachine(clock)
        val p = DrivingPolicy({ machine.state() }, override)
        assertEquals(PolicyDecision.Blocked(BlockReason.UNKNOWN), p.decide(SetupActions.AUTOSTART_EDITOR))
        machine.updateSpeed(60.0)
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), p.decide(SetupActions.AUTOSTART_EDITOR))
    }

    // REQ-SYS-123, fail closed: stale speed turns a Moving block into Unknown, never into allowed
    @Test
    fun staleMachineStaysBlocked() {
        val machine = DrivingStateMachine(clock)
        val p = DrivingPolicy({ machine.state() }, override)
        machine.updateSpeed(60.0)
        clock.advanceMillis(60_000)
        assertEquals(PolicyDecision.Blocked(BlockReason.UNKNOWN), p.decide(SetupActions.LAYOUT_EDIT))
    }

    // Registration API
    @Test
    fun otherDomainsRegisterThroughOneApiAndAreGated() {
        val p = policy()
        val extra = SetupAction("media.slot_picker")
        p.register(extra)
        assertTrue(p.isRegistered(extra))
        state = PARKED
        assertEquals(PolicyDecision.Allowed, p.decide(extra))
        state = MOVING
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), p.decide(extra))
        p.register(extra)
        assertEquals(SetupActions.ALL.size + 1, p.registeredActions().size)
    }

    // REQ-SYS-123, fail closed: an action nobody registered is blocked even when parked
    @Test
    fun unregisteredActionIsBlockedEvenWhenParked() {
        val p = policy()
        state = PARKED
        assertEquals(PolicyDecision.Blocked(BlockReason.UNREGISTERED), p.decide(SetupAction("not.registered")))
    }

    @Test
    fun badActionIdIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { SetupAction(" ") }
        assertThrows(IllegalArgumentException::class.java) { SetupAction("x".repeat(65)) }
    }

    // REQ-SYS-124: one step cannot grant
    @Test
    fun confirmWithoutRequestIsRejected() {
        state = MOVING
        assertEquals(OverrideRejection.NO_PENDING, rejection(override.confirm(OverrideChallenge(1))))
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), policy().decide(SetupActions.LAYOUT_EDIT))
    }

    // REQ-SYS-124: a single tap (request alone) leaves blocking in place
    @Test
    fun requestAloneDoesNotLift() {
        state = MOVING
        assertTrue(override.request() is OverrideRequestResult.Started)
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), policy().decide(SetupActions.LAYOUT_EDIT))
    }

    // REQ-SYS-124: two steps lift
    @Test
    fun twoStepsLiftBlocking() {
        state = MOVING
        assertEquals(OverrideConfirmResult.Granted, grant())
        assertEquals(PolicyDecision.AllowedByOverride, policy().decide(SetupActions.LAYOUT_EDIT))
        assertTrue(policy().decide(SetupActions.PLUGIN_INSTALL).isAllowed)
    }

    // REQ-SYS-124: double tap / duplicated event at the same instant cannot finish both steps
    @Test
    fun confirmInTheSameInstantIsRejectedAndCancels() {
        state = MOVING
        val started = override.request() as OverrideRequestResult.Started
        assertEquals(OverrideRejection.TOO_EARLY, rejection(override.confirm(started.challenge)))
        clock.advanceMillis(2_000)
        assertEquals(OverrideRejection.NO_PENDING, rejection(override.confirm(started.challenge)))
        assertFalse(policy().decide(SetupActions.LAYOUT_EDIT).isAllowed)
    }

    // REQ-SYS-124: confirm just under the delay is rejected, at the delay accepted
    @Test
    fun confirmDelayBoundary() {
        state = MOVING
        val a = override.request() as OverrideRequestResult.Started
        clock.advanceMillis(499)
        assertEquals(OverrideRejection.TOO_EARLY, rejection(override.confirm(a.challenge)))
        val b = override.request() as OverrideRequestResult.Started
        clock.advanceMillis(500)
        assertEquals(OverrideConfirmResult.Granted, override.confirm(b.challenge))
    }

    // REQ-SYS-124: a repeated stale event after a grant does not grant again
    @Test
    fun repeatedConfirmAfterGrantIsRejected() {
        state = MOVING
        val started = override.request() as OverrideRequestResult.Started
        clock.advanceMillis(1_000)
        assertEquals(OverrideConfirmResult.Granted, override.confirm(started.challenge))
        state = PARKED
        assertFalse(override.activeFor(PARKED))
        state = MOVING
        assertEquals(OverrideRejection.NO_PENDING, rejection(override.confirm(started.challenge)))
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), policy().decide(SetupActions.LAYOUT_EDIT))
    }

    // REQ-SYS-124: an id from an earlier request is stale
    @Test
    fun staleChallengeIdIsRejected() {
        state = MOVING
        val first = override.request() as OverrideRequestResult.Started
        val second = override.request() as OverrideRequestResult.Started
        clock.advanceMillis(1_000)
        assertEquals(OverrideRejection.STALE, rejection(override.confirm(first.challenge)))
        // the stale confirm consumed the pending step
        assertEquals(OverrideRejection.NO_PENDING, rejection(override.confirm(second.challenge)))
        assertFalse(policy().decide(SetupActions.LAYOUT_EDIT).isAllowed)
    }

    // REQ-SYS-124 / REQ-UX-032: the pending step expires after 10 s
    @Test
    fun pendingStepExpires() {
        state = MOVING
        val started = override.request() as OverrideRequestResult.Started
        clock.advanceMillis(10_001)
        assertEquals(OverrideRejection.EXPIRED, rejection(override.confirm(started.challenge)))
        val again = override.request() as OverrideRequestResult.Started
        clock.advanceMillis(10_000)
        assertEquals(OverrideConfirmResult.Granted, override.confirm(again.challenge))
    }

    // REQ-SYS-124, fail closed: clock going backwards counts as expired
    @Test
    fun clockGoingBackwardsExpiresPendingStep() {
        clock.advanceMillis(100_000)
        state = MOVING
        val started = override.request() as OverrideRequestResult.Started
        clock.reboot(0L)
        assertEquals(OverrideRejection.EXPIRED, rejection(override.confirm(started.challenge)))
    }

    // REQ-SYS-124: lift ends at the next Parked state, seen by a decision
    @Test
    fun overrideEndsAtNextParkedSeenByDecide() {
        state = MOVING
        grant()
        val p = policy()
        state = PARKED
        assertEquals(PolicyDecision.Allowed, p.decide(SetupActions.LAYOUT_EDIT))
        state = MOVING
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), p.decide(SetupActions.LAYOUT_EDIT))
    }

    // REQ-SYS-124: a Parked moment seen only by the observer still ends the lift
    @Test
    fun overrideEndsAtParkedSeenByObserver() {
        state = MOVING
        grant()
        override.onDrivingState(PARKED)
        state = MOVING
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), policy().decide(SetupActions.LAYOUT_EDIT))
    }

    // REQ-SYS-124: STOPPED and UNKNOWN do not end the lift
    @Test
    fun stoppedAndUnknownDoNotEndOverride() {
        state = MOVING
        grant()
        state = STOPPED
        assertEquals(PolicyDecision.AllowedByOverride, policy().decide(SetupActions.LAYOUT_EDIT))
        state = UNKNOWN
        assertEquals(PolicyDecision.AllowedByOverride, policy().decide(SetupActions.LAYOUT_EDIT))
    }

    // REQ-SYS-124: every start path ends the lift
    @Test
    fun everyStartPathEndsOverride() {
        for (path in StartPath.values()) {
            state = MOVING
            grant()
            assertTrue(path.logName, policy().decide(SetupActions.LAYOUT_EDIT).isAllowed)
            override.onStart(path)
            assertEquals(
                path.logName,
                PolicyDecision.Blocked(BlockReason.MOVING),
                policy().decide(SetupActions.LAYOUT_EDIT),
            )
        }
    }

    // REQ-SYS-124: a start drops a pending first step
    @Test
    fun startPathCancelsPendingStep() {
        state = MOVING
        val started = override.request() as OverrideRequestResult.Started
        override.onStart(StartPath.WAKE)
        clock.advanceMillis(1_000)
        assertEquals(OverrideRejection.NO_PENDING, rejection(override.confirm(started.challenge)))
    }

    // REQ-SYS-124: Parked cancels a pending step, a confirm after it cannot grant
    @Test
    fun parkedInBetweenCancelsPendingStep() {
        state = MOVING
        val started = override.request() as OverrideRequestResult.Started
        override.onDrivingState(PARKED)
        state = MOVING
        clock.advanceMillis(1_000)
        assertEquals(OverrideRejection.NO_PENDING, rejection(override.confirm(started.challenge)))
    }

    // REQ-SYS-124: nothing to lift while parked
    @Test
    fun requestWhileParkedIsNotRestricted() {
        state = PARKED
        assertEquals(OverrideRequestResult.NotRestricted, override.request())
    }

    // REQ-SYS-124, fail closed: a throwing source never reads as Parked
    @Test
    fun throwingSourceDoesNotReleaseOverride() {
        state = MOVING
        grant()
        failing = true
        assertEquals(PolicyDecision.AllowedByOverride, policy().decide(SetupActions.LAYOUT_EDIT))
    }

    // REQ-SYS-124: cancel drops the pending step
    @Test
    fun cancelDropsPendingStep() {
        state = MOVING
        val started = override.request() as OverrideRequestResult.Started
        override.cancel()
        clock.advanceMillis(1_000)
        assertEquals(OverrideRejection.NO_PENDING, rejection(override.confirm(started.challenge)))
    }

    // The override never lifts an unregistered action
    @Test
    fun overrideDoesNotLiftUnregisteredAction() {
        state = MOVING
        grant()
        assertEquals(
            PolicyDecision.Blocked(BlockReason.UNREGISTERED),
            policy().decide(SetupAction("not.registered")),
        )
    }

    @Test
    fun overrideConfigRejectsBadValues() {
        assertThrows(IllegalArgumentException::class.java) { OverrideConfig(challengeMillis = 0) }
        assertThrows(IllegalArgumentException::class.java) { OverrideConfig(challengeMillis = 1_000, minConfirmDelayMillis = 1_000) }
        assertThrows(IllegalArgumentException::class.java) { OverrideConfig(minConfirmDelayMillis = 0) }
    }
}
