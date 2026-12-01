package com.furgo.launcher.core.common

/** What the head unit reports about itself. A null field means the unit did not answer. */
data class UnitProbeValues(
    val apiLevel: Int?,
    val lowRamFlag: Boolean?,
    val features: Set<String>?,
    val windowWidthPx: Int?,
    val windowHeightPx: Int?,
    val densityDpi: Int?,
)

interface UnitProbe {
    fun read(): UnitProbeValues
}
