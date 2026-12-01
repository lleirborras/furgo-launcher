package com.furgo.launcher.core.signals.units

import com.furgo.launcher.core.signals.SampleQuality
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UnitFormatTest {
    private fun live(v: Double?, u: DisplayUnit) = UnitFormat.format(v, SampleQuality.LIVE, u).text

    // REQ-UX-220, REQ-UX-221: table of canonical -> display values.
    @Test fun conversionTable() {
        val rows = listOf(
            Triple(DisplayUnit.KMH, 100.0, 100.0),
            Triple(DisplayUnit.MPH, 100.0, 62.13711922373339),
            Triple(DisplayUnit.MPS, 36.0, 10.0),
            Triple(DisplayUnit.KM, 10.0, 10.0),
            Triple(DisplayUnit.MILE, 10.0, 6.213711922373339),
            Triple(DisplayUnit.CELSIUS, 20.0, 20.0),
            Triple(DisplayUnit.FAHRENHEIT, 100.0, 212.0),
            Triple(DisplayUnit.FAHRENHEIT, 0.0, 32.0),
            Triple(DisplayUnit.KELVIN, 0.0, 273.15),
            Triple(DisplayUnit.FAHRENHEIT, -40.0, -40.0),
            Triple(DisplayUnit.KELVIN, -10.0, 263.15),
            Triple(DisplayUnit.KPA, 220.0, 220.0),
            Triple(DisplayUnit.PA, 220.0, 220_000.0),
            Triple(DisplayUnit.BAR, 220.0, 2.2),
            Triple(DisplayUnit.PSI, 220.0, 31.908302),
            Triple(DisplayUnit.L_PER_100KM, 8.0, 8.0),
            Triple(DisplayUnit.KM_PER_L, 8.0, 12.5),
            Triple(DisplayUnit.MPG_US, 8.0, 29.401823),
            Triple(DisplayUnit.MPG_UK, 8.0, 35.310117),
        )
        for ((unit, canonical, expected) in rows) {
            val got = UnitFormat.convert(canonical, unit)
            assertEquals("$unit", expected, got, abs(expected) * 1e-6)
        }
    }

    // REQ-UX-221: round trip error under 0.01% for every unit.
    @Test fun roundTripUnderOneHundredthPercent() {
        val samples = listOf(0.5, 1.0, 7.3, 50.0, 123.456, 250.0)
        for (unit in DisplayUnit.values()) for (s in samples) {
            val back = unit.toCanonical(unit.fromCanonical(s))
            assertEquals("$unit $s", 0.0, abs(back - s) / abs(s), 1e-4)
        }
    }

    @Test fun everyQuantityHasCanonicalUnit() {
        val canonical = mapOf(
            Quantity.SPEED to DisplayUnit.KMH, Quantity.DISTANCE to DisplayUnit.KM, Quantity.TEMPERATURE to DisplayUnit.CELSIUS,
            Quantity.PRESSURE to DisplayUnit.KPA, Quantity.CONSUMPTION to DisplayUnit.L_PER_100KM,
        )
        for ((q, u) in canonical) {
            assertEquals(q, u.quantity)
            assertEquals(5.0, u.fromCanonical(5.0), 0.0)
        }
        assertEquals(Quantity.values().toSet(), DisplayUnit.values().map { it.quantity }.toSet())
    }

    // REQ-UX-222: precision per quantity.
    @Test fun precision() {
        assertEquals("62 mph", live(100.0, DisplayUnit.MPH))
        assertEquals("100 km/h", live(99.6, DisplayUnit.KMH))
        assertEquals("6.2 mi", live(10.0, DisplayUnit.MILE))
        assertEquals("10.0 km", live(10.0, DisplayUnit.KM))
        assertEquals("212 °F", live(100.0, DisplayUnit.FAHRENHEIT))
        assertEquals("21 °C", live(20.5, DisplayUnit.CELSIUS))
        assertEquals("8.0 L/100 km", live(8.0, DisplayUnit.L_PER_100KM))
        assertEquals("29.4 mpg US", live(8.0, DisplayUnit.MPG_US))
        assertEquals("2.2 bar", live(220.0, DisplayUnit.BAR))
        assertEquals("31.9 psi", live(220.0, DisplayUnit.PSI))
        assertEquals("220.0 kPa", live(220.0, DisplayUnit.KPA))
        assertEquals("220000 Pa", live(220.0, DisplayUnit.PA))
        assertEquals("-40 °F", live(-40.0, DisplayUnit.FAHRENHEIT))
        assertEquals("263 K", live(-10.0, DisplayUnit.KELVIN))
    }

    @Test fun negativeValuesKeepSignAndNeverShowNegativeZero() {
        assertEquals("-12 °C", live(-12.0, DisplayUnit.CELSIUS))
        assertEquals("0 °C", live(-0.2, DisplayUnit.CELSIUS))
        assertEquals("0.0 kPa", live(-0.04, DisplayUnit.KPA))
    }

    // REQ-UX-222: placeholder with the unit, never zero.
    @Test fun notLiveShowsPlaceholderWithUnit() {
        val notLive = listOf(SampleQuality.STALE, SampleQuality.UNSUPPORTED, SampleQuality.SOURCE_OFFLINE)
        assertEquals(SampleQuality.values().toSet() - setOf(SampleQuality.LIVE, SampleQuality.SIMULATED), notLive.toSet())
        for (q in notLive) {
            val v = UnitFormat.format(80.0, q, DisplayUnit.MPH)
            assertEquals("--", v.number)
            assertEquals("-- mph", v.text)
        }
    }

    @Test fun simulatedFormatsLikeLive() {
        assertEquals("62 mph", UnitFormat.format(100.0, SampleQuality.SIMULATED, DisplayUnit.MPH).text)
    }

    @Test fun simulatedFlagIsSetOnlyForSimulatedSamples() {
        val sim = UnitFormat.format(100.0, SampleQuality.SIMULATED, DisplayUnit.MPH)
        assertEquals("62", sim.number)
        assertEquals(true, sim.simulated)
        assertEquals(SampleQuality.SIMULATED, sim.quality)
        val live = UnitFormat.format(100.0, SampleQuality.LIVE, DisplayUnit.MPH)
        assertEquals("62", live.number)
        assertEquals(false, live.simulated)
        for (q in listOf(SampleQuality.STALE, SampleQuality.UNSUPPORTED, SampleQuality.SOURCE_OFFLINE)) {
            assertEquals(false, UnitFormat.format(100.0, q, DisplayUnit.MPH).simulated)
        }
    }

    @Test fun fuelRailPressureIsPlausible() {
        assertEquals("700000.0 kPa", live(700_000.0, DisplayUnit.KPA))
        assertEquals("-- kPa", live(700_001.0, DisplayUnit.KPA))
    }

    @Test fun negativeConsumptionIsPlaceholderInEveryUnit() {
        for (u in listOf(DisplayUnit.L_PER_100KM, DisplayUnit.KM_PER_L, DisplayUnit.MPG_US, DisplayUnit.MPG_UK)) {
            assertEquals("-- ${u.symbol}", live(-5.0, u))
        }
    }

    @Test fun hugeInverseConsumptionIsPlaceholder() {
        assertEquals("-- km/L", live(0.01, DisplayUnit.KM_PER_L))
        assertEquals("-- mpg US", live(0.01, DisplayUnit.MPG_US))
        assertEquals("-- mpg UK", live(0.01, DisplayUnit.MPG_UK))
        assertEquals("100.0 km/L", live(1.0, DisplayUnit.KM_PER_L))
    }

    @Test fun implausibleValuesAreAPlaceholder() {
        assertEquals("-- km/h", live(-1.0, DisplayUnit.KMH))
        assertEquals("-- mph", live(501.0, DisplayUnit.MPH))
        assertEquals("-- km", live(-0.1, DisplayUnit.KM))
        assertEquals("-- km/h", live(1e300, DisplayUnit.KMH))
        assertEquals("-- °C", live(-101.0, DisplayUnit.CELSIUS))
        assertEquals("-- kPa", live(1e300, DisplayUnit.KPA))
        assertEquals("-- L/100 km", live(1001.0, DisplayUnit.L_PER_100KM))
    }

    @Test fun rangeEdgesAreShown() {
        assertEquals("0 km/h", live(0.0, DisplayUnit.KMH))
        assertEquals("500 km/h", live(500.0, DisplayUnit.KMH))
    }

    @Test fun everyQuantityHasARange() {
        assertEquals(Quantity.values().toSet(), PlausibleRanges.canonical.keys)
    }

    @Test fun missingNanAndInfiniteShowPlaceholder() {
        assertEquals("-- km/h", live(null, DisplayUnit.KMH))
        assertEquals("-- km/h", live(Double.NaN, DisplayUnit.KMH))
        assertEquals("-- km/h", live(Double.POSITIVE_INFINITY, DisplayUnit.KMH))
        assertEquals("-- °F", live(Double.NEGATIVE_INFINITY, DisplayUnit.FAHRENHEIT))
    }

    @Test fun zeroConsumptionInInverseUnitsIsPlaceholder() {
        assertEquals("-- km/L", live(0.0, DisplayUnit.KM_PER_L))
        assertEquals("-- mpg UK", live(0.0, DisplayUnit.MPG_UK))
        assertEquals("0.0 L/100 km", live(0.0, DisplayUnit.L_PER_100KM))
    }

    // REQ-UX-220: regional defaults.
    @Test fun regionalDefaults() {
        val us = RegionalUnitDefaults.forRegion("US")
        assertEquals(
            listOf(DisplayUnit.MPH, DisplayUnit.MILE, DisplayUnit.FAHRENHEIT, DisplayUnit.PSI, DisplayUnit.MPG_US),
            listOf(us.speed, us.distance, us.temperature, us.pressure, us.consumption),
        )
        val gb = RegionalUnitDefaults.forRegion("GB")
        assertEquals(
            listOf(DisplayUnit.MPH, DisplayUnit.MILE, DisplayUnit.CELSIUS, DisplayUnit.PSI, DisplayUnit.MPG_UK),
            listOf(gb.speed, gb.distance, gb.temperature, gb.pressure, gb.consumption),
        )
        for (region in listOf("DE", "RU")) {
            val p = RegionalUnitDefaults.forRegion(region)
            assertEquals(
                listOf(DisplayUnit.KMH, DisplayUnit.KM, DisplayUnit.CELSIUS, DisplayUnit.BAR, DisplayUnit.L_PER_100KM),
                listOf(p.speed, p.distance, p.temperature, p.pressure, p.consumption),
            )
        }
    }

    @Test fun regionLookupIsTolerant() {
        assertEquals(RegionalUnitDefaults.byRegion.getValue("US"), RegionalUnitDefaults.forRegion(" us "))
        assertEquals(RegionalUnitDefaults.other, RegionalUnitDefaults.forRegion(null))
        assertEquals(RegionalUnitDefaults.other, RegionalUnitDefaults.forRegion(""))
        assertEquals(RegionalUnitDefaults.other, RegionalUnitDefaults.forRegion("ZZ"))
    }

    @Test fun preferencesRejectWrongQuantity() {
        assertThrows(IllegalArgumentException::class.java) {
            UnitPreferences(DisplayUnit.KM, DisplayUnit.KM, DisplayUnit.CELSIUS, DisplayUnit.BAR, DisplayUnit.L_PER_100KM)
        }
        val p = RegionalUnitDefaults.other
        for (q in Quantity.values()) assertEquals(q, p.unitFor(q).quantity)
    }
}
