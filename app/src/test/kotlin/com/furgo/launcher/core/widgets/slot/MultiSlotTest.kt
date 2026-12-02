package com.furgo.launcher.core.widgets.slot

import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.common.u
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tags: REQ-PLUG-030, REQ-PLUG-031, REQ-PLUG-032. */
class MultiSlotTest {
    private val clock = FakeClock()
    private val live = MemberSignal(active = true)
    private val idle = MemberSignal(active = false)
    private var aStale = false

    private val members = listOf(
        SlotMemberSpec("nav", isGuidance = true, allowedWhileRestricted = true),
        SlotMemberSpec("media", allowedWhileRestricted = true),
        SlotMemberSpec("clock", allowedWhileRestricted = true),
    )

    private fun config(m: List<SlotMemberSpec> = members, priority: List<String>? = null): MultiSlotConfig =
        (MultiSlotConfig.parse(m, priority) as SlotConfigResult.Valid).config

    /** Unrestricted, every member idle, the first dwell period already over. */
    private fun slot(
        dwell: Long = 10_000L,
        hold: Long = 60_000L,
        automatic: Boolean = true,
        m: List<SlotMemberSpec> = members,
    ): MultiStateSlot {
        val s = MultiStateSlot(clock, config(m, m.map { it.id }), MultiSlotTiming(dwell, hold), automatic)
        s.setRestricted(false)
        m.forEach { s.update(it.id, idle) }
        s.visible()
        clock.advanceMillis(dwell)
        return s
    }

    private fun MultiStateSlot.at(millis: Long): String? {
        clock.advanceMillis(millis)
        return visible()
    }

    private fun MultiStateSlot.step(): String? = at(1)

    @Test
    fun cycleAdvancesInOrderAndWraps() { // REQ-PLUG-030
        val s = slot(automatic = false)
        assertEquals("nav", s.visible())
        assertEquals("media", s.cycle())
        assertEquals("clock", s.cycle())
        assertEquals("nav", s.cycle())
    }

    @Test
    fun cycleSkipsStaleAndEmptyMembers() { // REQ-PLUG-030
        val s = slot(automatic = false)
        s.update("media", MemberSignal(active = true, stale = true))
        assertEquals("clock", s.cycle())
        s.update("nav", MemberSignal(active = false, empty = true))
        assertEquals("clock", s.cycle())
        assertEquals("clock", s.visible())
    }

    @Test
    fun oneTapIsOneJumpEvenWithAPendingAutomaticSwitch() { // REQ-PLUG-030, REQ-PLUG-032
        val s = slot(dwell = 10_000L, hold = 60_000L)
        s.update("media", live)
        assertEquals("media", s.visible())
        s.update("nav", live)
        clock.advanceMillis(10_000)
        assertEquals("clock", s.cycle())
        assertEquals("clock", s.at(59_999))
        assertEquals("nav", s.at(1))
    }

    @Test
    fun automaticShowsHighestPriorityActiveElseFirst() { // REQ-PLUG-031
        val s = slot(dwell = 1)
        assertEquals("nav", s.visible())
        s.update("clock", live)
        assertEquals("clock", s.visible())
        s.update("media", live)
        assertEquals("media", s.step())
        s.update("nav", live)
        assertEquals("nav", s.step())
        s.update("nav", idle)
        assertEquals("media", s.step())
        s.update("media", idle)
        s.update("clock", idle)
        assertEquals("nav", s.step())
    }

    @Test
    fun returnsToPreviousStateWhenAttentionClears() { // REQ-PLUG-031
        val s = slot(dwell = 1_000L)
        s.update("media", live)
        assertEquals("media", s.visible())
        clock.advanceMillis(1_000)
        s.update("nav", live)
        assertEquals("nav", s.visible())
        clock.advanceMillis(1_000)
        s.update("nav", idle)
        assertEquals("media", s.visible())
    }

    @Test
    fun userRankedPriorityDecidesAndUnrankedFollowMemberOrder() { // REQ-PLUG-031
        val cfg = config(priority = listOf("clock"))
        assertEquals(listOf("clock", "nav", "media"), cfg.priority)
        val s = MultiStateSlot(clock, cfg, MultiSlotTiming(1, 0))
        s.setRestricted(false)
        s.update("nav", live)
        s.update("clock", live)
        s.update("media", idle)
        assertEquals("clock", s.step())
    }

    @Test
    fun restrictedOnlyGuidanceStartAndEndSwitch() { // REQ-PLUG-031
        val s = slot(dwell = 1)
        s.update("clock", live)
        assertEquals("clock", s.visible())
        s.setRestricted(true)
        s.update("media", live)
        assertEquals("clock", s.step())
        s.update("nav", live)
        assertEquals("nav", s.at(1_000))
        s.update("nav", idle)
        assertEquals("clock", s.at(1_000))
        s.setRestricted(false)
        assertEquals("media", s.step())
    }

    @Test
    fun switchDeferredByDwellBeforeRestrictionDoesNotFireWhileRestricted() { // REQ-PLUG-031, REQ-PLUG-032
        val s = slot(dwell = 10_000L, hold = 60_000L)
        s.update("clock", live)
        assertEquals("clock", s.visible())
        s.update("media", live)
        assertEquals("clock", s.at(1_000))
        s.setRestricted(true)
        assertEquals("clock", s.at(100_000))
        assertNull(s.nextCheckAtNanos())
        s.setRestricted(false)
        assertEquals("media", s.visible())
    }

    @Test
    fun switchDeferredByHoldBeforeRestrictionDoesNotFireWhileRestricted() { // REQ-PLUG-031, REQ-PLUG-032
        val s = slot(dwell = 1_000L, hold = 60_000L)
        assertEquals("media", s.cycle())
        s.update("media", idle)
        s.update("clock", live)
        s.setRestricted(true)
        assertEquals("media", s.at(120_000))
        s.setRestricted(false)
        assertEquals("clock", s.visible())
    }

    @Test
    fun guidanceChangeWhileRestrictedStillWaitsForDwell() { // REQ-PLUG-031, REQ-PLUG-032
        val s = slot(dwell = 10_000L, hold = 0)
        s.update("clock", live)
        assertEquals("clock", s.visible())
        s.setRestricted(true)
        s.update("nav", live)
        assertEquals("clock", s.at(9_999))
        assertEquals("nav", s.at(1))
    }

    @Test
    fun beforeSetRestrictedTheSlotIsRestricted() { // REQ-PLUG-031
        val s = MultiStateSlot(clock, config(), MultiSlotTiming(1, 0))
        s.update("nav", idle)
        s.update("media", live)
        assertEquals("nav", s.step())
    }

    @Test
    fun contentNotAllowedWhileRestrictedIsReplacedAtOnce() { // REQ-PLUG-031
        val m = listOf(
            SlotMemberSpec("video", allowedWhileRestricted = false),
            SlotMemberSpec("clock", allowedWhileRestricted = true),
        )
        val s = slot(dwell = 60_000L, m = m)
        assertEquals("video", s.visible())
        s.setRestricted(true)
        assertEquals("clock", s.visible())
        assertEquals("clock", s.cycle())
    }

    @Test
    fun replacementOnRestrictionIgnoresAnActiveHold() { // REQ-PLUG-031, REQ-PLUG-032
        val m = listOf(
            SlotMemberSpec("video", allowedWhileRestricted = false),
            SlotMemberSpec("clock", allowedWhileRestricted = true),
        )
        val s = slot(dwell = 1_000L, hold = 60_000L, m = m)
        assertEquals("clock", s.cycle())
        assertEquals("video", s.cycle())
        clock.advanceMillis(1_000)
        s.setRestricted(true)
        assertEquals("clock", s.visible())
    }

    @Test
    fun replacementWhileRestrictedKeepsOneSecondBetweenChanges() { // REQ-PLUG-031, REQ-UX-015
        val m = listOf(
            SlotMemberSpec("a", allowedWhileRestricted = true),
            SlotMemberSpec("b", allowedWhileRestricted = true),
        )
        val s = slot(dwell = 1_000L, hold = 0, m = m)
        s.setRestricted(true)
        val usable = { id: String -> id == "a" && !aStale || id == "b" && aStale }
        val changes = mutableListOf<Long>()
        var last: String? = s.visible()
        val start = clock.monotonicNanos()
        repeat(60) { i ->
            aStale = i % 2 == 0
            s.update("a", MemberSignal(active = false, stale = aStale))
            s.update("b", MemberSignal(active = false, stale = !aStale))
            fun seen(v: String?) {
                if (v != null) assertTrue("unusable member shown: $v", usable(v))
                if (v != null && v != last) changes += (clock.monotonicNanos() - start) / 1_000_000L
                last = v
            }
            seen(s.visible())
            seen(s.at(100))
        }
        assertTrue("changes: $changes", changes.size >= 2)
        changes.zipWithNext().forEach { (x, y) -> assertTrue("gap $x $y", y - x >= 1_000L) }
    }

    @Test
    fun restrictedGuidanceThatStartsAndEndsInsideOneDwellDoesNotRevealFrozenActivity() { // REQ-PLUG-031
        val s = slot(dwell = 10_000L, hold = 60_000L)
        s.update("clock", live)
        assertEquals("clock", s.visible())
        s.update("media", live)
        assertEquals("clock", s.at(1_000))
        s.setRestricted(true)
        s.update("nav", live)
        assertEquals("clock", s.at(2_000))
        s.update("nav", idle)
        assertEquals("clock", s.at(30_000))
        assertNull(s.nextCheckAtNanos())
    }

    @Test
    fun restrictedGuidanceEndWithNoEarlierMemberStaysOnGuidance() { // REQ-PLUG-031
        val s = slot(dwell = 10_000L, hold = 0)
        assertEquals("nav", s.visible())
        s.setRestricted(true)
        s.update("media", live)
        s.update("nav", idle)
        assertEquals("nav", s.at(30_000))
        assertNull(s.nextCheckAtNanos())
    }

    @Test
    fun restrictedGuidanceSwitchWaitsAtLeastOneSecondEvenWithATinyDwell() { // REQ-UX-015
        val s = slot(dwell = 1, hold = 0)
        s.update("clock", live)
        assertEquals("clock", s.visible())
        s.setRestricted(true)
        s.update("nav", live)
        val expected = clock.monotonicNanos() + 1_000L * 1_000_000L
        assertEquals(expected, s.nextCheckAtNanos())
        assertEquals("clock", s.at(999))
        assertEquals("nav", s.at(1))
    }

    @Test
    fun restrictedGuidanceEndReturnsToTheMemberShownBefore() { // REQ-PLUG-031
        val s = slot(dwell = 1_000L, hold = 0)
        s.update("clock", live)
        assertEquals("clock", s.visible())
        s.update("media", live)
        s.setRestricted(true)
        s.update("nav", live)
        assertEquals("nav", s.at(1_000))
        s.update("nav", idle)
        assertEquals("clock", s.at(1_000))
    }

    @Test
    fun noAutomaticSwitchWithinDwell() { // REQ-PLUG-032
        val s = slot(dwell = 10_000L, hold = 0)
        s.update("clock", live)
        assertEquals("clock", s.visible())
        s.update("media", live)
        assertEquals("clock", s.at(9_999))
        assertEquals("media", s.at(1))
    }

    @Test
    fun sourceFlappingAcrossSeveralDwellPeriodsSwitchesOncePerPeriodAtMost() { // REQ-PLUG-032
        val s = slot(dwell = 10_000L, hold = 0)
        s.update("clock", live)
        var last = s.visible()
        val switchTimes = mutableListOf<Long>()
        var mediaOn = false
        val start = clock.monotonicNanos()
        repeat(35) {
            mediaOn = !mediaOn
            s.update("media", if (mediaOn) live else idle)
            fun seen(now: String?) {
                if (now != last) {
                    switchTimes += (clock.monotonicNanos() - start) / 1_000_000L
                    last = now
                }
            }
            seen(s.visible())
            seen(s.at(1_000))
        }
        assertTrue("switches: $switchTimes", switchTimes.size in 1..4)
        switchTimes.zipWithNext().forEach { (a, b) -> assertTrue("gap $a $b", b - a >= 10_000L) }
    }

    @Test
    fun noAutomaticSwitchWithinHoldAfterManualCycle() { // REQ-PLUG-032
        val s = slot(dwell = 1_000L, hold = 60_000L)
        assertEquals("media", s.cycle())
        s.update("clock", live)
        assertEquals("media", s.at(59_999))
        assertEquals("clock", s.at(1))
    }

    @Test
    fun manualModeNeverSwitchesOnItsOwn() { // REQ-PLUG-032
        val s = slot(dwell = 1, hold = 0, automatic = false)
        s.update("media", live)
        assertEquals("nav", s.at(1_000_000))
        s.setAutomatic(true)
        assertEquals("media", s.visible())
    }

    @Test
    fun staleOrEmptyMembersAreNeverChosenAutomatically() { // REQ-PLUG-031
        val s = slot(dwell = 1)
        s.update("nav", MemberSignal(active = true, stale = true))
        s.update("media", MemberSignal(active = true, empty = true))
        assertEquals("clock", s.visible())
        s.update("clock", MemberSignal(active = true, stale = true))
        assertNull(s.visible())
        s.update("media", live)
        assertEquals("media", s.visible())
    }

    @Test
    fun unknownMemberUpdateIsIgnoredAndNoSignalMeansNotShown() { // REQ-PLUG-031
        val s = MultiStateSlot(clock, config(), MultiSlotTiming(1, 0))
        s.setRestricted(false)
        s.update("ghost", live)
        assertNull(s.visible())
        s.update("clock", idle)
        assertEquals("clock", s.visible())
    }

    @Test
    fun monotonicClockGoingBackRestartsTheDwell() { // REQ-PLUG-032
        val s = slot(dwell = 10_000L, hold = 0)
        s.update("clock", live)
        s.at(0)
        clock.advanceMillis(50_000)
        s.update("media", live)
        assertEquals("media", s.visible())
        clock.reboot(0L)
        s.update("nav", live)
        assertEquals("media", s.at(9_999))
        assertEquals("nav", s.at(1))
    }

    @Test
    fun monotonicClockGoingBackRestartsTheHold() { // REQ-PLUG-032
        val s = slot(dwell = 1, hold = 60_000L)
        clock.advanceMillis(500_000)
        assertEquals("media", s.cycle())
        clock.reboot(0L)
        s.update("clock", live)
        assertEquals("media", s.at(59_999))
        assertEquals("clock", s.at(1))
    }

    @Test
    fun nextCheckTellsWhenADeferredSwitchBecomesAllowed() { // REQ-PLUG-032
        val s = slot(dwell = 10_000L, hold = 30_000L)
        assertNull(s.nextCheckAtNanos())
        s.update("clock", live)
        assertEquals("clock", s.visible())
        val changed = clock.monotonicNanos()
        s.update("media", live)
        assertEquals(changed + 10_000L * 1_000_000L, s.nextCheckAtNanos())
        clock.advanceMillis(5_000)
        assertEquals("clock", s.visible())
        s.cycle()
        val tapped = clock.monotonicNanos()
        assertEquals(tapped + 30_000L * 1_000_000L, s.nextCheckAtNanos())
    }

    @Test
    fun nextCheckIsNullWhileRestrictedWithoutAGuidanceChange() { // REQ-PLUG-031
        val s = slot(dwell = 10_000L, hold = 0)
        s.update("clock", live)
        s.visible()
        s.setRestricted(true)
        s.update("media", live)
        assertNull(s.nextCheckAtNanos())
        s.update("nav", live)
        assertNotNull(s.nextCheckAtNanos())
    }

    @Test
    fun specAcceptanceSequenceNavMediaClock() { // REQ-PLUG-031
        val s = slot(dwell = 1)
        // The spec text says clock here; the issue says the first member. The class follows the issue.
        assertEquals("nav", s.visible())
        s.update("media", live)
        assertEquals("media", s.step())
        s.update("nav", live)
        assertEquals("nav", s.step())
        s.update("nav", idle)
        assertEquals("media", s.step())

        val r = slot(dwell = 1)
        r.update("clock", live)
        assertEquals("clock", r.visible())
        r.setRestricted(true)
        r.update("media", live)
        assertEquals("clock", r.step())
        r.update("nav", live)
        assertEquals("nav", r.at(1_000))
    }

    @Test
    fun configRejectsBadPluginLists() { // REQ-PLUG-030
        fun bad(m: List<SlotMemberSpec>, p: List<String>? = null) {
            assertTrue(MultiSlotConfig.parse(m, p) is SlotConfigResult.Invalid)
        }
        bad(listOf(SlotMemberSpec("a")))
        bad(List(MultiSlotConfig.MAX_MEMBERS + 1) { SlotMemberSpec("m$it") })
        bad(listOf(SlotMemberSpec("a"), SlotMemberSpec("a")))
        bad(listOf(SlotMemberSpec("a"), SlotMemberSpec("")))
        bad(listOf(SlotMemberSpec("a"), SlotMemberSpec("b".repeat(MultiSlotConfig.MAX_ID_LENGTH + 1))))
        bad(listOf(SlotMemberSpec("a"), SlotMemberSpec("b")), listOf("c"))
        bad(listOf(SlotMemberSpec("a"), SlotMemberSpec("b")), listOf("a", "a"))
        bad(listOf(SlotMemberSpec("a"), SlotMemberSpec("b")), listOf("a", "b", "a"))
    }

    @Test
    fun configRejectsIdsOutsideTheAllowedAlphabet() { // REQ-PLUG-030
        val ids = listOf(
            " ", "A", "a b", "a/b",
            u(0x4E2D, 0x6587), u(0x0007), u(0x202E), u(0x200B), u(0xFF41), u(0x0430), "a" + u(0x000A),
        )
        for (id in ids) {
            val r = MultiSlotConfig.parse(listOf(SlotMemberSpec("ok"), SlotMemberSpec(id)))
            assertTrue("id accepted: ${id.map { it.code }}", r is SlotConfigResult.Invalid)
        }
    }

    @Test
    fun configAcceptsBoundsAndTheAllowedAlphabet() { // REQ-PLUG-030
        val ok = MultiSlotConfig.parse(
            List(MultiSlotConfig.MAX_MEMBERS - 1) { SlotMemberSpec("m$it") } + SlotMemberSpec("a.b_c-9"),
        )
        assertTrue(ok is SlotConfigResult.Valid)
        val longest = "a".repeat(MultiSlotConfig.MAX_ID_LENGTH)
        assertTrue(MultiSlotConfig.parse(listOf(SlotMemberSpec(longest), SlotMemberSpec("b"))) is SlotConfigResult.Valid)
    }

    @Test
    fun configRejectsGuidanceThatCannotActWhileRestricted() { // REQ-PLUG-031
        val bad = SlotMemberSpec("nav", isGuidance = true, allowedWhileRestricted = false)
        assertTrue(MultiSlotConfig.parse(listOf(bad, SlotMemberSpec("b"))) is SlotConfigResult.Invalid)
    }

    @Test
    fun timingRejectsOutOfRangeValues() { // REQ-PLUG-032
        for (bad in listOf(-1L, MultiSlotTiming.MAX_MILLIS + 1)) {
            assertTrue(runCatching { MultiSlotTiming(dwellMillis = bad) }.isFailure)
            assertTrue(runCatching { MultiSlotTiming(holdMillis = bad) }.isFailure)
        }
        assertTrue(runCatching { MultiSlotTiming(dwellMillis = 0) }.isFailure)
        assertEquals(0L, MultiSlotTiming(dwellMillis = 1, holdMillis = 0).holdMillis)
    }
}
