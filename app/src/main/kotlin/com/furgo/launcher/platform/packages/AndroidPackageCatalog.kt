package com.furgo.launcher.platform.packages

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import com.furgo.launcher.core.state.apps.PackageCatalog
import com.furgo.launcher.core.state.apps.PackageEntry
import com.furgo.launcher.core.state.apps.PackageEvent
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Package manager backed [PackageCatalog]. Needs the `MAIN`/`LAUNCHER` `<queries>` entry of the manifest for
 * package visibility. Disabled apps are included with `enabled = false`.
 */
class AndroidPackageCatalog(context: Context) : PackageCatalog {
    private val appContext = context.applicationContext
    private val pm: PackageManager = appContext.packageManager

    override fun queryLauncherEntries(): List<PackageEntry> = query(packageName = null)

    override fun register(listener: (PackageEvent) -> Unit): AutoCloseable {
        val closed = AtomicBoolean(false)
        val thread = HandlerThread("package-events").also { it.start() }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (closed.get()) return
                val pkg = intent.data?.schemeSpecificPart ?: return
                val replacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                when (intent.action) {
                    Intent.ACTION_PACKAGE_ADDED ->
                        if (!replacing) listener(PackageEvent.Added(pkg, query(pkg)))
                    Intent.ACTION_PACKAGE_REMOVED ->
                        if (!replacing) listener(PackageEvent.Removed(pkg))
                    Intent.ACTION_PACKAGE_REPLACED, Intent.ACTION_PACKAGE_CHANGED ->
                        listener(PackageEvent.Changed(pkg, query(pkg)))
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        try {
            val handler = Handler(thread.looper)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(receiver, filter, null, handler, Context.RECEIVER_NOT_EXPORTED)
            } else {
                appContext.registerReceiver(receiver, filter, null, handler)
            }
        } catch (e: RuntimeException) {
            thread.quitSafely()
            throw e
        }
        return AutoCloseable {
            if (closed.compareAndSet(false, true)) {
                appContext.unregisterReceiver(receiver)
                thread.quitSafely()
            }
        }
    }

    private fun query(packageName: String?): List<PackageEntry> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        if (packageName != null) intent.setPackage(packageName)
        return resolve(intent).mapNotNull { toEntry(it) }
    }

    private fun resolve(intent: Intent): List<ResolveInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(FLAGS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, FLAGS)
        }

    private fun toEntry(info: ResolveInfo): PackageEntry? {
        val activity = info.activityInfo ?: return null
        val app = activity.applicationInfo
        return PackageEntry(
            packageName = activity.packageName,
            activity = activity.name,
            label = info.loadLabel(pm).toString(),
            isSystem = app.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0,
            enabled = app.enabled && componentEnabled(activity),
        )
    }

    // ComponentInfo.enabled is the manifest value; the runtime state, such as a disabled launcher alias, is in the package manager.
    private fun componentEnabled(activity: ActivityInfo): Boolean =
        componentEnabled(activity.enabled) {
            pm.getComponentEnabledSetting(ComponentName(activity.packageName, activity.name))
        }

    private companion object {
        const val FLAGS = PackageManager.MATCH_DISABLED_COMPONENTS
    }
}

/**
 * Maps a runtime component setting to enabled. A setting that cannot be read (the package vanished between the
 * query and the call, or the binder died) counts as disabled, so the package-events thread never crashes.
 */
internal fun componentEnabled(manifestEnabled: Boolean, setting: () -> Int): Boolean =
    try {
        when (setting()) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> manifestEnabled
            else -> false
        }
    } catch (_: RuntimeException) {
        false
    }
