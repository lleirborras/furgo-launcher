package com.furgo.launcher.core.system.unitcheck

import com.furgo.launcher.core.system.privacy.LocationRedactor
import com.furgo.launcher.core.system.privacy.RoundedLocation
import java.text.Normalizer

/** A titled block of lines that another domain adds to the unit check export. */
data class UnitCheckSection(val title: String, val lines: List<UnitCheckLine>)

/**
 * The one way other domains add sections to the export. A section is built on each export, so it
 * shows current values. Sections follow the core report in registration order.
 */
class UnitCheckRegistry {
    internal class Entry(val id: String, val allowPackageNames: Boolean, val provider: () -> UnitCheckSection)

    private val entries = LinkedHashMap<String, Entry>()

    /**
     * [id] is 1 to 32 characters of letters, digits, '_' or '-'. Package names survive in line values
     * only when [allowPackageNames] is true, which is the registering code's decision, not the line's.
     * Throws [IllegalArgumentException] for a bad or taken [id], or when [UnitCheckExport.MAX_SECTIONS] is reached.
     */
    @Synchronized
    fun register(id: String, allowPackageNames: Boolean = false, provider: () -> UnitCheckSection) {
        require(ID_PATTERN.matches(id)) { "bad section id" }
        require(id !in entries) { "section id already registered: $id" }
        require(entries.size < UnitCheckExport.MAX_SECTIONS) { "too many sections" }
        entries[id] = Entry(id, allowPackageNames, provider)
    }

    /** A copy taken under the lock; callers run the providers outside it. */
    @Synchronized
    internal fun snapshot(): List<Entry> = entries.values.toList()

    private companion object {
        val ID_PATTERN = Regex("[A-Za-z0-9_-]{1,32}")
    }
}

/**
 * Plain-text export of the unit check. Fixed field order.
 *
 * Redaction here is a backstop only. The real control is that producers pass typed values (numbers,
 * enums, booleans) and never free text from the vehicle, the user or an account. REQ-SYS-221 covers
 * stored location (best-effort heuristic, see [LocationRedactor]); REQ-SYS-223 covers identifier
 * redaction in diagnostics exports. The local log export shares this pass through [redactFreeText].
 */
object UnitCheckExport {
    const val HEADER = "Unit check"
    const val REDACTED = LocationRedactor.REDACTED
    const val LOCATION_LABEL = "Last location (rounded)"
    const val SECTION_PREFIX = "[section] "
    const val MAX_FIELD_CHARS = 256
    const val SCAN_CHARS = 1024
    const val MAX_LINES = 64
    const val MAX_SECTIONS = 32

    /**
     * [includedLocation] is the user's opt-in (REQ-SYS-221). Null by default, so the export has no
     * coordinates. When set, its rounded text is added as [LOCATION_LABEL] after the core lines. Free
     * text from sections is redacted either way, so a section cannot carry a position past the option.
     */
    fun text(report: UnitCapabilityReport, registry: UnitCheckRegistry, includedLocation: RoundedLocation? = null): String {
        val out = StringBuilder(HEADER).append('\n')
        val coreLines = report.lines()
        for (line in coreLines) {
            out.append(line.label)
            if (line.reported) out.append(UnitCapabilityReport.REPORTED_SUFFIX)
            val value = redactFreeText(line.value, allowPackageNames = false)
            out.append(": ").append(value).append('\n')
        }
        if (includedLocation != null) out.append(LOCATION_LABEL).append(": ").append(includedLocation.text()).append('\n')
        val coreLabels = coreLines.map { skeleton(it.label) }.toSet() + reservedSkeleton
        for (entry in registry.snapshot().take(MAX_SECTIONS)) {
            out.append('\n')
            val section = try {
                render(entry, coreLabels)
            } catch (e: Exception) {
                null
            } catch (e: StackOverflowError) {
                null
            }
            if (section == null) {
                out.append(SECTION_PREFIX).append(entry.id).append(": unavailable\n")
            } else {
                out.append(section)
            }
        }
        return out.toString()
    }

    private fun render(entry: UnitCheckRegistry.Entry, coreLabels: Set<String>): String {
        val section = entry.provider()
        val title = label(section.title)
        require(title.isNotBlank() && title.lowercase() != HEADER.lowercase()) { "bad title" }
        val out = StringBuilder(SECTION_PREFIX).append(title).append('\n')
        for (line in section.lines.take(MAX_LINES)) {
            val name = label(line.label)
            val folded = skeleton(name)
            require(name.isNotBlank() && folded !in coreLabels && !folded.startsWith(reservedSkeleton) && !name.startsWith(SECTION_PREFIX)) { "bad label" }
            // A label that only mentions a location is dropped alone; the reserved label rejects the section.
            if (LOCATION_WORD in folded) continue
            out.append(name)
            if (line.reported) out.append(UnitCapabilityReport.REPORTED_SUFFIX)
            out.append(": ").append(clean(line.value, entry.allowPackageNames)).append('\n')
        }
        return out.toString()
    }

    /** Titles and labels of plugin sections: cleaned, with ':' and "(reported)" removed so they cannot pose as core lines. */
    private fun label(text: String): String {
        // Removing "(reported)" can join two halves of a coordinate, so clean again until nothing changes.
        var s = clean(text, allowPackageNames = false)
        repeat(MAX_LABEL_PASSES) {
            val stripped = clean(reportedText.replace(s, ""), allowPackageNames = false)
            if (stripped == s) return s.replace(':', '-').trim()
            s = stripped
        }
        // Still changing after the passes (hostile nesting): no label at all, which the caller rejects.
        return ""
    }

    private const val MAX_LABEL_PASSES = 16

    /**
     * Lowercase letters and digits only, with Cyrillic and Greek look-alikes folded to Latin and
     * i, l, 1, | folded to one letter and 0 to o, for label comparison. Best effort: other look-alikes
     * (for example Cherokee letters) are not folded; the real control is that the
     * location line is added by [text] from a typed value and a section line is always redacted.
     */
    private fun skeleton(text: String): String {
        val folded = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase()
        val out = StringBuilder()
        for (c in folded) {
            val m = CONFUSABLES[c] ?: c
            when {
                m == 'i' || m == 'l' || m == '1' || m == '|' -> out.append('l')
                m == '0' -> out.append('o')
                m.isLetterOrDigit() -> out.append(m)
            }
        }
        return out.toString()
    }

    internal val CONFUSABLES: Map<Char, Char> = mapOf(
        '\u0430' to 'a', '\u0435' to 'e', '\u043E' to 'o', '\u0440' to 'p', '\u0441' to 'c', '\u0445' to 'x',
        '\u0443' to 'y', '\u0456' to 'i', '\u0458' to 'j', '\u0455' to 's', '\u04CF' to 'l', '\u0501' to 'd',
        '\u03BF' to 'o', '\u03B1' to 'a', '\u03B9' to 'i', '\u03BD' to 'v', '\u03C1' to 'p', '\u0131' to 'i',
        '\u043A' to 'k', '\u043C' to 'm', '\u043D' to 'h', '\u0442' to 't', '\u0432' to 'b',
        '\u03B2' to 'b', '\u03B5' to 'e', '\u03BA' to 'k', '\u03C4' to 't', '\u03C5' to 'u', '\u03C7' to 'x',
        '\u03B7' to 'n', '\u03B6' to 'z',        '\u0585' to 'o', '\u0578' to 'n', '\u057D' to 'u', '\u0570' to 'h', '\u0581' to 'g', '\u0575' to 'j',
    )

    private val reservedSkeleton = skeleton(LOCATION_LABEL)
    private val LOCATION_WORD = skeleton("location")

    private val reportedText = Regex("\\( *reported *\\)", RegexOption.IGNORE_CASE)

    private const val ALNUM = "A-Za-z0-9"
    private const val VIN_CHAR = "A-HJ-NPR-Za-hj-npr-z0-9"

    private val email = Regex("(?<![\\p{L}\\p{N}._%+-])[\\p{L}\\p{N}._%+-]{1,64}@[\\p{L}\\p{N}.-]{1,255}")
    private val vin = Regex("(?<![$ALNUM])(?:[$VIN_CHAR][ -]?){16}[$VIN_CHAR](?![$ALNUM])")

    /** Seven or more digits with up to two separator characters between them: phone, IMEI, serial. */
    private val phone = Regex("(?<![0-9])\\+?[0-9](?:[ ().-]{0,2}[0-9]){6,}")
    private val isoDate = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")

    /** At most 4 groups of 1 to 2 digits, first not 0-led: "10.0.19.1" is a version, "06.12.34.56.78" is a phone. */
    private val dottedVersion = Regex("[1-9][0-9]?(?:\\.[0-9]{1,2}){3}")
    private val units = listOf("kHz", "MHz", "GHz", "Hz", "MB", "GB", "KB", "ms", "%")
    private val packageName = Regex("(?<![\\p{L}\\p{N}_.])\\p{L}[\\p{L}\\p{N}_]*(?:\\.\\p{L}[\\p{L}\\p{N}_]*)+")

    /**
     * The REQ-SYS-223 pass for any export: [clean] cut to [maxChars], with the whole value redacted if
     * the regex engine overflows the stack.
     */
    internal fun redactFreeText(text: String, allowPackageNames: Boolean, maxChars: Int = MAX_FIELD_CHARS): String =
        try {
            clean(text, allowPackageNames, maxChars)
        } catch (e: StackOverflowError) {
            REDACTED
        }

    /**
     * Scans a bounded window (SCAN_CHARS), normalises it (NFKC, no format or control characters),
     * removes email, VIN, DMS, phone, decimal-coordinate and package-name patterns, and only then cuts
     * the result to [maxChars], so an identifier straddling the cut leaves no prefix. The window
     * bound keeps the repeating groups of the phone and package patterns shallow, which makes a
     * StackOverflowError unlikely on a normal stack but not impossible on a tiny one (the JVM regex
     * recurses per group); callers therefore catch it and redact the whole value. Phone runs before the decimal rule so "123.456.789" leaves no
     * tail. Only explicit classes and lookarounds are used, so the JVM and Android regex engines agree.
     */
    internal fun clean(text: String, allowPackageNames: Boolean, maxChars: Int = MAX_FIELD_CHARS): String {
        val window = try {
            redactIdentifiers(text.take(SCAN_CHARS))
        } catch (e: RuntimeException) {
            return REDACTED
        }
        var s = LocationRedactor.normalise(window).take(SCAN_CHARS).trim()
        s = email.replace(s, REDACTED)
        s = vin.replace(s) { if (it.value.any { c -> c in '0'..'9' }) REDACTED else it.value }
        s = LocationRedactor.degreeForms(s)
        s = phone.replace(s) { if (isBenign(s, it)) it.value else REDACTED }
        s = LocationRedactor.decimals(s)
        if (!allowPackageNames) s = packageName.replace(s, REDACTED)
        return s.take(maxChars).trim()
    }

    /**
     * Email, VIN and phone patterns run on an [IdentifierFold] copy (marks removed, look-alikes and
     * non-ASCII digits folded) and the matching spans are replaced in the original, before the
     * normaliser can read a mark as a minute or degree sign.
     *
     * A VIN match needs at least one digit, so a long class name such as "SharedPreferences" stays.
     *
     * VIN limits: a VIN that needs the I/O/Q swap is caught only as one token (no space or hyphen)
     * with at least 4 real digits (so "CPU 10 max frequency" stays), so a swapped VIN written with separators is missed; a VIN with one inserted letter is not caught; O look-alikes that are
     * not folded (U+2C9E, U+13A4, U+00D8, U+0398) and Cherokee letters are missed. Over-redaction: with the
     * swap, any single token of 17 letters and digits with 4 digits counts as a VIN. A VIN with separators
     * can over-redact across a neighbouring position.
     *
     * Not covered, tracked in #332: "N 4851.400" with a degree sign, a hemisphere letter before a
     * space-separated pair ("N 35.7 139.7"), "W 054. 9300", MAC addresses and the tails of 16-hex serials.
     * Pre-existing over-redaction kept from master: build ids such as "RQ3A.211001.001" and kernel versions
     * such as "Linux 4.19.232" are removed.
     */
    private fun redactIdentifiers(original: String): String {
        // Over the cap (NFKD can multiply the length) the whole value goes: the caller catches this.
        val fold = IdentifierFold.of(original, SCAN_CHARS)
        val folded = fold.text
        val spans = ArrayList<IntRange>()
        for (m in email.findAll(folded)) spans.add(fold.originalSpan(m.range.first, m.range.last + 1))
        // A VIN has no I, O or Q, so those letters stand in for 1 and 0 in this copy only.
        val vinText = folded.map { c ->
            when (c) {
                'I', 'i' -> '1'
                'O', 'o', 'Q', 'q' -> '0'
                else -> c
            }
        }.joinToString("")
        val location = LocationRedactor.locationSpans(folded)
        // A match plus every position span it touches: a partial overlap would leave the rest of a number
        // or position. The location spans come from patterns run alone, so the sequence in clean() may
        // differ; taking the union is the safe side.
        fun addWithLocation(first: Int, last: Int) {
            spans.add(fold.originalSpan(first, last + 1))
            for (loc in location) {
                if (loc.first <= last && first <= loc.last) spans.add(fold.originalSpan(loc.first, loc.last + 1))
            }
        }
        for (m in vin.findAll(vinText)) {
            // A match that needed the I/O/Q swap must be one token with 4 real digits, so multi-word
            // values such as "CPU 10 max frequency" or "Rockchip RK3566 4GB" stay.
            val real = folded.substring(m.range.first, m.range.last + 1)
            if ((vin.matches(real) && real.any { it in '0'..'9' }) || (real.none { it == ' ' || it == '-' } && real.count { it in '0'..'9' } >= 4)) {
                addWithLocation(m.range.first, m.range.last)
            }
        }
        for (m in phone.findAll(folded)) {
            if (!isBenign(folded, m)) addWithLocation(m.range.first, m.range.last)
        }
        if (spans.isEmpty()) return original
        spans.sortBy { it.first }
        val out = StringBuilder()
        var pos = 0
        for (span in spans) {
            if (span.last < pos) continue
            if (span.first > pos) out.append(original, pos, span.first)
            out.append(REDACTED)
            pos = span.last + 1
        }
        out.append(original, pos, original.length)
        return out.toString()
    }

    private fun isBenign(whole: String, match: MatchResult): Boolean {
        val run = match.value
        if (isoDate.matches(run) || dottedVersion.matches(run)) return true
        return run.all { it in '0'..'9' } && unitFollows(whole, match.range.last + 1)
    }

    private fun unitFollows(whole: String, from: Int): Boolean {
        val start = if (from < whole.length && whole[from] == ' ') from + 1 else from
        return units.any { unit ->
            whole.startsWith(unit, start) && !(start + unit.length < whole.length && whole[start + unit.length].isLetter())
        }
    }
}
