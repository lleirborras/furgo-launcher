package com.furgo.launcher.core.state.layout

import com.furgo.launcher.core.state.geometry.DpRect
import com.furgo.launcher.core.state.geometry.DpSize
import com.furgo.launcher.core.state.geometry.HomeGrid
import com.furgo.launcher.core.state.geometry.HomeRegime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tags: REQ-CORE-005, REQ-CORE-007, REQ-CORE-008, REQ-CORE-020. */
class HomeLayoutTest {
    private val fixtures = listOf(1024 to 600, 1280 to 720, 1920 to 720, 2400 to 900, 1280 to 480)

    private fun template(w: Int, h: Int): LayoutTemplate =
        (LayoutTemplates.forWindow(w, h) as TemplateSelection.Selected).template

    private val t = template(1920, 720)
    private val left0 = CellId(HomeZone.LEADING_COLUMN, 0)
    private val left1 = CellId(HomeZone.LEADING_COLUMN, 1)
    private val centre = CellId(HomeZone.CENTRE, 0)
    private val right0 = CellId(HomeZone.TRAILING_COLUMN, 0)
    private val app = SlotContent.AppShortcut("com.a", "com.a.Main")
    private val widget = SlotContent.WidgetArea("w1")
    private val action = SlotContent.LauncherAction("open_drawer")
    private val published = SlotContent.PublishedShortcut("com.b", "s1")

    private fun session(layout: HomeLayout = HomeLayout.empty(t)) = EditSession.begin(layout)

    private fun EditSession.ok(op: LayoutOp): EditSession =
        (apply(op) as LayoutResult.Ok).value

    private fun EditSession.err(op: LayoutOp): LayoutError =
        (apply(op) as LayoutResult.Err).error

    private fun assertTemplate(
        w: Int, h: Int, regime: HomeRegime, rows: Int, cellSizes: List<DpSize>, centreSize: DpSize,
        trailingColumn: Boolean,
    ) {
        val tpl = template(w, h)
        assertEquals(TemplateKey(regime, rows), tpl.key)
        assertEquals(DpSize(w - 48, 96), tpl.dockSize)
        assertEquals(DpRect(24, h - 120, w - 24, h - 24), tpl.dockBar)
        val lead = tpl.cells.filter { it.id.zone == HomeZone.LEADING_COLUMN }
        assertEquals("$w x $h cells", cellSizes, lead.map { DpSize(it.rect.width, it.rect.height) })
        val c = tpl.cells.single { it.id.zone == HomeZone.CENTRE }
        assertEquals(centreSize, DpSize(c.rect.width, c.rect.height))
        val trail = tpl.cells.filter { it.id.zone == HomeZone.TRAILING_COLUMN }
        assertEquals(if (trailingColumn) cellSizes else emptyList<DpSize>(), trail.map { DpSize(it.rect.width, it.rect.height) })
        assertTrue(tpl.isConsistent())
    }

    @Test
    fun templateFixture1024x600() = assertTemplate(
        1024, 600, HomeRegime.ONE_COLUMN, 2, listOf(DpSize(280, 184), DpSize(280, 192)), DpSize(672, 400), false,
    )

    @Test
    fun templateFixture1280x720() = assertTemplate(
        1280, 720, HomeRegime.ONE_COLUMN, 2, listOf(DpSize(360, 248), DpSize(360, 248)), DpSize(848, 520), false,
    )

    @Test
    fun templateFixture1920x720() = assertTemplate(
        1920, 720, HomeRegime.THREE_ZONES, 2, listOf(DpSize(432, 248), DpSize(432, 248)), DpSize(960, 520), true,
    )

    @Test
    fun templateFixture2400x900() = assertTemplate(
        2400, 900, HomeRegime.THREE_ZONES, 2, listOf(DpSize(552, 336), DpSize(552, 340)), DpSize(1200, 700), true,
    )

    @Test
    fun templateFixture1280x480() = assertTemplate(
        1280, 480, HomeRegime.ONE_COLUMN, 1, listOf(DpSize(360, 280)), DpSize(848, 280), false,
    )

    @Test
    fun templateCellPositions1920x720() {
        val rects = t.cells.associate { it.id to it.rect }
        assertEquals(DpRect(24, 56, 456, 304), rects[left0])
        assertEquals(DpRect(480, 56, 1440, 576), rects[centre])
        assertEquals(DpRect(1464, 56, 1896, 304), rects[right0])
    }

    @Test
    fun selectionUsesWindowSizeOnlyAndMatchesGridKey() {
        for ((w, h) in fixtures) {
            assertEquals(template(w, h), template(w, h))
        }
        assertEquals(template(1920, 720).key, template(1920, 800).key)
        assertEquals(template(1280, 720).key, template(1280, 760).key)
    }

    @Test
    fun tooSmallOrOutOfRangeWindowsAreUnsupportedNotOverflowing() {
        val bad = listOf(
            1280 to 399, 0 to 720, -1 to 720, 1280 to -5, Int.MAX_VALUE to 720, 1280 to Int.MAX_VALUE,
            Int.MIN_VALUE to Int.MIN_VALUE, HomeGrid.MAX_WINDOW_DP + 1 to 720, 1280 to HomeGrid.MAX_WINDOW_DP + 1,
        )
        for ((w, h) in bad) {
            assertTrue("$w x $h", LayoutTemplates.forWindow(w, h) is TemplateSelection.Unsupported)
        }
        assertTrue(LayoutTemplates.forWindow(HomeGrid.MAX_WINDOW_DP, HomeGrid.MAX_WINDOW_DP) is TemplateSelection.Selected)
    }

    @Test
    fun noCellOverlapOrEscapeForAnyFixtureAndSide() {
        for ((w, h) in fixtures) {
            val tpl = template(w, h)
            for (side in DriverSide.values()) {
                val cells = tpl.placements(side)
                for (i in cells.indices) {
                    assertTrue(cells[i].rect.left >= 24 && cells[i].rect.right <= w - 24)
                    for (j in i + 1 until cells.size) assertTrue(!cells[i].rect.overlaps(cells[j].rect))
                }
            }
        }
    }

    @Test
    fun addPlacesContentInEmptyCell() {
        val s = session().ok(LayoutOp.Add(0, left0, app))
        assertEquals(app, s.working.pages[0].slots[left0])
        assertNull(s.working.validate())
    }

    @Test
    fun addRejectsOccupiedUnknownAndInvalid() {
        val s = session().ok(LayoutOp.Add(0, left0, app))
        assertEquals(LayoutError.CellOccupied(left0), s.err(LayoutOp.Add(0, left0, widget)))
        val unknown = CellId(HomeZone.LEADING_COLUMN, 9)
        assertEquals(LayoutError.UnknownCell(unknown), s.err(LayoutOp.Add(0, unknown, widget)))
        val bad = SlotContent.AppShortcut(" ", "x")
        assertEquals(LayoutError.InvalidContent(bad), s.err(LayoutOp.Add(0, left1, bad)))
        assertEquals(LayoutError.UnknownPage(5), s.err(LayoutOp.Add(5, left1, widget)))
        assertEquals(LayoutError.UnknownPage(-1), s.err(LayoutOp.Add(-1, left1, widget)))
    }

    @Test
    fun cellOutsideTemplateIsRejectedOnOneColumnTemplate() {
        val one = template(1280, 720)
        val s = session(HomeLayout.empty(one))
        assertEquals(LayoutError.UnknownCell(right0), s.err(LayoutOp.Add(0, right0, widget)))
    }

    @Test
    fun replaceSwapsContentOnlyWhenOccupied() {
        val s = session().ok(LayoutOp.Add(0, left0, app)).ok(LayoutOp.Replace(0, left0, widget))
        assertEquals(widget, s.working.pages[0].slots[left0])
        assertEquals(LayoutError.CellEmpty(left1), s.err(LayoutOp.Replace(0, left1, app)))
        assertEquals(LayoutError.InvalidContent(SlotContent.WidgetArea("")), s.err(LayoutOp.Replace(0, left0, SlotContent.WidgetArea(""))))
    }

    @Test
    fun removeClearsCellOnlyWhenOccupied() {
        val s = session().ok(LayoutOp.Add(0, left0, app)).ok(LayoutOp.Remove(0, left0))
        assertTrue(s.working.pages[0].slots.isEmpty())
        assertEquals(LayoutError.CellEmpty(left0), s.err(LayoutOp.Remove(0, left0)))
    }

    @Test
    fun reorderMovesToEmptyCellAndSwapsWithOccupied() {
        var s = session().ok(LayoutOp.Add(0, left0, app))
        s = s.ok(LayoutOp.Reorder(0, left0, centre))
        assertEquals(mapOf(centre to app), s.working.pages[0].slots)
        s = s.ok(LayoutOp.Add(0, right0, published)).ok(LayoutOp.Reorder(0, centre, right0))
        assertEquals(mapOf(right0 to app, centre to published), s.working.pages[0].slots)
        assertNull(s.working.validate())
    }

    @Test
    fun reorderRejectsSameEmptyAndUnknown() {
        val s = session().ok(LayoutOp.Add(0, left0, app))
        assertEquals(LayoutError.SameCell, s.err(LayoutOp.Reorder(0, left0, left0)))
        assertEquals(LayoutError.CellEmpty(left1), s.err(LayoutOp.Reorder(0, left1, left0)))
        val unknown = CellId(HomeZone.CENTRE, 3)
        assertEquals(LayoutError.UnknownCell(unknown), s.err(LayoutOp.Reorder(0, left0, unknown)))
    }

    @Test
    fun failedOperationLeavesSessionUnchanged() {
        val s = session().ok(LayoutOp.Add(0, left0, app))
        s.err(LayoutOp.Add(0, left0, widget))
        assertEquals(app, s.working.pages[0].slots[left0])
    }

    @Test
    fun everyContentTypeCanBeHeld() {
        var s = session()
        s = s.ok(LayoutOp.Add(0, left0, app)).ok(LayoutOp.Add(0, left1, published))
            .ok(LayoutOp.Add(0, centre, action)).ok(LayoutOp.Add(0, right0, widget))
        assertEquals(4, s.working.pages[0].slots.size)
    }

    @Test
    fun pageLimitIsNamedConstantOfThree() {
        assertEquals(3, HomeLayout.MAX_PAGES)
    }

    @Test
    fun layoutHoldsOneToMaxPages() {
        var s = session()
        assertEquals(1, s.working.pages.size)
        s = s.ok(LayoutOp.AddPage).ok(LayoutOp.AddPage)
        assertEquals(HomeLayout.MAX_PAGES, s.working.pages.size)
        assertEquals(LayoutError.PageLimitReached, s.err(LayoutOp.AddPage))
        s = s.ok(LayoutOp.RemovePage(2)).ok(LayoutOp.RemovePage(0))
        assertEquals(1, s.working.pages.size)
        assertEquals(LayoutError.LastPage, s.err(LayoutOp.RemovePage(0)))
        assertEquals(LayoutError.UnknownPage(4), s.err(LayoutOp.RemovePage(4)))
    }

    @Test
    fun removePageKeepsOtherPageContent() {
        val s = session().ok(LayoutOp.AddPage).ok(LayoutOp.Add(1, left0, app)).ok(LayoutOp.RemovePage(0))
        assertEquals(app, s.working.pages[0].slots[left0])
    }

    @Test
    fun validateFlagsHandBuiltInvalidLayouts() {
        assertEquals(LayoutError.InvalidLayout, HomeLayout(t, DriverSide.LEFT, emptyList()).validate())
        assertEquals(LayoutError.InvalidLayout, HomeLayout(t, DriverSide.LEFT, List(4) { HomePage() }).validate())
        val unknown = CellId(HomeZone.CENTRE, 7)
        assertEquals(
            LayoutError.UnknownCell(unknown),
            HomeLayout(t, DriverSide.LEFT, listOf(HomePage(mapOf(unknown to app)))).validate(),
        )
    }

    @Test
    fun cancelReturnsExactOriginalLayout() {
        val base = session().ok(LayoutOp.Add(0, left0, app)).commit()
        val s = EditSession.begin(base)
            .ok(LayoutOp.Add(0, centre, widget)).ok(LayoutOp.Replace(0, left0, action))
            .ok(LayoutOp.Remove(0, left0)).ok(LayoutOp.AddPage).ok(LayoutOp.SetDriverSide(DriverSide.RIGHT))
        assertEquals(base, s.cancel())
        assertTrue(base === s.cancel())
    }

    @Test
    fun commitReturnsWorkingLayout() {
        val s = session().ok(LayoutOp.Add(0, left0, app))
        assertEquals(s.working, s.commit())
        assertEquals(HomeLayout.empty(t), s.original)
    }

    @Test
    fun rightHandDriveMirrorsColumnsAndCentreAndKeepsDock() {
        val l = HomeLayout.empty(t)
        val r = l.copy(driverSide = DriverSide.RIGHT)
        val lp = l.placements().associate { it.id to it.rect }
        val rp = r.placements().associate { it.id to it.rect }
        assertEquals(DpRect(1464, 56, 1896, 304), rp[left0])
        assertEquals(DpRect(24, 56, 456, 304), rp[right0])
        assertEquals(DpRect(480, 56, 1440, 576), rp[centre])
        for ((id, rect) in lp) {
            assertEquals(rect.width, rp[id]!!.width)
            assertEquals(rect.height, rp[id]!!.height)
        }
        val dock = DpRect(24, 720 - 120, 1920 - 24, 720 - 24)
        assertEquals(dock, l.template.dockBar)
        assertEquals(dock, r.template.dockBar)
    }

    @Test
    fun oneColumnMirrorMovesColumnToEndAndCentreToStart() {
        val one = template(1280, 720)
        val rp = HomeLayout.empty(one, DriverSide.RIGHT).placements().associate { it.id to it.rect }
        assertEquals(DpRect(896, 56, 1256, 304), rp[left0])
        assertEquals(DpRect(24, 56, 872, 576), rp[centre])
    }

    @Test
    fun driverSideChangeKeepsSlotsAndCellIds() {
        val s = session().ok(LayoutOp.Add(0, left0, app)).ok(LayoutOp.SetDriverSide(DriverSide.RIGHT))
        assertEquals(app, s.working.pages[0].slots[left0])
        assertEquals(DriverSide.RIGHT, s.working.driverSide)
        assertNull(s.working.validate())
    }

    private fun cell(zone: HomeZone, row: Int, rect: DpRect) = TemplateCell(CellId(zone, row), rect)

    private fun custom(vararg cells: TemplateCell) = t.copy(cells = cells.toList())

    private fun assertInvalid(tpl: LayoutTemplate) {
        assertEquals(false, tpl.isConsistent())
        assertEquals(LayoutError.InvalidLayout, HomeLayout(tpl, DriverSide.LEFT, listOf(HomePage())).validate())
    }

    @Test
    fun inconsistentTemplateOverlappingCellsIsInvalid() = assertInvalid(
        custom(
            cell(HomeZone.LEADING_COLUMN, 0, DpRect(24, 56, 300, 300)),
            cell(HomeZone.CENTRE, 0, DpRect(200, 100, 600, 400)),
        ),
    )

    @Test
    fun inconsistentTemplateCellOutsideMainZoneIsInvalid() = assertInvalid(
        custom(cell(HomeZone.LEADING_COLUMN, 0, DpRect(0, 56, 300, 300))),
    )

    @Test
    fun inconsistentTemplateDuplicateCellIdIsInvalid() = assertInvalid(
        custom(
            cell(HomeZone.LEADING_COLUMN, 0, DpRect(24, 56, 300, 300)),
            cell(HomeZone.LEADING_COLUMN, 0, DpRect(400, 56, 700, 300)),
        ),
    )

    @Test
    fun validateFlagsInvalidContent() {
        val bad = SlotContent.LauncherAction("")
        assertEquals(
            LayoutError.InvalidContent(bad),
            HomeLayout(t, DriverSide.LEFT, listOf(HomePage(mapOf(left0 to bad)))).validate(),
        )
    }

    @Test
    fun removeRejectsUnknownCell() {
        val unknown = CellId(HomeZone.CENTRE, 5)
        assertEquals(LayoutError.UnknownCell(unknown), session().err(LayoutOp.Remove(0, unknown)))
    }
}
