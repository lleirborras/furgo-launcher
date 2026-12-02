package com.furgo.launcher.core.system.privacy

import com.furgo.launcher.core.common.FileSystem
import java.io.IOException

/**
 * A position kept at the precision the launcher needs (REQ-SYS-221). The only ways to get one are
 * [LocationPrivacy.round] and [LastLocationStore.load], and the store accepts nothing else, so a
 * full-precision coordinate has no path to disk.
 */
class RoundedLocation private constructor(
    private val latScaled: Long,
    private val lonScaled: Long,
    val decimals: Int,
) {
    init {
        require(decimals in 0..LocationPrivacy.PERSISTED_DECIMALS) { "decimals out of range" }
        val scale = pow10(decimals).toLong()
        val maxLat = (LocationPrivacy.MAX_LATITUDE * scale).toLong()
        val maxLon = (LocationPrivacy.MAX_LONGITUDE * scale).toLong()
        require(latScaled in -maxLat..maxLat) { "latitude out of range" }
        require(lonScaled in -maxLon..maxLon) { "longitude out of range" }
    }

    val latitude: Double get() = latScaled / pow10(decimals)
    val longitude: Double get() = lonScaled / pow10(decimals)

    /** Locale-independent "lat, lon" with exactly [decimals] decimals, for the opt-in export line. */
    fun text(): String = "${plain(latScaled)}, ${plain(lonScaled)}"

    internal fun fileText(): String = "${plain(latScaled)},${plain(lonScaled)}"

    private fun plain(scaled: Long): String {
        val digits = Math.abs(scaled).toString().padStart(decimals + 1, '0')
        val whole = digits.substring(0, digits.length - decimals)
        val sign = if (scaled < 0) "-" else ""
        return if (decimals == 0) sign + whole else "$sign$whole.${digits.substring(digits.length - decimals)}"
    }

    override fun equals(other: Any?): Boolean =
        other is RoundedLocation && latScaled == other.latScaled && lonScaled == other.lonScaled && decimals == other.decimals

    override fun hashCode(): Int = 31 * (31 * latScaled.hashCode() + lonScaled.hashCode()) + decimals

    override fun toString(): String = "RoundedLocation(${text()})"

    internal companion object {
        /** The only constructor path; the invariants in `init` hold for every value built here. */
        fun of(latScaled: Long, lonScaled: Long, decimals: Int): RoundedLocation = RoundedLocation(latScaled, lonScaled, decimals)

        fun pow10(decimals: Int): Double = if (decimals == 0) 1.0 else if (decimals == 1) 10.0 else 100.0
    }
}

/** Rounds a position before it is stored (REQ-SYS-221, architecture.md section 15). */
object LocationPrivacy {
    /** Persisted precision: 2 decimal places, about 1 km. Never finer. */
    const val PERSISTED_DECIMALS: Int = 2
    const val MAX_LATITUDE: Double = 90.0
    const val MAX_LONGITUDE: Double = 180.0

    /**
     * Rounds half away from zero to [decimals] places (0 to [PERSISTED_DECIMALS]; anything else throws
     * [IllegalArgumentException]). Returns null, so nothing is stored, when a value is NaN, infinite,
     * or outside latitude -90..90 or longitude -180..180; that also catches swapped arguments such as
     * (2.15, 141.38). The range is checked before rounding, so 89.996 becomes 90.00 and 179.999
     * becomes 180.00 (both valid) and nothing can round past a limit. A zero result is never negative.
     */
    fun round(latitude: Double, longitude: Double, decimals: Int = PERSISTED_DECIMALS): RoundedLocation? {
        require(decimals in 0..PERSISTED_DECIMALS) { "decimals must be 0..$PERSISTED_DECIMALS" }
        if (!valid(latitude, MAX_LATITUDE) || !valid(longitude, MAX_LONGITUDE)) return null
        return RoundedLocation.of(scale(latitude, decimals), scale(longitude, decimals), decimals)
    }

    private fun valid(v: Double, limit: Double): Boolean = !v.isNaN() && !v.isInfinite() && v >= -limit && v <= limit

    /** Half away from zero, on the scaled value; a long cannot carry a negative zero. */
    private fun scale(v: Double, decimals: Int): Long {
        val magnitude = Math.floor(Math.abs(v) * RoundedLocation.pow10(decimals) + 0.5).toLong()
        return if (v < 0) -magnitude else magnitude
    }
}

/**
 * Last known position, on the unit only. [save] rounds first and writes only the rounded text.
 * [load] reads defensively: a file that is not exactly "lat,lon" in range with 2 decimals is treated
 * as absent and deleted, so a full-precision file from a bug or an older build is never read back or
 * exported. Not thread-safe; call from one background thread. [path] follows the [FileSystem]
 * contract and must not clash with an ADR-0011 state file.
 */
class LastLocationStore(private val files: FileSystem, private val path: String = DEFAULT_PATH) {
    /** False when the position was rejected by [LocationPrivacy.round] or the write failed. Never throws on I/O. */
    fun save(latitude: Double, longitude: Double): Boolean {
        val rounded = LocationPrivacy.round(latitude, longitude) ?: return false
        return try {
            val temp = "$path.tmp"
            files.write(temp, (rounded.fileText() + "\n").toByteArray(Charsets.US_ASCII))
            files.sync(temp)
            files.rename(temp, path)
            files.syncDirectory()
            true
        } catch (e: IOException) {
            false
        }
    }

    fun load(): RoundedLocation? {
        val bytes = try {
            files.read(path)
        } catch (e: IOException) {
            return null
        } ?: return null
        val parsed = if (bytes.size > MAX_FILE_BYTES) null else parse(String(bytes, Charsets.US_ASCII))
        if (parsed == null) {
            try {
                files.delete(path)
            } catch (e: IOException) {
                // the file stays, and stays unread
            }
        }
        return parsed
    }

    fun clear() {
        try {
            files.delete(path)
        } catch (e: IOException) {
            // best effort
        }
        try {
            files.delete("$path.tmp")
        } catch (e: IOException) {
            // best effort
        }
    }

    private fun parse(text: String): RoundedLocation? {
        val match = FILE_FORMAT.matchEntire(text) ?: return null
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lon = match.groupValues[2].toDoubleOrNull() ?: return null
        return LocationPrivacy.round(lat, lon)
    }

    companion object {
        const val DEFAULT_PATH = "last-location.txt"
        private const val MAX_FILE_BYTES = 64
        private const val COORD = "(?!-0\\.00)-?(?:0|[1-9][0-9]{0,2})\\.[0-9]{2}"
        private val FILE_FORMAT = Regex("($COORD),($COORD)\n")
    }
}
