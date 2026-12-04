package com.furgo.launcher.ui.home

import com.furgo.launcher.core.state.dock.DockCompositionRules
import com.furgo.launcher.core.state.dock.DockItem
import com.furgo.launcher.core.state.geometry.DpRect
import com.furgo.launcher.core.state.geometry.HomeGrid
import com.furgo.launcher.core.state.geometry.HomeGridResult
import com.furgo.launcher.core.state.geometry.HomeRegime
import com.furgo.launcher.core.state.layout.CellId
import com.furgo.launcher.core.state.layout.HomeZone
import com.furgo.launcher.core.state.layout.LayoutTemplates
import com.furgo.launcher.core.state.layout.TemplateSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Placement acceptance checks for REQ-UX-100, 101, 103, 106 and 144 on pure geometry. */
class HomeNodesTest {
    private val names = DockNodes.Names("Apps", "Mute", "Quick settings")

    private fun dock(width: Int): List<Node> {
        val shown = minOf(DockCompositionRules.capacity(width, 80), DockCompositionRules.MAX_SHOWN_LINKS)
        val links = (1..shown).map { "pkg$it" }
        val composition = DockCompositionRules.compose(width, 80, links, null, 1, false)
        return DockNodes.place(width - 48, composition, links.associateWith { "App $it" }, names)
    }

    private fun drawer(width: Int, height: Int, tiles: Int): List<Node> {
        val grid = DrawerPaging.grid(width, height)
        return DrawerPaging.nodes(width, height, (1..minOf(tiles, grid.pageSize)).map { "T$it" }, "Previous", "Next")
    }

    private fun assertDisjoint(nodes: List<Node>) =
        nodes.indices.forEach { i -> (i + 1 until nodes.size).forEach { j -> assertFalse(nodes[i].rect.overlaps(nodes[j].rect)) } }

    @Test fun stripZoneAndDockBoundsAtReferenceUnit() {
        val t = (LayoutTemplates.forWindow(1280, 480) as TemplateSelection.Selected).template
        assertEquals(DpRect(24, 360, 1256, 456), t.dockBar)
        assertEquals(DpRect(24, 56, 1256, 336), t.mainZone)
        val g = HomeGrid.compute(1280, 480) as HomeGridResult.Supported
        assertEquals(DpRect(0, 0, 1280, 56), g.layout.regions.strip)
        assertEquals(HomeRegime.ONE_COLUMN, t.key.regime)
        assertTrue(t.isConsistent())
    }

    @Test fun threeZonesFrom1548() {
        val t = (LayoutTemplates.forWindow(1548, 480) as TemplateSelection.Selected).template
        assertEquals(HomeRegime.THREE_ZONES, t.key.regime)
        assertEquals(HomeRegime.ONE_COLUMN, (LayoutTemplates.forWindow(1547, 480) as TemplateSelection.Selected).template.key.regime)
    }

    @Test fun windowsUnder1024AreUnsupported() {
        assertFalse(HomeSupport.supportedWidth(1023))
        assertTrue(HomeSupport.supportedWidth(1024))
    }

    @Test fun cellRolesFollowTheDefaultTemplates() {
        assertEquals(CellRole.NOW_PLAYING, CellRoles.of(CellId(HomeZone.LEADING_COLUMN, 0), HomeRegime.ONE_COLUMN))
        assertEquals(CellRole.VEHICLE, CellRoles.of(CellId(HomeZone.LEADING_COLUMN, 1), HomeRegime.ONE_COLUMN))
        assertEquals(CellRole.VEHICLE, CellRoles.of(CellId(HomeZone.TRAILING_COLUMN, 0), HomeRegime.THREE_ZONES))
        assertEquals(CellRole.EMPTY, CellRoles.of(CellId(HomeZone.TRAILING_COLUMN, 1), HomeRegime.THREE_ZONES))
    }

    @Test fun exactlyOneDockNodeOpensTheDrawer() {
        for (w in listOf(1024, 1280, 1920, 2400)) assertEquals(1, dock(w).count { it.opensDrawer })
    }

    @Test fun dockHasMuteAndQuickSettingsAndStaysInsideTheBar() {
        for (w in listOf(1024, 1280, 1920, 2400)) {
            val nodes = dock(w)
            assertTrue(nodes.any { it.kind == NodeKind.MUTE })
            assertTrue(nodes.any { it.kind == NodeKind.QUICK_SETTINGS })
            nodes.forEach {
                assertTrue(it.rect.left >= 0 && it.rect.right <= w - 48 && it.rect.top >= 0 && it.rect.bottom <= 96)
            }
            assertDisjoint(nodes)
        }
    }

    @Test fun dockQuickLinksMatchCompositionShownCount() {
        assertEquals(6, dock(1280).count { it.kind == NodeKind.QUICK_LINK })
        assertEquals(4, dock(1024).count { it.kind == NodeKind.QUICK_LINK })
        assertTrue(DockItem.Apps in DockCompositionRules.compose(1280, 80, emptyList(), null, 1, false).items)
    }

    @Test fun everyDockAndDrawerTargetIsAtLeast76AndNamed() {
        val all = listOf(1024, 1280, 1920).flatMap { dock(it) } +
            listOf(1280 to 280, 1920 to 280, 1024 to 400).flatMap { (w, h) -> drawer(w - 48, h, 99) }
        all.forEach {
            assertTrue("${it.kind} ${it.rect}", it.rect.width >= 76 && it.rect.height >= 76)
            assertTrue(it.name.isNotBlank())
        }
    }

    @Test fun blankLinkLabelFallsBackToThePackageName() {
        val composition = DockCompositionRules.compose(1280, 80, listOf("p"), null, 1, false)
        val link = DockNodes.place(1232, composition, mapOf("p" to " "), names).first { it.kind == NodeKind.QUICK_LINK }
        assertEquals("p", link.name)
    }

    @Test fun drawerGridAtReferenceUnitKeepsTheInsetAndTilePitch() {
        val grid = DrawerPaging.grid(1232, 280)
        assertEquals(5, grid.columns)
        assertEquals(1, grid.rows)
        assertEquals(grid.tileRect(0).left + 184, grid.tileRect(1).left)
        assertEquals(160, grid.tileRect(0).width)
        assertEquals(120, grid.tileRect(0).height)
        assertTrue(grid.tileRect(0).top > 24)
    }

    @Test fun drawerNodesStayInsideThe24Inset() {
        for ((w, h) in listOf(1232 to 280, 976 to 400, 1872 to 520)) {
            val nodes = drawer(w, h, 99)
            nodes.forEach {
                assertTrue("${it.kind} ${it.rect}", it.rect.left >= 24 && it.rect.top >= 24 && it.rect.right <= w - 24 && it.rect.bottom <= h - 24)
            }
            val counter = DrawerPaging.counterRect(w, h)
            assertTrue(counter.bottom <= h - 24)
            nodes.forEach { assertFalse(it.rect.overlaps(counter)) }
            assertDisjoint(nodes)
        }
    }

    @Test fun drawerHasExactlyOnePreviousAndNextAndNoScrollNode() {
        val nodes = drawer(1232, 280, 3)
        assertEquals(1, nodes.count { it.kind == NodeKind.DRAWER_PREVIOUS })
        assertEquals(1, nodes.count { it.kind == NodeKind.DRAWER_NEXT })
        assertEquals(3, nodes.count { it.kind == NodeKind.DRAWER_TILE })
        assertTrue(NodeKind.values().none { it.name.contains("SCROLL") })
    }
}
