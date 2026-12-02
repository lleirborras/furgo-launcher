package com.furgo.launcher.core.system.privacy

import java.text.Normalizer

/**
 * Removes text that looks like a geographic position (REQ-SYS-221). BEST EFFORT: this is a heuristic
 * over free text, not a proof. It fails toward redaction, so it also removes some harmless numbers such
 * as "1.25" or "N 5". The real control is that producers pass typed values and never a position; a
 * position leaves the unit only as a [RoundedLocation] the user chose to include.
 *
 * Recognised: decimal degrees with 2 or more decimals ('.' or ',' as the mark, optional sign including
 * U+2212), pairs of 1-decimal numbers, a number beside an N/S/E/W letter in either order, and
 * degrees-minutes-seconds with degree signs, "deg", prime and double-prime marks (common Unicode
 * variants), whatever separator (space, comma, semicolon, slash) sits between latitude and longitude.
 * Text is normalised first (NFKC, format characters removed, control characters to spaces). Input over
 * [MAX_INPUT_CHARS] is cut and the rest removed. Known misses: positions written as bare integers or
 * as words, and digits in scripts that NFKC leaves alone. Dotted versions such as "10.0.19.1" are kept.
 */
object LocationRedactor {
    const val REDACTED = "[removed]"
    const val MAX_INPUT_CHARS = 4096

    private const val SIGN = "[-+\u2212\u2012-\u2015]?"
    private const val DEG = "(?:[\u00B0\u00BA\u02DA\u2218\u2070\u030A]|[Dd][Ee][Gg](?:[Rr][Ee][Ee][Ss]?)?)"
    private const val MIN = "['\u2032\u2019\u2018\u00B4\u02B9\u0301`]"
    private const val SEC = "(?:[\"\u2033\u201D\u201C]|$MIN$MIN)"
    private const val NUM = "[0-9]{1,3}(?:[.,][0-9]+)?"
    private const val HEMI = "[NSEWnsew]"

    private val degreeForms = Regex(
        "$SIGN[0-9]{1,3} ?$DEG ?(?:[0-9]{1,2}(?:[.,][0-9]+)? ?$MIN ?)?" +
            "(?:[0-9]{1,2}(?:[.,][0-9]+)? ?$SEC ?)?$HEMI?",
    )
    private val minuteForms = Regex(
        "$SIGN[0-9]{1,3} ?$MIN ?(?:[0-9]{1,2}(?:[.,][0-9]+)? ?(?:$SEC|$MIN)? ?)?$HEMI?",
    )
    private val hemisphereBefore = Regex("(?<![\\p{L}\\p{N}])[NSEW] ?$SIGN$NUM(?![0-9])")
    private val hemisphereAfter = Regex("(?<![0-9.])$NUM ?[NSEW](?![\\p{L}\\p{N}])")
    private val hemisphereAfterDecimal = Regex("(?<![0-9.])[0-9]{1,3}[.,][0-9]+ ?$HEMI(?![\\p{L}\\p{N}])")

    private val decimal = Regex(
        "(?<![0-9.])$SIGN[0-9]{1,3}(?:[.,][0-9]{3,}|[.,][0-9]{2}(?![0-9]|\\.[0-9]))",
    )
    private val oneDecimalPair = Regex(
        "(?<![0-9.])$SIGN[0-9]{1,3}\\.[0-9] ?[,;/ ] ?$SIGN[0-9]{1,3}\\.[0-9](?![0-9])",
    )

    private val dropped = Regex("[\\p{Cf}]")
    private val lineBreaks = Regex("[\\p{Cc}\\p{Zl}\\p{Zp}]+")

    /** Normalised and cut text: the form every pattern runs on. */
    internal fun normalise(text: String): String {
        val normal = Normalizer.normalize(text.take(MAX_INPUT_CHARS), Normalizer.Form.NFKC)
        val s = lineBreaks.replace(dropped.replace(normal, ""), " ")
        return if (text.length > MAX_INPUT_CHARS) "$s $REDACTED" else s
    }

    /** Applies every pattern; returns the normalised text with each match replaced by [REDACTED]. */
    fun redact(text: String): String = decimals(degreeForms(normalise(text)))

    /** Degree, minute, second and letter-marked forms. Run before phone-number removal. */
    internal fun degreeForms(s: String): String {
        var out = degreeForms.replace(s, REDACTED)
        out = minuteForms.replace(out, REDACTED)
        out = hemisphereAfterDecimal.replace(out, REDACTED)
        out = hemisphereBefore.replace(out, REDACTED)
        return hemisphereAfter.replace(out, REDACTED)
    }

    /** Plain decimal numbers. Run after phone-number removal so "123.456.789" leaves no tail. */
    internal fun decimals(s: String): String = decimal.replace(oneDecimalPair.replace(s, REDACTED), REDACTED)
}
