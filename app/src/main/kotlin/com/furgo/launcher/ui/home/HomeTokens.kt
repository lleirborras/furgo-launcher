package com.furgo.launcher.ui.home

import android.graphics.Color

/** Design tokens used by Home (docs/specs/design/tokens.md): night colours, Solid glass level, sizes in dp and sp. */
object HomeTokens {
    val BG = Color.parseColor("#000000")
    val SURFACE_1 = Color.parseColor("#161616")
    val SURFACE_2 = Color.parseColor("#242424")
    val SURFACE_PRESSED = Color.parseColor("#333333")
    val TEXT_PRIMARY = Color.parseColor("#F5F5F5")
    val TEXT_SECONDARY = Color.parseColor("#B8B8B8")
    val TEXT_TERTIARY = Color.parseColor("#8F8F8F")
    val ACCENT = Color.parseColor("#4DA3FF")

    const val RADIUS_2_DP = 16

    const val TARGET_DP = 80
    const val MIN_TARGET_DP = 76
    const val GAP_DP = 24
    const val DOCK_ITEM_WIDE_DP = 160
    const val ICON_DP = 64

    const val TYPE_DISPLAY_SP = 48f
    const val TYPE_HEADLINE_SP = 32f
    const val TYPE_BODY_SP = 24f
}
