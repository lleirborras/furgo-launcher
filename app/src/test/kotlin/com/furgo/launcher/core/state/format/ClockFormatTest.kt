package com.furgo.launcher.core.state.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

class ClockFormatTest {
    private val enUs = Locale.forLanguageTag("en-US")
    private val ruRu = Locale.forLanguageTag("ru-RU")

    private fun millis(hour: Int, minute: Int, second: Int = 0): Long =
        LocalDateTime.of(2026, 12, 1, hour, minute, second).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun time(locale: Locale, system: HourCycle, hour: Int, minute: Int, override: HourCycle? = null) =
        ClockFormat(locale, system, override).format(millis(hour, minute), ZoneOffset.UTC).time

    @Test
    fun enUs24Hour() {
        assertEquals("00:05", time(enUs, HourCycle.H24, 0, 5))
        assertEquals("12:00", time(enUs, HourCycle.H24, 12, 0))
        assertEquals("23:59", time(enUs, HourCycle.H24, 23, 59))
    }

    @Test
    fun enUs12Hour() {
        assertEquals("12:05 AM", time(enUs, HourCycle.H12, 0, 5))
        assertEquals("12:00 PM", time(enUs, HourCycle.H12, 12, 0))
        assertEquals("11:59 PM", time(enUs, HourCycle.H12, 23, 59))
    }

    @Test
    fun ruRu24Hour() {
        assertEquals("00:05", time(ruRu, HourCycle.H24, 0, 5))
        assertEquals("12:00", time(ruRu, HourCycle.H24, 12, 0))
        assertEquals("23:59", time(ruRu, HourCycle.H24, 23, 59))
    }

    @Test
    fun ruRu12Hour() {
        assertEquals("12:05 AM", time(ruRu, HourCycle.H12, 0, 5))
        assertEquals("12:00 PM", time(ruRu, HourCycle.H12, 12, 0))
        assertEquals("11:59 PM", time(ruRu, HourCycle.H12, 23, 59))
    }

    @Test
    fun launcherOverrideBeatsSystemSetting() {
        assertEquals("11:59 PM", time(enUs, HourCycle.H24, 23, 59, override = HourCycle.H12))
        assertEquals("23:59", time(enUs, HourCycle.H12, 23, 59, override = HourCycle.H24))
        assertEquals(HourCycle.H12, ClockFormat(enUs, HourCycle.H24, HourCycle.H12).hourCycle)
    }

    @Test
    fun noOverrideFollowsSystemSetting() {
        assertEquals(HourCycle.H24, ClockFormat(enUs, HourCycle.H24).hourCycle)
        assertEquals(HourCycle.H12, ClockFormat(enUs, HourCycle.H12).hourCycle)
    }

    @Test
    fun secondsNeverAppear() {
        val text = ClockFormat(enUs, HourCycle.H24).format(millis(10, 20, 37), ZoneOffset.UTC)
        assertEquals("10:20", text.time)
        assertFalse(text.time.contains("37"))
        val names = ClockText::class.java.declaredFields.map { it.name.lowercase() }
        assertTrue(names.none { it.contains("sec") })
    }

    @Test
    fun dateOrderFollowsLocale() {
        val at = millis(10, 0)
        assertEquals("Dec 1, 2026", ClockFormat(enUs, HourCycle.H24).format(at, ZoneOffset.UTC).date)
        assertTrue(ClockFormat(ruRu, HourCycle.H24).format(at, ZoneOffset.UTC).date.startsWith("1 "))
    }
}
