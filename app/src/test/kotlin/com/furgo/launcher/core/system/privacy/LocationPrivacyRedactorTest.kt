package com.furgo.launcher.core.system.privacy

import com.furgo.launcher.core.common.u
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-SYS-221: location-shaped text is removed from exports. Heuristic, so the cases are the contract. */
class LocationPrivacyRedactorTest {
    private val deg = u(0x00B0)
    private val prime = u(0x2032)
    private val dprime = u(0x2033)
    private val minus = u(0x2212)

    private fun assertRedacted(input: String, vararg leaked: String) {
        val out = LocationRedactor.redact(input)
        assertTrue("not redacted: $input -> $out", out.contains(LocationRedactor.REDACTED))
        for (l in leaked) assertFalse("leaked $l in $out", out.contains(l))
    }

    @Test
    fun decimalDegreesWithEverySeparator() {
        assertRedacted("41.38879, 2.15899", "41.38", "2.15")
        assertRedacted("41.38879 2.15899", "41.38", "2.15")
        assertRedacted("41.38879;2.15899", "41.38", "2.15")
        assertRedacted("41.38879,2.15899", "41.38", "2.15")
        assertRedacted("41.38879/2.15899", "41.38", "2.15")
        assertRedacted("41,38879 2,15899", "38879", "15899")
        assertRedacted("lat=41.38879 lon=2.15899", "41.38", "2.15")
    }

    @Test
    fun roundedTwoDecimalValuesAreAlsoRemoved() {
        assertRedacted("41.39, 2.16", "41.39", "2.16")
        assertRedacted("(41.39,2.16)", "41.39", "2.16")
    }

    @Test
    fun oneDecimalPairsAreRemoved() {
        assertRedacted("41.4, 2.2", "41.4", "2.2")
        assertRedacted("41.4 2.2", "41.4", "2.2")
        assertRedacted("-33.9;151.2", "33.9", "151.2")
    }

    @Test
    fun signsIncludingUnicodeMinus() {
        assertRedacted("-41.38879 +2.15899", "41.38", "2.15")
        assertRedacted("${minus}41.38879", "41.38")
        assertRedacted("${minus}33.87 ${minus}70.12", "33.87", "70.12")
    }

    @Test
    fun compassLettersAsSuffixAndPrefix() {
        assertRedacted("41.38879N 2.15899E", "41.38", "2.15")
        assertRedacted("41.38879 N, 2.15899 E", "41.38", "2.15")
        assertRedacted("33.87 S 151.21 E", "33.87", "151.21")
        assertRedacted("N 41.38879 E 2.15899", "41.38", "2.15")
        assertRedacted("N41.4 E2.2", "41.4", "2.2")
        assertRedacted("41N 2E", "41", "2E")
    }

    @Test
    fun degreesMinutesSecondsInEveryMarkStyle() {
        assertRedacted("41${deg}23'19.6\"N 2${deg}9'32\"E", "41", "19.6", "32")
        assertRedacted("41${deg}23${prime}19.6${dprime}N 2${deg}9${prime}32${dprime}E", "19.6", "32")
        assertRedacted("41 $deg 23 $prime 19.6 $dprime N", "19.6")
        assertRedacted("41${deg}23.332'N 2${deg}9.5'E", "23.332", "9.5")
        assertRedacted("41${deg}23''19''", "23", "19")
        assertRedacted("41 deg 23' 19\" N", "19")
        assertRedacted("41 degrees 23' N", "23")
        assertRedacted("S 41${deg}23'19\"", "19")
        assertRedacted("-41${deg}23'19\"", "19")
        assertRedacted("41${deg} N, 2${deg} E", "2")
        assertRedacted("41$prime 23$prime$prime", "23")
    }

    @Test
    fun obfuscationByInvisibleCharactersAndFullwidthDigits() {
        assertRedacted("41.38${u(0x200B)}879, 2.15899", "41.38", "879")
        assertRedacted("${u(0xFF14, 0xFF11)}.38879 ${u(0xFF12)}.15899", "38879", "15899")
        assertRedacted("41.38879\n2.15899", "38879", "15899")
        assertRedacted("41.38879${u(0x202E)} 2.15899", "38879")
        assertRedacted("41${u(0x02DA)}23'19\"N", "19")
    }

    @Test
    fun inputOverTheCapIsCutAndTheRestRemoved() {
        val long = "x".repeat(LocationRedactor.MAX_INPUT_CHARS) + " 41.38879"
        val out = LocationRedactor.redact(long)
        assertTrue(out.endsWith(LocationRedactor.REDACTED))
        assertFalse(out.contains("41.388"))
        assertTrue(out.length <= LocationRedactor.MAX_INPUT_CHARS + 1 + LocationRedactor.REDACTED.length)
    }

    @Test
    fun longHostileInputStaysFast() {
        val start = System.nanoTime()
        LocationRedactor.redact("1.".repeat(5000) + "9".repeat(5000) + (deg + "1 ").repeat(2000))
        LocationRedactor.redact("4 ".repeat(5000))
        assertTrue("took too long", (System.nanoTime() - start) / 1_000_000 < 2000)
    }

    @Test
    fun harmlessTextSurvives() {
        for (v in listOf("Android API level 29", "2048 MB", "10.0.19.1", "1280x720 px", "yes", "wake", "stalledMs=5000", "com.furgo.launcher.Foo.bar:12")) {
            assertEquals(v, LocationRedactor.redact(v))
        }
    }

    @Test
    fun invisibleFillersAndCombiningMarksBetweenDigitsDoNotHideACoordinate() {
        val fillers = listOf(0xFE00, 0xFE0F, 0xE0100, 0xE01EF, 0x034F, 0x115F, 0x1160, 0x3164, 0xFFA0, 0x2800, 0x0301, 0x200D, 0x2060)
        for (cp in fillers) {
            assertRedacted("48.${u(cp)}8566, 2.${u(cp)}3522", "8566", "3522")
            assertRedacted("4${u(cp)}8.8566", "8566")
        }
    }

    @Test
    fun leadingContextAndLeadingZerosDoNotHideACoordinate() {
        assertRedacted("x.48.8566", "8566")
        assertRedacted("pos.48.8566.2.3522", "8566", "3522")
        assertRedacted("0048,8566", "8566")
        assertRedacted("0048.8566", "8566")
        assertRedacted("lat:48.8566lon:2.3522", "8566", "3522")
    }

    @Test
    fun anotherDmsShapesAreRemoved() {
        assertRedacted("48 51 23.4 N 2 21 8 E", "23.4", "21")
        assertRedacted("48:51:23N", "51", "23")
        assertRedacted("48-51-23 N, 2-21-8 E", "51", "21")
        assertRedacted("48d51m23sN 2d21m8sE", "51", "21")
        assertRedacted("48d 51m 23s N", "51")
        assertRedacted("48${u(0x00BA)}51'23\"N", "51")
        assertRedacted("48${u(0x02DA)}51'23\"N", "51")
        assertRedacted("48${u(0x2218)}51'23\"N", "51")
    }

    @Test
    fun decimalMarkVariantsAndPercentEncodingAreRemoved() {
        assertRedacted("48${u(0x00B7)}8566", "8566")
        assertRedacted("48${u(0x066B)}8566", "8566")
        assertRedacted("48_8566", "8566")
        assertRedacted("48. 8566", "8566")
        assertRedacted("48 .8566", "8566")
        assertRedacted("48%2E8566 2%2c3522", "8566", "3522")
        assertRedacted("48${u(0xFF0E)}8566", "8566")
        assertRedacted("48${u(0x2024)}8566", "8566")
    }

    @Test
    fun knownOverRedactionIsPinnedForTimestampsAndPhones() {
        // Unchanged: no decimal mark or no hemisphere letter.
        for (v in listOf("2026-12-02 12:30:45", "12:30:45", "2026-12-02T12:30:45Z", "+34 612 345 678", "612-345-678", "+34 612 34 56 78")) {
            assertEquals(v, LocationRedactor.redact(v))
        }
        // Over-redacted on purpose: three or more fractional digits, two after a dot, a letter-marked duration.
        for (v in listOf("12:30:45.123", "2026-12-02T12:30:45.123Z", "612.345.678", "ratio 1.25", "5d 3m")) {
            assertTrue(v, LocationRedactor.redact(v).contains(LocationRedactor.REDACTED))
        }
    }

    @Test
    fun compactDmsWithCombiningMarksIsRemoved() {
        val ring = u(0x030A)
        val acute = u(0x0301)
        assertRedacted("48${ring}51${acute}23${acute}${acute}N", "51", "23")
        assertRedacted("41${ring}23'19\"N", "23", "19")
        assertRedacted("48${ring} 51' 24\" N", "51", "24")
        assertRedacted("48${u(0xB0)} 51${acute} 24${acute}${acute} N", "51", "24")
        assertRedacted("48${ring}51${u(0x030B)}N", "51")
    }

    @Test
    fun nmeaAndShortDottedPrefixesAreRemoved() {
        assertRedacted("4851.3960,N,00221.1320,E", "3960", "1320")
        assertRedacted("4851.3960 N 00221.1320 E", "3960", "1320")
        assertRedacted("1.48.8566", "8566")
        assertRedacted("10.48.8566", "8566")
        assertEquals("10.0.19.1", LocationRedactor.redact("10.0.19.1"))
    }

    @Test
    fun percentEncodingIsDecodedAfterInvisibleCharactersAreRemoved() {
        assertRedacted("48%${u(0x200B)}2E8566", "8566")
        assertRedacted("48${u(0xFF05, 0xFF12, 0xFF25)}8566", "8566")
        assertRedacted("48%2${u(0x2060)}c8566", "8566")
    }

    @Test
    fun marksInWordsOfOtherScriptsSurvive() {
        val devanagari = u(0x0928, 0x092E, 0x0938, 0x094D, 0x0924, 0x0947)
        val thai = u(0x0E2A, 0x0E27, 0x0E31, 0x0E2A, 0x0E14, 0x0E35)
        assertEquals(devanagari, LocationRedactor.redact(devanagari))
        assertEquals(thai, LocationRedactor.redact(thai))
    }

    @Test
    fun moreHostileShapesStayFast() {
        val start = System.nanoTime()
        LocationRedactor.redact("0".repeat(4000) + ".1")
        LocationRedactor.redact(u(0x0301).repeat(3000) + "1")
        LocationRedactor.redact("1_".repeat(2000) + "1 ".repeat(1000))
        assertTrue("took too long", (System.nanoTime() - start) / 1_000_000 < 2000)
    }

    @Test
    fun sentenceAndUnderscoreNumbersAreKnownOverRedaction() {
        for (v in listOf("step 3. 14", "v1_23")) assertTrue(v, LocationRedactor.redact(v).contains(LocationRedactor.REDACTED))
    }

    private fun assertNoDigits(input: String) {
        val out = LocationRedactor.redact(input)
        assertTrue("digits left: $input -> $out", out.none { it in '0'..'9' } && out.contains(LocationRedactor.REDACTED))
    }

    @Test
    fun decimalDegreesWithADegreeSignAreRemovedWhole() {
        val deg = u(0xB0)
        assertNoDigits("41.3874$deg N, 2.1686$deg E")
        assertNoDigits("-33.8688$deg, 151.2093$deg")
        assertNoDigits("41,3874$deg N")
        assertNoDigits("48.86$deg N")
        assertNoDigits("41.3874${u(0xBA)} N")
        assertNoDigits("48.8566 deg N")
        assertNoDigits("41.3$deg N,2.1$deg E")
        assertNoDigits("pos.48.8566$deg")
    }

    @Test
    fun marksBeforeOrAfterADecimalMarkAreDroppedNotReadAsSigns() {
        val acute = u(0x0301)
        assertRedacted("48.${acute}8566", "8566")
        assertRedacted("48${acute}.8566, 2${acute}.3522", "8566", "3522")
    }

    @Test
    fun marksBetweenDecimalDigitsAreDroppedAndTheWholeNumberGoes() {
        assertNoDigits("48.8${u(0x0301)}5566")
        assertNoDigits("48.8${u(0x0301)}566")
        assertNoDigits("48.8${u(0x030A)}${u(0x0301)}566")
    }

    @Test
    fun aSuperscriptZeroInAPhoneOrAfterNoMinutesStaysAPlainDigit() {
        assertEquals("06112" + "0" + "3344", LocationRedactor.redact("06112${u(0x2070)}3344"))
    }

    @Test
    fun nmeaWithOneDecimalMinutesIsRemoved() {
        assertNoDigits("4851.4,N,00221.1,E")
    }

    @Test
    fun dottedPairsLikeVersionsAreKnownMisses() {
        assertEquals("48.85.2.35", LocationRedactor.redact("48.85.2.35"))
    }

    @Test
    fun hemispherePrefixedAndConcatenatedNmeaAreRemoved() {
        assertRedacted("N4851.400 E12221.133", "4851", "12221")
        assertRedacted("n4851.400,e12221.133", "4851", "12221")
        assertRedacted("4851.400N00221.133E", "4851", "00221")
        assertRedacted("4851.400 N 00221.133 E", "4851", "00221")
    }

    @Test
    fun latLonWordFormsAreRemoved() {
        assertRedacted("lat 48.9 lon 2.4", "48.9", "2.4")
        assertRedacted("Latitude: 48.9, Longitude=-2.4", "48.9", "2.4")
        assertRedacted("lng 2.4", "2.4")
    }

    @Test
    fun harmlessWordsAndNumbersNearTheNewPatternsStayUnchanged() {
        for (v in listOf("plateau 12.5", "long press 1.5", "Salon 2.5", "1800 MHz", "10.0.19.1")) {
            assertEquals(v, LocationRedactor.redact(v))
        }
        // Log path only: a 3-part version with a 2-digit last part is now removed.
        assertRedacted("1.0.23", "0.23")
    }

    @Test
    fun aShortDottedPrefixBeforeTwoDecimalsIsRemovedOnTheLogPath() {
        assertRedacted("v1.48.85", "48.85")
        assertRedacted("app 12.48.85 x", "48.85")
    }

    @Test
    fun redactionIsIdempotent() {
        val once = LocationRedactor.redact("a 41.38879, 2.15899 b 41${deg}23'19\"N")
        assertEquals(once, LocationRedactor.redact(once))
    }
}
