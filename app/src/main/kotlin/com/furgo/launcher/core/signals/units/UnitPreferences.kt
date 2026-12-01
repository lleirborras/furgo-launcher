package com.furgo.launcher.core.signals.units

/** One display unit per quantity (REQ-UX-220). */
data class UnitPreferences(
    val speed: DisplayUnit,
    val distance: DisplayUnit,
    val temperature: DisplayUnit,
    val pressure: DisplayUnit,
    val consumption: DisplayUnit,
) {
    init {
        require(speed.quantity == Quantity.SPEED) { "speed: $speed" }
        require(distance.quantity == Quantity.DISTANCE) { "distance: $distance" }
        require(temperature.quantity == Quantity.TEMPERATURE) { "temperature: $temperature" }
        require(pressure.quantity == Quantity.PRESSURE) { "pressure: $pressure" }
        require(consumption.quantity == Quantity.CONSUMPTION) { "consumption: $consumption" }
    }

    fun unitFor(quantity: Quantity): DisplayUnit = when (quantity) {
        Quantity.SPEED -> speed
        Quantity.DISTANCE -> distance
        Quantity.TEMPERATURE -> temperature
        Quantity.PRESSURE -> pressure
        Quantity.CONSUMPTION -> consumption
    }
}

/** Default table of REQ-UX-220. Hypothesis data; the owner edits [byRegion] and [other], not the code that reads them. */
object RegionalUnitDefaults {
    val other = UnitPreferences(DisplayUnit.KMH, DisplayUnit.KM, DisplayUnit.CELSIUS, DisplayUnit.BAR, DisplayUnit.L_PER_100KM)

    val byRegion: Map<String, UnitPreferences> = mapOf(
        "US" to UnitPreferences(DisplayUnit.MPH, DisplayUnit.MILE, DisplayUnit.FAHRENHEIT, DisplayUnit.PSI, DisplayUnit.MPG_US),
        "GB" to UnitPreferences(DisplayUnit.MPH, DisplayUnit.MILE, DisplayUnit.CELSIUS, DisplayUnit.PSI, DisplayUnit.MPG_UK),
    )

    /** [region] is an ISO 3166 alpha-2 code; null, blank or unknown gives the "every other region" row. */
    fun forRegion(region: String?): UnitPreferences = byRegion[region?.trim()?.uppercase()] ?: other
}

/**
 * Plausible range per quantity, in canonical units, inclusive. A value outside it shows "--" (REQ-UX-222).
 * Data, like the regional table. Pressure allows a negative gauge reading (vacuum) and a fuel rail up to 700000 kPa.
 * Keep it aligned with the range validation of the plugin host (architecture.md section 5.1).
 */
object PlausibleRanges {
    val canonical: Map<Quantity, ClosedFloatingPointRange<Double>> = mapOf(
        Quantity.SPEED to 0.0..500.0,
        Quantity.DISTANCE to 0.0..10_000_000.0,
        Quantity.TEMPERATURE to -100.0..2000.0,
        Quantity.PRESSURE to -200.0..700_000.0,
        Quantity.CONSUMPTION to 0.0..1000.0,
    )

    /** Largest value shown in km/L, mpg US or mpg UK; a tiny L/100 km would otherwise give a huge number. */
    const val MAX_INVERSE_CONSUMPTION_SHOWN = 1000.0
}
