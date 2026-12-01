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
 */
class AppCatalog(
    private val source: PackageCatalog,
    locale: () -> Locale,
    initialHidden: Set<String> = emptySet(),
) {
    private val collator: Collator = Collator.getInstance(locale())
    private val lock = Any()
    private val byKey = HashMap<String, PackageEntry>()
    private val hidden = LinkedHashSet(initialHidden)
    private var registration: AutoCloseable? = null

    /** Replaces the content with a fresh query. Call off the main thread. */
    fun refresh() {
        val entries = source.queryLauncherEntries()
        synchronized(lock) {
            byKey.clear()
            entries.forEach { byKey[keyOf(it)] = it }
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
            when (event) {
                is PackageEvent.Added -> replace(event.packageName, event.entries)
                is PackageEvent.Changed -> replace(event.packageName, event.entries)
                is PackageEvent.Removed -> removePackage(event.packageName)
                is PackageEvent.Enabled -> setEnabled(event.packageName, true)
                is PackageEvent.Disabled -> setEnabled(event.packageName, false)
            }
        }
    }

    /** Enabled apps that are not hidden, sorted by label. */
    fun visible(): List<PackageEntry> = synchronized(lock) {
        byKey.values.filter { it.enabled && it.packageName !in hidden }
    }.sortedWith(order())

    /** Hidden apps that are still installed and enabled, sorted by label. */
    fun hiddenApps(): List<PackageEntry> = synchronized(lock) {
        byKey.values.filter { it.enabled && it.packageName in hidden }
    }.sortedWith(order())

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
        byKey.values.filter { it.packageName == packageName }
    }.sortedWith(order())

    private fun order(): Comparator<PackageEntry> =
        Comparator<PackageEntry> { a, b -> collator.compare(a.label, b.label) }
            .thenBy { it.packageName }
            .thenBy { it.activity }

    private fun keyOf(entry: PackageEntry) = "${entry.packageName}/${entry.activity}"

    private fun removePackage(packageName: String) {
        byKey.values.removeAll { it.packageName == packageName }
    }

    private fun replace(packageName: String, entries: List<PackageEntry>) {
        removePackage(packageName)
        entries.filter { it.packageName == packageName }.forEach { byKey[keyOf(it)] = it }
    }

    private fun setEnabled(packageName: String, enabled: Boolean) {
        val updated = byKey.values.filter { it.packageName == packageName }.map { it.copy(enabled = enabled) }
        updated.forEach { byKey[keyOf(it)] = it }
    }
}
