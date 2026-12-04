package com.furgo.launcher.ui.home

/** Page arithmetic of the app drawer: fixed pages, no free scroll. */
object DrawerPaging {
    /** Tiles per page for a grid area; at least one so paging never divides by zero. */
    fun pageSize(areaWidth: Int, areaHeight: Int, tileWidth: Int, tileHeight: Int, gap: Int): Int {
        val rows = ((areaHeight + gap) / (tileHeight + gap)).coerceAtLeast(1)
        return columns(areaWidth, tileWidth, gap) * rows
    }

    fun columns(areaWidth: Int, tileWidth: Int, gap: Int): Int =
        ((areaWidth + gap) / (tileWidth + gap)).coerceAtLeast(1)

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
