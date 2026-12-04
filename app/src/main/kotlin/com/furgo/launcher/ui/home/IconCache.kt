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
import java.util.concurrent.RejectedExecutionException

/** App icons decoded off the main thread at display size into a bounded cache (tokens.md: decode at display size only). */
class IconCache(private val context: Context, private val sizePx: Int) {
    private val cache = LruCache<String, Bitmap>(MAX_ICONS)
    private val main = Handler(Looper.getMainLooper())
    private val loader: ExecutorService = Executors.newSingleThreadExecutor()
    private val placeholder = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(HomeTokens.SURFACE_PRESSED)
    }
    private val binder = IconBinder<Bitmap>(
        lookup = { cache.get(it) },
        store = { key, bitmap -> cache.put(key, bitmap) },
        decode = ::decode,
        execute = { work ->
            try {
                loader.execute(work)
            } catch (_: RejectedExecutionException) {
                // Shut down with the activity; the placeholder stays.
            }
        },
        postMain = { main.post(it) },
    )

    /** Shows the cached icon now, or a neutral placeholder until the background decode finishes. */
    fun bind(view: ImageView, packageName: String, activity: String) {
        binder.bind(ViewTarget(view), "$packageName/$activity")
    }

    fun shutdown() = loader.shutdownNow()

    private fun decode(key: String): Bitmap? {
        val packageName = key.substringBefore('/')
        val activity = key.substringAfter('/')
        val drawable: Drawable = HomePlatform.icon(context, packageName, activity) ?: return null
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(Canvas(bitmap))
        return bitmap
    }

    private inner class ViewTarget(private val view: ImageView) : IconTarget<Bitmap> {
        // The tag lives on the view, so a view rebound to another key is not updated by an older decode.
        override var key: String?
            get() = view.tag as? String
            set(value) {
                view.tag = value
            }

        override fun showPlaceholder() = view.setImageDrawable(placeholder.constantState?.newDrawable() ?: placeholder)

        override fun show(icon: Bitmap) = view.setImageDrawable(BitmapDrawable(context.resources, icon))
    }

    private companion object {
        const val MAX_ICONS = 64
    }
}
