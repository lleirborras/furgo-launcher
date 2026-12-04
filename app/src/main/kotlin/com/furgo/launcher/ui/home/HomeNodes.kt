package com.furgo.launcher.ui.home

import com.furgo.launcher.core.state.dock.DockComposition
import com.furgo.launcher.core.state.dock.DockItem
import com.furgo.launcher.core.state.geometry.DpRect
import com.furgo.launcher.core.state.geometry.HomeRegime
import com.furgo.launcher.core.state.layout.CellId
import com.furgo.launcher.core.state.layout.HomeZone

enum class NodeKind { APPS, MUTE, QUICK_SETTINGS, QUICK_LINK, DRAWER_TILE, DRAWER_PREVIOUS, DRAWER_NEXT }

/** An interactive node: [rect] in dp relative to its container, [name] is its accessible name. */
data class Node(val kind: NodeKind, val rect: DpRect, val name: String, val key: String? = null) {
    val opensDrawer: Boolean get() = kind == NodeKind.APPS
}

/** Windows narrower than this show the unsupported notice (owner decision 2026-12-04, open item 12 I). */
object HomeSupport {
    const val MIN_WIDTH_DP = 1024
    fun supportedWidth(widthDp: Int): Boolean = widthDp >= MIN_WIDTH_DP
}

enum class CellRole { NOW_PLAYING, VEHICLE, EMPTY }

/** Default template roles (screens.md section 3): Media in the leading column, Vehicle next; the rest is user-picked. */
object CellRoles {
    fun of(id: CellId, regime: HomeRegime): CellRole = when (regime) {
        HomeRegime.ONE_COLUMN -> when (id.row) {
            0 -> CellRole.NOW_PLAYING
            1 -> CellRole.VEHICLE
            else -> CellRole.EMPTY
        }
        HomeRegime.THREE_ZONES -> when {
            id.zone == HomeZone.LEADING_COLUMN && id.row == 0 -> CellRole.NOW_PLAYING
            id.zone == HomeZone.TRAILING_COLUMN && id.row == 0 -> CellRole.VEHICLE
            else -> CellRole.EMPTY
        }
    }
}

object DockNodes {
    const val PAD = 8
    const val TARGET = HomeTokens.TARGET_DP
    const val WIDE = HomeTokens.DOCK_ITEM_WIDE_DP
    const val GAP = HomeTokens.GAP_DP

    data class Names(val apps: String, val mute: String, val quickSettings: String)

    private data class End(val item: DockItem, val kind: NodeKind, val width: Int, val name: String)

    /**
     * Dock nodes relative to the dock bar: quick links from the start, then Mute, Quick settings and Apps at the
     * end (item positions are open item 12 C, provisional). Present items come from [composition].
     */
    fun place(dockWidth: Int, composition: DockComposition, linkNames: Map<String, String>, names: Names): List<Node> {
        val y = PAD
        var x = PAD
        val links = composition.items.filterIsInstance<DockItem.QuickLink>().map { link ->
            val name = linkNames[link.appId]?.takeIf { it.isNotBlank() } ?: link.appId
            Node(NodeKind.QUICK_LINK, DpRect(x, y, x + TARGET, y + TARGET), name, link.appId).also { x += TARGET + GAP }
        }
        val ends = listOf(
            End(DockItem.Mute, NodeKind.MUTE, WIDE, names.mute),
            End(DockItem.QuickSettings, NodeKind.QUICK_SETTINGS, WIDE, names.quickSettings),
            End(DockItem.Apps, NodeKind.APPS, TARGET, names.apps),
        ).filter { it.item in composition.items }
        var right = dockWidth - PAD
        val placed = ends.reversed().map { end ->
            Node(end.kind, DpRect(right - end.width, y, right, y + TARGET), end.name).also { right -= end.width + GAP }
        }
        return links + placed.reversed()
    }
}
