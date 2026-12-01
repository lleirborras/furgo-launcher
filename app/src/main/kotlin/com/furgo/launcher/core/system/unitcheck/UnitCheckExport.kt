package com.furgo.launcher.core.system.unitcheck

/** A titled block of lines that another domain adds to the unit check export. */
data class UnitCheckSection(val title: String, val lines: List<UnitCheckLine>)

/**
 * The one way other domains add sections to the export. A section is built on each export, so it
 * shows current values. Sections follow the core report in registration order.
 */
class UnitCheckRegistry {
    private val providers = LinkedHashMap<String, () -> UnitCheckSection>()

    /** Throws [IllegalArgumentException] when [id] is taken or blank. */
    @Synchronized
    fun register(id: String, provider: () -> UnitCheckSection) {
        require(id.isNotBlank()) { "section id is blank" }
        require(id !in providers) { "section id already registered: $id" }
        providers[id] = provider
    }

    @Synchronized
    fun sections(): List<UnitCheckSection> = providers.values.toList().map { it() }
}

/** Plain-text export of the unit check. Fixed field order; scrubbed of identifiers (REQ-SYS-222). */
object UnitCheckExport {
    const val HEADER = "Unit check"
    const val REDACTED = "[removed]"

    fun text(report: UnitCapabilityReport, registry: UnitCheckRegistry = UnitCheckRegistry()): String {
        val out = StringBuilder(HEADER).append('\n')
        appendLines(out, report.lines())
        for (section in registry.sections()) {
            out.append('\n').append(clean(section.title, allowPackageNames = false)).append('\n')
            appendLines(out, section.lines)
        }
        return out.toString()
    }

    private fun appendLines(out: StringBuilder, lines: List<UnitCheckLine>) {
        for (line in lines) {
            val label = clean(line.label, allowPackageNames = false) +
                if (line.reported) UnitCapabilityReport.REPORTED_SUFFIX else ""
            out.append(label).append(": ").append(clean(line.value, line.allowPackageNames)).append('\n')
        }
    }

    private val vin = Regex("\\b[A-HJ-NPR-Z0-9]{17}\\b")
    private val email = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+")
    private val phone = Regex("\\+\\d[\\d\\s().-]{5,}\\d|\\b\\d{2,4}(?:[\\s.-]\\d{2,4}){2,}\\b")
    private val coordinate = Regex("-?\\d{1,3}\\.\\d{4,}")
    private val packageName = Regex("\\b[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*){2,}\\b")
    private val control = Regex("\\p{Cntrl}+")

    /** Defense in depth for text from other domains: one line, no VIN, mail, phone, coordinate or package name. */
    internal fun clean(text: String, allowPackageNames: Boolean): String {
        var s = control.replace(text, " ").trim()
        s = email.replace(s, REDACTED)
        s = vin.replace(s, REDACTED)
        s = phone.replace(s, REDACTED)
        s = coordinate.replace(s, REDACTED)
        if (!allowPackageNames) s = packageName.replace(s, REDACTED)
        return s
    }
}
