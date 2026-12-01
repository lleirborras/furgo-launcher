package com.furgo.launcher.core.signals.units.format

import com.furgo.launcher.core.signals.SampleQuality
import com.furgo.launcher.core.signals.units.DisplayUnit
import com.furgo.launcher.core.signals.units.UnitFormat
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * REQ-UX-224, REQ-UX-222. Tests named "JVM only" pin the CLDR text of the JDK that runs the unit tests
 * (the version is printed to the test output and added to every failure message). Android formats with its
 * own ICU and CLDR data, so the same values are compared on the reference unit in the T-083 checklist.
 */
class LocaleNumberFormatTest {
    private val enUs = Locale.forLanguageTag("en-US")
    private val deDe = Locale.forLanguageTag("de-DE")
    private val ruRu = Locale.forLanguageTag("ru-RU")
    private val frFr = Locale.forLanguageTag("fr-FR")
    private val arEg = Locale.forLanguageTag("ar-EG")
    private val all = listOf(enUs, deDe, ruRu, frFr, arEg)

    private val jdk = "JDK ${System.getProperty("java.version")} (${System.getProperty("java.vendor")}), CLDR text is JVM only"

    // Arabic-Indic digits U+0660..U+0669 for ar-EG.
    private fun arabicIndic(ascii: String) = ascii.map { if (it in '0'..'9') '٠' + (it - '0') else it }.joinToString("")

    private fun grouped(locale: Locale) = LocaleNumberFormat.format(1234567.5, 1, locale, grouping = true)
    private fun shown(canonical: Double?, unit: DisplayUnit, locale: Locale, q: SampleQuality = SampleQuality.LIVE) =
        UnitFormat.format(canonical, q, unit, locale).text

    @Test fun jvmOnlyRecordsTheJdkVersion() {
        println("LocaleNumberFormatTest JVM only: $jdk")
    }

    // JVM only: UnitFormat groups with the locale's separator; Locale.ROOT stays ungrouped.
    @Test fun jvmOnlyGroupedDistanceThroughUnitFormat() {
        assertEquals(jdk, "9,999,999.9 km", shown(9999999.9, DisplayUnit.KM, enUs))
        assertEquals(jdk, "9.999.999,9 km", shown(9999999.9, DisplayUnit.KM, deDe))
        assertEquals(jdk, "9 999 999,9 km", shown(9999999.9, DisplayUnit.KM, ruRu))
        assertEquals(jdk, "9 999 999,9 km", shown(9999999.9, DisplayUnit.KM, frFr))
        assertEquals(jdk, arabicIndic("9") + "٬" + arabicIndic("999") + "٬" + arabicIndic("999") + "٫" + arabicIndic("9") + " km", shown(9999999.9, DisplayUnit.KM, arEg))
        assertEquals("9999999.9 km", shown(9999999.9, DisplayUnit.KM, Locale.ROOT))
        assertEquals("220000 Pa", shown(220.0, DisplayUnit.PA, Locale.ROOT))
    }

    // JVM only: negative values through UnitFormat in every locale.
    @Test fun jvmOnlyNegativeThroughUnitFormat() {
        val minus = mapOf(enUs to "-", deDe to "-", ruRu to "-", frFr to "-", arEg to "؜-")
        for (l in all) {
            val digits = if (l == arEg) arabicIndic("12") else "12"
            assertEquals("$jdk $l", minus.getValue(l) + digits + " °C", shown(-12.0, DisplayUnit.CELSIUS, l))
        }
    }

    // Only BigDecimal(value).setScale(HALF_UP) gives these: the doubles 2.675 and 0.15 are both just below their ties.
    @Test fun roundingUsesTheExactDoubleValue() {
        for (l in all) {
            assertEquals("$l", LocaleNumberFormat.format(2.67, 2, l), LocaleNumberFormat.format(2.675, 2, l))
            assertEquals("$l", LocaleNumberFormat.format(0.1, 1, l), LocaleNumberFormat.format(0.15, 1, l))
            assertEquals("$l", LocaleNumberFormat.format(0.0, 0, l), LocaleNumberFormat.format(-0.4, 0, l))
            assertFalse("$l", LocaleNumberFormat.format(-0.4, 0, l).contains(Regex("[-−؜]")))
        }
    }

    // JVM only (JDK 21 CLDR): decimal separator for 1234.5 with one decimal, no grouping.
    @Test fun jvmOnlyDecimalSeparatorPerLocale() {
        assertEquals(jdk, "1234.5", LocaleNumberFormat.format(1234.5, 1, enUs))
        assertEquals(jdk, "1234,5", LocaleNumberFormat.format(1234.5, 1, deDe))
        assertEquals(jdk, "1234,5", LocaleNumberFormat.format(1234.5, 1, ruRu))
        assertEquals(jdk, "1234,5", LocaleNumberFormat.format(1234.5, 1, frFr))
        assertEquals(jdk, "١٢٣٤٫٥", LocaleNumberFormat.format(1234.5, 1, arEg))
    }

    // JVM only (JDK 21 CLDR): grouping separator for 1234567.5.
    @Test fun jvmOnlyGroupingSeparatorPerLocale() {
        assertEquals(jdk, "1,234,567.5", grouped(enUs))
        assertEquals(jdk, "1.234.567,5", grouped(deDe))
        assertEquals(jdk, "1 234 567,5", grouped(ruRu)) // no-break space
        assertEquals(jdk, "1 234 567,5", grouped(frFr)) // narrow no-break space
        assertEquals(jdk, "١٬٢٣٤٬٥٦٧٫٥", grouped(arEg)) // U+066C, U+066B
    }

    // JVM only: digit set. Only ar-EG leaves ASCII.
    @Test fun jvmOnlyDigitSetPerLocale() {
        for (l in listOf(enUs, deDe, ruRu, frFr)) {
            val s = LocaleNumberFormat.format(1234567890.0, 0, l, grouping = false)
            assertEquals("$jdk $l", "1234567890", s)
        }
        assertEquals(jdk, arabicIndic("1234567890"), LocaleNumberFormat.format(1234567890.0, 0, arEg))
    }

    // JVM only: minus sign text.
    @Test fun jvmOnlyNegativeSign() {
        assertEquals(jdk, "-12", LocaleNumberFormat.format(-12.0, 0, enUs))
        assertEquals(jdk, "-12", LocaleNumberFormat.format(-12.0, 0, deDe))
        assertEquals(jdk, "-12", LocaleNumberFormat.format(-12.0, 0, ruRu))
        assertEquals(jdk, "-12", LocaleNumberFormat.format(-12.0, 0, frFr))
        assertEquals(jdk, "؜-١٢", LocaleNumberFormat.format(-12.0, 0, arEg)) // ALM then hyphen-minus
    }

    @Test fun groupingIsOffUnlessAsked() {
        for (l in all) assertFalse("$l", LocaleNumberFormat.format(220000.0, 0, l).contains(Regex("[^\\p{Nd}]")))
    }

    // UnitFormat turns grouping on for every locale except ROOT (REQ-UX-224).
    @Test fun unitFormatGroupsForEveryRealLocale() {
        for (l in all) assertTrue("$l", UnitFormat.format(220.0, SampleQuality.LIVE, DisplayUnit.PA, l).number.contains(Regex("[^\\p{Nd}]")))
        assertEquals("220000", UnitFormat.format(220.0, SampleQuality.LIVE, DisplayUnit.PA, Locale.ROOT).number)
    }

    // REQ-UX-222 in each locale: whole numbers for speed and temperature, one decimal for distance and consumption.
    // JVM only: the expected strings carry each locale's separator and digits.
    @Test fun jvmOnlyRoundingRulesInEveryLocale() {
        fun d(s: String, l: Locale) = if (l == arEg) arabicIndic(s).replace('.', '٫') else s.replace('.', if (l == enUs) '.' else ',')
        for (l in all) {
            assertEquals("$jdk $l", d("100", l) + " km/h", shown(99.6, DisplayUnit.KMH, l))
            assertEquals("$jdk $l", d("62", l) + " mph", shown(100.0, DisplayUnit.MPH, l))
            assertEquals("$jdk $l", d("21", l) + " °C", shown(20.5, DisplayUnit.CELSIUS, l))
            assertEquals("$jdk $l", d("212", l) + " °F", shown(100.0, DisplayUnit.FAHRENHEIT, l))
            assertEquals("$jdk $l", d("10.0", l) + " km", shown(10.0, DisplayUnit.KM, l))
            assertEquals("$jdk $l", d("6.2", l) + " mi", shown(10.0, DisplayUnit.MILE, l))
            assertEquals("$jdk $l", d("8.0", l) + " L/100 km", shown(8.0, DisplayUnit.L_PER_100KM, l))
            assertEquals("$jdk $l", d("29.4", l) + " mpg US", shown(8.0, DisplayUnit.MPG_US, l))
            assertEquals("$jdk $l", d("0", l) + " °C", shown(-0.2, DisplayUnit.CELSIUS, l)) // never negative zero
        }
    }

    // Half-up on the exact decimal value, not on the locale's rounding or on the printed double.
    @Test fun roundingIsHalfUpInEveryLocale() {
        assertEquals("0", LocaleNumberFormat.format(0.0, 0, Locale.ROOT))
        for (l in all) {
            assertEquals("$l", LocaleNumberFormat.format(3.0, 0, l), LocaleNumberFormat.format(2.5, 0, l))
            assertEquals("$l", LocaleNumberFormat.format(-3.0, 0, l), LocaleNumberFormat.format(-2.5, 0, l))
            assertEquals("$l", LocaleNumberFormat.format(0.3, 1, l), LocaleNumberFormat.format(0.25, 1, l))
        }
    }

    // REQ-UX-222: "--" with the unit, never a digit, in every locale and for every non-live input.
    @Test fun placeholderIsTheSameInEveryLocale() {
        for (l in all) {
            for (q in listOf(SampleQuality.STALE, SampleQuality.UNSUPPORTED, SampleQuality.SOURCE_OFFLINE)) {
                val v = UnitFormat.format(80.0, q, DisplayUnit.MPH, l)
                assertEquals("--", v.number)
                assertEquals("-- mph", v.text)
            }
            assertEquals("$l", "-- km/h", shown(null, DisplayUnit.KMH, l))
            assertEquals("$l", "-- km/h", shown(Double.NaN, DisplayUnit.KMH, l))
            assertEquals("$l", "-- km/h", shown(Double.POSITIVE_INFINITY, DisplayUnit.KMH, l))
            assertEquals("$l", "-- km/h", shown(-1.0, DisplayUnit.KMH, l))
            assertEquals("$l", "-- km/L", shown(0.01, DisplayUnit.KM_PER_L, l))
            assertEquals("$l", "-- L/100 km", shown(-5.0, DisplayUnit.L_PER_100KM, l))
            assertEquals("$l", "-- kPa", shown(700_001.0, DisplayUnit.KPA, l))
        }
    }

    @Test fun simulatedFormatsLikeLiveInEveryLocale() {
        for (l in all) {
            assertEquals("$l", shown(100.0, DisplayUnit.MPH, l), shown(100.0, DisplayUnit.MPH, l, SampleQuality.SIMULATED))
        }
    }

    @Test fun defaultLocaleKeepsTheLegacyText() {
        assertEquals("220000 Pa", UnitFormat.format(220.0, SampleQuality.LIVE, DisplayUnit.PA).text)
        assertEquals("10.0 km", UnitFormat.format(10.0, SampleQuality.LIVE, DisplayUnit.KM).text)
    }

    @Test fun rejectsNonFiniteAndNegativeDecimals() {
        assertThrows(IllegalArgumentException::class.java) { LocaleNumberFormat.format(Double.NaN, 0, enUs) }
        assertThrows(IllegalArgumentException::class.java) { LocaleNumberFormat.format(1.0, -1, enUs) }
    }
}
