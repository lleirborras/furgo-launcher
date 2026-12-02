package com.furgo.launcher.core.system.memory

import com.furgo.launcher.core.common.u
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeCache(
    override val id: String,
    override val priority: TrimPriority = TrimPriority.EVICT_LATE,
    override val rebuildable: Boolean = true,
    override val persisted: Boolean = false,
    private val failing: Boolean = false,
    private val error: Throwable? = null,
    private val onClear: () -> Unit = {},
) : TrimmableCache {
    var clears = 0
    override fun clear() {
        clears++
        onClear()
        error?.let { throw it }
        if (failing) throw IllegalStateException("boom")
    }
}

class TrimPolicyTest {
    private val policy = TrimPolicy()

    // REQ-SYS-040
    @Test fun uiHiddenClearsEveryRegisteredCache() {
        val a = FakeCache("icons", TrimPriority.EVICT_FIRST)
        val b = FakeCache("art", TrimPriority.EVICT_LATE)
        policy.register(a)
        policy.register(b)
        val r = policy.onTrim(TrimLevel.UI_HIDDEN)
        assertEquals(listOf("icons", "art"), r.cleared)
        assertEquals(1, a.clears)
        assertEquals(1, b.clears)
    }

    // REQ-SYS-040
    @Test fun mildLevelsClearOnlyEvictFirst() {
        val a = FakeCache("icons", TrimPriority.EVICT_FIRST)
        val b = FakeCache("art", TrimPriority.EVICT_LATE)
        policy.register(a)
        policy.register(b)
        policy.onTrim(TrimLevel.RUNNING_MODERATE)
        policy.onTrim(TrimLevel.RUNNING_LOW)
        assertEquals(2, a.clears)
        assertEquals(0, b.clears)
    }

    // REQ-SYS-040
    @Test fun severeLevelsClearEverything() {
        val b = FakeCache("art")
        policy.register(b)
        for (l in listOf(TrimLevel.RUNNING_CRITICAL, TrimLevel.BACKGROUND, TrimLevel.MODERATE, TrimLevel.COMPLETE)) {
            policy.onTrim(l)
        }
        assertEquals(4, b.clears)
    }

    // REQ-SYS-040
    @Test fun unknownLevelsFailClosedAndClearEverything() {
        val b = FakeCache("art")
        policy.register(b)
        for (l in listOf(-1, 0, 7, 19, 21, 1000, Int.MIN_VALUE, Int.MAX_VALUE)) policy.onTrim(l)
        assertEquals(8, b.clears)
    }

    // REQ-SYS-040
    @Test fun nonRebuildableItemIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { policy.register(FakeCache("x", rebuildable = false)) }
        assertTrue(policy.registeredIds().isEmpty())
    }

    // REQ-SYS-040
    @Test fun persistedItemIsRejectedEvenIfMarkedRebuildable() {
        assertThrows(IllegalArgumentException::class.java) { policy.register(FakeCache("x", persisted = true)) }
        assertTrue(policy.registeredIds().isEmpty())
    }

    // REQ-SYS-040
    @Test fun malformedIdsAreRejected() {
        val bad = listOf(
            "", " ", "A", "-a", ".a", "a b", "a/b", "a\n", "a" + u(0x0430), u(0x202E) + "a", "a".repeat(65),
        )
        for (id in bad) {
            assertThrows("id: $id", IllegalArgumentException::class.java) { policy.register(FakeCache(id)) }
        }
        assertTrue(policy.registeredIds().isEmpty())
        policy.register(FakeCache("a".repeat(64)))
        policy.register(FakeCache("plugin.icons_v2-x"))
    }

    // REQ-SYS-040
    @Test fun duplicateIdIsRejectedAndFirstKept() {
        val first = FakeCache("icons")
        policy.register(first)
        assertThrows(IllegalArgumentException::class.java) { policy.register(FakeCache("icons")) }
        policy.onTrim(TrimLevel.UI_HIDDEN)
        assertEquals(1, first.clears)
    }

    // REQ-SYS-040
    @Test fun registryIsCapped() {
        repeat(TrimPolicy.MAX_CACHES) { policy.register(FakeCache("c$it")) }
        assertThrows(IllegalStateException::class.java) { policy.register(FakeCache("extra")) }
        assertEquals(TrimPolicy.MAX_CACHES, policy.registeredIds().size)
    }

    // REQ-SYS-040
    @Test fun failingCacheDoesNotStopOthers() {
        val bad = FakeCache("bad", failing = true)
        val good = FakeCache("good")
        policy.register(bad)
        policy.register(good)
        val r = policy.onTrim(TrimLevel.UI_HIDDEN)
        assertEquals(listOf("good"), r.cleared)
        assertEquals(listOf("bad"), r.failed)
        assertEquals(1, good.clears)
    }

    // REQ-SYS-040
    @Test fun unregisterStopsClearingAndFreesSlot() {
        val a = FakeCache("a")
        val handle = policy.register(a)
        assertTrue(handle.unregister())
        assertFalse(handle.unregister())
        policy.onTrim(TrimLevel.UI_HIDDEN)
        assertEquals(0, a.clears)
        policy.register(FakeCache("a"))
    }

    // REQ-SYS-040
    @Test fun trimLevelsMatchPlatformValues() {
        assertEquals(
            listOf(5, 10, 15, 20, 40, 60, 80),
            listOf(
                TrimLevel.RUNNING_MODERATE, TrimLevel.RUNNING_LOW, TrimLevel.RUNNING_CRITICAL,
                TrimLevel.UI_HIDDEN, TrimLevel.BACKGROUND, TrimLevel.MODERATE, TrimLevel.COMPLETE,
            ),
        )
    }

    // REQ-SYS-040
    @Test fun errorThrownByClearIsContainedAndOthersStillClear() {
        val bad = FakeCache("bad", error = NotImplementedError("x"))
        val good = FakeCache("good")
        policy.register(bad)
        policy.register(good)
        val r = policy.onTrim(TrimLevel.UI_HIDDEN)
        assertEquals(listOf("good"), r.cleared)
        assertEquals(listOf("bad"), r.failed)
    }

    // REQ-SYS-040
    @Test fun virtualMachineErrorIsRethrown() {
        policy.register(FakeCache("oom", error = OutOfMemoryError()))
        assertThrows(OutOfMemoryError::class.java) { policy.onTrim(TrimLevel.UI_HIDDEN) }
    }

    // REQ-SYS-040
    @Test fun idAndPriorityAreSnapshottedAtRegistration() {
        var id = "first"
        var prio = TrimPriority.EVICT_FIRST
        val c = object : TrimmableCache {
            override val id get() = id
            override val rebuildable = true
            override val persisted = false
            override val priority get() = prio
            override fun clear() {}
        }
        policy.register(c)
        id = "../evil"
        prio = TrimPriority.EVICT_LATE
        val r = policy.onTrim(TrimLevel.RUNNING_LOW)
        assertEquals(listOf("first"), r.cleared)
    }

    // REQ-SYS-040
    @Test fun registerAndUnregisterInsideClearDoNotDeadlockOrChangeTargets() {
        val late = FakeCache("late")
        var lateHandle: TrimRegistration? = null
        val first = FakeCache("first", onClear = {
            lateHandle?.unregister()
            policy.register(FakeCache("added"))
        })
        policy.register(first)
        lateHandle = policy.register(late)
        val r = policy.onTrim(TrimLevel.UI_HIDDEN)
        assertEquals(listOf("first", "late"), r.cleared)
        assertEquals(1, late.clears)
        assertEquals(listOf("first", "added"), policy.registeredIds())
    }

    // REQ-SYS-040
    @Test fun interruptFlagIsRestoredAndOthersStillClear() {
        val bad = FakeCache("bad", error = InterruptedException())
        val good = FakeCache("good")
        policy.register(bad)
        policy.register(good)
        try {
            val r = policy.onTrim(TrimLevel.UI_HIDDEN)
            assertTrue(Thread.currentThread().isInterrupted)
            assertEquals(listOf("bad"), r.failed)
            assertEquals(1, good.clears)
        } finally {
            Thread.interrupted()
        }
    }

    // REQ-SYS-040
    @Test fun policyStaysUsableAfterRethrownVirtualMachineError() {
        var fail = true
        val oom = FakeCache("oom", onClear = { if (fail) throw OutOfMemoryError() })
        val other = FakeCache("other")
        val oomHandle = policy.register(oom)
        policy.register(other)
        assertThrows(OutOfMemoryError::class.java) { policy.onTrim(TrimLevel.UI_HIDDEN) }
        assertEquals(0, other.clears)
        fail = false
        val r = policy.onTrim(TrimLevel.UI_HIDDEN)
        assertEquals(listOf("oom", "other"), r.cleared)
        assertTrue(oomHandle.unregister())
        policy.register(FakeCache("oom"))
    }

    // REQ-SYS-040
    @Test fun handleUnregistersOnlyItsOwnRegistration() {
        val first = policy.register(FakeCache("a"))
        assertTrue(first.unregister())
        assertFalse(first.unregister())
        val second = policy.register(FakeCache("a"))
        assertFalse(first.unregister())
        assertEquals(listOf("a"), policy.registeredIds())
        assertTrue(second.unregister())
        assertTrue(policy.registeredIds().isEmpty())
    }

    // REQ-SYS-040
    @Test fun coreIdNamespaceIsReserved() {
        assertThrows(IllegalArgumentException::class.java) { policy.register(FakeCache("core.icons")) }
        assertThrows(IllegalArgumentException::class.java) { policy.registerCore(FakeCache("icons")) }
        assertThrows(IllegalArgumentException::class.java) { policy.registerCore(FakeCache("core.", rebuildable = false)) }
        assertTrue(policy.registeredIds().isEmpty())
        val h = policy.registerCore(FakeCache("core.icons"))
        assertThrows(IllegalArgumentException::class.java) { policy.registerCore(FakeCache("core.icons")) }
        assertEquals(listOf("core.icons"), policy.registeredIds())
        assertTrue(h.unregister())
    }
}
