package com.furgo.launcher.core.system.privacy

import com.furgo.launcher.core.common.InMemoryFileSystem
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-SYS-221: stored location is rounded before it is persisted. */
class LocationPrivacyTest {
    private fun rounded(lat: Double, lon: Double) = LocationPrivacy.round(lat, lon)!!

    @Test
    fun roundsToTheArchitectureConstantOfTwoDecimals() {
        assertEquals(2, LocationPrivacy.PERSISTED_DECIMALS)
        val r = rounded(41.38879, 2.15899)
        assertEquals(41.39, r.latitude, 0.0)
        assertEquals(2.16, r.longitude, 0.0)
        assertEquals("41.39, 2.16", r.text())
    }

    @Test
    fun negativeValuesRoundAwayFromZeroOnHalves() {
        val r = rounded(-33.875, -70.125)
        assertEquals("-33.88, -70.13", r.text())
    }

    @Test
    fun tinyNegativeBecomesPlainZeroWithNoSign() {
        val r = rounded(-0.001, -0.0)
        assertEquals("0.00, 0.00", r.text())
        assertEquals(0, java.lang.Double.compare(0.0, r.latitude))
        assertEquals(0, java.lang.Double.compare(0.0, r.longitude))
    }

    @Test
    fun polesAndAntimeridianStayValidAfterRounding() {
        assertEquals("90.00, 180.00", rounded(89.996, 179.999).text())
        assertEquals("-90.00, -180.00", rounded(-89.996, -179.999).text())
        assertEquals("90.00, 180.00", rounded(90.0, 180.0).text())
        assertEquals("-90.00, -180.00", rounded(-90.0, -180.0).text())
        assertEquals("90.00, 0.00", rounded(90.0, 0.0).text())
    }

    @Test
    fun valuesJustOutsideTheRangeAreRejectedNotClamped() {
        assertNull(LocationPrivacy.round(90.001, 0.0))
        assertNull(LocationPrivacy.round(-90.001, 0.0))
        assertNull(LocationPrivacy.round(0.0, 180.001))
        assertNull(LocationPrivacy.round(0.0, -180.001))
    }

    @Test
    fun nanInfiniteAndSwappedValuesAreRejected() {
        assertNull(LocationPrivacy.round(Double.NaN, 2.0))
        assertNull(LocationPrivacy.round(2.0, Double.NaN))
        assertNull(LocationPrivacy.round(Double.POSITIVE_INFINITY, 2.0))
        assertNull(LocationPrivacy.round(2.0, Double.NEGATIVE_INFINITY))
        assertNull(LocationPrivacy.round(Double.MAX_VALUE, 0.0))
        // swapped: lat 2.15 lon 141.38 is valid in range, but lat 141.38 lon 2.15 is not
        assertNull(LocationPrivacy.round(141.38, 2.15))
        assertNull(LocationPrivacy.round(0.0, 1e300))
    }

    @Test
    fun finerPrecisionThanTheConstantIsRefused() {
        assertThrows(IllegalArgumentException::class.java) { LocationPrivacy.round(1.0, 1.0, 3) }
        assertThrows(IllegalArgumentException::class.java) { LocationPrivacy.round(1.0, 1.0, -1) }
        assertEquals("41, 2", LocationPrivacy.round(41.4, 2.4, 0)!!.text())
        assertEquals("41.4, 2.4", LocationPrivacy.round(41.38879, 2.4, 1)!!.text())
    }

    @Test
    fun theStoreWritesOnlyRoundedTextAndNeverLeavesAFullPrecisionTrace() {
        val fs = InMemoryFileSystem()
        val store = LastLocationStore(fs)
        assertTrue(store.save(41.388790123456, 2.158990987654))
        val bytes = fs.read(LastLocationStore.DEFAULT_PATH)!!
        assertEquals("41.39,2.16\n", String(bytes, Charsets.US_ASCII))
        assertFalse(fs.exists(LastLocationStore.DEFAULT_PATH + ".tmp"))
        assertEquals(rounded(41.39, 2.16), store.load())
    }

    @Test
    fun aRejectedPositionWritesNothingAndKeepsTheOldValue() {
        val fs = InMemoryFileSystem()
        val store = LastLocationStore(fs)
        assertTrue(store.save(41.39, 2.16))
        assertFalse(store.save(Double.NaN, 2.0))
        assertFalse(store.save(141.0, 2.0))
        assertEquals("41.39,2.16\n", String(fs.read(LastLocationStore.DEFAULT_PATH)!!, Charsets.US_ASCII))
    }

    @Test
    fun aFirstSaveThatIsRejectedLeavesNoFile() {
        val fs = InMemoryFileSystem()
        assertFalse(LastLocationStore(fs).save(Double.POSITIVE_INFINITY, 0.0))
        assertFalse(fs.exists(LastLocationStore.DEFAULT_PATH))
        assertFalse(fs.exists(LastLocationStore.DEFAULT_PATH + ".tmp"))
    }

    @Test
    fun aFullPrecisionFileFromElsewhereIsNeverReadBackAndIsDeleted() {
        val fs = InMemoryFileSystem()
        fs.write(LastLocationStore.DEFAULT_PATH, "41.388790123,2.158990987\n".toByteArray(Charsets.US_ASCII))
        val store = LastLocationStore(fs)
        assertNull(store.load())
        assertFalse(fs.exists(LastLocationStore.DEFAULT_PATH))
    }

    @Test
    fun garbageOrOutOfRangeFilesAreTreatedAsAbsent() {
        for (content in listOf("", "x", "91.00,2.00\n", "41.39,181.00\n", "2.00,141.38,1\n", "NaN,1.00", "41.39;2.16\n", "9".repeat(500))) {
            val fs = InMemoryFileSystem()
            fs.write(LastLocationStore.DEFAULT_PATH, content.toByteArray(Charsets.US_ASCII))
            assertNull(content, LastLocationStore(fs).load())
        }
    }

    @Test
    fun aMissingFileLoadsAsNull() {
        assertNull(LastLocationStore(InMemoryFileSystem()).load())
    }

    @Test
    fun aReadFailureLoadsAsNullAndAWriteFailureReturnsFalse() {
        val fs = InMemoryFileSystem()
        val store = LastLocationStore(fs)
        assertTrue(store.save(1.0, 2.0))
        fs.failReads(LastLocationStore.DEFAULT_PATH)
        assertNull(store.load())
        fs.failReads(LastLocationStore.DEFAULT_PATH, false)
        fs.cutWriteAt(fs.nextWriteIndex, 0)
        assertFalse(store.save(3.0, 4.0))
    }

    @Test
    fun roundIsTheOnlyRouteAndNeverYieldsMoreThanTwoDecimals() {
        val r = LocationPrivacy.round(48.8566, 2.3522)!!
        assertEquals("48.86, 2.35", r.text())
        for ((lat, lon) in listOf(48.856612345 to 2.352212345, -0.000001 to 179.99999, 90.0 to -180.0, 12.3 to 4.0)) {
            val t = LocationPrivacy.round(lat, lon)!!.text()
            for (part in t.split(", ")) assertEquals(t, 2, part.substringAfter('.').length)
        }
    }

    @Test
    fun roundTripThroughTheFileIsStableAndLooseFormsAreRejected() {
        val fs = InMemoryFileSystem()
        val store = LastLocationStore(fs)
        store.save(-0.001, 179.999)
        assertEquals("0.00,180.00\n", String(fs.read(LastLocationStore.DEFAULT_PATH)!!, Charsets.US_ASCII))
        assertEquals(rounded(0.0, 180.0), store.load())
        for (content in listOf("41.39,2.16", "041.39,2.16\n", "-0.00,2.16\n", "41.39, 2.16\n", "41.390,2.16\n", "41.39,2.16\n\n")) {
            fs.write(LastLocationStore.DEFAULT_PATH, content.toByteArray(Charsets.US_ASCII))
            assertNull(content, store.load())
        }
    }

    @Test
    fun outOfRangeScaledValuesCannotBeBuilt() {
        val limits = listOf(Triple(Long.MIN_VALUE, 0L, 2), Triple(0L, Long.MIN_VALUE, 2), Triple(9001L, 0L, 2), Triple(0L, 18001L, 2), Triple(0L, 0L, 3), Triple(0L, 0L, -1))
        for ((lat, lon, d) in limits) assertThrows(IllegalArgumentException::class.java) { RoundedLocation.of(lat, lon, d) }
        assertEquals("90.00, -180.00", RoundedLocation.of(9000L, -18000L, 2).text())
    }

    @Test
    fun clearTriesTheTempFileEvenWhenTheFirstDeleteFails() {
        val fs = object : com.furgo.launcher.core.common.FileSystem by InMemoryFileSystem() {
            val deleted = mutableListOf<String>()
            override fun delete(path: String): Boolean {
                deleted += path
                if (path == LastLocationStore.DEFAULT_PATH) throw IOException("boom")
                return false
            }
        }
        LastLocationStore(fs).clear()
        assertEquals(listOf(LastLocationStore.DEFAULT_PATH, LastLocationStore.DEFAULT_PATH + ".tmp"), fs.deleted)
    }

    @Test
    fun clearRemovesTheFile() {
        val fs = InMemoryFileSystem()
        val store = LastLocationStore(fs)
        store.save(1.0, 2.0)
        store.clear()
        assertNull(store.load())
        assertNotNull(rounded(1.0, 2.0))
    }
}
