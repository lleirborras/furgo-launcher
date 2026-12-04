package com.furgo.launcher.platform.home

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import com.furgo.launcher.core.state.geometry.DpSize

/** Android calls behind Home, kept out of the view code. */
object HomePlatform {
    /** Real window size in dp, from window metrics (API 30+) or the display (older). */
    @Suppress("DEPRECATION")
    fun windowSizeDp(activity: Activity): DpSize {
        val density = activity.resources.displayMetrics.density
        val widthPx: Int
        val heightPx: Int
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = activity.windowManager.currentWindowMetrics.bounds
            widthPx = bounds.width()
            heightPx = bounds.height()
        } else {
            val m = DisplayMetrics()
            activity.windowManager.defaultDisplay.getRealMetrics(m)
            widthPx = m.widthPixels
            heightPx = m.heightPixels
        }
        return DpSize(Math.round(widthPx / density), Math.round(heightPx / density))
    }

    @Suppress("DEPRECATION")
    fun enterImmersive(activity: Activity) {
        val window = activity.window
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
    }

    fun is24Hour(context: Context): Boolean = android.text.format.DateFormat.is24HourFormat(context)

    fun isMuted(context: Context): Boolean = audio(context).isStreamMute(AudioManager.STREAM_MUSIC)

    fun toggleMute(context: Context) {
        audio(context).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0)
    }

    fun launchPackage(context: Context, packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
        start(context, intent)
    }

    fun launchActivity(context: Context, packageName: String, activity: String) {
        start(
            context,
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(ComponentName(packageName, activity)),
        )
    }

    /** Opens the system Settings app: the first system activity for ACTION_SETTINGS, addressed by component (never the resolver). */
    fun openSettings(context: Context) {
        val intent = Intent(Settings.ACTION_SETTINGS)
        val flags = PackageManager.MATCH_SYSTEM_ONLY or PackageManager.MATCH_DEFAULT_ONLY
        val info = try {
            context.packageManager.queryIntentActivities(intent, flags).firstOrNull()?.activityInfo
        } catch (_: RuntimeException) {
            null
        } ?: return
        start(context, intent.setComponent(ComponentName(info.packageName, info.name)))
    }

    /** Calls [onChange] on volume or mute changes until the returned handle is closed. */
    fun observeAudio(context: Context, onChange: () -> Unit): AutoCloseable {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = onChange()
        }
        val filter = IntentFilter().apply {
            addAction(VOLUME_CHANGED_ACTION)
            addAction(STREAM_MUTE_CHANGED_ACTION)
        }
        // Before API 33 safety rests on both actions being protected broadcasts and the handler ignoring the intent.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        return AutoCloseable { context.unregisterReceiver(receiver) }
    }

    private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
    private const val STREAM_MUTE_CHANGED_ACTION = "android.media.STREAM_MUTE_CHANGED_ACTION"

    fun icon(context: Context, packageName: String, activity: String) =
        try {
            context.packageManager.getActivityIcon(ComponentName(packageName, activity))
        } catch (_: Exception) {
            null
        }

    private fun audio(context: Context) = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private fun start(context: Context, intent: Intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            // The target is gone or disabled; nothing to launch.
        } catch (_: SecurityException) {
            // The target is not exported to us.
        }
    }
}
