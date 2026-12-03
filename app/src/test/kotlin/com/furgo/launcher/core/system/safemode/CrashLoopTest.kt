package com.furgo.launcher.core.system.safemode

import com.furgo.launcher.core.common.FakeClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val OWN_PACKAGE = "com.furgo.launcher"

private fun comp(pkg: String, cls: String) = ThirdPartyComponent.of(pkg, cls, OWN_PACKAGE)

private class FakeStore(var state: CrashLoopState = CrashLoopState()) : CrashLoopStore {
    override fun load() = state
    override fun save(state: CrashLoopState) {
        this.state = state
    }
}

class CrashLoopTest {
    private val clock = FakeClock(monotonicNanos = 1_000_000_000_000L)
    private val store = FakeStore()
    private val config = CrashLoopConfig(maxCrashes = 3, windowMillis = 60_000L)
    private val detector = CrashLoopDetector(store, clock, config)
    private val a = comp("org.example.plugin", "A")
    private val b = comp("org.example.other", "B")

    /** Start, then crash [afterMillis] later. Returns the decision for that start. */
    private fun startAndCrash(afterMillis: Long, component: ThirdPartyComponent? = null): SafeModeDecision {
        val decision = detector.onStart()
        clock.advanceMillis(afterMillis)
        detector.recordCrash(component)
        return decision
    }

    // REQ-SYS-050
    @Test fun defaultsAreThreeCrashesInSixtySeconds() {
        val c = CrashLoopConfig()
        assertEquals(3, c.maxCrashes)
        assertEquals(60_000L, c.windowMillis)
    }

    // REQ-SYS-050
    @Test fun nCrashesWithinWindowTriggerSafeModeOnNextStart() {
        repeat(3) { assertEquals(SafeModeDecision.Normal, startAndCrash(5_000)) }
        assertEquals(SafeModeDecision.SuspendAll, detector.onStart())
    }

    // REQ-SYS-050
    @Test fun oneCrashFewerThanNStaysNormal() {
        repeat(2) { startAndCrash(5_000) }
        assertEquals(SafeModeDecision.Normal, detector.onStart())
    }

    // REQ-SYS-050
    @Test fun crashAtExactlyWindowCounts() {
        repeat(2) { startAndCrash(5_000) }
        startAndCrash(60_000)
        assertTrue(detector.onStart().isSafeMode)
    }

    // REQ-SYS-050
    @Test fun crashOneMillisecondPastWindowDoesNotCount() {
        repeat(2) { startAndCrash(5_000) }
        startAndCrash(60_001)
        assertFalse(detector.onStart().isSafeMode)
    }

    // REQ-SYS-050
    @Test fun crashesSpreadBeyondWindowNeverTrigger() {
        repeat(10) { assertEquals(SafeModeDecision.Normal, startAndCrash(90_000)) }
        assertEquals(SafeModeDecision.Normal, detector.onStart())
    }

    // REQ-SYS-050
    @Test fun lateCrashResetsTheCount() {
        repeat(2) { startAndCrash(5_000) }
        startAndCrash(120_000)
        startAndCrash(5_000)
        assertEquals(SafeModeDecision.Normal, detector.onStart())
    }

    // REQ-SYS-050
    @Test fun stableRunPastWindowResetsTheCount() {
        repeat(2) { startAndCrash(5_000) }
        detector.onStart()
        clock.advanceMillis(30_000)
        assertFalse(detector.checkStable())
        assertEquals(2, store.state.crashes.size)
        clock.advanceMillis(30_001)
        assertTrue(detector.checkStable())
        assertTrue(store.state.crashes.isEmpty())
        startAndCrash(5_000)
        assertEquals(SafeModeDecision.Normal, detector.onStart())
    }

    // REQ-SYS-050
    @Test fun safeModePersistsAcrossStartsUntilReenabled() {
        repeat(3) { startAndCrash(1_000) }
        assertEquals(SafeModeDecision.SuspendAll, detector.onStart())
        assertTrue(store.state.crashes.isEmpty())
        assertEquals(SafeModeDecision.SuspendAll, detector.onStart())
        clock.advanceMillis(600_000)
        detector.checkStable()
        assertEquals(SafeModeDecision.SuspendAll, detector.onStart())
    }

    // REQ-SYS-050
    @Test fun crashDuringSafeModeStartKeepsSafeMode() {
        repeat(3) { startAndCrash(1_000) }
        assertTrue(detector.onStart().isSafeMode)
        clock.advanceMillis(1_000)
        detector.recordCrash()
        assertEquals(SafeModeDecision.SuspendAll, detector.onStart())
    }

    // REQ-SYS-050
    @Test fun reenableAllReturnsToNormal() {
        repeat(3) { startAndCrash(1_000) }
        detector.onStart()
        detector.reenableAll()
        assertEquals(SafeModeDecision.Normal, detector.onStart())
    }

    // REQ-SYS-051
    @Test fun reenableOneLeavesOthersSuspended() {
        startAndCrash(1_000, a)
        startAndCrash(1_000, b)
        startAndCrash(1_000, a)
        assertEquals(SafeModeDecision.SuspendComponents(setOf(a, b)), detector.onStart())
        assertTrue(detector.reenable(a))
        assertEquals(SafeModeDecision.SuspendComponents(setOf(b)), detector.onStart())
        assertFalse(detector.reenable(a))
        assertTrue(detector.reenable(b))
        assertEquals(SafeModeDecision.Normal, detector.onStart())
    }

    // REQ-SYS-051
    @Test fun unattributedSuspensionCannotBeLiftedPerItem() {
        repeat(3) { startAndCrash(1_000) }
        detector.onStart()
        assertFalse(detector.reenable(a))
        assertEquals(SafeModeDecision.SuspendAll, detector.onStart())
    }

    // REQ-SYS-051
    @Test fun faultyComponentStaysSuspendedThenLoopEscalatesToSuspendAll() {
        repeat(3) { startAndCrash(1_000, a) }
        assertEquals(SafeModeDecision.SuspendComponents(setOf(a)), detector.onStart())
        clock.advanceMillis(1_000)
        detector.recordCrash(a)
        assertEquals(SafeModeDecision.SuspendComponents(setOf(a)), detector.onStart())
        repeat(2) { startAndCrash(1_000, a) }
        assertEquals(SafeModeDecision.SuspendAll, detector.onStart())
    }

    // REQ-SYS-050
    @Test fun persistedCrashListIsCappedAtMaxCrashes() {
        repeat(10) { CrashLoopDetector(store, clock, config).recordCrash() }
        assertEquals(3, store.state.crashes.size)
    }

    // REQ-SYS-050
    @Test fun secondCrashInSameStartIsIgnored() {
        detector.onStart()
        clock.advanceMillis(1_000)
        detector.recordCrash()
        detector.recordCrash()
        detector.recordCrash()
        assertEquals(1, store.state.crashes.size)
    }

    // REQ-SYS-050
    @Test fun crashBeforeOnStartInThisProcessIsCounted() {
        val fresh = CrashLoopDetector(store, clock, config)
        fresh.recordCrash(a)
        assertEquals(listOf(CrashRecord(a)), store.state.crashes)
    }

    // REQ-SYS-050
    @Test fun checkStableAfterRebootClearsStaleCount() {
        repeat(2) { startAndCrash(5_000) }
        detector.onStart()
        clock.reboot(1_000L)
        assertTrue(detector.checkStable())
        assertTrue(store.state.crashes.isEmpty())
    }

    // REQ-SYS-051
    @Test fun noDecisionCanNameFirstPartyOrMalformedComponents() {
        val bad = listOf(
            "com.furgo.launcher" to "Gate",
            "com.furgo.launcher.core.driving" to "DrivingGate",
            "com.furgo.launcher.camera" to "ReverseCamera",
            "" to "X",
            "com.x" to " ",
            "nodot" to "X",
            "com.x" to "Bad Name",
            "com.x/y" to "Z",
            "com.x" to "a".repeat(256),
            "com.x\n" to "Z",
        )
        for ((pkg, cls) in bad) {
            assertTrue("$pkg/$cls", runCatching { comp(pkg, cls) }.exceptionOrNull() is IllegalArgumentException)
        }
        comp("com.furgo.launcherx", "Y")
        comp("org.example.plugin", "Outer\$Inner")
    }

    // REQ-SYS-050
    @Test fun crashAfterRebootWithStaleStampIsNotCounted() {
        repeat(2) { startAndCrash(5_000) }
        detector.onStart()
        clock.reboot(1_000L)
        detector.recordCrash()
        assertTrue(store.state.crashes.isEmpty())
    }

    // REQ-SYS-050
    // REQ-SYS-050
    @Test fun nAndWindowAreInjected() {
        val d = CrashLoopDetector(FakeStore(), clock, CrashLoopConfig(maxCrashes = 1, windowMillis = 1_000L))
        d.onStart()
        clock.advanceMillis(1_000)
        d.recordCrash()
        assertEquals(SafeModeDecision.SuspendAll, d.onStart())
    }

    // REQ-SYS-050
    @Test fun invalidConfigIsRejected() {
        assertTrue(runCatching { CrashLoopConfig(maxCrashes = 0) }.isFailure)
        assertTrue(runCatching { CrashLoopConfig(windowMillis = -1) }.isFailure)
    }

    // REQ-SYS-051
    @Test fun attributedCrashesSuspendOnlyThatComponent() {
        repeat(3) { startAndCrash(2_000, a) }
        assertEquals(SafeModeDecision.SuspendComponents(setOf(a)), detector.onStart())
    }

    // REQ-SYS-051
    @Test fun attributionToTwoComponentsSuspendsBothOnly() {
        startAndCrash(2_000, a)
        startAndCrash(2_000, b)
        startAndCrash(2_000, a)
        assertEquals(SafeModeDecision.SuspendComponents(setOf(a, b)), detector.onStart())
    }

    // REQ-SYS-051
    @Test fun anyUnattributedCrashSuspendsEverything() {
        startAndCrash(2_000, a)
        startAndCrash(2_000, null)
        startAndCrash(2_000, a)
        assertEquals(SafeModeDecision.SuspendAll, detector.onStart())
    }

    // REQ-SYS-050, REQ-SYS-051
    @Test fun suspendAllNamesThirdPartyItemsAutostartAndReturnToHome() {
        assertEquals(
            setOf(
                SuspendedKind.THIRD_PARTY_ITEMS,
                SuspendedKind.AUTOSTART_CHAIN,
                SuspendedKind.RETURN_TO_HOME,
            ),
            SafeModeDecision.SuspendAll.kinds,
        )
    }

    // REQ-SYS-050: safe mode never suspends the driving-state gate or the reverse camera path.
    @Test fun suspendableKindsNeverIncludeDrivingGateOrCamera() {
        assertEquals(
            listOf("THIRD_PARTY_ITEMS", "AUTOSTART_CHAIN", "RETURN_TO_HOME"),
            SuspendedKind.entries.map { it.name },
        )
    }

    // REQ-SYS-050
    @Test fun emptyComponentSuspensionIsRejected() {
        assertTrue(runCatching { SafeModeDecision.SuspendComponents(emptySet()) }.isFailure)
    }

    // REQ-SYS-050
    @Test fun suspensionSurvivesRebootWithFreshDetector() {
        repeat(3) { startAndCrash(1_000, a) }
        detector.onStart()
        clock.reboot(1_000L)
        val fresh = CrashLoopDetector(store, clock, config)
        assertEquals(SafeModeDecision.SuspendComponents(setOf(a)), fresh.onStart())
    }

    // REQ-SYS-051
    @Test fun newlyNamedComponentsAreAddedNotEscalated() {
        repeat(3) { startAndCrash(1_000, a) }
        detector.onStart()
        repeat(3) { startAndCrash(1_000, b) }
        assertEquals(SafeModeDecision.SuspendComponents(setOf(a, b)), detector.onStart())
        assertTrue(detector.reenable(a))
        assertEquals(SafeModeDecision.SuspendComponents(setOf(b)), detector.onStart())
    }

    // REQ-SYS-051
    @Test fun crashNamingAlreadySuspendedComponentEscalates() {
        repeat(3) { startAndCrash(1_000, a) }
        detector.onStart()
        startAndCrash(1_000, b)
        startAndCrash(1_000, a)
        startAndCrash(1_000, b)
        assertEquals(SafeModeDecision.SuspendAll, detector.onStart())
    }

    // REQ-SYS-051
    @Test fun unattributedCrashWhileSuspendedEscalates() {
        repeat(3) { startAndCrash(1_000, a) }
        detector.onStart()
        startAndCrash(1_000, b)
        startAndCrash(1_000, null)
        startAndCrash(1_000, b)
        assertEquals(SafeModeDecision.SuspendAll, detector.onStart())
    }

    // REQ-SYS-051
    @Test fun suspendingMoreThanEightPackagesEscalates() {
        fun c(n: Int) = comp("org.example.p$n", "C")
        repeat(3) { startAndCrash(1_000, c(0)) }
        assertTrue(detector.onStart() is SafeModeDecision.SuspendComponents)
        for (n in 1..7) {
            repeat(3) { startAndCrash(1_000, c(n)) }
            assertEquals(n + 1, (detector.onStart() as SafeModeDecision.SuspendComponents).components.size)
        }
        repeat(3) { startAndCrash(1_000, c(8)) }
        assertEquals(SafeModeDecision.SuspendAll, detector.onStart())
    }

    // REQ-SYS-051
    @Test fun packageNamingNewClassEveryLoopEscalatesAndSetStaysBounded() {
        repeat(3) { startAndCrash(1_000, comp("org.example.big", "C0")) }
        assertTrue(detector.onStart() is SafeModeDecision.SuspendComponents)
        repeat(3) { startAndCrash(1_000, comp("org.example.big", "C1")) }
        assertEquals(SafeModeDecision.SuspendAll, detector.onStart())
    }

    // REQ-SYS-051
    @Test fun componentCapBoundsTheFirstDecision() {
        val d = CrashLoopDetector(store, clock, CrashLoopConfig(maxCrashes = 17, windowMillis = 60_000L))
        repeat(17) {
            d.onStart()
            clock.advanceMillis(1_000)
            d.recordCrash(comp("org.example.one", "C$it"))
        }
        assertEquals(SafeModeDecision.SuspendAll, d.onStart())
    }

    // REQ-SYS-051
    @Test fun exactlyEightPackagesOnFirstDecisionStaysAttributed() {
        val d = CrashLoopDetector(store, clock, CrashLoopConfig(maxCrashes = 8, windowMillis = 60_000L))
        repeat(8) {
            d.onStart()
            clock.advanceMillis(1_000)
            d.recordCrash(comp("org.example.p$it", "C"))
        }
        assertEquals(8, (d.onStart() as SafeModeDecision.SuspendComponents).components.size)
    }

    // REQ-SYS-051
    @Test fun capsAreInjectable() {
        val d = CrashLoopDetector(store, clock, CrashLoopConfig(maxCrashes = 2, maxSuspendedPackages = 1, maxSuspendedComponents = 2))
        repeat(2) {
            d.onStart()
            clock.advanceMillis(1_000)
            d.recordCrash(comp("org.example.p$it", "C"))
        }
        assertEquals(SafeModeDecision.SuspendAll, d.onStart())
        assertTrue(runCatching { CrashLoopConfig(maxSuspendedPackages = 0) }.isFailure)
        assertTrue(runCatching { CrashLoopConfig(maxSuspendedPackages = 4, maxSuspendedComponents = 3) }.isFailure)
    }

    // REQ-SYS-051
    @Test fun invalidFirstPartyPackageIsRejected() {
        for (own in listOf(" com.furgo.launcher", "com.furgo.launcher ", "com.furgo.launcher\n", "com.furgo.launcher.", "", "nodot", ".com.x")) {
            assertTrue("[$own]", runCatching { ThirdPartyComponent.of("org.example.p", "X", own) }.exceptionOrNull() is IllegalArgumentException)
        }
        assertEquals("org.example.p/X", ThirdPartyComponent.of("org.example.p", "X", "com.furgo.launcher").flattened)
    }

    // REQ-SYS-051
    @Test fun firstPartyCheckIgnoresCase() {
        for (pkg in listOf("COM.FURGO.LAUNCHER", "Com.Furgo.Launcher.Sub")) {
            assertTrue(pkg, runCatching { comp(pkg, "X") }.isFailure)
        }
    }

    // REQ-SYS-051
    @Test fun ofOrNullReturnsNullForHostileNamesAndNeverThrows() {
        assertEquals(null, ThirdPartyComponent.ofOrNull("org.example.p", "a".repeat(300), OWN_PACKAGE))
        assertEquals(null, ThirdPartyComponent.ofOrNull("org.example.p", "Kl\u00e4ss", OWN_PACKAGE))
        assertEquals(null, ThirdPartyComponent.ofOrNull("com.furgo.launcher.x", "X", OWN_PACKAGE))
        assertEquals(null, ThirdPartyComponent.ofOrNull("", "", OWN_PACKAGE))
        assertEquals("org.example.p/X", ThirdPartyComponent.ofOrNull("org.example.p", "X", OWN_PACKAGE)?.flattened)
        assertTrue(runCatching { ThirdPartyComponent.ofOrNull("org.example.p", "X", " ") }.isFailure)
    }

    // REQ-SYS-051
    @Test fun failedNameIsRecordedAsUnattributedAndSuspendsAll() {
        repeat(3) { startAndCrash(1_000, ThirdPartyComponent.ofOrNull("com.furgo.launcher.x", "X", OWN_PACKAGE)) }
        assertEquals(SafeModeDecision.SuspendAll, detector.onStart())
    }

    // REQ-SYS-051
    @Test fun firstDecisionAppliesThePackageCap() {
        val d = CrashLoopDetector(store, clock, CrashLoopConfig(maxCrashes = 9, windowMillis = 60_000L))
        repeat(9) {
            d.onStart()
            clock.advanceMillis(1_000)
            d.recordCrash(comp("org.example.p$it", "C"))
        }
        assertEquals(SafeModeDecision.SuspendAll, d.onStart())
    }

    // REQ-SYS-051
    @Test fun firstDecisionWithManyClassesOfOnePackageStaysAttributed() {
        val d = CrashLoopDetector(store, clock, CrashLoopConfig(maxCrashes = 9, windowMillis = 60_000L))
        repeat(9) {
            d.onStart()
            clock.advanceMillis(1_000)
            d.recordCrash(comp("org.example.one", "C$it"))
        }
        assertEquals(9, (d.onStart() as SafeModeDecision.SuspendComponents).components.size)
    }

    // REQ-SYS-051
    @Test fun firstPartyPackageIsInjectedNotHardCoded() {
        assertTrue(runCatching { ThirdPartyComponent.of("org.own.app", "X", "org.own.app") }.isFailure)
        assertTrue(runCatching { ThirdPartyComponent.of("org.own.app.sub", "X", "org.own.app") }.isFailure)
        assertTrue(runCatching { ThirdPartyComponent.of("org.example.p", "X", " ") }.isFailure)
        assertEquals("org.example.p", ThirdPartyComponent.of("org.example.p", "X", "org.own.app").packageName)
        ThirdPartyComponent.of("com.furgo.launcher", "X", "org.own.app")
    }
}
