package com.furgo.launcher.ui.home

/** Delay until the next full minute so the strip clock changes exactly when the minute does. */
object ClockTicks {
    private const val MINUTE_MS = 60_000L

    fun millisToNextMinute(wallMillis: Long): Long = MINUTE_MS - Math.floorMod(wallMillis, MINUTE_MS)
}
