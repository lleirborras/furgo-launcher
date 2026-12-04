package com.furgo.launcher.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import com.furgo.launcher.platform.home.HomePlatform
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** App icons decoded off the main thread at display size into a bounded cache (tokens.md: decode at display size only). */
class IconCache(private val context: Context, private val sizePx: Int) {
    private val cache = LruCache<String, Bitmap>(MAX_ICONS)
    private val main = Handler(Looper.getMainLooper())
    private val inFlight = HashSet<String>()
    private val loader: ExecutorService = Executors.newSingleThreadExecutor()
    private val placeholder = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(HomeTokens.SURFACE_PRESSED)
    }

    /** Shows the cached icon now, or a neutral placeholder until the background decode finishes. */
    fun bind(view: ImageView, packageName: String, activity: String) {
        val key = "$packageName/$activity"
        view.tag = key
        val hit = cache.get(key)
        if (hit != null) {
            view.setImageDrawable(BitmapDrawable(context.resources, hit))
            return
        }
        view.setImageDrawable(placeholder.constantState?.newDrawable() ?: placeholder)
        if (loader.isShutdown || !inFlight.add(key)) return
        loader.execute {
            // A malformed vendor icon must never crash the launcher: keep the placeholder on any failure.
            val bitmap = runCatching { decode(packageName, activity) }.getOrNull()
            main.post {
                inFlight.remove(key)
                if (bitmap != null) {
                    cache.put(key, bitmap)
                    if (view.tag == key) view.setImageDrawable(BitmapDrawable(context.resources, bitmap))
                }
            }
        }
    }

    fun shutdown() = loader.shutdownNow()

    private fun decode(packageName: String, activity: String): Bitmap? {
        val drawable: Drawable = HomePlatform.icon(context, packageName, activity) ?: return null
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(Canvas(bitmap))
        return bitmap
    }

    private companion object {
        const val MAX_ICONS = 64
    }
}
