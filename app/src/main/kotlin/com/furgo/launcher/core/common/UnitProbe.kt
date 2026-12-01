package com.furgo.launcher.core.common

/**
 * What the head unit reports about itself (REQ-SYS-230). A null field means the unit did not answer.
 * Rule: no device, vehicle or user identifiers and no location. [features] holds system feature names only.
 */
data class UnitProbeValues(
    val apiLevel: Int?,
    val lowRamFlag: Boolean?,
    val totalMemBytes: Long?,
    val features: Set<String>?,
    val windowWidthPx: Int?,
    val windowHeightPx: Int?,
    val densityDpi: Int?,
)

interface UnitProbe {
    fun read(): UnitProbeValues
}
