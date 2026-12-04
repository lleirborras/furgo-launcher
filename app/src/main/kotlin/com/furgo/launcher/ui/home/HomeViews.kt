package com.furgo.launcher.ui.home

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.furgo.launcher.core.state.geometry.DpRect

/** Small view factory for Home: flat Solid panels and Tier D buttons from [HomeTokens]. */
class HomeViews(private val context: Context) {
    private val density = context.resources.displayMetrics.density

    fun px(dp: Int): Int = Math.round(dp * density)

    fun place(view: View, rect: DpRect, parent: FrameLayout) {
        parent.addView(view, FrameLayout.LayoutParams(px(rect.width), px(rect.height)).apply {
            leftMargin = px(rect.left)
            topMargin = px(rect.top)
        })
    }

    fun place(view: View, x: Int, y: Int, width: Int, height: Int, parent: FrameLayout) {
        parent.addView(view, FrameLayout.LayoutParams(px(width), px(height)).apply {
            leftMargin = px(x)
            topMargin = px(y)
        })
    }

    private fun fill(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = px(HomeTokens.RADIUS_2_DP).toFloat()
    }

    fun panelBackground(): Drawable = fill(HomeTokens.SURFACE_1)

    fun pressable(color: Int): Drawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), fill(HomeTokens.SURFACE_PRESSED))
        addState(intArrayOf(), fill(color))
    }

    fun text(value: CharSequence, sp: Float, color: Int, gravity: Int = Gravity.CENTER): TextView =
        TextView(context).apply {
            text = value
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(color)
            this.gravity = gravity
            includeFontPadding = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

    fun panel(): FrameLayout = FrameLayout(context).apply { background = panelBackground() }

    /** Text button; pressed state is set by the background selector in the first frame. */
    fun button(label: CharSequence, description: CharSequence, sp: Float, onClick: () -> Unit): TextView =
        text(label, sp, HomeTokens.TEXT_PRIMARY).apply {
            contentDescription = description
            background = pressable(HomeTokens.SURFACE_2)
            isClickable = true
            isFocusable = true
            minimumWidth = px(HomeTokens.MIN_TARGET_DP)
            minimumHeight = px(HomeTokens.MIN_TARGET_DP)
            setOnClickListener { onClick() }
        }

    fun iconButton(icon: Drawable?, description: CharSequence, onClick: () -> Unit): FrameLayout =
        FrameLayout(context).apply {
            contentDescription = description
            background = pressable(HomeTokens.SURFACE_2)
            isClickable = true
            isFocusable = true
            addView(
                ImageView(context).apply { setImageDrawable(icon) },
                FrameLayout.LayoutParams(px(HomeTokens.ICON_DP), px(HomeTokens.ICON_DP), Gravity.CENTER),
            )
            setOnClickListener { onClick() }
        }

    /** Drawer tile: icon over a one-line label; a tap launches. */
    fun tile(icon: Drawable?, label: String, onClick: () -> Unit): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            contentDescription = label
            background = pressable(HomeTokens.SURFACE_2)
            isClickable = true
            isFocusable = true
            addView(
                ImageView(context).apply { setImageDrawable(icon) },
                LinearLayout.LayoutParams(px(HomeTokens.ICON_DP), px(HomeTokens.ICON_DP)),
            )
            addView(
                text(label, HomeTokens.TYPE_BODY_SP, HomeTokens.TEXT_SECONDARY),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(DRAWER_LABEL_DP)),
            )
            setOnClickListener { onClick() }
        }

    companion object {
        const val DRAWER_LABEL_DP = 32
        const val TILE_WIDTH_DP = 144
        const val TILE_HEIGHT_DP = 104
    }
}
