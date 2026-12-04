package com.furgo.launcher.platform.home

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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

    fun openSettings(context: Context) = start(context, Intent(Settings.ACTION_SETTINGS))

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
