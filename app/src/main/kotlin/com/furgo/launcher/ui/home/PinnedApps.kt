package com.furgo.launcher.ui.home

import com.furgo.launcher.core.state.apps.PackageEntry

/** Provisional v0 pinning: the first installed launchable apps by label, one per package, never the launcher itself. */
object PinnedApps {
    fun firstN(sortedEntries: List<PackageEntry>, count: Int, ownPackage: String): List<String> =
        sortedEntries.asSequence()
            .map { it.packageName }
            .filter { it != ownPackage }
            .distinct()
            .take(count.coerceAtLeast(0))
            .toList()
}
