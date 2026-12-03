package com.furgo.launcher.core.state.setup

import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.common.u
import com.furgo.launcher.core.driving.policy.BlockReason
import com.furgo.launcher.core.driving.policy.DrivingInputs
import com.furgo.launcher.core.driving.policy.DrivingPolicy
import com.furgo.launcher.core.driving.policy.DrivingStateSource
import com.furgo.launcher.core.driving.policy.OverrideRequestResult
import com.furgo.launcher.core.driving.policy.PassengerOverride
import com.furgo.launcher.core.driving.policy.PolicyDecision
import com.furgo.launcher.core.driving.policy.SetupAction
import com.furgo.launcher.core.driving.state.DrivingState
import com.furgo.launcher.core.driving.state.UnknownPolicy
import com.furgo.launcher.core.state.features.FeatureDeclaration
import com.furgo.launcher.core.state.features.FeaturePermissions
import com.furgo.launcher.core.state.features.FeatureRegistry
import com.furgo.launcher.core.state.features.FeatureSource
import com.furgo.launcher.core.state.features.launcherDeclaration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CancellationException

/** Tags: REQ-CORE-040, REQ-CORE-041, REQ-CORE-044, REQ-CORE-046, REQ-CORE-048, REQ-CORE-052, REQ-SYS-121, REQ-SYS-123. */
class SetupFlowTest {
    private class MemoryStore(var saved: SetupProgress? = null) : SetupStore {
        var failLoad = false
        var failSave = false
        var saves = 0
        override fun load(): SetupProgress? {
            if (failLoad) error("load")
            return saved
        }

        override fun save(progress: SetupProgress) {
            if (failSave) error("save")
            saves++
            saved = progress
        }
    }

    private val store = MemoryStore()
    private val clock = FakeClock()
    private var state = DrivingState.PARKED
    private val source = object : DrivingStateSource {
        override fun state() = state
        override fun parkedEpoch() = 0L
    }
    private val registry = FeatureRegistry.of(
        listOf(
            launcherDeclaration("nav", listOf(FeaturePermissions.LOCATION), reason = "Navigation needs location."),
            launcherDeclaration("media", listOf(FeaturePermissions.NOTIFICATION_ACCESS), reason = "Now playing."),
            launcherDeclaration("plain", reason = "Needs nothing."),
            FeatureDeclaration(
                "plug.maps",
                listOf(FeaturePermissions.LOCATION),
                reason = "Plugin maps need location.",
                source = FeatureSource.PLUGIN,
            ),
        ),
    )

    private fun policyOver(inputs: DrivingInputs, override: PassengerOverride) = DrivingPolicy(inputs, override.status)

    private fun flow(s: SetupStore = store, unknown: UnknownPolicy = UnknownPolicy.AS_MOVING): SetupFlow {
        val inputs = DrivingInputs(source, unknown)
        return SetupFlow(s, policyOver(inputs, PassengerOverride(clock, inputs)), registry)
    }

    private fun stored(vararg pairs: Pair<String, String>, version: Int = SetupFlow.VERSION) =
        SetupProgress(version, pairs.map { StepRecord(it.first, it.second) })

    private fun SetupFlow.done() = complete(ticket()!!)

    private fun SetupFlow.skipped() = skip(ticket()!!)

    private val order = SetupStep.entries

    @Test
    fun stepsAreInTheSpecOrderAndBounded() {
        assertEquals(
            listOf("default.home", "default.apps", "permissions", "unit.check", "performance.recommend"),
            order.map { it.id },
        )
        assertEquals(order.size, order.map { it.id }.toSet().size)
        assertEquals(SetupStep.DEFAULT_HOME, flow().current())
    }

    @Test
    fun skipAllFinishesWithEveryStepSkipped() {
        val f = flow()
        repeat(order.size) { assertTrue(f.skipped() is SetupAdvance.Recorded) }
        assertTrue(f.isFinished())
        assertNull(f.current())
        assertNull(f.ticket())
        assertTrue(f.statuses().all { it.outcome == StepOutcome.SKIPPED })
    }

    @Test
    fun completeSavesAfterEachStep() {
        val f = flow()
        assertEquals(SetupAdvance.Recorded(SetupStep.DEFAULT_APPS), f.done())
        assertEquals(1, store.saves)
        assertEquals(stored("default.home" to "COMPLETED"), store.saved)
        f.skipped()
        assertEquals(2, store.saves)
    }

    // Stale tap protection
    @Test
    fun staleTicketsAreRejected() {
        val f = flow()
        val first = f.ticket()!!
        assertEquals(SetupAdvance.NotCurrent, f.complete(SetupTicket(SetupStep.PERMISSIONS, first.generation)))
        assertEquals(SetupAdvance.Recorded(SetupStep.DEFAULT_APPS), f.complete(first))
        assertEquals(SetupAdvance.NotCurrent, f.complete(first))
        assertEquals(SetupAdvance.NotCurrent, f.skip(first))
        assertEquals(1, store.saves)
    }

    @Test
    fun redoAndReenterInvalidateTickets() {
        val f = flow()
        f.done()
        val before = f.ticket()!!
        f.reenter()
        assertEquals(SetupAdvance.NotCurrent, f.skip(before))
        val again = f.ticket()!!
        f.redo(SetupStep.DEFAULT_HOME)
        assertEquals(SetupAdvance.NotCurrent, f.complete(again))
        assertEquals(SetupStep.DEFAULT_HOME, f.ticket()!!.step)
    }

    @Test
    fun newInstanceResumesAtStepThree() {
        val first = flow()
        first.done()
        first.skipped()
        val resumed = flow()
        assertEquals(SetupStep.PERMISSIONS, resumed.current())
        assertEquals(StepOutcome.COMPLETED, resumed.statuses()[0].outcome)
        assertEquals(StepOutcome.SKIPPED, resumed.statuses()[1].outcome)
    }

    @Test
    fun finishedStateSurvivesRestart() {
        val first = flow()
        repeat(order.size) { first.skipped() }
        assertTrue(flow().isFinished())
    }

    @Test
    fun invalidStoredProgressRestoresTheStart() {
        val bad = listOf(
            stored("nope" to "COMPLETED"),
            stored("default.hom" + u(0x0435) to "COMPLETED"),
            stored("default.home" to "DONE"),
            stored("default.home" to "completed"),
            stored("default.home" to "COMPLETED", version = 0),
            stored("default.home" to "COMPLETED", version = 99),
            stored("default.apps" to "COMPLETED", "default.home" to "COMPLETED"),
            stored("default.home" to "COMPLETED", "default.home" to "SKIPPED"),
            SetupProgress(SetupFlow.VERSION, List(1000) { StepRecord("default.home", "COMPLETED") }),
            stored("default.home" to "COMPLETED", "default.apps" to "COMPLETED", "nope" to "SKIPPED"),
        )
        for (progress in bad) {
            val f = flow(MemoryStore(progress))
            assertEquals(progress.toString(), SetupStep.DEFAULT_HOME, f.current())
            assertTrue(f.statuses().all { it.outcome == null })
        }
    }

    @Test
    fun lateRecordNeverMovesCurrentPastAnOpenStep() {
        val f = flow(MemoryStore(stored("performance.recommend" to "COMPLETED")))
        assertEquals(SetupStep.DEFAULT_HOME, f.current())
        assertEquals(SetupAdvance.NotCurrent, f.complete(SetupTicket(SetupStep.PERMISSIONS, f.ticket()!!.generation)))
    }

    @Test
    fun throwingStoreStartsFresh() {
        val s = MemoryStore(stored("default.home" to "COMPLETED")).apply { failLoad = true }
        assertEquals(SetupStep.DEFAULT_HOME, flow(s).current())
    }

    @Test
    fun throwingStoreStartsFreshButFatalErrorsPropagate() {
        val hostile = object : SetupStore {
            override fun load(): SetupProgress = throw LinkageError()
            override fun save(progress: SetupProgress) = Unit
        }
        assertEquals(SetupStep.DEFAULT_HOME, flow(hostile).current())
        val oom = object : SetupStore {
            override fun load(): SetupProgress = throw OutOfMemoryError()
            override fun save(progress: SetupProgress) = Unit
        }
        assertThrows(OutOfMemoryError::class.java) { flow(oom) }
    }

    @Test
    fun missingStoreStartsFresh() {
        assertEquals(SetupStep.DEFAULT_HOME, flow(MemoryStore(null)).current())
    }

    @Test
    fun failingSaveDoesNotStopSetup() {
        store.failSave = true
        val f = flow()
        assertEquals(SetupAdvance.Recorded(SetupStep.DEFAULT_APPS), f.skipped())
        assertEquals(SetupStep.DEFAULT_APPS, f.current())
    }

    // Re-entry
    @Test
    fun reenterIsReadOnly() {
        val f = flow()
        f.done()
        f.skipped()
        f.skipped()
        f.done()
        f.skipped()
        assertTrue(f.isFinished())
        val savesBefore = store.saves
        val shown = f.reenter()
        assertEquals(StepOutcome.COMPLETED, shown[0].outcome)
        assertEquals(StepOutcome.SKIPPED, shown[1].outcome)
        assertEquals(StepOutcome.SKIPPED, shown[2].outcome)
        assertEquals(StepOutcome.COMPLETED, shown[3].outcome)
        assertEquals(StepOutcome.SKIPPED, shown[4].outcome)
        assertEquals(savesBefore, store.saves)
        assertTrue(f.isFinished())
        assertTrue(flow().isFinished())
    }

    @Test
    fun redoReopensOneStepAndSurvivesRestart() {
        val f = flow()
        repeat(order.size) { f.done() }
        assertEquals(SetupStep.PERMISSIONS, f.redo(SetupStep.PERMISSIONS))
        val again = flow()
        assertEquals(SetupStep.PERMISSIONS, again.current())
        assertEquals(StepOutcome.COMPLETED, again.statuses()[4].outcome)
        assertEquals(SetupAdvance.Recorded(null), again.done())
    }

    // Driving gate: the whole surface
    @Test
    fun everyStepIsBlockedUnlessParkedAndNothingIsSaved() {
        for (blocked in listOf(DrivingState.MOVING, DrivingState.STOPPED, DrivingState.UNKNOWN)) {
            for (step in order) {
                val s = MemoryStore(
                    SetupProgress(records = order.take(step.ordinal).map { StepRecord(it.id, "COMPLETED") }),
                )
                state = DrivingState.PARKED
                val f = flow(s)
                assertEquals(step, f.current())
                state = blocked
                val complete = f.done()
                val skip = f.skipped()
                assertTrue("$blocked $step", complete is SetupAdvance.Blocked && skip is SetupAdvance.Blocked)
                assertFalse((complete as SetupAdvance.Blocked).decision.isAllowed)
                assertEquals(0, s.saves)
                assertEquals(step, f.current())
                assertFalse(f.mayOpen().isAllowed)
            }
        }
        state = DrivingState.PARKED
        val f = flow()
        assertTrue(f.mayOpen().isAllowed)
        assertEquals(SetupAdvance.Recorded(SetupStep.DEFAULT_APPS), f.done())
    }

    @Test
    fun unitStepIsBlockedWhileMoving() {
        val f = flow()
        repeat(3) { f.skipped() }
        state = DrivingState.MOVING
        assertEquals(SetupStep.UNIT_CHECK, f.current())
        assertEquals(SetupAdvance.Blocked(PolicyDecision.Blocked(BlockReason.MOVING)), f.done())
        assertEquals(3, store.saves)
    }

    @Test
    fun ticketTakenWhileBlockedCannotBeReusedAfterParking() {
        val f = flow()
        state = DrivingState.MOVING
        val ticket = f.ticket()!!
        assertTrue(f.complete(ticket) is SetupAdvance.Blocked)
        state = DrivingState.PARKED
        assertEquals(SetupAdvance.NotCurrent, f.complete(ticket))
        assertEquals(SetupAdvance.Recorded(SetupStep.DEFAULT_APPS), f.done())
    }

    @Test
    fun interruptionAndCancellationFromTheStoreAreRethrown() {
        for (failure in listOf<() -> Throwable>({ InterruptedException() }, { CancellationException() })) {
            val loading = object : SetupStore {
                override fun load(): SetupProgress = throw failure()
                override fun save(progress: SetupProgress) = Unit
            }
            assertThrows(failure()::class.java) { flow(loading) }
            var saves = 0
            val saving = object : SetupStore {
                override fun load(): SetupProgress? = null
                override fun save(progress: SetupProgress) {
                    if (saves++ == 0) throw failure()
                }
            }
            val f = flow(saving)
            assertThrows(failure()::class.java) { f.done() }
            // The change stands in memory, unsaved; setup carries on from there.
            assertEquals(SetupStep.DEFAULT_APPS, f.current())
            assertEquals(SetupAdvance.Recorded(SetupStep.PERMISSIONS), f.done())
            assertEquals(2, saves)
            saves = 0
            assertThrows(failure()::class.java) { f.redo(SetupStep.DEFAULT_HOME) }
            assertEquals(SetupStep.DEFAULT_HOME, f.current())
        }
    }

    @Test
    fun unknownCountsAsMovingByDefault() {
        state = DrivingState.UNKNOWN
        assertEquals(PolicyDecision.Blocked(BlockReason.UNKNOWN), flow().mayOpen())
        assertTrue(flow(unknown = UnknownPolicy.AS_PARKED).mayOpen().isAllowed)
    }

    @Test
    fun activeOverrideAllowsSetup() {
        val inputs = DrivingInputs(source)
        val override = PassengerOverride(clock, inputs)
        val f = SetupFlow(store, policyOver(inputs, override), registry)
        state = DrivingState.MOVING
        assertEquals(PolicyDecision.Blocked(BlockReason.MOVING), f.mayOpen())
        val started = override.request() as OverrideRequestResult.Started
        clock.advanceMillis(1_000)
        override.confirm(started.challenge)
        assertEquals(PolicyDecision.AllowedByOverride, f.mayOpen())
        assertEquals(SetupAdvance.Recorded(SetupStep.DEFAULT_APPS), f.done())
    }

    @Test
    fun flowRegistersItsOwnPolicyActionAndFailsIfItCannot() {
        val inputs = DrivingInputs(source)
        val policy = policyOver(inputs, PassengerOverride(clock, inputs))
        assertFalse(policy.isRegistered(SetupFlow.ACTION))
        SetupFlow(store, policy, registry)
        assertTrue(policy.isRegistered(SetupFlow.ACTION))

        val full = policyOver(inputs, PassengerOverride(clock, inputs))
        var i = 0
        while (full.register(SetupAction("fill.$i"))) i++
        assertThrows(IllegalStateException::class.java) { SetupFlow(store, full, registry) }
    }

    // Permission items (REQ-CORE-041)
    @Test
    fun permissionItemsAreOnePerEnabledFeatureWithNeedsOnly() {
        val f = flow()
        assertTrue(f.permissionItems(emptySet()).isEmpty())
        assertTrue(f.permissionItems(setOf("plain", "unknown")).isEmpty())
        val nav = f.permissionItems(setOf("nav")).single()
        assertEquals("nav", nav.featureId)
        assertEquals(FeatureSource.LAUNCHER, nav.source)
        assertEquals("Navigation needs location.", nav.reason)
        assertEquals(listOf(FeaturePermissions.LOCATION), nav.permissions)
    }

    @Test
    fun pluginPermissionIsNeverMergedIntoALauncherFeature() {
        val items = flow().permissionItems(setOf("nav", "plug.maps", "media"))
        assertEquals(listOf("nav", "media", "plug.maps"), items.map { it.featureId })
        val plugin = items.first { it.featureId == "plug.maps" }
        assertEquals(FeatureSource.PLUGIN, plugin.source)
        assertEquals("Plugin maps need location.", plugin.reason)
        assertEquals(listOf(FeaturePermissions.LOCATION), plugin.permissions)
        assertEquals(FeatureSource.LAUNCHER, items.first { it.featureId == "nav" }.source)
    }
}
