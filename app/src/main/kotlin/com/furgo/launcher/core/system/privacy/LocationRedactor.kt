package com.furgo.launcher.core.system.privacy

import java.text.Normalizer

/**
 * Removes text that looks like a geographic position (REQ-SYS-221). BEST EFFORT: this is a heuristic
 * over free text, not a proof. It fails toward redaction, so it also removes some harmless text: numbers
 * such as "1.25", "N 5" or "1o", a timestamp with 3 or more fractional digits ("12:30:45.123"), a
 * number list such as "12.25", durations such as "5d 3m", sentence numbers such as "step 3. 14", underscored numbers such as "v1_23", and a digit followed by a degree mark. The
 * real control is that producers pass typed values and never a position; a position leaves the unit
 * only as a [RoundedLocation] the user chose to include.
 *
 * Recognised: decimal degrees with 2 or more decimals ('.', ',', middle dot, Arabic decimal mark or
 * '_' as the mark, a single space around a non-comma mark, leading zeros, optional sign including
 * U+2212), pairs of 1-decimal numbers, a number beside an N/S/E/W letter in either order, and
 * NMEA ddmm.mmmm with a hemisphere letter, degrees-minutes-seconds with degree signs, "deg", d/m/s letters, prime marks, or ' ', ':' and '-'
 * between the parts when a hemisphere letter follows. Separators between latitude and longitude do not
 * matter. Text is normalised first: NFKC, degree-like signs and the combining ring, acute and double acute
 * mapped to degree, minute and second signs, format characters and invisible fillers (U+115F, U+1160,
 * U+3164, U+FFA0, U+2800) removed, combining marks next to a digit, decimal mark or degree sign removed
 * (see "Combining marks" below), control characters turned into spaces, then percent-encoded '.', ',' and '-'
 * decoded.
 * Input over [MAX_INPUT_CHARS] is cut and the rest removed.
 *
 * Known misses: integer E6/E7 forms (48856600), digits in scripts that NFKC leaves alone, other
 * encodings (base64, hex, URL-encoded beyond the three characters above), positions in words, a
 * position split across fields or lines, positions with 0 or 1 decimals and no hemisphere or pair
 * shape, and dotted pairs such as "48.85.2.35", which look like version numbers and are kept. Also
 * missed: plus codes and geohashes, ISO 6709 integer forms (+4851-00221), integer words
 * ("lat 48 lon 2"), "deg/min/sec" spelled out, double percent-encoding (%252E), "48 degree-sign 51 23N" with no
 * minute mark, merged digits such as "12348.8566 N", and a phone number or IMEI split by a mark: a stray
 * combining acute or ring after a digit is read as a minute or degree sign here, so a mark inside an
 * identifier is handled only by the export's identifier pass, not by this class. "1.2.345" is
 * over-redacted. The local log runs the shared export pass on a crash message before its sanitiser turns
 * non-ASCII into '?'; other log entries are typed and bypass the pass when they match the log grammar.
 *
 * Also recognised: NMEA with a hemisphere prefix ("N4851.400 E12221.133") or concatenated
 * ("4851.400N00221.133E"), "lat"/"lon"/"lng" words followed by a decimal number ("lat 48.9 lon 2.4"), and, in
 * [redact] and [dottedTwoDecimalsForm] only (the log path), a short dotted prefix before 2 decimals
 * ("v1.48.85", so versions such as "1.0.23" are removed there).
 *
 * Superscript zero (U+2070) after a digit and before minutes or a hemisphere letter, and U+00B4 after a
 * digit and before minutes, are read as degree signs (otherwise they stay digits or marks).
 *
 * Combining marks: a combining ring, acute or double acute directly after a digit or a degree, minute
 * or second sign, not before a decimal mark and digit and not inside a decimal number, is read as a
 * degree, minute or second sign.
 * Every other combining mark after an ASCII letter, a digit, '.', ',' or those signs, or before a
 * digit, is removed. Trade-off: marks on non-Latin letters stay (Devanagari, Thai), so a coordinate
 * hidden with marks on non-Latin base characters is not seen.
 */
object LocationRedactor {
    const val REDACTED = "[removed]"
    const val MAX_INPUT_CHARS = 4096

    private const val SIGN = "[-+\u2212\u2012-\u2015]?"
    private const val DEG = "(?:\u00B0|[Dd][Ee][Gg](?:[Rr][Ee][Ee][Ss]?)?)"
    private const val MIN = "['\u2032\u2019\u2018\u00B4\u02B9`]"
    private const val SEC = "(?:[\"\u2033\u201D\u201C]|$MIN$MIN)"
    private const val NUM = "[0-9]{1,3}(?:[.,][0-9]+)?"
    private const val HEMI = "[NSEWnsew]"
    private const val MARKS = "[.\u00B7\u066B_]"
    private const val WIDE = "0*[0-9]{1,3}"

    private val degreeForms = Regex(
        "(?<![0-9])$SIGN[0-9]{1,3}(?:[.,][0-9]+)? ?$DEG ?(?:[0-9]{1,2}(?:[.,][0-9]+)? ?$MIN ?)?" +
            "(?:[0-9]{1,2}(?:[.,][0-9]+)? ?$SEC ?)?$HEMI?",
    )
    private val minuteForms = Regex(
        "(?<![0-9])$SIGN[0-9]{1,3} ?$MIN ?(?:[0-9]{1,2}(?:[.,][0-9]+)? ?(?:$SEC|$MIN)? ?)?$HEMI?",
    )
    private val separatedDms = Regex(
        "(?<![0-9])[0-9]{1,3}[ :-][0-9]{1,2}[ :-][0-9]{1,2}(?:[.,][0-9]+)? ?$HEMI(?![\\p{L}\\p{N}])",
    )
    private val letterDms = Regex(
        "(?<![\\p{L}\\p{N}])[0-9]{1,3} ?[Dd] ?[0-9]{1,2}(?:[.,][0-9]+)? ?[Mm]" +
            "(?: ?[0-9]{1,2}(?:[.,][0-9]+)? ?[Ss])?(?: ?$HEMI)?(?![\\p{L}\\p{N}])",
    )
    // A digit may follow the letter, so "4851.400N00221.133E" is read as two parts.
    private val nmea = Regex("(?<![0-9])[0-9]{4,5}\\.[0-9]+ ?,? ?$HEMI(?![\\p{L}])")
    // Without a space it runs before [nmea], so "N4851.400 E12221.133" does not lose its "E" to the suffix rule.
    private val nmeaPrefixedTight = Regex("(?<![\\p{L}\\p{N}])$HEMI[0-9]{4,5}[.,][0-9]+(?![0-9])")
    private val nmeaPrefixed =Regex("(?<![\\p{L}\\p{N}])$HEMI ?[0-9]{4,5}[.,][0-9]+(?![0-9])")
    private val wordForms = Regex(
        "(?<![\\p{L}])(?:lat(?:itude)?|lon(?:g|gitude)?|lng)[ :=]{0,3}$SIGN[0-9]{1,3}[.,][0-9]+(?![0-9])",
        RegexOption.IGNORE_CASE,
    )
    // Log path only: a short dotted prefix before a 2-decimal value ("v1.48.85"); versions there are over-redacted.
    private val dottedTwoDecimals = Regex("(?<![0-9.])[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{2}(?![0-9]|\\.[0-9])")
    private val hemisphereBefore = Regex("(?<![\\p{L}\\p{N}])[NSEW] ?$SIGN$NUM(?![0-9])")
    private val hemisphereAfter = Regex("(?<![0-9.])$NUM ?[NSEW](?![\\p{L}\\p{N}])")
    private val hemisphereAfterDecimal = Regex("(?<![0-9.])[0-9]{1,3}[.,][0-9]+ ?$HEMI(?![\\p{L}\\p{N}])")

    private val decimal = Regex(
        "(?<![0-9])(?:$SIGN$WIDE(?: ?$MARKS ?|,)[0-9]{3,}|" +
            "(?<![0-9]\\.)$SIGN$WIDE(?: ?$MARKS ?|,)[0-9]{2}(?![0-9]|$MARKS[0-9]))",
    )
    private val oneDecimalPair = Regex(
        "(?<![0-9])(?<![0-9]\\.)$SIGN$WIDE\\.[0-9] ?[,;/ ] ?$SIGN$WIDE\\.[0-9](?![0-9])",
    )

    private val toDegree = Regex("[\u00BA\u02DA\u2218\u1D52\u29BE]")
    // A superscript zero is a degree sign only after a digit and before minutes or a hemisphere letter, so a
    // phone number or VIN with one still reads as plain digits after NFKC. Acute accent U+00B4 likewise.
    private const val MINUTES_AHEAD = "[0-9]{1,2}(?:[.,][0-9]+)? ?['\u2032\u2019\u2018`\u00B4\u02B9]"
    private val superscriptDegree = Regex("(?<=[0-9])\u2070(?= ?(?:$MINUTES_AHEAD|[NSEWnsew](?![\\p{L}\\p{N}])))")
    private val acuteDegree = Regex("(?<=[0-9])\u00B4(?=$MINUTES_AHEAD)")
    private val percent = Regex("%2[EeCcDd]")
    private val dropped = Regex("[\\p{Cf}\u115F\u1160\u3164\uFFA0\u2800]")
    private val combiningToMark = Regex("(?<=[0-9\u00B0\u2032\u2033\u030A\u0301\u030B])(?<![0-9][.,][0-9\u030A\u0301\u030B]{0,15})[\u030A\u0301\u030B](?![.,][0-9])")
    // Marks on ASCII letters, digits and decimal marks hide a coordinate, VIN or email; marks on other scripts stay.
    private val adjacentMarks = Regex("(?<=[A-Za-z0-9.,\u00B0\u2032\u2033'\"])\\p{M}++|\\p{M}++(?=[0-9])")
    private val lineBreaks = Regex("[\\p{Cc}\\p{Zl}\\p{Zp}]+")

    private fun degreeSigns(text: String): String =
        acuteDegree.replace(superscriptDegree.replace(toDegree.replace(text, "\u00B0"), "\u00B0"), "\u00B0")

    /** Normalised and cut text: the form every pattern runs on. */
    internal fun normalise(text: String): String {
        val cut = text.take(MAX_INPUT_CHARS)
        val normal = Normalizer.normalize(degreeSigns(cut), Normalizer.Form.NFKC)
        val marked = combiningToMark.replace(dropped.replace(normal, "")) {
            when (it.value[0]) {
                '\u030A' -> "\u00B0"
                '\u0301' -> "\u2032"
                else -> "\u2033"
            }
        }
        val plain = percent.replace(adjacentMarks.replace(marked, "")) {
            when (it.value[2]) {
                'E', 'e' -> "."
                'C', 'c' -> ","
                else -> "-"
            }
        }
        val s = lineBreaks.replace(plain, " ")
        return if (text.length > MAX_INPUT_CHARS) "$s $REDACTED" else s
    }

    /** Applies every pattern; returns the normalised text with each match replaced by [REDACTED]. */
    fun redact(text: String): String = dottedTwoDecimals.replace(decimals(degreeForms(normalise(text))), REDACTED)

    /** The log path's short dotted prefix before 2 decimals ("v1.48.85"), each match replaced by [REDACTED]. */
    internal fun dottedTwoDecimalsForm(s: String): String = dottedTwoDecimals.replace(s, REDACTED)

    /** Degree, minute, second and letter-marked forms. Run before phone-number removal. */
    internal fun degreeForms(s: String): String {
        // Pairs first, so a half-pair rule (lat words, NMEA prefix) cannot cut "lat 48.8, 2.3" in two.
        var out = degreeForms.replace(oneDecimalPair.replace(s, REDACTED), REDACTED)
        out = minuteForms.replace(out, REDACTED)
        out = separatedDms.replace(out, REDACTED)
        out = letterDms.replace(out, REDACTED)
        out = hemisphereAfterDecimal.replace(out, REDACTED)
        out = nmea.replace(nmeaPrefixedTight.replace(out, REDACTED), REDACTED)
        out = nmeaPrefixed.replace(out, REDACTED)
        out = wordForms.replace(out, REDACTED)
        out = hemisphereBefore.replace(out, REDACTED)
        return hemisphereAfter.replace(out, REDACTED)
    }

    /** Spans that any location pattern matches in [s], each pattern run on its own; the spans may overlap. */
    internal fun locationSpans(s: String): List<IntRange> {
        val patterns = listOf(
            degreeForms, minuteForms, separatedDms, letterDms, hemisphereAfterDecimal, nmeaPrefixedTight, nmea,
            nmeaPrefixed, wordForms, hemisphereBefore, hemisphereAfter, decimal, oneDecimalPair,
        )
        val spans = ArrayList<IntRange>()
        for (p in patterns) for (m in p.findAll(s)) spans.add(m.range)
        return spans
    }

    /** Plain decimal numbers. Run after phone-number removal so "123.456.789" leaves no tail. */
    internal fun decimals(s: String): String {
        // A second pass sees the text after the first replacement, so "48.8566.2.3522" loses both halves.
        var out = s
        repeat(DECIMAL_PASSES) {
            val next = decimal.replace(oneDecimalPair.replace(out, REDACTED), REDACTED)
            if (next == out) return out
            out = next
        }
        return out
    }

    private const val DECIMAL_PASSES = 3
}
