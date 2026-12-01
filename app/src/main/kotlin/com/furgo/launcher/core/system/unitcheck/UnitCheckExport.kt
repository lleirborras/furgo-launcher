package com.furgo.launcher.core.system.unitcheck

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
 * stored location; no requirement yet covers identifier redaction in exports (spec follow-up).
 */
object UnitCheckExport {
    const val HEADER = "Unit check"
    const val REDACTED = "[removed]"
    const val SECTION_PREFIX = "[section] "
    const val MAX_FIELD_CHARS = 256
    const val MAX_LINES = 64
    const val MAX_SECTIONS = 32

    fun text(report: UnitCapabilityReport, registry: UnitCheckRegistry): String {
        val out = StringBuilder(HEADER).append('\n')
        val coreLines = report.lines()
        for (line in coreLines) {
            out.append(line.label)
            if (line.reported) out.append(UnitCapabilityReport.REPORTED_SUFFIX)
            out.append(": ").append(clean(line.value, allowPackageNames = false)).append('\n')
        }
        val coreLabels = coreLines.map { it.label.lowercase() }.toSet()
        for (entry in registry.snapshot().take(MAX_SECTIONS)) {
            out.append('\n')
            val section = try {
                render(entry, coreLabels)
            } catch (e: Exception) {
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
            require(name.isNotBlank() && name.lowercase() !in coreLabels) { "bad label" }
            out.append(name)
            if (line.reported) out.append(UnitCapabilityReport.REPORTED_SUFFIX)
            out.append(": ").append(clean(line.value, entry.allowPackageNames)).append('\n')
        }
        return out.toString()
    }

    /** Titles and labels of plugin sections: cleaned, with ':' and "(reported)" removed so they cannot pose as core lines. */
    private fun label(text: String): String =
        reportedText.replace(clean(text, allowPackageNames = false), "").replace(':', '-').trim()

    private val reportedText = Regex("\\( *reported *\\)", RegexOption.IGNORE_CASE)

    private const val ALNUM = "A-Za-z0-9"
    private const val VIN_CHAR = "A-HJ-NPR-Za-hj-npr-z0-9"

    private val email = Regex("(?<![\\p{L}\\p{N}._%+-])[\\p{L}\\p{N}._%+-]{1,64}@[\\p{L}\\p{N}.-]{1,255}")
    private val vin = Regex("(?<![$ALNUM])(?:[$VIN_CHAR][ -]?){16}[$VIN_CHAR](?![$ALNUM])")
    private val dms = Regex(
        "[0-9]{1,3} ?° ?(?:[0-9]{1,2}(?:[.,][0-9]+)? ?['′’] ?)?" +
            "(?:[0-9]{1,2}(?:[.,][0-9]+)? ?(?:[\"″”]|'') ?)?[NSEWnsew]?",
    )
    private val decimalCoordinate = Regex("(?<![0-9.,])-?[0-9]{1,3}[.,][0-9]{3,}(?![0-9])")

    /** Seven or more digits with up to two separator characters between them: phone, IMEI, serial. */
    private val phone = Regex("(?<![0-9])\\+?[0-9](?:[ ().-]{0,2}[0-9]){6,}")
    private val isoDate = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
    private val dottedVersion = Regex("[0-9]{1,2}(?:\\.[0-9]{1,2}){3,}")
    private val packageName = Regex("(?<![\\p{L}\\p{N}_.])\\p{L}[\\p{L}\\p{N}_]*(?:\\.\\p{L}[\\p{L}\\p{N}_]*)+")
    private val dropped = Regex("[\\p{Cf}]")
    private val lineBreaks = Regex("[\\p{Cc}\\p{Zl}\\p{Zp}]+")

    /**
     * Bounds the text first, normalises it (NFKC, no format or control characters), then removes
     * email, VIN, coordinate, phone and package-name patterns. Only explicit classes and lookarounds
     * are used, so the JVM and Android regex engines agree.
     */
    internal fun clean(text: String, allowPackageNames: Boolean): String {
        val bounded = text.take(MAX_FIELD_CHARS)
        val normal = Normalizer.normalize(bounded, Normalizer.Form.NFKC).take(MAX_FIELD_CHARS)
        var s = lineBreaks.replace(dropped.replace(normal, ""), " ").trim()
        s = email.replace(s, REDACTED)
        s = vin.replace(s, REDACTED)
        s = dms.replace(s, REDACTED)
        s = decimalCoordinate.replace(s, REDACTED)
        s = phone.replace(s) { if (isBenign(it.value)) it.value else REDACTED }
        if (!allowPackageNames) s = packageName.replace(s, REDACTED)
        return s
    }

    private fun isBenign(run: String) = isoDate.matches(run) || dottedVersion.matches(run)
}
