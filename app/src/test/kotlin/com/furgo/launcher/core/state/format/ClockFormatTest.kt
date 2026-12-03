package com.furgo.launcher.core.state.format

import com.furgo.launcher.core.common.u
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
    private val arEg = Locale.forLanguageTag("ar-EG")
    private val jdk = "JDK ${System.getProperty("java.version")}, CLDR text is JVM only"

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

    /** JVM only: pins CLDR text from JDK 21; Android ICU may differ (T-083 checks the reference unit). */
    @Test
    fun ruRu12Hour() {
        assertEquals("12:05 AM", time(ruRu, HourCycle.H12, 0, 5))
        assertEquals("12:00 PM", time(ruRu, HourCycle.H12, 12, 0))
        assertEquals("11:59 PM", time(ruRu, HourCycle.H12, 23, 59))
    }

    /** The ru-RU part is JVM only: CLDR text from JDK 21; Android ICU may differ. */
    @Test
    fun launcherOverrideBeatsSystemSetting() {
        val times = listOf(0 to 5, 12 to 0, 23 to 59)
        val h12 = listOf("12:05 AM", "12:00 PM", "11:59 PM")
        val h24 = listOf("00:05", "12:00", "23:59")
        for (locale in listOf(enUs, ruRu)) {
            times.forEachIndexed { i, (h, m) ->
                assertEquals("$locale $h:$m $jdk", h12[i], time(locale, HourCycle.H24, h, m, override = HourCycle.H12))
                assertEquals("$locale $h:$m $jdk", h24[i], time(locale, HourCycle.H12, h, m, override = HourCycle.H24))
            }
            assertEquals(HourCycle.H12, ClockFormat(locale, HourCycle.H24, HourCycle.H12).hourCycle)
        }
    }

    @Test
    fun arEgTimeAndDateKeepLatinDigits() {
        val text = ClockFormat(arEg, HourCycle.H12).format(millis(23, 59), ZoneOffset.UTC)
        assertTrue("${text.time} $jdk", text.time.startsWith("11:59"))
        val arabicIndic = (0x660..0x669) + (0x6F0..0x6F9)
        assertTrue(text.date, arabicIndic.none { text.date.contains(u(it)) } && text.date.contains("2026"))
        assertTrue(text.time, arabicIndic.none { text.time.contains(u(it)) })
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

    /** The ru-RU date is JVM only: CLDR text from JDK 21 (narrow no-break space before the year marker). */
    @Test
    fun dateOrderFollowsLocale() {
        val at = millis(10, 0)
        assertEquals("Dec 1, 2026", ClockFormat(enUs, HourCycle.H24).format(at, ZoneOffset.UTC).date)
        assertEquals("1 " + u(0x434, 0x435, 0x43A) + ". 2026" + u(0x202F, 0x433) + ".", ClockFormat(ruRu, HourCycle.H24).format(at, ZoneOffset.UTC).date)
    }
}
