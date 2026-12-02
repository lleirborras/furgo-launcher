package com.furgo.launcher.core.widgets.slot

import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.common.u
import com.furgo.launcher.core.driving.state.DrivingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tags: REQ-PLUG-030, REQ-PLUG-031, REQ-PLUG-032. */
class MultiSlotTest {
    private val clock = FakeClock()
    private val live = MemberSignal(active = true)
    private val idle = MemberSignal(active = false)

    private val members = listOf(
        SlotMemberSpec("nav", isGuidance = true, allowedWhileRestricted = true),
        SlotMemberSpec("media", allowedWhileRestricted = true),
        SlotMemberSpec("clock", allowedWhileRestricted = true),
    )

    private fun config(m: List<SlotMemberSpec> = members, priority: List<String>? = null): MultiSlotConfig =
        (MultiSlotConfig.parse(m, priority) as SlotConfigResult.Valid).config

    private fun slot(
        dwell: Long = 10_000L,
        hold: Long = 60_000L,
        automatic: Boolean = true,
        m: List<SlotMemberSpec> = members,
    ): MultiStateSlot {
        val s = MultiStateSlot(clock, config(m, m.map { it.id }), MultiSlotTiming(dwell, hold), automatic)
        s.setDrivingState(DrivingState.PARKED)
        m.forEach { s.update(it.id, idle) }
        s.visible()
        clock.advanceMillis(dwell)
        return s
    }

    private fun MultiStateSlot.at(millis: Long): String? {
        clock.advanceMillis(millis)
        return visible()
    }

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
    fun automaticShowsHighestPriorityActiveElseFirst() { // REQ-PLUG-031
        val s = slot(dwell = 0)
        assertEquals("nav", s.visible())
        s.update("clock", live)
        assertEquals("clock", s.visible())
        s.update("media", live)
        assertEquals("media", s.visible())
        s.update("nav", live)
        assertEquals("nav", s.visible())
        s.update("nav", idle)
        assertEquals("media", s.visible())
        s.update("media", idle)
        s.update("clock", idle)
        assertEquals("nav", s.visible())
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
        val s = MultiStateSlot(clock, cfg, MultiSlotTiming(0, 0))
        s.setDrivingState(DrivingState.PARKED)
        s.update("nav", live)
        s.update("clock", live)
        s.update("media", idle)
        assertEquals("clock", s.visible())
    }

    @Test
    fun restrictedOnlyGuidanceStartAndEndSwitch() { // REQ-PLUG-031
        val s = slot(dwell = 0)
        s.update("clock", live)
        assertEquals("clock", s.visible())
        s.setDrivingState(DrivingState.MOVING)
        s.update("media", live)
        assertEquals("clock", s.visible())
        s.update("nav", live)
        assertEquals("nav", s.visible())
        s.update("nav", idle)
        assertEquals("clock", s.visible())
        s.setDrivingState(DrivingState.PARKED)
        assertEquals("media", s.visible())
    }

    @Test
    fun unknownDrivingStateCountsAsRestricted() { // REQ-PLUG-031
        val s = slot(dwell = 0)
        s.setDrivingState(DrivingState.UNKNOWN)
        s.update("media", live)
        assertEquals("nav", s.visible())
    }

    @Test
    fun beforeAnyDrivingStateTheSlotIsRestricted() { // REQ-PLUG-031
        val s = MultiStateSlot(clock, config(), MultiSlotTiming(0, 0))
        s.update("nav", idle)
        s.update("media", live)
        assertEquals("nav", s.visible())
    }

    @Test
    fun contentNotAllowedWhileRestrictedIsReplacedAtOnce() { // REQ-PLUG-031
        val m = listOf(
            SlotMemberSpec("video", allowedWhileRestricted = false),
            SlotMemberSpec("clock", allowedWhileRestricted = true),
        )
        val s = slot(dwell = 60_000L, m = m)
        assertEquals("video", s.visible())
        s.setDrivingState(DrivingState.MOVING)
        assertEquals("clock", s.visible())
        assertEquals("clock", s.cycle())
        s.setDrivingState(DrivingState.UNKNOWN)
        assertEquals("clock", s.cycle())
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
    fun sourceFlappingInsideDwellCausesNoSwitch() { // REQ-PLUG-032
        val s = slot(dwell = 10_000L, hold = 0)
        s.update("clock", live)
        assertEquals("clock", s.visible())
        repeat(4) {
            s.update("media", live)
            assertEquals("clock", s.at(1_000))
            s.update("media", idle)
            assertEquals("clock", s.at(1_000))
        }
        assertEquals("clock", s.at(1_000))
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
    fun noAutomaticSwitchWhileTouchedOrWithinHoldAfterTouch() { // REQ-PLUG-032
        val s = slot(dwell = 0, hold = 5_000L)
        s.touchStarted()
        s.update("clock", live)
        assertEquals("nav", s.at(100_000))
        s.touchEnded()
        assertEquals("nav", s.at(4_999))
        assertEquals("clock", s.at(1))
    }

    @Test
    fun manualModeNeverSwitchesOnItsOwn() { // REQ-PLUG-032
        val s = slot(dwell = 0, hold = 0, automatic = false)
        s.update("media", live)
        assertEquals("nav", s.at(1_000_000))
        s.setAutomatic(true)
        assertEquals("media", s.visible())
    }

    @Test
    fun staleOrEmptyMembersAreNeverChosenAutomatically() { // REQ-PLUG-031
        val s = slot(dwell = 0)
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
        val s = MultiStateSlot(clock, config(), MultiSlotTiming(0, 0))
        s.setDrivingState(DrivingState.PARKED)
        s.update("ghost", live)
        assertNull(s.visible())
        s.update("clock", idle)
        assertEquals("clock", s.visible())
    }

    @Test
    fun monotonicClockResetCountsAsJustNow() { // REQ-PLUG-032
        val s = slot(dwell = 10_000L, hold = 0)
        s.update("clock", live)
        s.at(0)
        clock.advanceMillis(50_000)
        s.update("media", live)
        assertEquals("media", s.visible())
        clock.reboot(0L)
        s.update("nav", live)
        assertEquals("media", s.visible())
    }

    @Test
    fun configRejectsBadPluginLists() { // REQ-PLUG-030
        fun bad(m: List<SlotMemberSpec>, p: List<String>? = null) {
            assertTrue(MultiSlotConfig.parse(m, p) is SlotConfigResult.Invalid)
        }
        bad(listOf(SlotMemberSpec("a")))
        bad(List(MultiSlotConfig.MAX_MEMBERS + 1) { SlotMemberSpec("m$it") })
        bad(listOf(SlotMemberSpec("a"), SlotMemberSpec("a")))
        bad(listOf(SlotMemberSpec("a"), SlotMemberSpec(" ")))
        bad(listOf(SlotMemberSpec("a"), SlotMemberSpec("b".repeat(MultiSlotConfig.MAX_ID_LENGTH + 1))))
        bad(listOf(SlotMemberSpec("a"), SlotMemberSpec("b")), listOf("c"))
        bad(listOf(SlotMemberSpec("a"), SlotMemberSpec("b")), listOf("a", "a"))
        bad(listOf(SlotMemberSpec("a"), SlotMemberSpec("b")), listOf("a", "b", "a"))
    }

    @Test
    fun configAcceptsBoundsAndNonAsciiIds() { // REQ-PLUG-030
        val id = u(0x4E2D, 0x6587)
        val ok = MultiSlotConfig.parse(
            List(MultiSlotConfig.MAX_MEMBERS - 1) { SlotMemberSpec("m$it") } + SlotMemberSpec(id),
        )
        assertTrue(ok is SlotConfigResult.Valid)
        assertTrue(MultiSlotConfig.parse(listOf(SlotMemberSpec(id), SlotMemberSpec("b"))) is SlotConfigResult.Valid)
    }

    @Test
    fun timingRejectsOutOfRangeValues() { // REQ-PLUG-032
        for (bad in listOf(-1L, MultiSlotTiming.MAX_MILLIS + 1)) {
            assertTrue(runCatching { MultiSlotTiming(dwellMillis = bad) }.isFailure)
            assertTrue(runCatching { MultiSlotTiming(holdMillis = bad) }.isFailure)
        }
    }
}
