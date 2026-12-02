package com.furgo.launcher.core.system.revalidate

import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.common.u
import com.furgo.launcher.core.state.features.PermissionFix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private class FakeCheck(
    override val id: String,
    var result: () -> CheckResult = { CheckResult.Healthy },
    var repairResult: () -> Boolean = { true },
) : RevalidationCheck {
    var checks = 0
    var repairs = 0
    override fun check(): CheckResult {
        checks++
        return result()
    }

    override fun repair(): Boolean {
        repairs++
        return repairResult()
    }
}

class RevalidationCoordinatorTest {
    private val clock = FakeClock(monotonicNanos = 5_000L)
    private val published = mutableListOf<Pair<String, RevalidationState>>()
    private var sinkFailure: RuntimeException? = null
    private val coordinator = RevalidationCoordinator(clock) { id, state ->
        published += id to state
        sinkFailure?.let { throw it }
    }

    private fun last(id: String) = published.last { it.first == id }.second

    // REQ-SYS-003
    @Test fun checksRunOnlyAfterFirstFrameOfAVisibleEvent() {
        val a = FakeCheck("media")
        coordinator.register(a)
        coordinator.onFirstFrameDrawn()
        coordinator.onVisible()
        assertEquals(0, a.checks)
        coordinator.onFirstFrameDrawn()
        assertEquals(1, a.checks)
        assertEquals(RevalidationState.Ok, last("media"))
        coordinator.onFirstFrameDrawn()
        assertEquals(1, a.checks)
    }

    // REQ-SYS-003
    @Test fun repairableCheckRepairsOnceAndClearsOnSuccess() {
        val a = FakeCheck("media", result = { CheckResult.Repairable("Listener lost") })
        coordinator.register(a)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        coordinator.onFirstFrameDrawn()
        assertEquals(1, a.repairs)
        assertEquals(RevalidationState.Ok, last("media"))
    }

    // REQ-SYS-003
    @Test fun failedRepairPublishesReasonWithFix() {
        val a = FakeCheck(
            "media",
            result = { CheckResult.Repairable("Access lost", PermissionFix.OPEN_SYSTEM_SCREEN) },
            repairResult = { false },
        )
        coordinator.register(a)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        assertEquals(RevalidationState.Reason("Access lost", PermissionFix.OPEN_SYSTEM_SCREEN, 5_000L), last("media"))
    }

    // REQ-SYS-003
    @Test fun throwingRepairCountsAsFailed() {
        val a = FakeCheck("media", result = { CheckResult.Repairable("Lost") }, repairResult = { error("boom") })
        coordinator.register(a)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        assertEquals(RevalidationState.Reason("Lost", null, 5_000L), last("media"))
    }

    // REQ-SYS-003
    @Test fun repairHappensOncePerVisibleEventAndAgainOnTheNext() {
        val a = FakeCheck("media", result = { CheckResult.Repairable("Lost") }, repairResult = { false })
        coordinator.register(a)
        repeat(3) {
            coordinator.onVisible()
            coordinator.onFirstFrameDrawn()
            coordinator.onFirstFrameDrawn()
            coordinator.onVisible()
            coordinator.onHidden()
        }
        assertEquals(3, a.repairs)
        assertEquals(3, a.checks)
    }

    // REQ-SYS-003
    @Test fun unrepairableCheckPublishesReasonWithoutRepair() {
        val a = FakeCheck("perm", result = { CheckResult.Unrepairable("Permission lost", PermissionFix.REQUEST_PERMISSION) })
        coordinator.register(a)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        assertEquals(0, a.repairs)
        assertEquals(RevalidationState.Reason("Permission lost", PermissionFix.REQUEST_PERMISSION, 5_000L), last("perm"))
    }

    // REQ-SYS-003
    @Test fun healthyCheckClearsEarlierReason() {
        var broken = true
        val a = FakeCheck("perm", result = { if (broken) CheckResult.Unrepairable("Lost") else CheckResult.Healthy })
        coordinator.register(a)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        assertTrue(last("perm") is RevalidationState.Reason)
        broken = false
        coordinator.onHidden()
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        assertEquals(RevalidationState.Ok, last("perm"))
    }

    // REQ-SYS-003
    @Test fun throwingCheckDoesNotStopOthersAndReplacesStaleReason() {
        var throwing = false
        val a = FakeCheck("a", result = { if (throwing) error("boom") else CheckResult.Unrepairable("Old reason") })
        val b = FakeCheck("b")
        coordinator.register(a)
        coordinator.register(b)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        throwing = true
        coordinator.onHidden()
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        assertEquals(RevalidationState.Reason("Check failed", null, 5_000L), last("a"))
        assertEquals(2, b.checks)
        assertEquals(RevalidationState.Ok, last("b"))
    }

    // REQ-SYS-003
    @Test fun throwingSinkDoesNotStopOtherChecks() {
        sinkFailure = IllegalStateException("sink")
        val a = FakeCheck("a")
        val b = FakeCheck("b")
        coordinator.register(a)
        coordinator.register(b)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        assertEquals(1, b.checks)
        assertEquals(2, published.size)
    }

    // REQ-SYS-003
    @Test fun hiddenCancelsPendingChecks() {
        val b = FakeCheck("b")
        val a = FakeCheck("a", result = {
            coordinator.onHidden()
            CheckResult.Unrepairable("late")
        })
        coordinator.register(a)
        coordinator.register(b)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        assertEquals(1, a.checks)
        assertEquals(0, b.checks)
        assertTrue(published.isEmpty())
    }

    // REQ-SYS-003
    @Test fun hiddenDuringRepairSkipsPublishAndNextChecks() {
        val b = FakeCheck("b")
        val a = FakeCheck(
            "a",
            result = { CheckResult.Repairable("Lost") },
            repairResult = {
                coordinator.onHidden()
                false
            },
        )
        coordinator.register(a)
        coordinator.register(b)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        assertEquals(0, b.checks)
        assertTrue(published.isEmpty())
    }

    // REQ-SYS-003
    @Test fun lateFirstFrameAfterHiddenRunsNothing() {
        val a = FakeCheck("a")
        coordinator.register(a)
        coordinator.onVisible()
        coordinator.onHidden()
        coordinator.onFirstFrameDrawn()
        assertEquals(0, a.checks)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        assertEquals(1, a.checks)
    }

    // REQ-SYS-003
    @Test fun checkRegisteredMidRunWaitsForTheNextEvent() {
        val late = FakeCheck("late")
        val a = FakeCheck("a", result = {
            coordinator.register(late)
            CheckResult.Healthy
        })
        coordinator.register(a)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        assertEquals(0, late.checks)
        coordinator.onHidden()
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        assertEquals(1, late.checks)
    }

    // REQ-SYS-003
    @Test fun unregisteredCheckDoesNotRun() {
        val a = FakeCheck("a")
        coordinator.register(a)
        coordinator.unregister("a")
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        assertEquals(0, a.checks)
    }

    // REQ-SYS-003
    @Test fun registrationValidatesIdsAndDuplicates() {
        for (bad in listOf("", "Upper", "a b", "a".repeat(65), "caf" + u(0xE9), "a" + u(0x202E))) {
            try {
                coordinator.register(FakeCheck(bad))
                fail("accepted $bad")
            } catch (expected: IllegalArgumentException) {
            }
        }
        coordinator.register(FakeCheck("a".repeat(64)))
        coordinator.register(FakeCheck("ok.id-1-x"))
        try {
            coordinator.register(FakeCheck("ok.id-1-x"))
            fail("duplicate accepted")
        } catch (expected: IllegalArgumentException) {
        }
    }

    // REQ-SYS-003
    @Test fun registrationsAreBounded() {
        repeat(RevalidationCoordinator.MAX_CHECKS) { coordinator.register(FakeCheck("c$it")) }
        try {
            coordinator.register(FakeCheck("extra"))
            fail("accepted")
        } catch (expected: IllegalStateException) {
        }
        coordinator.unregister("c0")
        coordinator.register(FakeCheck("extra"))
    }

    // REQ-SYS-003
    @Test fun reasonTextIsBoundedAndCleaned() {
        val a = FakeCheck("a", result = { CheckResult.Unrepairable("x".repeat(500)) })
        coordinator.register(a)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        assertEquals(RevalidationCoordinator.MAX_REASON_LENGTH, (last("a") as RevalidationState.Reason).reason.length)
        assertEquals("a b" + " " + "c", RevalidationCoordinator.clean("a\nb" + u(0x202E) + "c"))
        assertEquals("Check failed", RevalidationCoordinator.clean("   "))
        assertEquals("Check failed", RevalidationCoordinator.clean(""))
    }

    // REQ-SYS-003
    @Test fun reasonCutNeverSplitsASurrogatePair() {
        val pair = u(0x1F600)
        val text = "x".repeat(RevalidationCoordinator.MAX_REASON_LENGTH - 1) + pair
        assertEquals(RevalidationCoordinator.MAX_REASON_LENGTH - 1, RevalidationCoordinator.clean(text).length)
        assertEquals(pair, RevalidationCoordinator.clean(pair + u(0xD800)))
        assertEquals("ab", RevalidationCoordinator.clean("a" + u(0xDC00) + "b"))
    }
}
