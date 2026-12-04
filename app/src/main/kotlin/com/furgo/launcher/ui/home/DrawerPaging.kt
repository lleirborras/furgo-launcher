package com.furgo.launcher.ui.home

import com.furgo.launcher.core.state.geometry.DpRect

/** Tile grid of one drawer page: the only place where columns and rows are derived. */
data class DrawerGrid(val columns: Int, val rows: Int, val originX: Int, val originY: Int) {
    val pageSize: Int get() = columns * rows

    fun tileRect(index: Int): DpRect {
        val x = originX + (index % columns) * DrawerPaging.PITCH_X
        val y = originY + (index / columns) * DrawerPaging.PITCH_Y
        return DpRect(x, y, x + DrawerPaging.TILE_W, y + DrawerPaging.TILE_H)
    }
}

/**
 * Drawer geometry and page arithmetic, fixed pages and no free scroll. Tile 160 x 120 dp on a 184 x 144 pitch
 * (tokens size.tile.drawer, screens.md section 2 rule 9); the grid and the page controls keep 24 dp from the
 * panel edges. Provisional, not decided: tiles per page (open item 12 F), the Previous and Next placement
 * (item 12 J) and the page counter placement (item 12 G; the header and search are not drawn).
 */
object DrawerPaging {
    const val TILE_W = 160
    const val TILE_H = 120
    const val GAP = 24
    const val PITCH_X = TILE_W + GAP
    const val PITCH_Y = TILE_H + GAP
    const val INSET = 24
    const val NAV_W = 80
    const val COUNTER_H = 32

    private const val GRID_SIDE = INSET + NAV_W + GAP

    fun grid(panelW: Int, panelH: Int): DrawerGrid {
        val areaW = panelW - 2 * GRID_SIDE
        val areaH = panelH - 2 * INSET - COUNTER_H
        val columns = ((areaW + GAP) / PITCH_X).coerceAtLeast(1)
        val rows = ((areaH + GAP) / PITCH_Y).coerceAtLeast(1)
        val usedW = columns * PITCH_X - GAP
        val usedH = rows * PITCH_Y - GAP
        return DrawerGrid(columns, rows, GRID_SIDE + (areaW - usedW) / 2, INSET + (areaH - usedH) / 2)
    }

    fun counterRect(panelW: Int, panelH: Int): DpRect =
        DpRect(INSET, panelH - INSET - COUNTER_H, panelW - INSET, panelH - INSET)

    /** Interactive nodes of one page: tiles, then Previous and Next. Names are supplied by the caller. */
    fun nodes(panelW: Int, panelH: Int, tileNames: List<String>, previousName: String, nextName: String): List<Node> {
        val grid = grid(panelW, panelH)
        val navH = panelH - 2 * INSET - COUNTER_H
        return buildList {
            tileNames.forEachIndexed { i, name -> add(Node(NodeKind.DRAWER_TILE, grid.tileRect(i), name, i.toString())) }
            add(Node(NodeKind.DRAWER_PREVIOUS, DpRect(INSET, INSET, INSET + NAV_W, INSET + navH), previousName))
            add(Node(NodeKind.DRAWER_NEXT, DpRect(panelW - INSET - NAV_W, INSET, panelW - INSET, INSET + navH), nextName))
        }
    }

    fun pageCount(itemCount: Int, pageSize: Int): Int =
        if (itemCount <= 0) 1 else (itemCount + pageSize - 1) / pageSize

    fun clampPage(page: Int, itemCount: Int, pageSize: Int): Int =
        page.coerceIn(0, pageCount(itemCount, pageSize) - 1)

    /** Items on [page], which is clamped into range. */
    fun <T> slice(items: List<T>, page: Int, pageSize: Int): List<T> {
        val p = clampPage(page, items.size, pageSize)
        return items.drop(p * pageSize).take(pageSize)
    }
}
