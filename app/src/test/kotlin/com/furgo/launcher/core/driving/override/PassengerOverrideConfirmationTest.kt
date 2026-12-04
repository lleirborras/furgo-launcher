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
import com.furgo.launcher.core.driving.policy.OverrideChallenge
import com.furgo.launcher.core.driving.policy.OverrideConfirmResult
import com.furgo.launcher.core.driving.policy.OverrideRejection
import com.furgo.launcher.core.driving.policy.PassengerOverride
import com.furgo.launcher.core.driving.policy.PolicyDecision
import com.furgo.launcher.core.driving.policy.SetupActions
import com.furgo.launcher.core.driving.state.DrivingState
import com.furgo.launcher.core.driving.state.DrivingState.MOVING
import com.furgo.launcher.core.driving.state.DrivingState.PARKED
import com.furgo.launcher.core.driving.state.DrivingState.UNKNOWN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import com.furgo.launcher.core.driving.policy.OverrideConfig
import com.furgo.launcher.core.driving.policy.OverrideRequestResult
import com.furgo.launcher.core.driving.state.UnknownPolicy
import com.furgo.launcher.core.system.start.StartPath
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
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

    @Test
    fun otherCallerRequestingMakesConfirmStale() { // REQ-UX-032
        requested()
        clock.advanceMillis(1_000)
        assertTrue(override.request() is OverrideRequestResult.Started)
        assertEquals(OverrideOutcome.Rejected(OverrideRejection.STALE), flow.onInput(UNLOCK, TAP))
        assertFalse(lifted())
    }

    @Test
    fun liftSurvivesLeaveAndLaterTimeoutOfFlow() { // REQ-UX-032
        requested()
        clock.advanceMillis(1_000)
        assertEquals(OverrideOutcome.Lifted, flow.onInput(UNLOCK, TAP))
        flow.leave()
        clock.advanceMillis(20_000)
        assertEquals(OverrideUiState.Idle, flow.state())
        assertTrue(lifted())
    }

    @Test
    fun unknownMappedToParkedIsNotRestricted() { // REQ-SYS-121
        state = UNKNOWN
        val asParked = DrivingInputs(source, UnknownPolicy.AS_PARKED)
        val o = PassengerOverride(clock, asParked)
        val f = OverrideConfirmation(clock, asParked, o)
        assertEquals(OverrideOutcome.NotRestricted, f.onInput(NOT_DRIVING, TAP))
        assertEquals(OverrideOutcome.ConfirmationRequested, flow.onInput(NOT_DRIVING, TAP))
    }

    @Test
    fun parkedClosesConfirmationOnPoll() { // REQ-SYS-124
        requested()
        state = PARKED
        assertEquals(OverrideUiState.Idle, flow.state())
        state = MOVING
        epoch++
        assertEquals(OverrideOutcome.Ignored, flow.onInput(UNLOCK, TAP))
    }

    @Test
    fun parkedEpochChangeClosesConfirmationOnPoll() { // REQ-SYS-124
        requested()
        epoch++
        assertEquals(OverrideUiState.Idle, flow.state())
    }

    @Test
    fun startPathClosesConfirmationAndEndsLift() { // REQ-SYS-124
        requested()
        flow.onStart(StartPath.BOOT)
        assertEquals(OverrideUiState.Idle, flow.state())
        requested()
        clock.advanceMillis(1_000)
        flow.onInput(UNLOCK, TAP)
        flow.onStart(StartPath.WAKE)
        assertFalse(lifted())
    }

    @Test
    fun remainingMillisCountsDownAndEndsAtTenSeconds() { // REQ-UX-032
        assertEquals(null, flow.remainingMillis())
        requested()
        assertEquals(10_000L, flow.remainingMillis())
        clock.advanceMillis(2_500)
        assertEquals(7_500L, flow.remainingMillis())
        clock.advanceMillis(7_500)
        assertEquals(null, flow.remainingMillis())
    }

    @Test
    fun customConfigSetsTimeout() { // REQ-UX-032
        val config = OverrideConfig(challengeMillis = 4_000L)
        val o = PassengerOverride(clock, inputs, config)
        val f = OverrideConfirmation(clock, inputs, o, config)
        f.onInput(NOT_DRIVING, TAP)
        clock.advanceMillis(3_999)
        assertEquals(OverrideUiState.Confirming, f.state())
        clock.advanceMillis(1)
        assertEquals(OverrideUiState.Idle, f.state())
    }

    @Test
    fun timeoutLongerThanConfigOrNotAboveMinDelayIsRejected() { // REQ-UX-032
        val config = OverrideConfig()
        assertThrows(IllegalArgumentException::class.java) {
            OverrideConfirmation(clock, inputs, override, config, timeoutMillis = config.challengeMillis + 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            OverrideConfirmation(clock, inputs, override, config, timeoutMillis = config.minConfirmDelayMillis)
        }
    }

    @Test
    fun configThatDiffersFromTheOverridesIsRejected() { // REQ-UX-032
        val other = OverrideConfig(challengeMillis = 4_000L)
        assertThrows(IllegalArgumentException::class.java) { OverrideConfirmation(clock, inputs, override, other) }
        assertEquals(OverrideConfig(), override.config)
        val custom = PassengerOverride(clock, inputs, other)
        val f = OverrideConfirmation(clock, inputs, custom)
        assertEquals(OverrideOutcome.ConfirmationRequested, f.onInput(NOT_DRIVING, TAP))
        assertEquals(OverrideUiState.Confirming, f.state())
        clock.advanceMillis(3_999)
        assertEquals(OverrideUiState.Confirming, f.state())
        clock.advanceMillis(1)
        assertEquals(OverrideUiState.Idle, f.state())
    }

    @Test
    fun remainingMillisSeesTheEndOfTheRestriction() { // REQ-SYS-124
        requested()
        state = PARKED
        assertEquals(null, flow.remainingMillis())
        state = MOVING
        epoch++
        requested()
        epoch++
        assertEquals(null, flow.remainingMillis())
        assertEquals(OverrideUiState.Idle, flow.state())
    }

    @Test
    fun concurrentFirstTapsRequestOnce() { // REQ-UX-032
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val blockOnce = AtomicBoolean(true)
        val blocking = object : DrivingStateSource {
            override fun state(): DrivingState {
                if (blockOnce.getAndSet(false)) {
                    entered.countDown()
                    release.await(5, TimeUnit.SECONDS)
                }
                return MOVING
            }

            override fun parkedEpoch(): Long = 1L
        }
        val bi = DrivingInputs(blocking)
        val f = OverrideConfirmation(clock, bi, PassengerOverride(clock, bi))
        val results = arrayOfNulls<OverrideOutcome>(2)
        val t1 = thread { results[0] = f.onInput(NOT_DRIVING, TAP) }
        assertTrue(entered.await(5, TimeUnit.SECONDS))
        val t2 = thread { results[1] = f.onInput(NOT_DRIVING, TAP) }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (t2.state != Thread.State.BLOCKED && System.nanoTime() < deadline) Thread.sleep(1)
        assertEquals(Thread.State.BLOCKED, t2.state)
        release.countDown()
        t1.join(5_000)
        t2.join(5_000)
        assertFalse(t1.isAlive)
        assertFalse(t2.isAlive)
        assertEquals(1, results.count { it == OverrideOutcome.ConfirmationRequested })
        assertEquals(1, results.count { it == OverrideOutcome.Ignored })
    }

    @Test
    fun reentrantSourceFailsVisiblyAndLeavesFlowUsable() { // REQ-UX-032
        lateinit var f: OverrideConfirmation
        var armed = true
        var nested: Throwable? = null
        val reentrant = object : DrivingStateSource {
            override fun state(): DrivingState {
                if (armed) {
                    armed = false
                    nested = runCatching { f.onInput(NOT_DRIVING, TAP) }.exceptionOrNull()
                }
                return MOVING
            }

            override fun parkedEpoch(): Long = 1L
        }
        val ri = DrivingInputs(reentrant)
        f = OverrideConfirmation(clock, ri, PassengerOverride(clock, ri))
        assertEquals(OverrideOutcome.ConfirmationRequested, f.onInput(NOT_DRIVING, TAP))
        assertTrue(nested is IllegalStateException)
        assertEquals(OverrideUiState.Confirming, f.state())
        f.leave()
        assertEquals(OverrideUiState.Idle, f.state())
    }

    /** A source that, when armed, calls [nested] once from inside a read and lets any exception propagate. */
    private inner class PropagatingSource(private val epoch: Long = 1L) {
        lateinit var f: OverrideConfirmation
        lateinit var override: PassengerOverride
        lateinit var policy: DrivingPolicy
        var armed = false

        /** Healthy reads to let through before the armed failure. */
        var skip = 0
        var nested: (() -> Unit)? = null
        var thrown: Throwable? = null
        val inputs = DrivingInputs(object : DrivingStateSource {
            override fun state(): DrivingState {
                if (armed && skip > 0) {
                    skip--
                } else if (armed) {
                    armed = false
                    try {
                        nested?.invoke()
                    } catch (t: Throwable) {
                        thrown = t
                        throw t
                    }
                }
                return MOVING
            }

            override fun parkedEpoch(): Long = epoch
        })

        fun lifted() = policy.decide(SetupActions.LAYOUT_EDIT) == PolicyDecision.AllowedByOverride

        fun build(): PropagatingSource {
            override = PassengerOverride(clock, inputs)
            policy = DrivingPolicy(inputs, override.status)
            f = OverrideConfirmation(clock, inputs, override)
            return this
        }
    }

    @Test
    fun polledReentrantFirstReadFailureDropsTheConfirmation() { // REQ-UX-032
        val s = PropagatingSource().build()
        s.nested = { s.f.onInput(NOT_DRIVING, TAP) }
        s.armed = true
        assertEquals(OverrideOutcome.ConfirmationRequested, s.f.onInput(NOT_DRIVING, TAP))
        assertTrue(s.thrown is IllegalStateException)
        clock.advanceMillis(OverrideConfig().minConfirmDelayMillis + 1)
        // The first read failed (epoch -1), so the next poll sees a changed epoch and drops the confirmation.
        assertEquals(OverrideUiState.Idle, s.f.state())
        val second = s.f.onInput(UNLOCK, TAP)
        assertEquals(OverrideOutcome.Ignored, second)
        s.f.leave()
        assertEquals(OverrideUiState.Idle, s.f.state())
    }

    private fun PropagatingSource.firstTapWithFailingRead(skipReads: Int) {
        nested = { f.onInput(NOT_DRIVING, TAP) }
        skip = skipReads
        armed = true
        assertEquals(OverrideOutcome.ConfirmationRequested, f.onInput(NOT_DRIVING, TAP))
        assertTrue(thrown is IllegalStateException)
        clock.advanceMillis(OverrideConfig().minConfirmDelayMillis + 1)
    }

    /**
     * The failed first read (epoch -1) is acted on by the second tap itself, with no poll in between. The override
     * grants nothing and its pending step is dropped (cancel reached it: a direct confirm finds NO_PENDING, not STALE).
     */
    @Test
    fun unpolledNestedFirstReadFailureRejectsSourceUnavailable() { // REQ-UX-032
        val s = PropagatingSource().build()
        s.firstTapWithFailingRead(skipReads = 0)
        assertEquals(OverrideOutcome.Rejected(OverrideRejection.SOURCE_UNAVAILABLE), s.f.onInput(UNLOCK, TAP))
        assertFalse(s.lifted())
        assertFalse(s.override.status.activeFor(s.inputs.read()))
        assertEquals(OverrideUiState.Idle, s.f.state())
        assertEquals(
            OverrideConfirmResult.Rejected(OverrideRejection.NO_PENDING),
            s.override.confirm(OverrideChallenge.issue()),
        )
    }

    @Test
    fun liftsThroughTheFlowAtEpochZero() { // REQ-UX-032
        val s = PropagatingSource(epoch = 0L).build()
        assertEquals(OverrideOutcome.ConfirmationRequested, s.f.onInput(NOT_DRIVING, TAP))
        clock.advanceMillis(OverrideConfig().minConfirmDelayMillis + 1)
        assertEquals(OverrideOutcome.Lifted, s.f.onInput(UNLOCK, TAP))
        assertTrue(s.lifted())
    }

    @Test
    fun freshTapsLiftAfterTheRejectedUnpolledSecondTap() { // REQ-UX-032
        val s = PropagatingSource().build()
        s.firstTapWithFailingRead(skipReads = 0)
        assertEquals(OverrideOutcome.Rejected(OverrideRejection.SOURCE_UNAVAILABLE), s.f.onInput(UNLOCK, TAP))
        assertEquals(OverrideOutcome.ConfirmationRequested, s.f.onInput(NOT_DRIVING, TAP))
        clock.advanceMillis(OverrideConfig().minConfirmDelayMillis + 1)
        assertEquals(OverrideOutcome.Lifted, s.f.onInput(UNLOCK, TAP))
        assertTrue(s.lifted())
    }

    /** Only the override's own read inside request() fails: the flow's epoch is good, the override's is not. */
    @Test
    fun requestReadFailureRejectsTheSecondTapWithoutAGrant() { // REQ-UX-032
        val s = PropagatingSource().build()
        s.firstTapWithFailingRead(skipReads = 1)
        val second = s.f.onInput(UNLOCK, TAP)
        assertTrue(second.toString(), second is OverrideOutcome.Rejected)
        assertFalse(s.lifted())
        assertEquals(OverrideUiState.Idle, s.f.state())
    }

    @Test
    fun reentranceDuringSecondStateAndRemainingMillisFailsClosed() { // REQ-UX-032
        val calls = listOf<Pair<String, (OverrideConfirmation) -> Any?>>(
            "second" to { it.onInput(UNLOCK, TAP) },
            "state" to { it.state() },
            "remainingMillis" to { it.remainingMillis() },
        )
        for ((name, nestedCall) in calls) {
            for ((outer, outerCall) in calls) {
                val s = PropagatingSource().build()
                s.nested = { nestedCall(s.f) }
                assertEquals(OverrideOutcome.ConfirmationRequested, s.f.onInput(NOT_DRIVING, TAP))
                clock.advanceMillis(OverrideConfig().minConfirmDelayMillis + 1)
                s.armed = true
                val result = outerCall(s.f)
                val label = "$outer then nested $name -> $result"
                assertFalse(label, result == OverrideOutcome.Lifted)
                assertTrue(label, s.thrown is IllegalStateException)
                s.f.leave()
                assertEquals(label, OverrideUiState.Idle, s.f.state())
                assertEquals(label, null, s.f.remainingMillis())
            }
        }
    }
}
