package com.furgo.launcher.core.state.apps

import java.text.Collator
import java.util.Locale

/**
 * The apps the driver can start (REQ-CORE-030) and the hidden set (REQ-CORE-032).
 *
 * [visible] is sorted by label with the collator of [locale] and leaves out hidden and disabled apps.
 * [find] and [entriesOf] still return hidden apps, so a home slot keeps working after the app is hidden.
 * The hidden set is kept by package name, so it survives an uninstall and a reinstall. The owner of the
 * persisted state passes it back as [initialHidden] and reads [hiddenPackages] after each change.
 * A locale change needs a new instance.
 *
 * Call [start] before [refresh], so that no event is missed between the query and the registration.
 */
class AppCatalog(
    private val source: PackageCatalog,
    locale: Locale,
    initialHidden: Set<String> = emptySet(),
) {
    private val collator: Collator = Collator.getInstance(locale)
    private val lock = Any()
    private val byKey = HashMap<String, PackageEntry>()
    private val hidden = LinkedHashSet(initialHidden)
    private var registration: AutoCloseable? = null
    private var generation = 0L

    /**
     * Replaces the content with a fresh query. Call off the main thread. When an event arrives during the
     * query, the snapshot may be stale, so the query runs again, at most [MAX_ATTEMPTS] times. The last
     * snapshot is committed whatever happens; later events correct it.
     */
    fun refresh() {
        var attempt = 0
        while (true) {
            attempt++
            val before = synchronized(lock) { generation }
            val entries = source.queryLauncherEntries()
            val done = synchronized(lock) {
                if (generation != before && attempt < MAX_ATTEMPTS) return@synchronized false
                byKey.clear()
                entries.forEach { byKey[keyOf(it)] = it }
                true
            }
            if (done) return
        }
    }

    /** Starts applying package events. Calling it twice keeps the first registration. */
    fun start() {
        synchronized(lock) {
            if (registration == null) registration = source.register(::apply)
        }
    }

    fun stop() {
        val handle = synchronized(lock) { registration.also { registration = null } }
        handle?.close()
    }

    fun apply(event: PackageEvent) {
        synchronized(lock) {
            generation++
            when (event) {
                is PackageEvent.Added -> replace(event.packageName, event.entries)
                is PackageEvent.Changed -> replace(event.packageName, event.entries)
                is PackageEvent.Removed -> removePackage(event.packageName)
            }
        }
    }

    /** Enabled apps that are not hidden, sorted by label. */
    fun visible(): List<PackageEntry> = synchronized(lock) {
        sorted(byKey.values.filter { it.enabled && it.packageName !in hidden })
    }

    /** Hidden apps that are still installed and enabled, sorted by label. */
    fun hiddenApps(): List<PackageEntry> = synchronized(lock) {
        sorted(byKey.values.filter { it.enabled && it.packageName in hidden })
    }

    fun hiddenPackages(): Set<String> = synchronized(lock) { LinkedHashSet(hidden) }

    /** Returns false when the package was already hidden. */
    fun hide(packageName: String): Boolean = synchronized(lock) { hidden.add(packageName) }

    /** Returns false when the package was not hidden. */
    fun unhide(packageName: String): Boolean = synchronized(lock) { hidden.remove(packageName) }

    fun isHidden(packageName: String): Boolean = synchronized(lock) { packageName in hidden }

    /** Resolves one launcher activity whether hidden or not. Null when it is not installed. */
    fun find(packageName: String, activity: String): PackageEntry? = synchronized(lock) {
        byKey["$packageName/$activity"]
    }

    /** Every launcher activity of the package whether hidden or not, sorted by label. */
    fun entriesOf(packageName: String): List<PackageEntry> = synchronized(lock) {
        sorted(byKey.values.filter { it.packageName == packageName })
    }

    // A Collator is not thread safe: callers hold [lock].
    private fun sorted(entries: List<PackageEntry>): List<PackageEntry> =
        entries.sortedWith(
            Comparator<PackageEntry> { a, b -> collator.compare(a.label, b.label) }
                .thenBy { it.packageName }
                .thenBy { it.activity },
        )

    private fun keyOf(entry: PackageEntry) = "${entry.packageName}/${entry.activity}"

    private fun removePackage(packageName: String) {
        byKey.values.removeAll { it.packageName == packageName }
    }

    private fun replace(packageName: String, entries: List<PackageEntry>) {
        removePackage(packageName)
        entries.filter { it.packageName == packageName }.forEach { byKey[keyOf(it)] = it }
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
    }
}
