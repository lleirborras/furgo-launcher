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
    fun redactionIsIdempotent() {
        val once = LocationRedactor.redact("a 41.38879, 2.15899 b 41${deg}23'19\"N")
        assertEquals(once, LocationRedactor.redact(once))
    }
}
