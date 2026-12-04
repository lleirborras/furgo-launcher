package com.furgo.launcher.core.state.layout

import com.furgo.launcher.core.state.geometry.DpRect
import com.furgo.launcher.core.state.geometry.DpSize
import com.furgo.launcher.core.state.geometry.HomeGrid
import com.furgo.launcher.core.state.geometry.HomeGridLayout
import com.furgo.launcher.core.state.geometry.HomeGridResult
import com.furgo.launcher.core.state.geometry.HomeRegime

/**
 * Logical zone of home in left-hand-drive order. Ids stay the same when the driver side
 * changes; only the placement mirrors (REQ-CORE-008).
 */
enum class HomeZone { LEADING_COLUMN, CENTRE, TRAILING_COLUMN }

/** A place a slot can occupy. [row] counts from the top inside its zone. */
data class CellId(val zone: HomeZone, val row: Int)

data class TemplateCell(val id: CellId, val rect: DpRect)

/** Templates are keyed by the regime and the rows per column of the home grid (T-033). */
data class TemplateKey(val regime: HomeRegime, val rowsPerColumn: Int)

enum class DriverSide { LEFT, RIGHT }

/**
 * Layout template as data, in left-hand-drive coordinates. [dockBar] is a bottom bar at every
 * size. Cell rects come from the home grid; nothing here repeats its formulas.
 */
data class LayoutTemplate(
    val key: TemplateKey,
    val window: DpSize,
    val mainZone: DpRect,
    val dockBar: DpRect,
    val cells: List<TemplateCell>,
) {
    val dockSize: DpSize get() = DpSize(dockBar.width, dockBar.height)

    fun contains(id: CellId): Boolean = cells.any { it.id == id }

    /** Cell rects for [side]. Right-hand drive mirrors columns and centre slot; the dock stays. */
    fun placements(side: DriverSide): List<TemplateCell> =
        if (side == DriverSide.LEFT) {
            cells
        } else {
            cells.map {
                TemplateCell(
                    it.id,
                    DpRect(window.width - it.rect.right, it.rect.top, window.width - it.rect.left, it.rect.bottom),
                )
            }
        }

    /** True when every cell lies in the main zone and no two cells overlap. */
    fun isConsistent(): Boolean {
        val inside = cells.all {
            it.rect.left >= mainZone.left && it.rect.right <= mainZone.right &&
                it.rect.top >= mainZone.top && it.rect.bottom <= mainZone.bottom &&
                it.rect.width > 0 && it.rect.height > 0
        }
        val disjoint = cells.indices.all { i ->
            (i + 1 until cells.size).none { j -> cells[i].rect.overlaps(cells[j].rect) }
        }
        val unique = cells.map { it.id }.toSet().size == cells.size
        return inside && disjoint && unique
    }
}

sealed interface TemplateSelection {
    data class Selected(val template: LayoutTemplate) : TemplateSelection
    data class Unsupported(val window: DpSize) : TemplateSelection
}

object LayoutTemplates {
    /** Picks a template from the measured window size only (REQ-CORE-005). */
    fun forWindow(widthDp: Int, heightDp: Int): TemplateSelection =
        when (val grid = HomeGrid.compute(widthDp, heightDp)) {
            is HomeGridResult.Unsupported -> TemplateSelection.Unsupported(grid.window)
            is HomeGridResult.Supported -> TemplateSelection.Selected(fromGrid(grid.layout))
        }

    private fun fromGrid(g: HomeGridLayout): LayoutTemplate {
        val main = g.regions.mainZone
        val centreX = main.left + g.columnWidth + HomeGrid.GUTTER
        val cells = buildList {
            fun column(zone: HomeZone, x: Int) {
                var y = main.top
                g.columnCells.forEachIndexed { row, size ->
                    add(TemplateCell(CellId(zone, row), DpRect(x, y, x + size.width, y + size.height)))
                    y += size.height + HomeGrid.GUTTER
                }
            }
            column(HomeZone.LEADING_COLUMN, main.left)
            add(
                TemplateCell(
                    CellId(HomeZone.CENTRE, 0),
                    DpRect(centreX, main.top, centreX + g.centreSlot.width, main.top + g.centreSlot.height),
                ),
            )
            if (g.regime == HomeRegime.THREE_ZONES) {
                column(HomeZone.TRAILING_COLUMN, centreX + g.centreSlot.width + HomeGrid.GUTTER)
            }
        }
        return LayoutTemplate(
            key = TemplateKey(g.regime, g.rowsPerColumn),
            window = g.window,
            mainZone = main,
            dockBar = g.regions.dockBar,
            cells = cells,
        )
    }
}
