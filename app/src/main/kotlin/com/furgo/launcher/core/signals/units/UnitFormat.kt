package com.furgo.launcher.core.signals.units

import com.furgo.launcher.core.signals.SampleQuality
import com.furgo.launcher.core.signals.units.format.LocaleNumberFormat
import java.util.Locale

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

    val isInverseConsumption: Boolean get() = this == KM_PER_L || this == MPG_US || this == MPG_UK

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

/** Number and unit are separate so the UI can size them apart (screens.md: numeral 72 sp, unit 24 sp). */
data class FormattedValue(val number: String, val unit: String, val quality: SampleQuality) {
    /** True for a simulated sample: the widget shows the demo marker (REQ-ENG-015). */
    val simulated: Boolean get() = quality == SampleQuality.SIMULATED

    val text: String get() = "$number $unit"
}

object UnitFormat {
    const val PLACEHOLDER = "--"

    fun convert(canonicalValue: Double, to: DisplayUnit): Double = to.fromCanonical(canonicalValue)

    /**
     * Converts [canonical] (the canonical unit of [unit]'s quantity) and rounds it for display.
     * Returns "--" with the unit when the sample is not live, missing, NaN, infinite or not convertible (REQ-UX-222).
     * The number uses [locale]'s separators, grouping and digits (REQ-UX-224); the placeholder is the same in every locale.
     * [Locale.ROOT] (the default) keeps the plain legacy text without grouping. UI callers must pass the configuration locale.
     * Grouping can be misread across locales (de-DE "1.234" is one thousand two hundred thirty-four, en-US "1.234" is about one),
     * so the reading rule stays in the glance checklist T-083.
     */
    fun format(canonical: Double?, quality: SampleQuality, unit: DisplayUnit, locale: Locale = Locale.ROOT): FormattedValue {
        val missing = FormattedValue(PLACEHOLDER, unit.symbol, quality)
        // SIMULATED formats like LIVE; the demo marker is the widget's job.
        if (quality != SampleQuality.LIVE && quality != SampleQuality.SIMULATED) return missing
        if (canonical == null || !canonical.isFinite()) return missing
        if (canonical !in PlausibleRanges.canonical.getValue(unit.quantity)) return missing
        val shown = unit.fromCanonical(canonical)
        if (!shown.isFinite()) return missing
        if (unit.isInverseConsumption && shown > PlausibleRanges.MAX_INVERSE_CONSUMPTION_SHOWN) return missing
        return FormattedValue(LocaleNumberFormat.format(shown, decimals(unit), locale, grouping = locale != Locale.ROOT), unit.symbol, quality)
    }

    // Pressure precision is not fixed by REQ-UX-222: one decimal, except whole Pa.
    private fun decimals(unit: DisplayUnit): Int = when (unit.quantity) {
        Quantity.SPEED, Quantity.TEMPERATURE -> 0
        Quantity.PRESSURE -> if (unit == DisplayUnit.PA) 0 else 1
        Quantity.DISTANCE, Quantity.CONSUMPTION -> 1
    }
}
