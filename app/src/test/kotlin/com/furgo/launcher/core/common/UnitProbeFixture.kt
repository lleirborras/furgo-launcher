package com.furgo.launcher.core.common

enum class ProbeField { API_LEVEL, LOW_RAM_FLAG, TOTAL_MEM, FEATURES, WINDOW_WIDTH, WINDOW_HEIGHT, DENSITY }

class FakeUnitProbe(private val values: UnitProbeValues) : UnitProbe {
    override fun read(): UnitProbeValues = values
}

/** Builds probe values. Every field starts as a plausible value; [unavailable] makes fields null. */
class UnitProbeFixture {
    private var apiLevel: Int? = 29
    private var lowRamFlag: Boolean? = false
    private var totalMemBytes: Long? = 2L * 1024 * 1024 * 1024
    private var features: Set<String>? = emptySet()
    private var windowWidthPx: Int? = 1280
    private var windowHeightPx: Int? = 720
    private var densityDpi: Int? = 160

    fun apiLevel(value: Int) = apply { apiLevel = value }

    fun lowRam(value: Boolean) = apply { lowRamFlag = value }

    fun totalMemBytes(value: Long) = apply { totalMemBytes = value }

    fun features(vararg names: String) = apply { features = names.toSet() }

    fun window(widthPx: Int, heightPx: Int, densityDpi: Int) = apply {
        windowWidthPx = widthPx
        windowHeightPx = heightPx
        this.densityDpi = densityDpi
    }

    fun unavailable(vararg fields: ProbeField) = apply {
        for (field in fields) {
            when (field) {
                ProbeField.API_LEVEL -> apiLevel = null
                ProbeField.LOW_RAM_FLAG -> lowRamFlag = null
                ProbeField.TOTAL_MEM -> totalMemBytes = null
                ProbeField.FEATURES -> features = null
                ProbeField.WINDOW_WIDTH -> windowWidthPx = null
                ProbeField.WINDOW_HEIGHT -> windowHeightPx = null
                ProbeField.DENSITY -> densityDpi = null
            }
        }
    }

    fun values() = UnitProbeValues(
        apiLevel = apiLevel,
        lowRamFlag = lowRamFlag,
        totalMemBytes = totalMemBytes,
        features = features,
        windowWidthPx = windowWidthPx,
        windowHeightPx = windowHeightPx,
        densityDpi = densityDpi,
    )

    fun build(): UnitProbe = FakeUnitProbe(values())
}
