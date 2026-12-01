package com.furgo.launcher.core.state.apps

/** One launcher activity of an installed app. A package with several launcher activities yields several entries. */
data class PackageEntry(
    val packageName: String,
    val activity: String,
    val label: String,
    val isSystem: Boolean,
    val enabled: Boolean,
)

/**
 * A change to the installed apps. [entries] always hold the complete launcher activities of the one package.
 * Enabling or disabling an app or one of its activities is a [Changed] event whose entries carry the new
 * `enabled` flags.
 */
sealed interface PackageEvent {
    data class Added(val packageName: String, val entries: List<PackageEntry>) : PackageEvent
    data class Removed(val packageName: String) : PackageEvent
    data class Changed(val packageName: String, val entries: List<PackageEntry>) : PackageEvent
}

/**
 * Source of launchable apps (production: the package manager). Both calls may block on binder I/O, so callers
 * run them off the main thread.
 */
interface PackageCatalog {
    /** Every launcher activity, system and vendor apps included, in no particular order. */
    fun queryLauncherEntries(): List<PackageEntry>

    /** Delivers events on a thread owned by the source until the returned handle is closed. */
    fun register(listener: (PackageEvent) -> Unit): AutoCloseable
}
