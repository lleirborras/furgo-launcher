package com.furgo.launcher.core.state.dock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-UX-106. */
class DockCompositionTest {
    private val widths = listOf(1024, 1280, 1920, 2400, 683, 853, 1600, 1200, 800)
    private val cap80 = listOf(4, 7, 13, 18, 1, 3, 10, 6, 2)
    private val cap76 = listOf(5, 7, 13, 18, 1, 3, 10, 6, 2)
    private val shown = listOf(4, 6, 6, 6, 1, 3, 6, 6, 2)
    private val many = (1..20).map { "app$it" }

    private fun compose(w: Int, t: Int = 80, pinned: List<String> = many, voice: Boolean = true) =
        DockCompositionRules.compose(w, t, pinned, recentApp = null, pageCount = 1, voiceResolves = voice)

    private fun DockComposition.links() = items.filterIsInstance<DockItem.QuickLink>().map { it.appId }

    @Test fun capacityAt80dp() {
        assertEquals(cap80, widths.map { DockCompositionRules.capacity(it, 80) })
    }

    @Test fun capacityAt76dp() {
        assertEquals(cap76, widths.map { DockCompositionRules.capacity(it, 76) })
    }

    @Test fun capacityBoundaryAtFirstLink() {
        assertEquals(0, DockCompositionRules.capacity(631, 80))
        assertEquals(1, DockCompositionRules.capacity(632, 80))
    }

    @Test fun capacityNeverNegative() {
        for (w in 0..400) for (t in listOf(76, 80)) assertTrue(DockCompositionRules.capacity(w, t) >= 0)
        assertEquals(0, DockCompositionRules.capacity(300, 80))
    }

    @Test fun shownLinksIsMinOfCapacityAndSix() {
        assertEquals(shown, widths.map { compose(it).shownLinks })
        assertEquals(shown, widths.map { compose(it).links().size })
    }

    @Test fun droppedLinksComeFromTheEnd() {
        for ((i, w) in widths.withIndex()) {
            val c = compose(w)
            assertEquals(many.drop(shown[i]), c.dropped)
            assertEquals(many.take(shown[i]), c.links())
        }
    }

    @Test fun fewerLinksThanCapacityDropsNothing() {
        val c = compose(1920, pinned = listOf("a", "b"))
        assertTrue(c.dropped.isEmpty())
        assertEquals(listOf("a", "b"), c.links())
    }

    @Test fun appsMuteQuickSettingsAlwaysPresentOnce() {
        for (w in widths) for (t in listOf(76, 80)) for (voice in listOf(true, false))
            for (recent in listOf(null, "r")) for (pages in listOf(1, 3)) {
                val items = DockCompositionRules.compose(w, t, many, recent, pages, voice).items
                assertEquals(1, items.count { it == DockItem.Apps })
                assertEquals(1, items.count { it == DockItem.Mute })
                assertEquals(1, items.count { it == DockItem.QuickSettings })
            }
    }

    @Test fun noDayNightItem() {
        for (w in widths) for (t in listOf(76, 80)) {
            val c = DockCompositionRules.compose(w, t, many, recentApp = "r", pageCount = 3, voiceResolves = true)
            assertFalse(c.items.any { it.toString().lowercase().let { s -> "night" in s || "daynight" in s } })
        }
    }

    @Test fun voiceAbsentWhenNoAssistantResolves() {
        for (w in widths) assertFalse(compose(w, voice = false).items.contains(DockItem.Voice))
    }

    @Test fun voicePresentWhenAssistantResolves() {
        assertTrue(compose(1920, pinned = listOf("a", "b"), voice = true).items.contains(DockItem.Voice))
    }
}
