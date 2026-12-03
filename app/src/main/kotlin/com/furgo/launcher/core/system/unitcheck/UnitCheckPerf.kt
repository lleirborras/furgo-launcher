package com.furgo.launcher.core.system.unitcheck

import java.io.IOException

/**
 * Absolute-path text reads of system files (sysfs). Returns null when the file is absent; throws when unreadable.
 *
 * Implementations must read at most 64 bytes, accept only paths under `/sys/`, and must not block the
 * main thread. [UnitCheckPerf.section] reads files, so it must not run on the main thread either.
 * The cpu0..cpu(n-1) numbering used by the section is a diagnostics-only assumption: offline cores
 * may be missed.
 */
interface SysfsReader {
    @Throws(IOException::class)
    fun readText(path: String): String?
}

/**
 * What the unit reports about performance, before validation. A null field is unanswered.
 * [thermalStatus] is the raw `PowerManager` status int; [thermalHeadroom] the raw headroom float. The section shows headroom as a whole percent (1.0 = 100 %).
 */
data class PerfProbeValues(
    val apiLevel: Int?,
    val memoryClassMb: Int?,
    val processors: Int?,
    val thermalStatus: Int?,
    val thermalHeadroom: Float?,
)

fun interface PerfProbe {
    fun read(): PerfProbeValues
}

/**
 * Performance section of the unit check (REQ-ENG-031). Nothing is estimated: a value that is missing,
 * malformed or outside its plausible range shows the fixed text of its field.
 */
object UnitCheckPerf {
    const val SECTION_ID = "performance"
    const val TITLE = "Performance"
    const val UNKNOWN = "unknown"
    const val UNREADABLE = "unreadable"
    const val NOT_AVAILABLE = "not available"
    const val NOT_LISTED = "not listed"

    const val MIN_MEMORY_CLASS_MB = 16
    const val MAX_MEMORY_CLASS_MB = 2048
    const val MIN_PROCESSORS = 1
    const val MAX_PROCESSORS = 64

    /** Cores listed in the export; the rest get one "not listed" line, which bounds the line count. */
    const val MAX_CORE_LINES = 32
    const val MIN_FREQ_KHZ = 100_000L
    const val MAX_FREQ_KHZ = 6_000_000L
    const val MAX_FREQ_FILE_CHARS = 16
    const val MIN_THERMAL_API = 29
    const val MIN_HEADROOM_API = 30
    const val MAX_HEADROOM = 10f

    /** Index is the `PowerManager.THERMAL_STATUS_*` value. */
    private val thermalNames = listOf("none", "light", "moderate", "severe", "critical", "emergency", "shutdown")

    fun cpuFreqPath(core: Int): String = "/sys/devices/system/cpu/cpu$core/cpufreq/cpuinfo_max_freq"

    fun register(registry: UnitCheckRegistry, probe: PerfProbe, sysfs: SysfsReader) {
        registry.register(SECTION_ID) { section(probe, sysfs) }
    }

    fun section(probe: PerfProbe, sysfs: SysfsReader): UnitCheckSection {
        val v = probe.read()
        val processors = v.processors?.takeIf { it in MIN_PROCESSORS..MAX_PROCESSORS }
        val lines = ArrayList<UnitCheckLine>()
        lines += UnitCheckLine("Memory class", memoryClass(v.memoryClassMb), reported = true)
        lines += UnitCheckLine("Processors", processors?.toString() ?: UNKNOWN, reported = true)
        if (processors == null) {
            lines += UnitCheckLine("CPU max frequency", UNREADABLE)
        } else {
            for (core in 0 until minOf(processors, MAX_CORE_LINES)) {
                lines += UnitCheckLine("CPU $core max frequency", maxFrequency(sysfs, core))
            }
            if (processors > MAX_CORE_LINES) {
                val range = if (processors - 1 == MAX_CORE_LINES) "$MAX_CORE_LINES" else "$MAX_CORE_LINES-${processors - 1}"
                lines += UnitCheckLine("CPU $range max frequency", NOT_LISTED)
            }
        }
        lines += UnitCheckLine("Thermal status", thermalStatus(v.apiLevel, v.thermalStatus))
        lines += UnitCheckLine("Thermal headroom", headroom(v.apiLevel, v.thermalHeadroom))
        return UnitCheckSection(TITLE, lines)
    }

    private fun memoryClass(mb: Int?): String =
        if (mb != null && mb in MIN_MEMORY_CLASS_MB..MAX_MEMORY_CLASS_MB) "$mb MB" else UNKNOWN

    private fun maxFrequency(sysfs: SysfsReader, core: Int): String {
        val raw = try {
            sysfs.readText(cpuFreqPath(core))
        } catch (e: Exception) {
            null
        } ?: return UNREADABLE
        val text = raw.trim()
        if (text.isEmpty() || text.length > MAX_FREQ_FILE_CHARS || !text.all { it in '0'..'9' }) return UNREADABLE
        val khz = text.toLongOrNull() ?: return UNREADABLE
        return if (khz in MIN_FREQ_KHZ..MAX_FREQ_KHZ) "${khz / 1000} MHz" else UNREADABLE
    }

    private fun thermalStatus(api: Int?, status: Int?): String {
        if (api == null || api < MIN_THERMAL_API || status == null) return NOT_AVAILABLE
        return thermalNames.getOrNull(status) ?: NOT_AVAILABLE
    }

    private fun headroom(api: Int?, value: Float?): String {
        if (api == null || api < MIN_HEADROOM_API || value == null) return NOT_AVAILABLE
        if (value.isNaN() || value.isInfinite() || value < 0f || value > MAX_HEADROOM) return NOT_AVAILABLE
        // Whole percent with a unit: a decimal such as "0.85" would look like a coordinate to the export redactor.
        return "${Math.round(value * 100f)} %"
    }
}
