package com.furgo.launcher.core.state.apps

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun entry(
    pkg: String,
    label: String,
    activity: String = "$pkg.Main",
    isSystem: Boolean = false,
    enabled: Boolean = true,
) = PackageEntry(pkg, activity, label, isSystem, enabled)

private class FakePackageCatalog(var entries: List<PackageEntry> = emptyList()) : PackageCatalog {
    var listener: ((PackageEvent) -> Unit)? = null
    var registrations = 0
    var closed = 0

    override fun queryLauncherEntries(): List<PackageEntry> = entries

    override fun register(listener: (PackageEvent) -> Unit): AutoCloseable {
        registrations++
        this.listener = listener
        return AutoCloseable {
            closed++
            this.listener = null
        }
    }

    fun emit(event: PackageEvent) = listener!!.invoke(event)
}

private fun catalog(
    source: FakePackageCatalog,
    locale: Locale = Locale.ENGLISH,
    hidden: Set<String> = emptySet(),
): AppCatalog = AppCatalog(source, locale, hidden).also { it.refresh() }

private fun AppCatalog.labels() = visible().map { it.label }

/** REQ-CORE-030: list and sort. */
class AppCatalogSortTest {
    @Test
    fun req_core_030_latinSortsIgnoringCase() {
        val source = FakePackageCatalog(
            listOf(entry("c", "camera"), entry("a", "Zoom"), entry("b", "Bluetooth"), entry("d", "alarm")),
        )
        assertEquals(listOf("alarm", "Bluetooth", "camera", "Zoom"), catalog(source).labels())
    }

    @Test
    fun req_core_030_cyrillicSortsInAlphabetOrderWithYo() {
        val source = FakePackageCatalog(
            listOf(
                entry("a", "Яндекс"),
                entry("b", "Музыка"),
                entry("c", "Ёлка"),
                entry("d", "Ежик"),
                entry("e", "Жук"),
                entry("f", "Аудио"),
            ),
        )
        val ru = catalog(source, Locale.forLanguageTag("ru-RU")).labels()
        assertEquals(listOf("Аудио", "Ежик", "Ёлка", "Жук", "Музыка", "Яндекс"), ru)
    }

    @Test
    fun req_core_030_mixedScriptsKeepOrderWithinEachScript() {
        val source = FakePackageCatalog(
            listOf(entry("a", "Яндекс"), entry("b", "Maps"), entry("c", "Аудио"), entry("d", "Camera")),
        )
        val labels = catalog(source, Locale.forLanguageTag("ru-RU")).labels()
        assertEquals(listOf("Camera", "Maps"), labels.filter { it in setOf("Camera", "Maps") })
        assertEquals(listOf("Аудио", "Яндекс"), labels.filter { it in setOf("Аудио", "Яндекс") })
    }

    @Test
    fun req_core_030_localeChangesOrder() {
        val source = FakePackageCatalog(listOf(entry("a", "Zebra"), entry("b", "Åpne"), entry("c", "Apple")))
        val swedish = catalog(source, Locale.forLanguageTag("sv-SE")).labels()
        assertEquals(listOf("Apple", "Zebra", "Åpne"), swedish)
        val english = catalog(source, Locale.ENGLISH).labels()
        assertEquals(listOf("Åpne", "Apple", "Zebra"), english)
    }

    @Test
    fun req_core_030_equalLabelsOrderByPackageThenActivity() {
        val source = FakePackageCatalog(
            listOf(entry("p.b", "Radio"), entry("p.a", "Radio", activity = "p.a.Two"), entry("p.a", "Radio", activity = "p.a.One")),
        )
        assertEquals(
            listOf("p.a/p.a.One", "p.a/p.a.Two", "p.b/p.b.Main"),
            catalog(source).visible().map { "${it.packageName}/${it.activity}" },
        )
    }

    @Test
    fun req_core_030_systemAndVendorAppsAreListed() {
        val source = FakePackageCatalog(
            listOf(entry("com.vendor.radio", "Radio", isSystem = true), entry("com.user.app", "Notes")),
        )
        val list = catalog(source).visible()
        assertEquals(listOf("Notes", "Radio"), list.map { it.label })
        assertTrue(list.first { it.label == "Radio" }.isSystem)
    }

    @Test
    fun req_core_030_disabledAppIsNotVisibleButResolvable() {
        val source = FakePackageCatalog(listOf(entry("a", "Alpha", enabled = false), entry("b", "Beta")))
        val apps = catalog(source)
        assertEquals(listOf("Beta"), apps.labels())
        assertNotNull(apps.find("a", "a.Main"))
    }

    @Test
    fun req_core_030_refreshReplacesContent() {
        val source = FakePackageCatalog(listOf(entry("a", "Alpha")))
        val apps = catalog(source)
        source.entries = listOf(entry("b", "Beta"))
        apps.refresh()
        assertEquals(listOf("Beta"), apps.labels())
    }
}

/** REQ-CORE-030: incremental updates from package events. */
class AppCatalogEventsTest {
    @Test
    fun req_core_030_addedInsertsInSortedPosition() {
        val source = FakePackageCatalog(listOf(entry("a", "Alpha"), entry("c", "Gamma")))
        val apps = catalog(source)
        apps.start()
        source.emit(PackageEvent.Added("b", listOf(entry("b", "Beta"))))
        assertEquals(listOf("Alpha", "Beta", "Gamma"), apps.labels())
    }

    @Test
    fun req_core_030_removedDropsEveryActivityOfThePackage() {
        val source = FakePackageCatalog(
            listOf(entry("a", "Alpha"), entry("a", "Alpha Two", activity = "a.Two"), entry("b", "Beta")),
        )
        val apps = catalog(source)
        apps.start()
        source.emit(PackageEvent.Removed("a"))
        assertEquals(listOf("Beta"), apps.labels())
        assertNull(apps.find("a", "a.Main"))
    }

    @Test
    fun req_core_030_changedReplacesLabelAndDropsGoneActivities() {
        val source = FakePackageCatalog(
            listOf(entry("a", "Alpha"), entry("a", "Old Two", activity = "a.Two"), entry("b", "Beta")),
        )
        val apps = catalog(source)
        apps.apply(PackageEvent.Changed("a", listOf(entry("a", "Zulu"))))
        assertEquals(listOf("Beta", "Zulu"), apps.labels())
        assertNull(apps.find("a", "a.Two"))
    }

    @Test
    fun req_core_030_changedWithNoEntriesRemovesThePackage() {
        val source = FakePackageCatalog(listOf(entry("a", "Alpha")))
        val apps = catalog(source)
        apps.apply(PackageEvent.Changed("a", emptyList()))
        assertTrue(apps.visible().isEmpty())
    }

    @Test
    fun req_core_030_changedWithDisabledEntryHidesAndEnabledEntryRestores() {
        val source = FakePackageCatalog(listOf(entry("a", "Alpha"), entry("b", "Beta")))
        val apps = catalog(source)
        apps.apply(PackageEvent.Changed("a", listOf(entry("a", "Alpha", enabled = false))))
        assertEquals(listOf("Beta"), apps.labels())
        assertFalse(apps.find("a", "a.Main")!!.enabled)
        apps.apply(PackageEvent.Changed("a", listOf(entry("a", "Alpha"))))
        assertEquals(listOf("Alpha", "Beta"), apps.labels())
    }

    @Test
    fun req_core_030_oneDisabledActivityDoesNotDisableTheOther() {
        val source = FakePackageCatalog(listOf(entry("a", "One"), entry("a", "Two", activity = "a.Two")))
        val apps = catalog(source)
        apps.apply(
            PackageEvent.Changed("a", listOf(entry("a", "One", enabled = false), entry("a", "Two", activity = "a.Two"))),
        )
        assertEquals(listOf("Two"), apps.labels())
    }

    @Test
    fun req_core_030_eventDuringRefreshIsNotOverwrittenByStaleSnapshot() {
        val stale = listOf(entry("a", "Alpha"))
        var calls = 0
        lateinit var apps: AppCatalog
        val source = object : PackageCatalog {
            override fun queryLauncherEntries(): List<PackageEntry> {
                calls++
                if (calls == 1) {
                    apps.apply(PackageEvent.Removed("a"))
                    return stale
                }
                return emptyList()
            }

            override fun register(listener: (PackageEvent) -> Unit) = AutoCloseable { }
        }
        apps = AppCatalog(source, Locale.ENGLISH)
        apps.refresh()
        assertEquals(2, calls)
        assertTrue(apps.visible().isEmpty())
    }

    @Test
    fun req_core_030_addedIgnoresEntriesOfOtherPackages() {
        val source = FakePackageCatalog()
        val apps = catalog(source)
        apps.apply(PackageEvent.Added("a", listOf(entry("a", "Alpha"), entry("x", "Intruder"))))
        assertEquals(listOf("Alpha"), apps.labels())
    }

    @Test
    fun req_core_030_eventsForUnknownPackagesAreHarmless() {
        val source = FakePackageCatalog(listOf(entry("a", "Alpha")))
        val apps = catalog(source)
        apps.apply(PackageEvent.Removed("zzz"))
        assertEquals(listOf("Alpha"), apps.labels())
    }

    @Test
    fun req_core_030_startRegistersOnceAndStopCloses() {
        val source = FakePackageCatalog()
        val apps = catalog(source)
        apps.start()
        apps.start()
        assertEquals(1, source.registrations)
        apps.stop()
        assertEquals(1, source.closed)
        apps.stop()
        assertEquals(1, source.closed)
        apps.start()
        assertEquals(2, source.registrations)
    }
}

/** REQ-CORE-032: hidden set. */
class AppCatalogHiddenTest {
    @Test
    fun req_core_032_hideRemovesFromVisibleAndListsAsHidden() {
        val source = FakePackageCatalog(listOf(entry("a", "Alpha"), entry("b", "Beta")))
        val apps = catalog(source)
        assertTrue(apps.hide("a"))
        assertEquals(listOf("Beta"), apps.labels())
        assertEquals(listOf("Alpha"), apps.hiddenApps().map { it.label })
        assertEquals(setOf("a"), apps.hiddenPackages())
        assertTrue(apps.isHidden("a"))
    }

    @Test
    fun req_core_032_unhideBringsTheAppBack() {
        val source = FakePackageCatalog(listOf(entry("a", "Alpha"), entry("b", "Beta")))
        val apps = catalog(source)
        apps.hide("a")
        assertTrue(apps.unhide("a"))
        assertEquals(listOf("Alpha", "Beta"), apps.labels())
        assertTrue(apps.hiddenApps().isEmpty())
        assertTrue(apps.hiddenPackages().isEmpty())
    }

    @Test
    fun req_core_032_hideAndUnhideReportNoChange() {
        val apps = catalog(FakePackageCatalog(listOf(entry("a", "Alpha"))))
        assertFalse(apps.unhide("a"))
        assertTrue(apps.hide("a"))
        assertFalse(apps.hide("a"))
    }

    @Test
    fun req_core_032_hiddenAppStaysResolvableForHomeSlots() {
        val source = FakePackageCatalog(
            listOf(entry("a", "Alpha"), entry("a", "Alpha Two", activity = "a.Two")),
        )
        val apps = catalog(source)
        apps.hide("a")
        assertTrue(apps.visible().isEmpty())
        assertEquals("Alpha", apps.find("a", "a.Main")!!.label)
        assertEquals(listOf("Alpha", "Alpha Two"), apps.entriesOf("a").map { it.label })
    }

    @Test
    fun req_core_032_hidingAppliesToEveryActivityOfThePackage() {
        val source = FakePackageCatalog(
            listOf(entry("a", "Alpha"), entry("a", "Alpha Two", activity = "a.Two"), entry("b", "Beta")),
        )
        val apps = catalog(source)
        apps.hide("a")
        assertEquals(listOf("Beta"), apps.labels())
    }

    @Test
    fun req_core_032_initialHiddenSetIsHonoured() {
        val source = FakePackageCatalog(listOf(entry("a", "Alpha"), entry("b", "Beta")))
        val apps = catalog(source, hidden = setOf("b"))
        assertEquals(listOf("Alpha"), apps.labels())
        assertEquals(setOf("b"), apps.hiddenPackages())
    }

    @Test
    fun req_core_032_hiddenStateSurvivesUpdateAndReinstall() {
        val source = FakePackageCatalog(listOf(entry("a", "Alpha")))
        val apps = catalog(source)
        apps.hide("a")
        apps.apply(PackageEvent.Changed("a", listOf(entry("a", "Alpha 2"))))
        assertTrue(apps.visible().isEmpty())
        apps.apply(PackageEvent.Removed("a"))
        assertTrue(apps.hiddenApps().isEmpty())
        assertEquals(setOf("a"), apps.hiddenPackages())
        apps.apply(PackageEvent.Added("a", listOf(entry("a", "Alpha"))))
        assertTrue(apps.visible().isEmpty())
        assertEquals(1, apps.hiddenApps().size)
    }

    @Test
    fun req_core_032_hiddenPackagesReturnsACopy() {
        val apps = catalog(FakePackageCatalog(listOf(entry("a", "Alpha"))))
        val snapshot = apps.hiddenPackages()
        apps.hide("a")
        assertTrue(snapshot.isEmpty())
    }
}
