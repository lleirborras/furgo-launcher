package com.furgo.launcher.core.state.format

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

enum class HourCycle { H12, H24 }

/** Hours and minutes only: REQ-UX-223 forbids seconds on home, so no seconds value exists here. */
data class ClockText(val time: String, val date: String)

/**
 * Formats the home clock and date. [systemHourCycle] is the platform 12 or 24 hour setting;
 * [launcherOverride], when set, wins over it. Date order comes from [locale].
 *
 * Known limit: the time patterns "HH:mm" and "h:mm a" are fixed, so the locale time separator and the
 * AM/PM position are not applied (ko, zh and ja put the marker first). The AM/PM marker text follows [locale], but digits are always Latin
 * (DecimalStyle.STANDARD), so locale digits such as ar-EG are not applied to the time or the date.
 */
class ClockFormat(
    private val locale: Locale,
    private val systemHourCycle: HourCycle,
    private val launcherOverride: HourCycle? = null,
) {
    val hourCycle: HourCycle get() = launcherOverride ?: systemHourCycle

    fun format(wallMillis: Long, zone: ZoneId): ClockText {
        val moment = Instant.ofEpochMilli(wallMillis).atZone(zone)
        val timePattern = if (hourCycle == HourCycle.H24) "HH:mm" else "h:mm a"
        return ClockText(
            time = DateTimeFormatter.ofPattern(timePattern, locale).format(moment),
            date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(moment),
        )
    }
}
