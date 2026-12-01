package com.furgo.launcher.core.signals.units.format

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/**
 * The only number-formatting call site (REQ-UX-224). Separators and digits come from the locale's
 * default numerals; rounding is half up on the exact decimal value of the double (REQ-UX-222).
 * UI callers must pass the configuration locale. The scan test covers Kotlin and Java sources and numeric
 * format arguments in res XML; it cannot see strings built from templates or a plain toString().
 */
object LocaleNumberFormat {
    fun format(value: Double, decimals: Int, locale: Locale, grouping: Boolean = false): String {
        require(value.isFinite()) { "value must be finite" }
        require(decimals >= 0) { "decimals must not be negative" }
        val rounded = BigDecimal(value).setScale(decimals, RoundingMode.HALF_UP)
        val nf = NumberFormat.getNumberInstance(locale)
        nf.isGroupingUsed = grouping
        nf.minimumFractionDigits = decimals
        nf.maximumFractionDigits = decimals
        nf.roundingMode = RoundingMode.HALF_UP
        return nf.format(rounded)
    }
}
