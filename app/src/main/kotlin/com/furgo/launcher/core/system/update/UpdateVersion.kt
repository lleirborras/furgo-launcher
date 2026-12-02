package com.furgo.launcher.core.system.update

enum class VersionComparison { EQUAL, NEWER, OLDER, MALFORMED }

/**
 * Compares dotted numeric versions ("1.4", "2.0.1"; 1 to 6 parts of 1 to 9 ASCII digits). A missing
 * trailing part counts as 0, so "1.2" equals "1.2.0". Leading zeros are accepted
 * ("01.2" equals "1.2"). Anything else is MALFORMED. Never throws.
 * NEWER means [offered] is newer than [installed].
 */
fun compareVersions(installed: String, offered: String): VersionComparison {
    val a = parseVersion(installed) ?: return VersionComparison.MALFORMED
    val b = parseVersion(offered) ?: return VersionComparison.MALFORMED
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (y != x) return if (y > x) VersionComparison.NEWER else VersionComparison.OLDER
    }
    return VersionComparison.EQUAL
}

private const val MAX_PARTS = 6
private const val MAX_DIGITS = 9

private fun parseVersion(text: String): List<Int>? {
    if (text.length > MAX_PARTS * (MAX_DIGITS + 1)) return null
    val parts = text.split('.')
    if (parts.size > MAX_PARTS) return null
    val out = ArrayList<Int>(parts.size)
    for (p in parts) {
        if (p.isEmpty() || p.length > MAX_DIGITS || !p.all { it in '0'..'9' }) return null
        out.add(p.toInt())
    }
    return out
}
