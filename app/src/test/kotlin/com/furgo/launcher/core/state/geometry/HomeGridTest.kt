package com.furgo.launcher.core.state.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tags: REQ-UX-100, REQ-UX-101, REQ-UX-145. */
class HomeGridTest {
    private val sizes = listOf(
        1024 to 600, 1280 to 720, 1920 to 720, 2400 to 900, 683 to 400,
        853 to 480, 1280 to 480, 1600 to 600, 1200 to 450, 800 to 480,
    )

    private fun layout(w: Int, h: Int): HomeGridLayout =
        (HomeGrid.compute(w, h) as HomeGridResult.Supported).layout

    private fun c(w: Int, h: Int) = DpSize(w, h)

    private fun check(
        w: Int, h: Int, regime: HomeRegime, col: Int, slotW: Int, slotH: Int, cells: List<DpSize>,
    ) {
        val l = layout(w, h)
        assertEquals("regime $w x $h", regime, l.regime)
        assertEquals("column $w x $h", col, l.columnWidth)
        assertEquals("slot $w x $h", DpSize(slotW, slotH), l.centreSlot)
        assertEquals("cells $w x $h", cells, l.columnCells)
        assertEquals(cells.size, l.rowsPerColumn)
    }

    @Test
    fun switchConstantIs1500() {
        assertEquals(1500, HomeGrid.THREE_ZONE_MIN_CONTENT_WIDTH)
    }

    @Test
    fun floor8RoundsDownToMultipleOf8() {
        assertEquals(280, HomeGrid.floor8(285))
        assertEquals(280, HomeGrid.floor8(280))
        assertEquals(0, HomeGrid.floor8(7))
    }

    @Test
    fun r1024() = check(1024, 600, HomeRegime.ONE_COLUMN, 280, 672, 400, listOf(c(280, 184), c(280, 192)))

    @Test
    fun r1280() = check(1280, 720, HomeRegime.ONE_COLUMN, 360, 848, 520, listOf(c(360, 248), c(360, 248)))

    @Test
    fun r1920() {
        check(1920, 720, HomeRegime.THREE_ZONES, 432, 960, 520, listOf(c(432, 248), c(432, 248)))
        assertEquals(2, layout(1920, 720).columnCount)
    }

    @Test
    fun r2400() = check(2400, 900, HomeRegime.THREE_ZONES, 552, 1200, 700, listOf(c(552, 336), c(552, 340)))

    @Test
    fun s1600() = check(1600, 600, HomeRegime.THREE_ZONES, 360, 784, 400, listOf(c(360, 184), c(360, 192)))

    @Test
    fun s683() = check(683, 400, HomeRegime.ONE_COLUMN, 176, 435, 200, listOf(c(176, 200)))

    @Test
    fun s853() = check(853, 480, HomeRegime.ONE_COLUMN, 232, 549, 280, listOf(c(232, 280)))

    @Test
    fun s1280() {
        check(1280, 480, HomeRegime.ONE_COLUMN, 360, 848, 280, listOf(c(360, 280)))
        assertEquals(1, layout(1280, 480).columnCount)
    }

    @Test
    fun s1200() = check(1200, 450, HomeRegime.ONE_COLUMN, 336, 792, 250, listOf(c(336, 250)))

    @Test
    fun w800() = check(800, 480, HomeRegime.ONE_COLUMN, 216, 512, 280, listOf(c(216, 280)))

    @Test
    fun switchBoundaryIsWindowWidth1548() {
        assertEquals(HomeRegime.ONE_COLUMN, layout(1547, 720).regime)
        assertEquals(HomeRegime.THREE_ZONES, layout(1548, 720).regime)
    }

    @Test
    fun regionsAtEverySize() {
        for ((w, h) in sizes) {
            val r = layout(w, h).regions
            assertEquals(DpRect(0, 0, w, 56), r.strip)
            assertEquals(56, r.strip.height)
            assertEquals(DpRect(24, 56, w - 24, h - 144), r.mainZone)
            assertEquals(DpRect(24, h - 120, w - 24, h - 24), r.dockBar)
            assertEquals(24, r.dockBar.left)
            assertEquals(h - 120, r.dockBar.top)
            assertEquals(w - 48, r.dockBar.width)
            assertEquals(96, r.dockBar.height)
        }
    }

    @Test
    fun regionsDoNotOverlapAndStayInsideWindow() {
        for (h in 400..1000 step 7) for (w in 640..2600 step 13) {
            val r = layout(w, h).regions
            for (rect in listOf(r.strip, r.mainZone, r.dockBar)) {
                assertTrue(
                    "$w x $h inside",
                    rect.left >= 0 && rect.top >= 0 && rect.right <= w && rect.bottom <= h,
                )
            }
            assertFalse("$w x $h strip/main", r.strip.overlaps(r.mainZone))
            assertFalse("$w x $h strip/dock", r.strip.overlaps(r.dockBar))
            assertFalse("$w x $h main/dock", r.mainZone.overlaps(r.dockBar))
        }
    }

    @Test
    fun threeZoneSlotSizes() {
        val s1920 = layout(1920, 720).slotSizes
        assertEquals(DpSize(960, 520), s1920[SlotState.NORMAL])
        assertEquals(DpSize(1416, 520), s1920[SlotState.OVER_LEFT])
        assertEquals(DpSize(1416, 520), s1920[SlotState.OVER_RIGHT])
        assertEquals(DpSize(1872, 520), s1920[SlotState.FULL_WIDTH])
        val s2400 = layout(2400, 900).slotSizes
        assertEquals(1776, s2400[SlotState.OVER_LEFT]?.width)
        assertEquals(1776, s2400[SlotState.OVER_RIGHT]?.width)
        assertEquals(2352, s2400[SlotState.FULL_WIDTH]?.width)
        val s1600 = layout(1600, 600).slotSizes
        assertEquals(1168, s1600[SlotState.OVER_LEFT]?.width)
        assertEquals(1168, s1600[SlotState.OVER_RIGHT]?.width)
        assertEquals(1552, s1600[SlotState.FULL_WIDTH]?.width)
    }

    @Test
    fun oneColumnSlotSizesAreNormalAndFullWidthOnly() {
        val s = layout(1280, 480).slotSizes
        assertEquals(setOf(SlotState.NORMAL, SlotState.FULL_WIDTH), s.keys)
        assertEquals(DpSize(848, 280), s[SlotState.NORMAL])
        assertEquals(DpSize(1232, 280), s[SlotState.FULL_WIDTH])
        assertNull(layout(1024, 600).slotSizes[SlotState.OVER_LEFT])
    }

    @Test
    fun noCellUnder136TallInSweep() {
        for (h in 400..1200) for (w in 640..2800 step 4) {
            for (cell in layout(w, h).columnCells) {
                assertTrue("$w x $h cell ${cell.height}", cell.height >= 136)
            }
        }
    }

    @Test
    fun under400TallIsUnsupported() {
        for (h in listOf(399, 360, 100, 0)) {
            assertEquals(HomeGridResult.Unsupported(DpSize(1280, h)), HomeGrid.compute(1280, h))
        }
        assertTrue(HomeGrid.compute(1280, 400) is HomeGridResult.Supported)
    }

    @Test
    fun inputGuardRejectsOutOfRangeWidths() {
        assertEquals(99, HomeGrid.MIN_WINDOW_WIDTH)
        assertEquals(HomeGridResult.Unsupported(DpSize(98, 600)), HomeGrid.compute(98, 600))
        assertTrue(HomeGrid.compute(99, 600) is HomeGridResult.Supported)
        val min = HomeGrid.MIN_WINDOW_WIDTH
        for (w in listOf(0, 1, min - 1, HomeGrid.MAX_WINDOW_DP + 1)) {
            assertEquals("w=$w", HomeGridResult.Unsupported(DpSize(w, 600)), HomeGrid.compute(w, 600))
        }
        assertTrue(HomeGrid.compute(min, 600) is HomeGridResult.Supported)
        assertTrue(HomeGrid.compute(HomeGrid.MAX_WINDOW_DP, 600) is HomeGridResult.Supported)
    }

    @Test
    fun minimumWidthGivesPositiveColumnAndRegions() {
        for (w in HomeGrid.MIN_WINDOW_WIDTH..2400) {
            val l = layout(w, 600)
            assertTrue("w=$w", l.columnWidth > 0 && l.centreSlot.width > 0)
            assertTrue("w=$w", l.regions.mainZone.width > 0 && l.regions.dockBar.width > 0)
        }
        assertEquals(8, layout(99, 600).columnWidth)
    }
}
