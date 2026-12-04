package com.furgo.launcher.core.state.geometry

/** Rectangle in dp, window coordinates; right and bottom are exclusive. */
data class DpRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top

    fun overlaps(other: DpRect): Boolean =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom
}

data class DpSize(val width: Int, val height: Int)

enum class HomeRegime { ONE_COLUMN, THREE_ZONES }

enum class SlotState { NORMAL, OVER_LEFT, OVER_RIGHT, FULL_WIDTH }

data class HomeRegions(val strip: DpRect, val mainZone: DpRect, val dockBar: DpRect)

data class HomeGridLayout(
    val window: DpSize,
    val regime: HomeRegime,
    val rowsPerColumn: Int,
    val columnWidth: Int,
    val centreSlot: DpSize,
    /** Cells of one widget column, top to bottom; the same list applies to each column. */
    val columnCells: List<DpSize>,
    val slotSizes: Map<SlotState, DpSize>,
    val regions: HomeRegions,
) {
    val columnCount: Int get() = if (regime == HomeRegime.THREE_ZONES) 2 else 1
}

sealed interface HomeGridResult {
    data class Supported(val layout: HomeGridLayout) : HomeGridResult
    data class Unsupported(val window: DpSize) : HomeGridResult
}

/** Home grid option A (docs/specs/design/screens.md section 2, REQ-UX-100, 101, 145). */
object HomeGrid {
    const val MARGIN = 24
    const val GUTTER = 24
    const val STRIP_HEIGHT = 56
    const val DOCK_HEIGHT = 96
    const val MIN_WINDOW_HEIGHT = 400

    /** Largest window side in dp accepted; larger values would overflow the integer arithmetic. */
    const val MAX_WINDOW_DP = 16_384

    /** Smallest width at which every region and column has a positive width. Not a cell-width floor. */
    const val MIN_WINDOW_WIDTH = 99

    /** Main zone width at and above which home shows two widget columns (REQ-UX-100, 149). */
    const val THREE_ZONE_MIN_CONTENT_WIDTH = 1500

    private const val CHROME_HEIGHT = 200
    private const val ROW_PITCH = 160
    private const val MAX_ROWS = 2

    fun floor8(x: Int): Int = x - Math.floorMod(x, 8)

    fun compute(windowWidthDp: Int, windowHeightDp: Int): HomeGridResult {
        val window = DpSize(windowWidthDp, windowHeightDp)
        if (windowHeightDp < MIN_WINDOW_HEIGHT || windowHeightDp > MAX_WINDOW_DP ||
            windowWidthDp !in MIN_WINDOW_WIDTH..MAX_WINDOW_DP
        ) {
            return HomeGridResult.Unsupported(window)
        }

        val av = (windowWidthDp - 2 * MARGIN).coerceAtLeast(0)
        val mh = windowHeightDp - CHROME_HEIGHT
        val rows = ((mh + GUTTER) / ROW_PITCH).coerceIn(1, MAX_ROWS)
        val threeZones = av >= THREE_ZONE_MIN_CONTENT_WIDTH

        val col: Int
        val slotWidth: Int
        if (threeZones) {
            val a = av - 2 * GUTTER
            col = floor8(a * 24 / 100)
            slotWidth = a - 2 * col
        } else {
            col = floor8((av - GUTTER).coerceAtLeast(0) * 30 / 100)
            slotWidth = (av - GUTTER - col).coerceAtLeast(0)
        }

        val cellHeight = floor8((mh - GUTTER * (rows - 1)) / rows)
        val lastHeight = mh - GUTTER * (rows - 1) - cellHeight * (rows - 1)
        val cells = List(rows) { i -> DpSize(col, if (i == rows - 1) lastHeight else cellHeight) }

        val slot = DpSize(slotWidth, mh)
        val sizes = buildMap {
            put(SlotState.NORMAL, slot)
            if (threeZones) {
                put(SlotState.OVER_LEFT, DpSize(col + GUTTER + slotWidth, mh))
                put(SlotState.OVER_RIGHT, DpSize(col + GUTTER + slotWidth, mh))
            }
            put(SlotState.FULL_WIDTH, DpSize(av, mh))
        }

        val regions = HomeRegions(
            strip = DpRect(0, 0, windowWidthDp, STRIP_HEIGHT),
            mainZone = DpRect(MARGIN, STRIP_HEIGHT, windowWidthDp - MARGIN, windowHeightDp - 144),
            dockBar = DpRect(MARGIN, windowHeightDp - 120, windowWidthDp - MARGIN, windowHeightDp - 24),
        )

        return HomeGridResult.Supported(
            HomeGridLayout(
                window = window,
                regime = if (threeZones) HomeRegime.THREE_ZONES else HomeRegime.ONE_COLUMN,
                rowsPerColumn = rows,
                columnWidth = col,
                centreSlot = slot,
                columnCells = cells,
                slotSizes = sizes,
                regions = regions,
            ),
        )
    }
}
