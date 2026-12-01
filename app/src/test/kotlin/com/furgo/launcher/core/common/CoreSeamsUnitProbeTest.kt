package com.furgo.launcher.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class CoreSeamsUnitProbeTest {
    private fun nullFields(v: UnitProbeValues): Set<ProbeField> = buildSet {
        if (v.apiLevel == null) add(ProbeField.API_LEVEL)
        if (v.lowRamFlag == null) add(ProbeField.LOW_RAM_FLAG)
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
        val v = UnitProbeFixture().apiLevel(26).lowRam(true).features("a", "b").window(800, 480, 120).build().read()
        assertEquals(UnitProbeValues(26, true, setOf("a", "b"), 800, 480, 120), v)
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
        assertEquals(UnitProbeValues(null, null, null, null, null, null), v)
    }
}
