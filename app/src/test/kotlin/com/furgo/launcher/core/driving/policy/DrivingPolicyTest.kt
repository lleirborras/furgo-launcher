package com.furgo.launcher.core.driving.policy

import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.driving.state.DrivingState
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
    private var epoch = 0L
    private var failing = false
    private val source = object : DrivingStateSource {
        override fun state(): DrivingState {
            if (failing) error("source down")
            return state
        }

        override fun parkedEpoch(): Long = epoch
    }
    private var unknown = UnknownPolicy.AS_MOVING
    private val inputs get() = DrivingInputs(source, unknown)
    private val override by lazy { PassengerOverride(clock, inputs) }

    private fun policy(u: UnknownPolicy = UnknownPolicy.AS_MOVING): DrivingPolicy {
        unknown = u
        return DrivingPolicy(inputs, override.status)
    }

    /** The state enters PARKED and leaves it again with nobody asking in between. */
    private fun passThroughParked() {
        epoch++
    }

    private fun machineSource(m: DrivingStateMachine) = object : DrivingStateSource {
        override fun state() = m.state()

        override fun parkedEpoch() = m.parkedEpoch()
    }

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

    // REQ-SYS-123, fail closed: a throwing source reads as Moving, whatever the Unknown setting
    @Test
    fun throwingSourceBlocksEvenWithAsParked() {
        failing = true
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), policy().decide(SetupActions.PLUGIN_INSTALL))
        assertEquals(
            PolicyDecision.Blocked(BlockReason.MOVING),
            policy(UnknownPolicy.AS_PARKED).decide(SetupActions.PLUGIN_INSTALL),
        )
    }

    // REQ-SYS-123, fail closed: the real machine with no input blocks
    @Test
    fun machineWithNoInputBlocks() {
        val machine = DrivingStateMachine(clock)
        val p = DrivingPolicy(DrivingInputs(machineSource(machine)), override.status)
        assertEquals(PolicyDecision.Blocked(BlockReason.UNKNOWN), p.decide(SetupActions.AUTOSTART_EDITOR))
        machine.updateSpeed(60.0)
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), p.decide(SetupActions.AUTOSTART_EDITOR))
    }

    // REQ-SYS-123, fail closed: stale speed turns a Moving block into Unknown, never into allowed
    @Test
    fun staleMachineStaysBlocked() {
        val machine = DrivingStateMachine(clock)
        val p = DrivingPolicy(DrivingInputs(machineSource(machine)), override.status)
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
        assertThrows(IllegalArgumentException::class.java) { SetupAction("Upper") }
        assertThrows(IllegalArgumentException::class.java) { SetupAction("a b") }
        assertThrows(IllegalArgumentException::class.java) { SetupAction("") }
    }

    // REQ-SYS-124: one step cannot grant
    @Test
    fun confirmWithoutRequestIsRejected() {
        state = MOVING
        assertEquals(OverrideRejection.NO_PENDING, rejection(override.confirm((override.request() as OverrideRequestResult.Started).challenge.also { override.cancel() })))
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
        passThroughParked()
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
        passThroughParked()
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
        passThroughParked()
        state = MOVING
        clock.advanceMillis(1_000)
        assertEquals(OverrideRejection.NOT_RESTRICTED, rejection(override.confirm(started.challenge)))
        assertFalse(policy().decide(SetupActions.LAYOUT_EDIT).isAllowed)
    }

    // REQ-SYS-124: nothing to lift while parked
    @Test
    fun requestWhileParkedIsNotRestricted() {
        state = PARKED
        assertEquals(OverrideRequestResult.NotRestricted, override.request())
    }

    // REQ-SYS-124, fail closed: while the source fails the override does not apply, and recovers after
    @Test
    fun throwingSourceSuspendsOverride() {
        state = MOVING
        grant()
        failing = true
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), policy().decide(SetupActions.LAYOUT_EDIT))
        failing = false
        assertEquals(PolicyDecision.AllowedByOverride, policy().decide(SetupActions.LAYOUT_EDIT))
    }

    // REQ-SYS-124, fail closed: no grant while the source fails
    @Test
    fun confirmWithFailingSourceIsRejected() {
        state = MOVING
        val started = override.request() as OverrideRequestResult.Started
        clock.advanceMillis(1_000)
        failing = true
        assertEquals(OverrideRejection.SOURCE_UNAVAILABLE, rejection(override.confirm(started.challenge)))
    }

    // REQ-SYS-124: the lift ends at a Parked moment nobody polled
    @Test
    fun parkedMomentWithoutAnyCallStillEndsOverride() {
        state = MOVING
        grant()
        val p = policy()
        passThroughParked()
        state = MOVING
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), p.decide(SetupActions.LAYOUT_EDIT))
    }

    // REQ-SYS-124 with the real machine: MOVING, grant, PARKED unobserved, MOVING
    @Test
    fun realMachinePassingThroughParkedEndsOverride() {
        val machine = DrivingStateMachine(clock)
        val inp = DrivingInputs(machineSource(machine))
        val ov = PassengerOverride(clock, inp)
        val p = DrivingPolicy(inp, ov.status)
        machine.updateSpeed(60.0)
        val started = ov.request() as OverrideRequestResult.Started
        clock.advanceMillis(1_000)
        machine.updateSpeed(60.0)
        assertEquals(OverrideConfirmResult.Granted, ov.confirm(started.challenge))
        assertEquals(PolicyDecision.AllowedByOverride, p.decide(SetupActions.LAYOUT_EDIT))
        machine.updateSpeed(0.0)
        clock.advanceMillis(5_000)
        machine.updateSpeed(0.0)
        machine.updateParkBrake(true)
        machine.updateParkBrake(false)
        machine.updateSpeed(60.0)
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), p.decide(SetupActions.LAYOUT_EDIT))
    }

    // REQ-SYS-124: the backstop ends an override the state never ended
    @Test
    fun maxDurationEndsOverride() {
        state = MOVING
        grant()
        val p = policy()
        clock.advanceMillis(15L * 60_000 - 1)
        assertEquals(PolicyDecision.AllowedByOverride, p.decide(SetupActions.LAYOUT_EDIT))
        clock.advanceMillis(2)
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), p.decide(SetupActions.LAYOUT_EDIT))
        clock.advanceMillis(1_000)
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), p.decide(SetupActions.LAYOUT_EDIT))
    }

    // REQ-SYS-124, fail closed: a clock that goes backwards ends the override
    @Test
    fun clockGoingBackwardsEndsGrantedOverride() {
        clock.advanceMillis(100_000)
        state = MOVING
        grant()
        clock.reboot(0L)
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), policy().decide(SetupActions.LAYOUT_EDIT))
    }

    // REQ-SYS-124 and REQ-SYS-121: AS_PARKED with UNKNOWN is a mapped Parked: it ends the override
    @Test
    fun mappedParkedEndsOverrideAndRequestIsNotRestricted() {
        unknown = UnknownPolicy.AS_PARKED
        state = MOVING
        grant()
        val p = DrivingPolicy(inputs, override.status)
        state = UNKNOWN
        assertEquals(PolicyDecision.Allowed, p.decide(SetupActions.LAYOUT_EDIT))
        assertEquals(OverrideRequestResult.NotRestricted, override.request())
        state = MOVING
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), p.decide(SetupActions.LAYOUT_EDIT))
    }

    // REQ-SYS-124: with AS_MOVING an UNKNOWN reading can be overridden
    @Test
    fun unknownCanBeOverriddenWithAsMoving() {
        state = UNKNOWN
        assertEquals(OverrideConfirmResult.Granted, grant())
        assertEquals(PolicyDecision.AllowedByOverride, policy().decide(SetupActions.LAYOUT_EDIT))
    }

    // The policy's view cannot be cast back to the grantor
    @Test
    fun statusViewIsNotThePassengerOverride() {
        assertFalse((override.status as Any) is PassengerOverride)
    }

    // Challenges are opaque: one from another request source is stale
    @Test
    fun challengeFromAnotherOverrideInstanceIsRejected() {
        state = MOVING
        val other = PassengerOverride(clock, inputs)
        val foreign = (other.request() as OverrideRequestResult.Started).challenge
        override.request()
        clock.advanceMillis(1_000)
        assertEquals(OverrideRejection.STALE, rejection(override.confirm(foreign)))
    }

    @Test
    fun isAllowedMatchesVariants() {
        assertTrue(PolicyDecision.Allowed.isAllowed)
        assertTrue(PolicyDecision.AllowedByOverride.isAllowed)
        assertFalse(PolicyDecision.Blocked(BlockReason.UNREGISTERED).isAllowed)
    }

    // The registry is capped, a refused action stays blocked
    @Test
    fun registryIsCapped() {
        val p = policy()
        var i = 0
        while (p.registeredActions().size < DrivingPolicy.MAX_ACTIONS) assertTrue(p.register(SetupAction("a.${i++}")))
        val late = SetupAction("late.one")
        assertFalse(p.register(late))
        assertEquals(PolicyDecision.Blocked(BlockReason.UNREGISTERED), p.decide(late))
        assertTrue(p.register(SetupAction("a.0")))
    }

    // Machine: parkedEpoch counts transitions into PARKED
    @Test
    fun machineCountsParkedEntries() {
        val m = DrivingStateMachine(clock)
        assertEquals(0L, m.parkedEpoch())
        m.updateSpeed(0.0)
        m.updateParkBrake(true)
        assertEquals(1L, m.parkedEpoch())
        m.updateParkBrake(true)
        assertEquals(1L, m.parkedEpoch())
        m.updateParkBrake(false)
        m.updateParkBrake(true)
        assertEquals(2L, m.parkedEpoch())
    }

    // Machine: Parked moments seen only by update calls (no state() or parkedEpoch() between) are counted
    @Test
    fun machineCountsParkedMomentsSeenOnlyByUpdates() {
        val m = DrivingStateMachine(clock)
        m.updateSpeed(0.0)
        m.updateParkBrake(true)
        m.updateParkBrake(false)
        m.updateParkBrake(true)
        m.updateParkBrake(false)
        assertEquals(2L, m.parkedEpoch())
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
        assertThrows(IllegalArgumentException::class.java) { OverrideConfig(minConfirmDelayMillis = 299) }
        assertThrows(IllegalArgumentException::class.java) { OverrideConfig(maxOverrideMillis = 5_000) }
    }
}
