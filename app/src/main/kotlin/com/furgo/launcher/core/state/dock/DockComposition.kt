package com.furgo.launcher.core.state.dock

/** One dock item. Quick links carry the pinned app id. */
sealed interface DockItem {
    data object Apps : DockItem
    data object Mute : DockItem
    data object QuickSettings : DockItem
    data object Voice : DockItem
    data object PageSwitcher : DockItem
    data class Recent(val appId: String) : DockItem
    data class QuickLink(val appId: String) : DockItem
}

/** [items] holds every present item; [dropped] are the pinned apps beyond the shown count, in original order. */
data class DockComposition(
    val capacity: Int,
    val shownLinks: Int,
    val items: List<DockItem>,
    val dropped: List<String>,
)

/** Dock capacity and composition, REQ-UX-106. Item order inside [DockComposition.items] is a hypothesis, not a contract. */
object DockCompositionRules {
    const val MAX_SHOWN_LINKS = 6
    private const val GAP_DP = 24
    private const val APPS_DP = 80
    private const val FIXED_ITEM_DP = 160
    private const val MARGINS_DP = 48

    /** `max(0, floor((free + 24) / (t + 24)))` with `free = (W - 80) - 160 - (160 + t + 24) - 48`. */
    fun capacity(widthDp: Int, targetDp: Int): Int {
        val free = (widthDp - APPS_DP) - FIXED_ITEM_DP - (FIXED_ITEM_DP + targetDp + GAP_DP) - MARGINS_DP
        return maxOf(0, Math.floorDiv(free + GAP_DP, targetDp + GAP_DP))
    }

    fun compose(
        widthDp: Int,
        targetDp: Int,
        pinnedApps: List<String>,
        recentApp: String?,
        pageCount: Int,
        voiceResolves: Boolean,
    ): DockComposition {
        val capacity = capacity(widthDp, targetDp)
        val shownLinks = minOf(capacity, MAX_SHOWN_LINKS)
        val shownApps = pinnedApps.take(shownLinks)
        val items = buildList {
            add(DockItem.Apps)
            add(DockItem.Mute)
            add(DockItem.QuickSettings)
            if (voiceResolves) add(DockItem.Voice)
            if (recentApp != null) add(DockItem.Recent(recentApp))
            if (pageCount > 1) add(DockItem.PageSwitcher)
            shownApps.forEach { add(DockItem.QuickLink(it)) }
        }
        return DockComposition(capacity, shownLinks, items, pinnedApps.drop(shownLinks))
    }
}
