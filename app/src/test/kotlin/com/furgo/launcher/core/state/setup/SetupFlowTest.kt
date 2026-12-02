package com.furgo.launcher.core.state.setup

import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.common.u
import com.furgo.launcher.core.driving.policy.BlockReason
import com.furgo.launcher.core.driving.policy.DrivingInputs
import com.furgo.launcher.core.driving.policy.DrivingPolicy
import com.furgo.launcher.core.driving.policy.DrivingStateSource
import com.furgo.launcher.core.driving.policy.PassengerOverride
import com.furgo.launcher.core.driving.policy.PolicyDecision
import com.furgo.launcher.core.driving.state.DrivingState
import com.furgo.launcher.core.driving.state.UnknownPolicy
import com.furgo.launcher.core.state.features.FeatureRegistry
import com.furgo.launcher.core.state.features.FeaturePermissions
import com.furgo.launcher.core.state.features.launcherDeclaration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tags: REQ-CORE-040, REQ-CORE-044, REQ-CORE-046, REQ-CORE-048, REQ-SYS-123, REQ-SYS-121. */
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
    private var state = DrivingState.PARKED
    private val source = object : DrivingStateSource {
        override fun state() = state
        override fun parkedEpoch() = 0L
    }
    private val registry = FeatureRegistry.of(
        listOf(
            launcherDeclaration("nav", listOf(FeaturePermissions.LOCATION), reason = "Navigation needs location."),
            launcherDeclaration("media", listOf(FeaturePermissions.NOTIFICATION_ACCESS), reason = "Now playing."),
        ),
    )

    private fun flow(s: SetupStore = store, unknown: UnknownPolicy = UnknownPolicy.AS_MOVING): SetupFlow {
        val inputs = DrivingInputs(source, unknown)
        return SetupFlow(s, DrivingPolicy(inputs, PassengerOverride(FakeClock(), inputs).status), registry)
    }

    private fun stored(vararg pairs: Pair<String, String>, version: Int = SetupFlow.VERSION) =
        SetupProgress(version, pairs.map { StepRecord(it.first, it.second) })

    private val order = SetupStep.entries

    // REQ-CORE-040, 044, 046, 048: order
    @Test
    fun stepsAreInTheSpecOrderAndBounded() {
        assertEquals(
            listOf("default.home", "default.apps", "permissions", "unit.check", "performance.recommend"),
            order.map { it.id },
        )
        assertEquals(order.size, order.map { it.id }.toSet().size)
        assertEquals(SetupStep.DEFAULT_HOME, flow().current())
    }

    // REQ-CORE-040: skip all
    @Test
    fun skipAllFinishesWithEveryStepSkipped() {
        val f = flow()
        for (step in order) assertTrue(f.skip(step) is SetupAdvance.Recorded)
        assertTrue(f.isFinished())
        assertNull(f.current())
        assertTrue(f.statuses().all { it.outcome == StepOutcome.SKIPPED })
    }

    @Test
    fun skipWorksWhileMoving() {
        state = DrivingState.MOVING
        val f = flow()
        assertEquals(SetupAdvance.Recorded(SetupStep.DEFAULT_APPS), f.skip(SetupStep.DEFAULT_HOME))
    }

    // REQ-CORE-040: complete, persist after each step
    @Test
    fun completeSavesAfterEachStep() {
        val f = flow()
        assertEquals(SetupAdvance.Recorded(SetupStep.DEFAULT_APPS), f.complete(SetupStep.DEFAULT_HOME))
        assertEquals(1, store.saves)
        assertEquals(stored("default.home" to "COMPLETED"), store.saved)
        f.skip(SetupStep.DEFAULT_APPS)
        assertEquals(2, store.saves)
    }

    @Test
    fun onlyTheCurrentStepCanBeRecorded() {
        val f = flow()
        assertEquals(SetupAdvance.NotCurrent, f.complete(SetupStep.PERMISSIONS))
        assertEquals(SetupAdvance.NotCurrent, f.skip(SetupStep.PERFORMANCE))
        f.complete(SetupStep.DEFAULT_HOME)
        assertEquals(SetupAdvance.NotCurrent, f.complete(SetupStep.DEFAULT_HOME))
        assertEquals(1, store.saves)
    }

    // REQ-CORE-040: kill at step 3 and resume
    @Test
    fun newInstanceResumesAtStepThree() {
        val first = flow()
        first.complete(SetupStep.DEFAULT_HOME)
        first.skip(SetupStep.DEFAULT_APPS)
        val resumed = flow()
        assertEquals(SetupStep.PERMISSIONS, resumed.current())
        assertEquals(StepOutcome.COMPLETED, resumed.statuses()[0].outcome)
        assertEquals(StepOutcome.SKIPPED, resumed.statuses()[1].outcome)
    }

    @Test
    fun finishedStateSurvivesRestart() {
        val first = flow()
        order.forEach { first.skip(it) }
        assertTrue(flow().isFinished())
    }

    // Validation on load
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
        assertEquals(SetupAdvance.NotCurrent, f.complete(SetupStep.PERMISSIONS))
    }

    @Test
    fun throwingStoreStartsFresh() {
        val s = MemoryStore(stored("default.home" to "COMPLETED")).apply { failLoad = true }
        assertEquals(SetupStep.DEFAULT_HOME, flow(s).current())
    }

    @Test
    fun missingStoreStartsFresh() {
        assertEquals(SetupStep.DEFAULT_HOME, flow(MemoryStore(null)).current())
    }

    @Test
    fun failingSaveDoesNotStopSetup() {
        store.failSave = true
        val f = flow()
        assertEquals(SetupAdvance.Recorded(SetupStep.DEFAULT_APPS), f.skip(SetupStep.DEFAULT_HOME))
        assertEquals(SetupStep.DEFAULT_APPS, f.current())
    }

    // REQ-CORE-040: re-entry
    @Test
    fun reenterReopensSkippedStepsAndKeepsCompleted() {
        val f = flow()
        f.complete(SetupStep.DEFAULT_HOME)
        f.skip(SetupStep.DEFAULT_APPS)
        f.skip(SetupStep.PERMISSIONS)
        f.complete(SetupStep.UNIT_CHECK)
        f.skip(SetupStep.PERFORMANCE)
        assertTrue(f.isFinished())
        assertEquals(SetupStep.DEFAULT_APPS, f.reenter())
        val s = f.statuses()
        assertEquals(StepOutcome.COMPLETED, s[0].outcome)
        assertNull(s[1].outcome)
        assertNull(s[2].outcome)
        assertEquals(StepOutcome.COMPLETED, s[3].outcome)
        assertNull(s[4].outcome)
        assertEquals(SetupStep.DEFAULT_APPS, flow().current())
    }

    @Test
    fun redoReopensOneCompletedStepAndSurvivesRestart() {
        val f = flow()
        order.forEach { f.complete(it) }
        assertEquals(null, f.reenter())
        assertEquals(SetupStep.PERMISSIONS, f.redo(SetupStep.PERMISSIONS))
        val again = flow()
        assertEquals(SetupStep.PERMISSIONS, again.current())
        assertEquals(StepOutcome.COMPLETED, again.statuses()[4].outcome)
        assertEquals(SetupAdvance.Recorded(null), again.complete(SetupStep.PERMISSIONS))
    }

    // REQ-SYS-123, REQ-SYS-121: driving gate
    @Test
    fun interactiveStepsAreBlockedUnlessParked() {
        val f = flow()
        for (blocked in listOf(DrivingState.MOVING, DrivingState.STOPPED, DrivingState.UNKNOWN)) {
            state = blocked
            val r = f.complete(SetupStep.DEFAULT_HOME)
            assertTrue(blocked.name, r is SetupAdvance.Blocked)
            assertFalse((r as SetupAdvance.Blocked).decision.isAllowed)
        }
        assertEquals(0, store.saves)
        state = DrivingState.PARKED
        assertEquals(SetupAdvance.Recorded(SetupStep.DEFAULT_APPS), f.complete(SetupStep.DEFAULT_HOME))
    }

    @Test
    fun unknownCountsAsMovingByDefault() {
        state = DrivingState.UNKNOWN
        val f = flow()
        assertEquals(PolicyDecision.Blocked(BlockReason.UNKNOWN), f.gate(SetupStep.PERFORMANCE))
        assertTrue(flow(unknown = UnknownPolicy.AS_PARKED).gate(SetupStep.PERFORMANCE).isAllowed)
    }

    @Test
    fun unitStepNeedsNoInteractionAndIsNeverBlocked() {
        state = DrivingState.MOVING
        val f = flow()
        f.skip(SetupStep.DEFAULT_HOME)
        f.skip(SetupStep.DEFAULT_APPS)
        f.skip(SetupStep.PERMISSIONS)
        assertEquals(SetupAdvance.Recorded(SetupStep.PERFORMANCE), f.complete(SetupStep.UNIT_CHECK))
    }

    @Test
    fun flowRegistersItsOwnPolicyAction() {
        val inputs = DrivingInputs(source)
        val policy = DrivingPolicy(inputs, PassengerOverride(FakeClock(), inputs).status)
        assertFalse(policy.isRegistered(SetupFlow.ACTION))
        SetupFlow(store, policy, registry)
        assertTrue(policy.isRegistered(SetupFlow.ACTION))
    }

    // REQ-CORE-040: permission step generated from the registry (REQ-CORE-041)
    @Test
    fun permissionItemsComeFromEnabledFeaturesOnly() {
        val f = flow()
        assertTrue(f.permissionItems(emptySet()).isEmpty())
        assertEquals(listOf(FeaturePermissions.LOCATION), f.permissionItems(setOf("nav")))
        assertEquals(
            listOf(FeaturePermissions.LOCATION, FeaturePermissions.NOTIFICATION_ACCESS),
            f.permissionItems(setOf("nav", "media")),
        )
    }
}
