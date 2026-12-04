package com.furgo.launcher.ui.home

import com.furgo.launcher.core.state.apps.PackageEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeHelpersTest {
    private fun entry(pkg: String) = PackageEntry(pkg, "$pkg.Main", pkg, isSystem = false, enabled = true)

    @Test fun pinnedSkipsOwnAndDuplicatesAndTakesN() {
        val list = listOf(entry("a"), entry("a"), entry("me"), entry("b"), entry("c"))
        assertEquals(listOf("a", "b"), PinnedApps.firstN(list, 2, "me"))
        assertEquals(emptyList<String>(), PinnedApps.firstN(list, 0, "me"))
        assertEquals(emptyList<String>(), PinnedApps.firstN(list, -1, "me"))
    }

    @Test fun pageSizeFromArea() {
        assertEquals(12, DrawerPaging.pageSize(992, 248, 144, 104, 24))
        assertEquals(1, DrawerPaging.pageSize(10, 10, 144, 104, 24))
    }

    @Test fun pageCountAndClamp() {
        assertEquals(1, DrawerPaging.pageCount(0, 12))
        assertEquals(1, DrawerPaging.pageCount(12, 12))
        assertEquals(2, DrawerPaging.pageCount(13, 12))
        assertEquals(1, DrawerPaging.clampPage(5, 13, 12))
        assertEquals(0, DrawerPaging.clampPage(-1, 13, 12))
    }

    @Test fun sliceReturnsPage() {
        val items = (1..13).toList()
        assertEquals(listOf(13), DrawerPaging.slice(items, 1, 12))
        assertEquals(listOf(13), DrawerPaging.slice(items, 9, 12))
        assertEquals((1..12).toList(), DrawerPaging.slice(items, 0, 12))
    }

    @Test fun clockTicksToNextMinute() {
        assertEquals(60_000L, ClockTicks.millisToNextMinute(0))
        assertEquals(1L, ClockTicks.millisToNextMinute(59_999))
        assertEquals(30_000L, ClockTicks.millisToNextMinute(90_000))
    }
}
