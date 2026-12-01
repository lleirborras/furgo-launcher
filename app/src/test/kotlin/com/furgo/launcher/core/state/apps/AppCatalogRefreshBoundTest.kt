package com.furgo.launcher.core.state.apps

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class AppCatalogRefreshBoundTest {
    @Test
    fun req_core_030_continuousEventsCannotLoopRefreshForever() {
        var calls = 0
        lateinit var apps: AppCatalog
        val source = object : PackageCatalog {
            override fun queryLauncherEntries(): List<PackageEntry> {
                calls++
                apps.apply(PackageEvent.Removed("noise"))
                return listOf(PackageEntry("a", "a.Main", "Alpha", isSystem = false, enabled = true))
            }

            override fun register(listener: (PackageEvent) -> Unit) = AutoCloseable { }
        }
        apps = AppCatalog(source, Locale.ENGLISH)
        apps.refresh()
        assertEquals(3, calls)
        assertEquals(listOf("Alpha"), apps.visible().map { it.label })
    }
}
