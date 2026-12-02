package com.furgo.launcher.core.system.unitcheck

import com.furgo.launcher.core.common.UnitProbeFixture
import com.furgo.launcher.core.common.u
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-ENG-031 performance fields of the unit check; REQ-SYS-230 export. */
class UnitCheckPerfTest {
    private class FakeSysfs(private val files: Map<String, String?> = emptyMap(), private val fail: Boolean = false,
        private val failWith: Exception = IOException("denied"),
    ) : SysfsReader {
        val reads = mutableListOf<String>()

        override fun readText(path: String): String? {
            reads += path
            if (fail) throw failWith
            return files[path]
        }
    }

    private fun values(
        api: Int? = 30,
        mem: Int? = 128,
        cpus: Int? = 2,
        status: Int? = 1,
        headroom: Float? = 0.456f,
    ) = PerfProbeValues(api, mem, cpus, status, headroom)

    private fun lines(v: PerfProbeValues, sysfs: SysfsReader = FakeSysfs()): Map<String, String> =
        UnitCheckPerf.section({ v }, sysfs).lines.associate { it.label to it.value }

    private fun freqs(vararg khz: String?) =
        FakeSysfs(khz.withIndex().associate { UnitCheckPerf.cpuFreqPath(it.index) to it.value })

    private fun report(state: UnitStateValues = UnitStateValues(true, true, true, true, null, null)) =
        UnitCapabilityReport.from(UnitProbeFixture().values(), state)

    @Test
    fun `api 30 fills every field`() {
        val l = lines(values(), freqs("1800000\n", "1200000"))
        assertEquals("128 MB", l["Memory class"])
        assertEquals("2", l["Processors"])
        assertEquals("1800 MHz", l["CPU 0 max frequency"])
        assertEquals("1200 MHz", l["CPU 1 max frequency"])
        assertEquals("light", l["Thermal status"])
        assertEquals("46 %", l["Thermal headroom"])
    }

    @Test
    fun `api 29 has status but no headroom`() {
        val l = lines(values(api = 29), freqs("1800000", "1800000"))
        assertEquals("light", l["Thermal status"])
        assertEquals(UnitCheckPerf.NOT_AVAILABLE, l["Thermal headroom"])
    }

    @Test
    fun `api 26 and 28 have neither thermal field`() {
        for (api in listOf(26, 28)) {
            val l = lines(values(api = api), freqs("1800000", "1800000"))
            assertEquals(UnitCheckPerf.NOT_AVAILABLE, l["Thermal status"])
            assertEquals(UnitCheckPerf.NOT_AVAILABLE, l["Thermal headroom"])
            assertEquals("128 MB", l["Memory class"])
        }
    }

    @Test
    fun `unknown api level hides thermal fields`() {
        val l = lines(values(api = null))
        assertEquals(UnitCheckPerf.NOT_AVAILABLE, l["Thermal status"])
        assertEquals(UnitCheckPerf.NOT_AVAILABLE, l["Thermal headroom"])
    }

    @Test
    fun `absent or failing sysfs shows unreadable`() {
        assertEquals(UnitCheckPerf.UNREADABLE, lines(values(), FakeSysfs())["CPU 0 max frequency"])
        val failing = lines(values(), FakeSysfs(fail = true))
        assertEquals(UnitCheckPerf.UNREADABLE, failing["CPU 0 max frequency"])
        assertEquals(UnitCheckPerf.UNREADABLE, failing["CPU 1 max frequency"])
    }

    @Test
    fun `malformed or out of range frequency shows unreadable`() {
        val bad = listOf(
            "", "abc", "-1800000", "18e5", "99999", "6000001", "0", "9".repeat(40), "1800.5", "1800 000",
            u(0x0661) + "800000",
        )
        for (text in bad) {
            val l = lines(values(cpus = 1), freqs(text))
            assertEquals("for '$text'", UnitCheckPerf.UNREADABLE, l["CPU 0 max frequency"])
        }
    }

    @Test
    fun `frequency file longer than 16 chars is unreadable even when in range`() {
        val l = lines(values(cpus = 1), freqs("0000000000001800000"))
        assertEquals(UnitCheckPerf.UNREADABLE, l["CPU 0 max frequency"])
    }

    @Test
    fun `security and runtime exceptions from sysfs show unreadable per core`() {
        for (e in listOf(SecurityException("no"), IllegalStateException("odd"))) {
            val l = lines(values(), FakeSysfs(fail = true, failWith = e))
            assertEquals(UnitCheckPerf.UNREADABLE, l["CPU 0 max frequency"])
            assertEquals(UnitCheckPerf.UNREADABLE, l["CPU 1 max frequency"])
            assertEquals("128 MB", l["Memory class"])
        }
    }

    @Test
    fun `cores past the cap get one not listed line`() {
        val section = UnitCheckPerf.section({ values(cpus = 64) }, FakeSysfs())
        val l = section.lines.associate { it.label to it.value }
        assertEquals(UnitCheckPerf.NOT_LISTED, l["CPU 32-63 max frequency"])
        assertTrue(section.lines.size < UnitCheckExport.MAX_LINES)
        assertEquals(UnitCheckPerf.NOT_LISTED, lines(values(cpus = 33))["CPU 32-32 max frequency"])
        assertFalse(lines(values(cpus = 32)).keys.any { it.startsWith("CPU 32") })
    }

    @Test
    fun `frequency range edges are accepted`() {
        val l = lines(values(), freqs("100000", "6000000"))
        assertEquals("100 MHz", l["CPU 0 max frequency"])
        assertEquals("6000 MHz", l["CPU 1 max frequency"])
    }

    @Test
    fun `out of range memory class and processors show unknown`() {
        for (m in listOf(-1, 0, 15, 2049, Int.MAX_VALUE, Int.MIN_VALUE)) {
            assertEquals("m=$m", UnitCheckPerf.UNKNOWN, lines(values(mem = m))["Memory class"])
        }
        assertEquals("16 MB", lines(values(mem = 16))["Memory class"])
        assertEquals("2048 MB", lines(values(mem = 2048))["Memory class"])
        assertEquals(UnitCheckPerf.UNKNOWN, lines(values(mem = null))["Memory class"])
        for (c in listOf(0, -3, 65, Int.MAX_VALUE)) {
            val l = lines(values(cpus = c))
            assertEquals("c=$c", UnitCheckPerf.UNKNOWN, l["Processors"])
            assertEquals(UnitCheckPerf.UNREADABLE, l["CPU max frequency"])
        }
    }

    @Test
    fun `out of range thermal status and headroom are not available`() {
        for (s in listOf(-1, 7, 99, Int.MAX_VALUE, Int.MIN_VALUE)) {
            assertEquals("s=$s", UnitCheckPerf.NOT_AVAILABLE, lines(values(status = s))["Thermal status"])
        }
        assertEquals("none", lines(values(status = 0))["Thermal status"])
        assertEquals("shutdown", lines(values(status = 6))["Thermal status"])
        for (h in listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -0.1f, 10.1f, 1e30f)) {
            assertEquals("h=$h", UnitCheckPerf.NOT_AVAILABLE, lines(values(headroom = h))["Thermal headroom"])
        }
        assertEquals("0 %", lines(values(headroom = 0f))["Thermal headroom"])
        assertEquals("100 %", lines(values(headroom = 1f))["Thermal headroom"])
        assertEquals("1000 %", lines(values(headroom = 10f))["Thermal headroom"])
    }

    @Test
    fun `core lines are bounded and every read uses the cpufreq path`() {
        val sysfs = FakeSysfs()
        val section = UnitCheckPerf.section({ values(cpus = 64) }, sysfs)
        assertEquals(UnitCheckPerf.MAX_CORE_LINES, sysfs.reads.size)
        assertTrue(sysfs.reads.all { it.startsWith("/sys/devices/system/cpu/cpu") && it.endsWith("/cpufreq/cpuinfo_max_freq") })
        assertTrue(section.lines.size <= UnitCheckExport.MAX_LINES)
        assertEquals("64", section.lines.first { it.label == "Processors" }.value)
    }

    @Test
    fun `no sysfs read when processors unknown`() {
        val sysfs = FakeSysfs()
        UnitCheckPerf.section({ values(cpus = null) }, sysfs)
        assertTrue(sysfs.reads.isEmpty())
    }

    @Test
    fun `export keeps every performance value unredacted and in fixed order`() {
        val registry = UnitCheckRegistry()
        UnitCheckPerf.register(registry, { values() }, freqs("1800000", "1200000"))
        val text = UnitCheckExport.text(report(), registry)
        val tail = text.substringAfter("${UnitCheckExport.SECTION_PREFIX}${UnitCheckPerf.TITLE}\n")
        assertEquals(
            "Memory class (reported): 128 MB\n" +
                "Processors (reported): 2\n" +
                "CPU 0 max frequency: 1800 MHz\n" +
                "CPU 1 max frequency: 1200 MHz\n" +
                "Thermal status: light\n" +
                "Thermal headroom: 46 %\n",
            tail,
        )
        assertFalse(text.contains(UnitCheckExport.REDACTED))
    }

    @Test
    fun `no performance value is ever redacted whatever the reading`() {
        val freqKhz = listOf("100000", "1234567", "1800000", "2208000", "6000000", "1111111", "2222222")
        for (cpus in listOf(1, 2, 8, 33, 64)) for (mem in listOf(16, 128, 512, 1000, 2048)) for (status in 0..6) {
            for (percent in 0..1000 step 7) {
                val registry = UnitCheckRegistry()
                val v = values(mem = mem, cpus = cpus, status = status, headroom = percent / 100f)
                UnitCheckPerf.register(registry, { v }, freqs(*Array(cpus) { freqKhz[it % freqKhz.size] }))
                val text = UnitCheckExport.text(report(), registry)
                assertFalse("cpus=$cpus mem=$mem status=$status percent=$percent:\n$text", text.contains(UnitCheckExport.REDACTED))
            }
        }
    }

    @Test
    fun `export of a failing probe shows unavailable not a crash`() {
        val registry = UnitCheckRegistry()
        UnitCheckPerf.register(registry, { throw IllegalStateException("boom") }, FakeSysfs())
        val text = UnitCheckExport.text(report(), registry)
        assertTrue(text.contains("[section] ${UnitCheckPerf.SECTION_ID}: unavailable"))
    }

    @Test
    fun `section id cannot be registered twice`() {
        val registry = UnitCheckRegistry()
        UnitCheckPerf.register(registry, { values() }, FakeSysfs())
        assertThrows(IllegalArgumentException::class.java) { UnitCheckPerf.register(registry, { values() }, FakeSysfs()) }
    }
}
