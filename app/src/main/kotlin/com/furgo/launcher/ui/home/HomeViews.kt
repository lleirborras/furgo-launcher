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

/**
 * Small view factory for Home: flat Solid panels and Tier D buttons from [HomeTokens].
 * Positions are absolute left/top in the left-hand-drive coordinates of the layout template; a mirrored
 * placement (right-hand drive, RTL) comes from the template's own placements, not from view start/end.
 */
class HomeViews(private val context: Context) {
    private val density = context.resources.displayMetrics.density

    fun px(dp: Int): Int = Math.round(dp * density)

    fun place(view: View, rect: DpRect, parent: FrameLayout) = place(view, rect.left, rect.top, rect.width, rect.height, parent)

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

    private fun pressable(color: Int): Drawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), fill(HomeTokens.SURFACE_PRESSED))
        addState(intArrayOf(), fill(color))
    }

    fun text(value: CharSequence, sp: Float, color: Int, gravity: Int = Gravity.CENTER, lines: Int = 1): TextView =
        TextView(context).apply {
            text = value
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(color)
            this.gravity = gravity
            includeFontPadding = false
            maxLines = lines
            ellipsize = TextUtils.TruncateAt.END
        }

    /** Non-interactive panel on [color]. */
    fun panel(color: Int): FrameLayout = FrameLayout(context).apply { background = fill(color) }

    private fun makeTarget(view: View, description: CharSequence, color: Int, onClick: () -> Unit) {
        view.contentDescription = description
        view.background = pressable(color)
        view.isClickable = true
        view.isFocusable = true
        view.minimumWidth = px(HomeTokens.MIN_TARGET_DP)
        view.minimumHeight = px(HomeTokens.MIN_TARGET_DP)
        view.setOnClickListener { onClick() }
    }

    /** Text button on [color]; the label and the accessible name are set together. */
    fun button(label: CharSequence, sp: Float, color: Int, lines: Int = 1, onClick: () -> Unit): TextView =
        text(label, sp, HomeTokens.TEXT_PRIMARY, lines = lines).also { makeTarget(it, label, color, onClick) }

    fun setLabel(button: TextView, label: CharSequence) {
        button.text = label
        button.contentDescription = label
    }

    /** Icon button; [icon] is bound by the caller (placeholder first, real icon when decoded). */
    fun iconButton(description: CharSequence, onClick: () -> Unit): Pair<FrameLayout, ImageView> {
        val image = ImageView(context)
        val frame = FrameLayout(context).apply {
            addView(image, FrameLayout.LayoutParams(px(HomeTokens.ICON_DP), px(HomeTokens.ICON_DP), Gravity.CENTER))
        }
        makeTarget(frame, description, HomeTokens.SURFACE_2, onClick)
        return frame to image
    }

    /** Drawer tile (surface.1 on the surface.2 panel): icon over a one-line label; a tap launches. */
    fun tile(label: String, onClick: () -> Unit): Pair<LinearLayout, ImageView> {
        val image = ImageView(context)
        val tile = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(image, LinearLayout.LayoutParams(px(HomeTokens.ICON_DP), px(HomeTokens.ICON_DP)))
            addView(
                text(label, HomeTokens.TYPE_BODY_SP, HomeTokens.TEXT_SECONDARY),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(LABEL_DP)),
            )
        }
        makeTarget(tile, label, HomeTokens.SURFACE_1, onClick)
        return tile to image
    }

    private companion object {
        const val LABEL_DP = 32
    }
}
