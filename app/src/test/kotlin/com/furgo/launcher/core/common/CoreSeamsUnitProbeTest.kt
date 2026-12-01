package com.furgo.launcher.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class CoreSeamsUnitProbeTest {
    private fun nullFields(v: UnitProbeValues): Set<ProbeField> = buildSet {
        if (v.apiLevel == null) add(ProbeField.API_LEVEL)
        if (v.lowRamFlag == null) add(ProbeField.LOW_RAM_FLAG)
        if (v.totalMemBytes == null) add(ProbeField.TOTAL_MEM)
        if (v.features == null) add(ProbeField.FEATURES)
        if (v.windowWidthPx == null) add(ProbeField.WINDOW_WIDTH)
        if (v.windowHeightPx == null) add(ProbeField.WINDOW_HEIGHT)
        if (v.densityDpi == null) add(ProbeField.DENSITY)
    }

    @Test
    fun defaultsAreAllAvailable() {
        val v = UnitProbeFixture().build().read()
        assertNotNull(v.apiLevel)
        assertEquals(emptySet<ProbeField>(), nullFields(v))
    }

    @Test
    fun setValuesAreReturned() {
        val v = UnitProbeFixture().apiLevel(value = 26).lowRam(value = true).totalMemBytes(value = 1024L)
            .features("a", "b").window(widthPx = 800, heightPx = 480, densityDpi = 120).build().read()
        val expected = UnitProbeValues(
            apiLevel = 26,
            lowRamFlag = true,
            totalMemBytes = 1024L,
            features = setOf("a", "b"),
            windowWidthPx = 800,
            windowHeightPx = 480,
            densityDpi = 120,
        )
        assertEquals(expected, v)
    }

    @Test
    fun eachFieldCanBeUnavailableAlone() {
        for (field in ProbeField.values()) {
            assertEquals("$field", setOf(field), nullFields(UnitProbeFixture().unavailable(field).values()))
        }
    }

    @Test
    fun allFieldsCanBeUnavailable() {
        val v = UnitProbeFixture().unavailable(*ProbeField.values()).values()
        val expected = UnitProbeValues(
            apiLevel = null,
            lowRamFlag = null,
            totalMemBytes = null,
            features = null,
            windowWidthPx = null,
            windowHeightPx = null,
            densityDpi = null,
        )
        assertEquals(expected, v)
    }
}
