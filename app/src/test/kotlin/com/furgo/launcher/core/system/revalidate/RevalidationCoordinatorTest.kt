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
    private val queue = ArrayDeque<Pair<() -> Unit, () -> Unit>>()
    private val scheduler = RevalidationScheduler { work, deliver -> queue.addLast(work to deliver) }
    private val coordinator = RevalidationCoordinator(clock, scheduler) { id, state ->
        published += id to state
        sinkFailure?.let { throw it }
    }

    private fun step(): Boolean {
        val (work, deliver) = queue.removeFirstOrNull() ?: return false
        work()
        deliver()
        return true
    }

    /** First-frame signal, then every posted step. */
    private fun frame() {
        coordinator.onFirstFrameDrawn()
        while (step()) { /* drain */ }
    }

    private fun last(id: String) = published.last { it.first == id }.second

    // REQ-SYS-003
    @Test fun checksRunOnlyAfterFirstFrameOfAVisibleEvent() {
        val a = FakeCheck("media")
        coordinator.register(a)
        frame()
        coordinator.onVisible()
        assertEquals(0, a.checks)
        frame()
        assertEquals(1, a.checks)
        assertEquals(RevalidationState.Ok, last("media"))
        frame()
        assertEquals(1, a.checks)
    }

    // REQ-SYS-003
    @Test fun repairableCheckRepairsOnceAndClearsOnSuccess() {
        var calls = 0
        val a = FakeCheck("media", result = { if (calls++ == 0) CheckResult.Repairable("Listener lost") else CheckResult.Healthy })
        coordinator.register(a)
        coordinator.onVisible()
        frame()
        frame()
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
        frame()
        assertEquals(RevalidationState.Reason("Access lost", PermissionFix.OPEN_SYSTEM_SCREEN, 5_000L), last("media"))
        assertEquals(1, a.repairs)
    }

    // REQ-SYS-003
    @Test fun repairedButStillBrokenPublishesReason() {
        val a = FakeCheck("media", result = { CheckResult.Repairable("Still lost") }, repairResult = { true })
        coordinator.register(a)
        coordinator.onVisible()
        frame()
        assertEquals(2, a.checks)
        assertEquals(1, a.repairs)
        assertEquals(RevalidationState.Reason("Still lost", null, 5_000L), last("media"))
    }

    // REQ-SYS-003
    @Test fun repairedAndHealthyOnRecheckClears() {
        var calls = 0
        val a = FakeCheck("media", result = { if (calls++ == 0) CheckResult.Repairable("Lost") else CheckResult.Healthy })
        coordinator.register(a)
        coordinator.onVisible()
        frame()
        assertEquals(RevalidationState.Ok, last("media"))
    }

    // REQ-SYS-003
    @Test fun oneCheckPerPostedStepAndHiddenBetweenStepsCancelsTheRest() {
        val a = FakeCheck("a")
        val b = FakeCheck("b")
        coordinator.register(a)
        coordinator.register(b)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        assertEquals(0, a.checks)
        step()
        assertEquals(1, a.checks)
        assertEquals(0, b.checks)
        coordinator.onHidden()
        while (step()) { /* drain */ }
        assertEquals(0, b.checks)
        assertEquals(1, published.size)
    }

    // REQ-SYS-003
    @Test fun newVisibleBetweenStepsCancelsOldRunAndStartsAfterNextFrame() {
        val a = FakeCheck("a")
        val b = FakeCheck("b")
        coordinator.register(a)
        coordinator.register(b)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        step()
        coordinator.onVisible()
        while (step()) { /* drain */ }
        assertEquals(0, b.checks)
        frame()
        assertEquals(2, a.checks)
        assertEquals(1, b.checks)
    }

    // REQ-SYS-003
    @Test fun repeatedVisibleIsANewEvent() {
        val a = FakeCheck("a")
        coordinator.register(a)
        coordinator.onVisible()
        frame()
        coordinator.onVisible()
        frame()
        assertEquals(2, a.checks)
    }

    // REQ-SYS-003
    @Test fun sameReasonKeepsEarlierSinceNanos() {
        val a = FakeCheck("a", result = { CheckResult.Unrepairable("Lost") })
        coordinator.register(a)
        coordinator.onVisible()
        frame()
        clock.advanceMillis(1)
        coordinator.onVisible()
        frame()
        assertEquals(5_000L, (last("a") as RevalidationState.Reason).sinceNanos)
        a.result = { CheckResult.Unrepairable("Other") }
        coordinator.onVisible()
        frame()
        assertEquals(5_000L + 1_000_000L, (last("a") as RevalidationState.Reason).sinceNanos)
    }

    // REQ-SYS-003
    @Test fun unregisterClearsReasonAndInFlightResultIsDropped() {
        lateinit var ha: RevalidationHandle
        val a = FakeCheck("a", result = {
            coordinator.unregister(ha)
            CheckResult.Unrepairable("Lost")
        })
        ha = coordinator.register(a)
        coordinator.onVisible()
        frame()
        assertEquals(listOf("a" to RevalidationState.Ok), published)
        val b = FakeCheck("b", result = { CheckResult.Unrepairable("Lost") })
        val hb = coordinator.register(b)
        coordinator.onVisible()
        frame()
        coordinator.unregister(hb)
        assertEquals(RevalidationState.Ok, last("b"))
    }

    // REQ-SYS-003
    @Test fun checkUnregisteredBeforeItsStepIsSkipped() {
        val a = FakeCheck("a")
        val ha = coordinator.register(a)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        coordinator.unregister(ha)
        while (step()) { /* drain */ }
        assertEquals(0, a.checks)
    }

    // REQ-SYS-003
    @Test fun throwingRepairCountsAsFailed() {
        val a = FakeCheck("media", result = { CheckResult.Repairable("Lost") }, repairResult = { error("boom") })
        coordinator.register(a)
        coordinator.onVisible()
        frame()
        assertEquals(RevalidationState.Reason("Lost", null, 5_000L), last("media"))
    }

    // REQ-SYS-003
    @Test fun repairHappensOncePerVisibleEventAndAgainOnTheNext() {
        val a = FakeCheck("media", result = { CheckResult.Repairable("Lost") }, repairResult = { false })
        coordinator.register(a)
        repeat(3) {
            coordinator.onVisible()
            frame()
            frame()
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
        frame()
        assertEquals(0, a.repairs)
        assertEquals(RevalidationState.Reason("Permission lost", PermissionFix.REQUEST_PERMISSION, 5_000L), last("perm"))
    }

    // REQ-SYS-003
    @Test fun healthyCheckClearsEarlierReason() {
        var broken = true
        val a = FakeCheck("perm", result = { if (broken) CheckResult.Unrepairable("Lost") else CheckResult.Healthy })
        coordinator.register(a)
        coordinator.onVisible()
        frame()
        assertTrue(last("perm") is RevalidationState.Reason)
        broken = false
        coordinator.onHidden()
        coordinator.onVisible()
        frame()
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
        frame()
        throwing = true
        coordinator.onHidden()
        coordinator.onVisible()
        frame()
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
        frame()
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
        frame()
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
        frame()
        assertEquals(0, b.checks)
        assertTrue(published.isEmpty())
    }

    // REQ-SYS-003
    @Test fun lateFirstFrameAfterHiddenRunsNothing() {
        val a = FakeCheck("a")
        coordinator.register(a)
        coordinator.onVisible()
        coordinator.onHidden()
        frame()
        assertEquals(0, a.checks)
        coordinator.onVisible()
        frame()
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
        frame()
        assertEquals(0, late.checks)
        coordinator.onHidden()
        coordinator.onVisible()
        frame()
        assertEquals(1, late.checks)
    }

    // REQ-SYS-003
    @Test fun unregisteredCheckDoesNotRun() {
        val a = FakeCheck("a")
        coordinator.unregister(coordinator.register(a))
        coordinator.onVisible()
        frame()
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
        val handles = List(RevalidationCoordinator.MAX_CHECKS) { coordinator.register(FakeCheck("c$it")) }
        try {
            coordinator.register(FakeCheck("extra"))
            fail("accepted")
        } catch (expected: IllegalStateException) {
        }
        coordinator.unregister(handles[0])
        coordinator.register(FakeCheck("extra"))
    }

    // REQ-SYS-003
    @Test fun reasonTextIsBoundedAndCleaned() {
        val a = FakeCheck("a", result = { CheckResult.Unrepairable("x".repeat(500)) })
        coordinator.register(a)
        coordinator.onVisible()
        frame()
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

    // REQ-SYS-003
    @Test fun throwableOtherThanVmErrorFailsClosedAndOthersStillRun() {
        val a = FakeCheck("a", result = { throw NotImplementedError("x") })
        val b = FakeCheck("b", result = { throw LinkageError("missing class") })
        val c = FakeCheck("c", result = { CheckResult.Repairable("Lost") }, repairResult = { throw LinkageError("x") })
        val d = FakeCheck("d")
        listOf(a, b, c, d).forEach { coordinator.register(it) }
        coordinator.onVisible()
        frame()
        assertEquals(RevalidationState.Reason("Check failed", null, 5_000L), last("a"))
        assertEquals(RevalidationState.Reason("Check failed", null, 5_000L), last("b"))
        assertEquals(RevalidationState.Reason("Lost", null, 5_000L), last("c"))
        assertEquals(RevalidationState.Ok, last("d"))
    }

    // REQ-SYS-003
    @Test fun throwingSinkWithErrorDoesNotStopOthers() {
        sinkFailure = null
        val b = FakeCheck("b")
        val c = RevalidationCoordinator(clock, scheduler) { _, _ -> throw NotImplementedError() }
        c.register(FakeCheck("a"))
        c.register(b)
        c.onVisible()
        c.onFirstFrameDrawn()
        while (step()) { /* drain */ }
        assertEquals(1, b.checks)
    }

    // REQ-SYS-003
    @Test fun vmErrorIsRethrown() {
        val a = FakeCheck("a", result = { throw OutOfMemoryError() })
        coordinator.register(a)
        coordinator.onVisible()
        try {
            frame()
            fail("swallowed")
        } catch (expected: OutOfMemoryError) {
        }
    }

    // REQ-SYS-003
    @Test fun sanitizerReplacesInvisibleAndUnassignedCodePointsIncludingNonBmp() {
        val bad = listOf(
            0x0000, 0x200B, 0x202E, 0x2028, 0x2029, 0xE000, 0x0378, 0xF0000, 0xE0001, 0xE0020, 0xE007F, 0x1D173, 0x1D17A,
        )
        for (cp in bad) {
            assertEquals("cp $cp", "a b", RevalidationCoordinator.clean("a" + u(cp) + "b"))
        }
        assertEquals(u(0x1F600) + " x", RevalidationCoordinator.clean(u(0x1F600, 0xE0041) + "x"))
    }

    // REQ-SYS-003
    @Test fun sanitizerBoundCountsCharsForNonBmp() {
        val text = u(0x1F600).repeat(150)
        val cleaned = RevalidationCoordinator.clean(text)
        assertEquals(RevalidationCoordinator.MAX_REASON_LENGTH, cleaned.length)
    }

    // REQ-SYS-003
    @Test fun publishUsesRegisteredIdEvenIfCheckIdChanges() {
        val a = object : RevalidationCheck {
            var id0 = "first"
            override val id get() = id0
            override fun check(): CheckResult {
                id0 = "Other id!"
                return CheckResult.Healthy
            }

            override fun repair() = true
        }
        coordinator.register(a)
        coordinator.onVisible()
        frame()
        assertEquals(listOf("first" to RevalidationState.Ok), published)
    }

    // REQ-SYS-003
    @Test fun sinkIsNeverReenteredAndCallsFromTheSinkAreDeferred() {
        var depth = 0
        var maxDepth = 0
        var count = 0
        lateinit var c: RevalidationCoordinator
        val owned = HashMap<String, RevalidationHandle>()
        c = RevalidationCoordinator(clock, scheduler) { id, _ ->
            depth++
            maxDepth = maxOf(maxDepth, depth)
            count++
            owned[id]?.let { c.unregister(it) }
            c.onHidden()
            c.unregister(RevalidationHandle("zz"))
            depth--
        }
        val a = FakeCheck("a", result = { CheckResult.Unrepairable("Lost") })
        val b = FakeCheck("b")
        owned["a"] = c.register(a)
        owned["b"] = c.register(b)
        c.onVisible()
        c.onFirstFrameDrawn()
        while (step()) { /* drain */ }
        assertEquals(1, maxDepth)
        assertEquals(0, b.checks)
        assertEquals(2, count)
        c.onVisible()
        c.onFirstFrameDrawn()
        while (step()) { /* drain */ }
        assertEquals(1, b.checks)
    }

    // REQ-SYS-003
    @Test fun lateResultFromARealWorkerThreadAfterHiddenIsDropped() {
        val started = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        var checkThread: Thread? = null
        val a = FakeCheck("a", result = {
            checkThread = Thread.currentThread()
            started.countDown()
            release.await()
            CheckResult.Unrepairable("late")
        })
        val b = FakeCheck("b")
        val delivers = ArrayDeque<() -> Unit>()
        val worker = mutableListOf<Thread>()
        val out = mutableListOf<String>()
        val c = RevalidationCoordinator(clock, { work, deliver ->
            val t = Thread(work)
            worker += t
            delivers.addLast(deliver)
            t.start()
        }) { id, _ -> out += id }
        c.register(a)
        c.register(b)
        c.onVisible()
        c.onFirstFrameDrawn()
        started.await()
        c.onHidden()
        release.countDown()
        worker.single().join()
        delivers.removeFirst()()
        assertTrue(checkThread !== Thread.currentThread())
        assertTrue(out.isEmpty())
        assertEquals(0, b.checks)
        assertTrue(delivers.isEmpty())
    }

    // REQ-SYS-003
    @Test fun hiddenDuringPostRepairRecheckDropsResult() {
        var calls = 0
        val a = FakeCheck("a", result = {
            if (calls++ == 1) coordinator.onHidden()
            CheckResult.Repairable("Lost")
        })
        coordinator.register(a)
        coordinator.onVisible()
        frame()
        assertEquals(2, a.checks)
        assertEquals(1, a.repairs)
        assertTrue(published.isEmpty())
    }

    // REQ-SYS-003
    @Test fun inlineSchedulerIsNotRecursedAndEveryCheckRunsOnce() {
        val c = RevalidationCoordinator(clock, { work, deliver ->
            work()
            deliver()
        }) { id, state -> published += id to state }
        val list = (1..3).map { FakeCheck("c$it") }
        list.forEach { c.register(it) }
        c.onVisible()
        c.onFirstFrameDrawn()
        assertEquals(listOf(1, 1, 1), list.map { it.checks })
        assertEquals(3, published.size)
    }

    // REQ-SYS-003
    @Test fun interruptedCheckRestoresFlagAndFailsClosed() {
        val a = FakeCheck("a", result = { throw InterruptedException() })
        val b = FakeCheck("b")
        coordinator.register(a)
        coordinator.register(b)
        coordinator.onVisible()
        frame()
        assertTrue(Thread.interrupted())
        assertEquals(RevalidationState.Reason("Check failed", null, 5_000L), last("a"))
        assertEquals(RevalidationState.Ok, last("b"))
    }

    // REQ-SYS-003
    @Test fun deferredCallsApplyInOrderAndDeferredRegisterIsValidatedAtCallTime() {
        val errors = mutableListOf<String>()
        val extra = FakeCheck("extra")
        lateinit var c: RevalidationCoordinator
        var first = true
        c = RevalidationCoordinator(clock, scheduler) { id, _ ->
            if (id == "a" && first) {
                first = false
                c.onHidden()
                c.onVisible()
                c.register(extra)
                try {
                    c.register(FakeCheck("extra"))
                } catch (e: IllegalArgumentException) {
                    errors += "dup-pending"
                }
                try {
                    c.register(FakeCheck("a"))
                } catch (e: IllegalArgumentException) {
                    errors += "dup-registered"
                }
            }
        }
        c.register(FakeCheck("a"))
        c.onVisible()
        c.onFirstFrameDrawn()
        while (step()) { /* drain */ }
        assertEquals(listOf("dup-pending", "dup-registered"), errors)
        c.onFirstFrameDrawn()
        while (step()) { /* drain */ }
        assertEquals(1, extra.checks)
    }

    // REQ-SYS-003
    @Test fun vmErrorFromRepairAndFromSinkIsRethrown() {
        val a = FakeCheck("a", result = { CheckResult.Repairable("x") }, repairResult = { throw StackOverflowError() })
        coordinator.register(a)
        coordinator.onVisible()
        try {
            frame()
            fail("swallowed")
        } catch (expected: StackOverflowError) {
        }
        val c = RevalidationCoordinator(clock, scheduler) { _, _ -> throw OutOfMemoryError() }
        c.register(FakeCheck("s"))
        c.onVisible()
        try {
            c.onFirstFrameDrawn()
            while (step()) { /* drain */ }
            fail("swallowed")
        } catch (expected: OutOfMemoryError) {
        }
    }

    // REQ-SYS-003
    @Test fun postFailingBeforeAnyStepFailsClosedAndKeepsFirstFrameArmed() {
        var rejecting = true
        val c = RevalidationCoordinator(clock, { work, deliver ->
            if (rejecting) throw IllegalStateException("rejected")
            queue.addLast(work to deliver)
        }) { id, state -> published += id to state }
        c.register(FakeCheck("a"))
        c.register(FakeCheck("b"))
        c.onVisible()
        c.onFirstFrameDrawn()
        assertEquals(listOf("a", "b"), published.map { it.first })
        assertTrue(published.all { it.second == RevalidationState.Reason("Check failed", null, 5_000L) })
        rejecting = false
        c.onFirstFrameDrawn()
        while (step()) { /* drain */ }
        assertEquals(RevalidationState.Ok, last("a"))
        assertEquals(RevalidationState.Ok, last("b"))
    }

    // REQ-SYS-003
    @Test fun postFailingMidChainFailsClosedForUnrunChecksWithoutLeaking() {
        var posts = 0
        val c = RevalidationCoordinator(clock, { work, deliver ->
            if (++posts == 2) throw IllegalStateException("rejected")
            queue.addLast(work to deliver)
        }) { id, state -> published += id to state }
        val list = listOf(FakeCheck("a"), FakeCheck("b"), FakeCheck("c"))
        list.forEach { c.register(it) }
        c.onVisible()
        c.onFirstFrameDrawn()
        while (step()) { /* drain */ }
        assertEquals(RevalidationState.Ok, published.first { it.first == "a" }.second)
        assertEquals(RevalidationState.Reason("Check failed", null, 5_000L), published.last { it.first == "b" }.second)
        assertEquals(RevalidationState.Reason("Check failed", null, 5_000L), published.last { it.first == "c" }.second)
        assertEquals(listOf(1, 0, 0), list.map { it.checks })
    }

    // REQ-SYS-003
    @Test fun schedulerThatWaitsForTheWorkerThenDeliversInsidePostKeepsTheChain() {
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            val c = RevalidationCoordinator(clock, { work, deliver ->
                executor.submit(work).get()
                deliver()
            }) { id, state -> published += id to state }
            val list = (1..3).map { FakeCheck("c$it") }
            list.forEach { c.register(it) }
            c.onVisible()
            c.onFirstFrameDrawn()
            assertEquals(listOf(1, 1, 1), list.map { it.checks })
            assertEquals(listOf("c1", "c2", "c3"), published.map { it.first })
        } finally {
            executor.shutdownNow()
        }
    }

    // REQ-SYS-003
    @Test fun inlineWorkFollowedByLaterAsyncDeliverRunsOnce() {
        val delivers = ArrayDeque<() -> Unit>()
        val c = RevalidationCoordinator(clock, { work, deliver ->
            work()
            delivers.addLast(deliver)
        }) { id, state -> published += id to state }
        val list = (1..2).map { FakeCheck("c$it") }
        list.forEach { c.register(it) }
        c.onVisible()
        c.onFirstFrameDrawn()
        assertEquals(listOf(1, 0), list.map { it.checks })
        assertTrue(published.isEmpty())
        while (delivers.isNotEmpty()) delivers.removeFirst()()
        assertEquals(listOf(1, 1), list.map { it.checks })
        assertEquals(listOf("c1", "c2"), published.map { it.first })
    }

    // REQ-SYS-003
    @Test fun workerComputedResultIsPublishedAndChainAdvances() {
        val delivers = java.util.concurrent.LinkedBlockingQueue<() -> Unit>()
        val threads = mutableSetOf<Thread>()
        val c = RevalidationCoordinator(clock, { work, deliver ->
            Thread {
                synchronized(threads) { threads += Thread.currentThread() }
                work()
                delivers.put(deliver)
            }.start()
        }) { id, state -> published += id to state }
        val a = FakeCheck("a", result = { CheckResult.Unrepairable("Lost") })
        val b = FakeCheck("b")
        c.register(a)
        c.register(b)
        c.onVisible()
        c.onFirstFrameDrawn()
        repeat(2) { delivers.poll(5, java.util.concurrent.TimeUnit.SECONDS)!!() }
        assertEquals(listOf("a", "b"), published.map { it.first })
        assertEquals(RevalidationState.Ok, last("b"))
        assertTrue(Thread.currentThread() !in threads)
    }

    // REQ-SYS-003
    @Test fun deliverWithoutWorkPublishesCheckFailed() {
        val c = RevalidationCoordinator(clock, { _, deliver -> queue.addLast({} to deliver) }) { id, state ->
            published += id to state
        }
        c.register(FakeCheck("a"))
        c.onVisible()
        c.onFirstFrameDrawn()
        while (step()) { /* drain */ }
        assertEquals(RevalidationState.Reason("Check failed", null, 5_000L), last("a"))
    }

    // REQ-SYS-003
    @Test fun reRegisteredSameInstanceDropsTheOldStep() {
        val a = FakeCheck("a")
        val first = coordinator.register(a)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        coordinator.unregister(first)
        coordinator.register(a)
        while (step()) { /* drain */ }
        assertEquals(0, a.checks)
        assertEquals(listOf("a" to RevalidationState.Ok), published)
    }

    // REQ-SYS-003
    @Test fun reRegisteredInstanceRunsOnTheNextVisibleEvent() {
        val a = FakeCheck("a")
        coordinator.unregister(coordinator.register(a))
        coordinator.register(a)
        coordinator.onVisible()
        frame()
        assertEquals(1, a.checks)
        assertEquals(RevalidationState.Ok, last("a"))
    }

    // REQ-SYS-003
    @Test fun checkUnregisteredByEarlierCheckIsNeverPosted() {
        val b = FakeCheck("b", result = { CheckResult.Repairable("x") })
        lateinit var hb: RevalidationHandle
        val a = FakeCheck("a", result = {
            coordinator.unregister(hb)
            CheckResult.Healthy
        })
        coordinator.register(a)
        hb = coordinator.register(b)
        coordinator.onVisible()
        frame()
        assertEquals(0, b.checks)
        assertEquals(0, b.repairs)
    }

    // REQ-SYS-003
    @Test fun vmErrorFromSinkClearsPendingRegistrationsAndQueue() {
        lateinit var c: RevalidationCoordinator
        val x = FakeCheck("x")
        var armed = true
        c = RevalidationCoordinator(clock, scheduler) { _, _ ->
            if (armed) {
                armed = false
                c.register(x)
                c.onHidden()
                throw OutOfMemoryError()
            }
        }
        c.register(FakeCheck("a"))
        c.onVisible()
        try {
            c.onFirstFrameDrawn()
            while (step()) { /* drain */ }
            fail("swallowed")
        } catch (expected: OutOfMemoryError) {
        }
        c.register(x)
        c.onVisible()
        c.onFirstFrameDrawn()
        while (step()) { /* drain */ }
        assertEquals(1, x.checks)
    }

    private fun sinkThatStartsAnotherEventOnce(c: () -> RevalidationCoordinator): RevalidationSink {
        var armed = true
        return RevalidationSink { id, state ->
            published += id to state
            if (armed) {
                armed = false
                c().onHidden()
                c().onVisible()
                c().onFirstFrameDrawn()
            }
        }
    }

    private fun assertSecondEventRanEverything(c: RevalidationCoordinator, a: FakeCheck, b: FakeCheck) {
        c.onVisible()
        c.onFirstFrameDrawn()
        while (step()) { /* drain */ }
        assertEquals(2, a.checks)
        assertEquals(1, b.checks)
        assertEquals(RevalidationState.Ok, last("b"))
    }

    // REQ-SYS-003
    @Test fun runStartedFromTheSinkInsideAnInlineDeliverIsStillPumped() {
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            lateinit var c: RevalidationCoordinator
            c = RevalidationCoordinator(clock, { work, deliver ->
                executor.submit(work).get()
                deliver()
            }, sinkThatStartsAnotherEventOnce { c })
            val a = FakeCheck("a")
            val b = FakeCheck("b")
            c.register(a)
            c.register(b)
            assertSecondEventRanEverything(c, a, b)
        } finally {
            executor.shutdownNow()
        }
    }

    // REQ-SYS-003
    @Test fun runStartedFromTheSinkWithAFullyInlineSchedulerIsStillPumped() {
        lateinit var c: RevalidationCoordinator
        c = RevalidationCoordinator(clock, { work, deliver ->
            work()
            deliver()
        }, sinkThatStartsAnotherEventOnce { c })
        val a = FakeCheck("a")
        val b = FakeCheck("b")
        c.register(a)
        c.register(b)
        assertSecondEventRanEverything(c, a, b)
    }

    // REQ-SYS-003
    @Test fun runStartedFromACheckBodyWithAnInlineSchedulerIsStillPumped() {
        lateinit var c: RevalidationCoordinator
        c = RevalidationCoordinator(clock, { work, deliver ->
            work()
            deliver()
        }) { id, state -> published += id to state }
        var first = true
        val a = FakeCheck("a", result = {
            if (first) {
                first = false
                c.onHidden()
                c.onVisible()
                c.onFirstFrameDrawn()
            }
            CheckResult.Healthy
        })
        val b = FakeCheck("b")
        c.register(a)
        c.register(b)
        c.onVisible()
        c.onFirstFrameDrawn()
        assertEquals(2, a.checks)
        assertEquals(1, b.checks)
        assertEquals(RevalidationState.Ok, last("b"))
    }

    // REQ-SYS-003
    @Test fun wrongThreadDeliverIsRejectedWithoutConsumingTheStep() {
        val a = FakeCheck("a")
        coordinator.register(a)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        val (work, deliver) = queue.removeFirst()
        work()
        var failure: Throwable? = null
        val t = Thread {
            try {
                deliver()
            } catch (e: IllegalStateException) {
                failure = e
            }
        }
        t.start()
        t.join()
        assertTrue(failure is IllegalStateException)
        assertTrue(published.isEmpty())
        deliver()
        assertEquals(RevalidationState.Ok, last("a"))
    }

    // REQ-SYS-003
    @Test fun repairAndRecheckAreSkippedOnceACancelTokenIsSet() {
        var hid = false
        val a = FakeCheck("a", result = {
            if (!hid) {
                hid = true
                coordinator.onHidden()
            }
            CheckResult.Repairable("Lost")
        })
        coordinator.register(a)
        coordinator.onVisible()
        frame()
        assertEquals(1, a.checks)
        assertEquals(0, a.repairs)
        lateinit var hb: RevalidationHandle
        val b = FakeCheck("b", result = {
            coordinator.unregister(hb)
            CheckResult.Repairable("Lost")
        })
        hb = coordinator.register(b)
        coordinator.onVisible()
        frame()
        assertEquals(1, b.checks)
        assertEquals(0, b.repairs)
    }

    // REQ-SYS-003
    @Test fun sameInstanceReRegisteredBeforeItsTurnIsSkipped() {
        val b = FakeCheck("b")
        lateinit var hb: RevalidationHandle
        val a = FakeCheck("a", result = {
            coordinator.unregister(hb)
            coordinator.register(b)
            CheckResult.Healthy
        })
        coordinator.register(a)
        hb = coordinator.register(b)
        coordinator.onVisible()
        frame()
        assertEquals(0, b.checks)
    }

    // REQ-SYS-003
    @Test fun staleOrForeignHandleCannotUnregisterAnotherOwnersCheck() {
        val old = coordinator.register(FakeCheck("a"))
        coordinator.unregister(old)
        val a = FakeCheck("a", result = { CheckResult.Unrepairable("Lost") })
        val mine = coordinator.register(a)
        coordinator.unregister(old)
        coordinator.unregister(RevalidationHandle("a"))
        val other = RevalidationCoordinator(clock, scheduler) { _, _ -> }
        other.unregister(mine)
        coordinator.onVisible()
        frame()
        assertEquals(1, a.checks)
        assertEquals(RevalidationState.Reason("Lost", null, 5_000L), last("a"))
        coordinator.unregister(mine)
        assertEquals(RevalidationState.Ok, last("a"))
    }

    // REQ-SYS-003
    @Test fun handleFromADeferredRegisterOwnsTheCheckOnceApplied() {
        val own = HashMap<String, RevalidationHandle>()
        val log = mutableListOf<String>()
        lateinit var c: RevalidationCoordinator
        c = RevalidationCoordinator(clock, scheduler) { id, _ ->
            log += id
            if (id == "seed") {
                val h = c.register(FakeCheck("late"))
                own["late"] = h
                c.unregister(h)
            }
        }
        val seed = c.register(FakeCheck("seed"))
        c.unregister(seed)
        assertEquals(listOf("seed", "late"), log)
        assertEquals(1, own.size)
    }

    // REQ-SYS-003
    @Test fun invisibleFillerLettersBecomeSpaces() {
        for (cp in listOf(0x115F, 0x1160, 0x3164, 0xFFA0, 0x2800)) {
            assertEquals("cp $cp", "a b", RevalidationCoordinator.clean("a" + u(cp) + "b"))
            assertEquals("cp $cp", "Check failed", RevalidationCoordinator.clean(u(cp, cp)))
        }
    }

    // REQ-SYS-003
    @Test fun consecutiveCombiningMarksAreCapped() {
        val marks = u(0x301, 0x302, 0x303, 0x304, 0x305)
        assertEquals("e" + u(0x301, 0x302) + "x", RevalidationCoordinator.clean("e" + marks + "x"))
        assertEquals(
            "e" + u(0x301, 0x302) + "f" + u(0x301, 0x302),
            RevalidationCoordinator.clean("e" + marks + "f" + marks),
        )
        assertEquals("a" + u(0x20DD, 0x301), RevalidationCoordinator.clean("a" + u(0x20DD, 0x301, 0x302, 0x303)))
    }

    // REQ-SYS-003
    @Test fun skippedChecksStartTheNextRunSoRapidVisibleEventsCannotStarveThem() {
        val order = mutableListOf<String>()
        val a = FakeCheck("a", result = { order += "a"; CheckResult.Healthy })
        val b = FakeCheck("b", result = { order += "b"; CheckResult.Healthy })
        val c = FakeCheck("c", result = { order += "c"; CheckResult.Healthy })
        coordinator.register(a)
        coordinator.register(b)
        coordinator.register(c)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        step()
        coordinator.onVisible()
        step() // the cancelled step of the first event
        coordinator.onFirstFrameDrawn()
        step()
        assertEquals(listOf("a", "c"), order)
        coordinator.onVisible()
        step()
        coordinator.onFirstFrameDrawn()
        step()
        assertEquals(listOf("a", "c", "b"), order)
        while (step()) { /* drain */ }
        assertEquals(listOf("a", "c", "b", "c", "a"), order)
    }

    // REQ-SYS-003
    @Test fun deferredCallRaisedDuringANestedDrainWaitsForTheWholeDeferredCall() {
        val sync = RevalidationScheduler { work, deliver ->
            work()
            deliver()
        }
        val log = mutableListOf<String>()
        var hiddenQueued = false
        lateinit var c: RevalidationCoordinator
        c = RevalidationCoordinator(clock, sync) { id, _ ->
            log += id
            if (id == "seed") {
                c.onVisible()
                c.onFirstFrameDrawn()
            }
            if (id == "a" && !hiddenQueued) {
                hiddenQueued = true
                c.onHidden()
            }
        }
        val seed = c.register(FakeCheck("seed"))
        c.register(FakeCheck("a", result = { CheckResult.Unrepairable("Lost") }))
        c.register(FakeCheck("b", result = { CheckResult.Unrepairable("Lost") }))
        c.unregister(seed)
        assertEquals(listOf("seed", "a", "b"), log)
    }

    // REQ-SYS-003
    @Test fun virtualMachineErrorFromACheckPublishesFailedForTheRestBeforeRethrowing() {
        val a = FakeCheck("a", result = { throw OutOfMemoryError("boom") })
        val b = FakeCheck("b")
        val c = FakeCheck("c")
        coordinator.register(a)
        coordinator.register(b)
        coordinator.register(c)
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        try {
            step()
            fail("not rethrown")
        } catch (expected: OutOfMemoryError) {
        }
        assertEquals(listOf("a", "b", "c"), published.map { it.first })
        published.forEach { assertEquals(RevalidationState.Reason("Check failed", null, 5_000L), it.second) }
        assertEquals(0, b.checks)
        while (step()) { /* drain */ }
        assertEquals(0, c.checks)
    }

    private fun runEvent() {
        coordinator.onVisible()
        coordinator.onFirstFrameDrawn()
        while (true) {
            val (work, deliver) = queue.removeFirstOrNull() ?: break
            try {
                work()
                deliver()
            } catch (expected: OutOfMemoryError) {
            }
        }
    }

    private fun oks(id: String) = published.count { it.first == id && it.second == RevalidationState.Ok }

    // REQ-SYS-003
    @Test fun fatalCheckRegisteredLastDoesNotStarveTheOthers() {
        val a = FakeCheck("a")
        val b = FakeCheck("b")
        coordinator.register(a)
        coordinator.register(b)
        coordinator.register(FakeCheck("f", result = { throw OutOfMemoryError("boom") }))
        repeat(3) { runEvent() }
        assertEquals(3, a.checks)
        assertEquals(3, b.checks)
        assertEquals(3, oks("a"))
        assertEquals(3, oks("b"))
    }

    // REQ-SYS-003
    @Test fun fatalCheckInTheMiddleLetsTheOthersRunOnLaterEvents() {
        val a = FakeCheck("a")
        val b = FakeCheck("b")
        coordinator.register(a)
        coordinator.register(FakeCheck("f", result = { throw OutOfMemoryError("boom") }))
        coordinator.register(b)
        repeat(3) { runEvent() }
        assertTrue(a.checks >= 2)
        assertTrue(b.checks >= 2)
        assertTrue(oks("a") >= 2)
        assertTrue(oks("b") >= 2)
    }

    // REQ-SYS-003
    @Test fun checkThatNeverDeliversDoesNotStarveTheOthersAcrossEvents() {
        var slowRan = false
        val inline = RevalidationScheduler { work, deliver ->
            work()
            if (!slowRan) deliver()
            slowRan = false
        }
        val c = RevalidationCoordinator(clock, inline) { _, _ -> }
        val a = FakeCheck("a")
        val b = FakeCheck("b")
        c.register(FakeCheck("slow", result = { slowRan = true; CheckResult.Healthy }))
        c.register(a)
        c.register(b)
        repeat(4) {
            c.onVisible()
            c.onFirstFrameDrawn()
        }
        assertEquals(3, a.checks)
        assertEquals(3, b.checks)
    }

    // REQ-SYS-003
    @Test fun fatalCheckWithInlineDeliverSchedulerDoesNotStarveTheOthers() {
        val inline = RevalidationScheduler { work, deliver ->
            work()
            deliver()
        }
        val c = RevalidationCoordinator(clock, inline) { _, _ -> }
        val a = FakeCheck("a")
        val b = FakeCheck("b")
        c.register(a)
        c.register(FakeCheck("f", result = { throw OutOfMemoryError("boom") }))
        c.register(b)
        repeat(3) {
            c.onVisible()
            try {
                c.onFirstFrameDrawn()
            } catch (expected: OutOfMemoryError) {
            }
        }
        assertTrue(a.checks >= 2)
        assertTrue(b.checks >= 2)
    }

    // REQ-SYS-003
    @Test fun nextEventAfterAFatalErrorStartsClean() {
        var boom = true
        val f = FakeCheck("f", result = { if (boom) throw OutOfMemoryError("boom") else CheckResult.Healthy })
        coordinator.register(f)
        coordinator.register(FakeCheck("a"))
        runEvent()
        assertEquals(RevalidationState.Reason("Check failed", null, 5_000L), last("f"))
        assertEquals(RevalidationState.Reason("Check failed", null, 5_000L), last("a"))
        boom = false
        runEvent()
        assertEquals(RevalidationState.Ok, last("f"))
        assertEquals(RevalidationState.Ok, last("a"))
    }

    // REQ-SYS-003
    @Test fun reRegisteredCheckIsNotMovedToTheFrontOfTheOrder() {
        val order = mutableListOf<String>()
        val ha = coordinator.register(FakeCheck("a"))
        coordinator.register(FakeCheck("b", result = { order += "b"; CheckResult.Healthy }))
        runEvent()
        coordinator.unregister(ha)
        coordinator.register(FakeCheck("a", result = { order += "a"; CheckResult.Healthy }))
        order.clear()
        runEvent()
        assertEquals(listOf("b", "a"), order)
    }

    // REQ-SYS-003
    @Test fun unregisteringAPendingHandleCancelsTheDeferredAdd() {
        val sync = RevalidationScheduler { work, deliver ->
            work()
            deliver()
        }
        lateinit var pending: RevalidationHandle
        lateinit var c: RevalidationCoordinator
        val late = FakeCheck("late")
        c = RevalidationCoordinator(clock, sync) { id, _ ->
            if (id == "seed") {
                c.onVisible()
                c.onFirstFrameDrawn()
                pending = c.register(late)
            }
        }
        val seed = c.register(FakeCheck("seed"))
        c.register(FakeCheck("x", result = {
            c.unregister(pending)
            CheckResult.Healthy
        }))
        c.unregister(seed)
        c.onVisible()
        c.onFirstFrameDrawn()
        assertEquals(0, late.checks)
        c.register(FakeCheck("late"))
    }

    // REQ-SYS-003
    @Test fun everyRemainingCardIsFailedEvenWhenTheSinkThrowsDuringAFatalError() {
        val seen = mutableListOf<String>()
        val c = RevalidationCoordinator(clock, scheduler) { id, _ ->
            seen += id
            if (id == "b") throw StackOverflowError("sink")
        }
        c.register(FakeCheck("a", result = { throw OutOfMemoryError("boom") }))
        c.register(FakeCheck("b"))
        c.register(FakeCheck("c"))
        c.onVisible()
        c.onFirstFrameDrawn()
        try {
            step()
            fail("not rethrown")
        } catch (e: OutOfMemoryError) {
            assertEquals(1, e.suppressed.size)
            assertTrue(e.suppressed[0] is StackOverflowError)
        }
        assertEquals(listOf("a", "b", "c"), seen)
    }

    // REQ-SYS-003
    @Test fun combiningMarksWithoutABaseAreDropped() {
        val two = u(0x301, 0x302)
        assertEquals("e" + two + " x", RevalidationCoordinator.clean("e" + two + u(0x3164) + two + "x"))
        assertEquals("e" + two, RevalidationCoordinator.clean("e" + two + u(0x3164) + two))
        assertEquals("a", RevalidationCoordinator.clean(two + "a"))
    }
}
