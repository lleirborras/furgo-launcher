package com.furgo.launcher.core.system.unitcheck

import com.furgo.launcher.core.common.UnitProbe
import com.furgo.launcher.core.common.UnitProbeValues
import com.furgo.launcher.core.system.start.StartPath

/** One value of the unit check: known, or not answered by the unit (REQ-SYS-230). */
sealed interface Reading<out T> {
    data class Known<T>(val value: T) : Reading<T>

    data object Unknown : Reading<Nothing>
}

/** Outcome of the brightness write test; [exportName] is the fixed export text. */
enum class BrightnessWriteResult(val exportName: String) {
    WRITTEN("written"),
    DENIED("denied"),
    FAILED("failed"),
}

/** Launcher and permission state that [UnitProbeValues] does not carry. A null field is unknown. */
data class UnitStateValues(
    val notificationAccess: Boolean?,
    val overlayPermission: Boolean?,
    val multiWindowSupported: Boolean?,
    val defaultHome: Boolean?,
    val lastStartPath: StartPath?,
    val brightnessWrite: BrightnessWriteResult?,
)

/** Second input of the report, next to [UnitProbe]. The Android implementation comes with T-071. */
interface UnitStateProbe {
    fun read(): UnitStateValues
}

/** One export line. [reported] marks a value the firmware can falsify. */
data class UnitCheckLine(
    val label: String,
    val value: String,
    val reported: Boolean = false,
    val allowPackageNames: Boolean = false,
)

data class WindowSize(val widthPx: Int, val heightPx: Int)

/** What this unit reports and allows (REQ-SYS-230). Holds no vehicle, location or user identifier. */
data class UnitCapabilityReport(
    val apiLevel: Reading<Int>,
    val lowRam: Reading<Boolean>,
    val totalMemBytes: Reading<Long>,
    val appWidgetFeature: Reading<Boolean>,
    val notificationAccess: Reading<Boolean>,
    val overlayPermission: Reading<Boolean>,
    val multiWindowSupported: Reading<Boolean>,
    val windowSize: Reading<WindowSize>,
    val densityDpi: Reading<Int>,
    val defaultHome: Reading<Boolean>,
    val lastStartPath: Reading<StartPath>,
    val brightnessWrite: Reading<BrightnessWriteResult>,
) {
    /** False when low-RAM or multi-window unsupported; true only when both are known to allow it. */
    val multiWindowUsable: Reading<Boolean>
        get() {
            val low = (lowRam as? Reading.Known)?.value
            val multi = (multiWindowSupported as? Reading.Known)?.value
            return when {
                low == true || multi == false -> Reading.Known(false)
                low == false && multi == true -> Reading.Known(true)
                else -> Reading.Unknown
            }
        }

    /** The fixed-order lines of the report. */
    fun lines(): List<UnitCheckLine> = listOf(
        UnitCheckLine("Android API level", text(apiLevel) { it.toString() }, reported = true),
        UnitCheckLine("Low-RAM flag", text(lowRam, ::yesNo), reported = true),
        UnitCheckLine("Total memory", text(totalMemBytes) { "${it / BYTES_PER_MB} MB" }, reported = true),
        UnitCheckLine("App widgets", text(appWidgetFeature, ::yesNo), reported = true),
        UnitCheckLine("Notification access", text(notificationAccess, ::granted)),
        UnitCheckLine("Overlay permission", text(overlayPermission, ::granted)),
        UnitCheckLine("Multi-window supported", text(multiWindowSupported, ::yesNo), reported = true),
        UnitCheckLine("Multi-window usable", text(multiWindowUsable, ::yesNo)),
        UnitCheckLine("Window size", text(windowSize) { "${it.widthPx}x${it.heightPx} px" }, reported = true),
        UnitCheckLine("Density", text(densityDpi) { "$it dpi" }, reported = true),
        UnitCheckLine("Default home", text(defaultHome, ::yesNo)),
        UnitCheckLine("Last start", text(lastStartPath) { it.logName }),
        UnitCheckLine("Brightness write", text(brightnessWrite) { it.exportName }),
    )

    private fun <T> text(reading: Reading<T>, format: (T) -> String): String = when (reading) {
        is Reading.Known -> format(reading.value)
        Reading.Unknown -> UNKNOWN_TEXT
    }

    private fun yesNo(value: Boolean) = if (value) "yes" else "no"

    private fun granted(value: Boolean) = if (value) "granted" else "not granted"

    companion object {
        const val UNKNOWN_TEXT = "unknown"
        const val REPORTED_SUFFIX = " (reported)"
        const val APP_WIDGETS_FEATURE = "android.software.app_widgets"
        private const val BYTES_PER_MB = 1024L * 1024L

        fun build(probe: UnitProbe, state: UnitStateProbe): UnitCapabilityReport =
            from(probe.read(), state.read())

        fun from(p: UnitProbeValues, s: UnitStateValues): UnitCapabilityReport {
            val width = p.windowWidthPx
            val height = p.windowHeightPx
            return UnitCapabilityReport(
                apiLevel = reading(p.apiLevel),
                lowRam = reading(p.lowRamFlag),
                totalMemBytes = reading(p.totalMemBytes),
                appWidgetFeature = reading(p.features?.contains(APP_WIDGETS_FEATURE)),
                notificationAccess = reading(s.notificationAccess),
                overlayPermission = reading(s.overlayPermission),
                multiWindowSupported = reading(s.multiWindowSupported),
                windowSize = if (width != null && height != null) Reading.Known(WindowSize(width, height)) else Reading.Unknown,
                densityDpi = reading(p.densityDpi),
                defaultHome = reading(s.defaultHome),
                lastStartPath = reading(s.lastStartPath),
                brightnessWrite = reading(s.brightnessWrite),
            )
        }

        private fun <T : Any> reading(value: T?): Reading<T> = if (value == null) Reading.Unknown else Reading.Known(value)
    }
}
