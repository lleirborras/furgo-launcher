package com.furgo.launcher.core.signals.units

import java.math.BigDecimal
import java.math.RoundingMode

enum class Quantity { SPEED, DISTANCE, TEMPERATURE, PRESSURE, CONSUMPTION }

/**
 * The only place that holds conversion constants (REQ-UX-221). Canonical units follow ADR-0005:
 * km/h, km, degrees C, kPa, L/100 km. Every unit converts to and from its quantity's canonical unit.
 */
enum class DisplayUnit(
    val quantity: Quantity,
    val symbol: String,
    private val toCanonicalFn: (Double) -> Double,
    private val fromCanonicalFn: (Double) -> Double,
) {
    KMH(Quantity.SPEED, "km/h", { it }, { it }),
    MPH(Quantity.SPEED, "mph", { it * KM_PER_MILE }, { it / KM_PER_MILE }),
    MPS(Quantity.SPEED, "m/s", { it * 3.6 }, { it / 3.6 }),

    KM(Quantity.DISTANCE, "km", { it }, { it }),
    MILE(Quantity.DISTANCE, "mi", { it * KM_PER_MILE }, { it / KM_PER_MILE }),

    CELSIUS(Quantity.TEMPERATURE, "°C", { it }, { it }),
    FAHRENHEIT(Quantity.TEMPERATURE, "°F", { (it - 32.0) / 1.8 }, { it * 1.8 + 32.0 }),
    KELVIN(Quantity.TEMPERATURE, "K", { it - 273.15 }, { it + 273.15 }),

    KPA(Quantity.PRESSURE, "kPa", { it }, { it }),
    PA(Quantity.PRESSURE, "Pa", { it / 1000.0 }, { it * 1000.0 }),
    BAR(Quantity.PRESSURE, "bar", { it * 100.0 }, { it / 100.0 }),
    PSI(Quantity.PRESSURE, "psi", { it * KPA_PER_PSI }, { it / KPA_PER_PSI }),

    L_PER_100KM(Quantity.CONSUMPTION, "L/100 km", { it }, { it }),
    KM_PER_L(Quantity.CONSUMPTION, "km/L", { 100.0 / it }, { 100.0 / it }),
    MPG_US(Quantity.CONSUMPTION, "mpg US", { MPG_US_FACTOR / it }, { MPG_US_FACTOR / it }),
    MPG_UK(Quantity.CONSUMPTION, "mpg UK", { MPG_UK_FACTOR / it }, { MPG_UK_FACTOR / it });

    fun toCanonical(value: Double): Double = toCanonicalFn(value)
    fun fromCanonical(canonical: Double): Double = fromCanonicalFn(canonical)

    private companion object {
        const val KM_PER_MILE = 1.609344
        const val KPA_PER_PSI = 6.894757293168

        // 100 km per (litres per mile) with the US and imperial gallon.
        const val MPG_US_FACTOR = 100.0 * 3.785411784 / KM_PER_MILE
        const val MPG_UK_FACTOR = 100.0 * 4.54609 / KM_PER_MILE
    }
}

/** Sample quality as the broker reports it (architecture.md: live, stale, unsupported, source offline). */
enum class SampleQuality { LIVE, STALE, UNSUPPORTED, SOURCE_OFFLINE }

/** Number and unit are separate so the UI can size them apart (screens.md: numeral 72 sp, unit 24 sp). */
data class FormattedValue(val number: String, val unit: String) {
    val text: String get() = "$number $unit"
}

object UnitFormat {
    const val PLACEHOLDER = "--"

    fun convert(canonicalValue: Double, to: DisplayUnit): Double = to.fromCanonical(canonicalValue)

    /**
     * Converts [canonical] (the canonical unit of [unit]'s quantity) and rounds it for display.
     * Returns "--" with the unit when the sample is not live, missing, NaN, infinite or not convertible (REQ-UX-222).
     */
    fun format(canonical: Double?, quality: SampleQuality, unit: DisplayUnit): FormattedValue {
        val missing = FormattedValue(PLACEHOLDER, unit.symbol)
        if (quality != SampleQuality.LIVE || canonical == null || !canonical.isFinite()) return missing
        val shown = unit.fromCanonical(canonical)
        if (!shown.isFinite()) return missing
        return FormattedValue(round(shown, decimals(unit.quantity)), unit.symbol)
    }

    // Pressure precision is not fixed by REQ-UX-222; one decimal keeps bar readable.
    private fun decimals(q: Quantity): Int = when (q) {
        Quantity.SPEED, Quantity.TEMPERATURE -> 0
        Quantity.DISTANCE, Quantity.CONSUMPTION, Quantity.PRESSURE -> 1
    }

    private fun round(value: Double, decimals: Int): String =
        BigDecimal(value).setScale(decimals, RoundingMode.HALF_UP).toPlainString()
}
