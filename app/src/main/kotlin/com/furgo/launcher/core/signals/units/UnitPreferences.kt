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
