package com.furgo.launcher.hygiene

import java.io.ByteArrayOutputStream

/** Tiny protobuf writer for planting structures that source xml cannot produce. Field numbers as in Resources.proto. */
object PbW {
    private fun varint(v: Long): ByteArray {
        val out = ByteArrayOutputStream()
        var x = v
        while (x and 0x7fL.inv() != 0L) {
            out.write(((x and 0x7f) or 0x80).toInt())
            x = x ushr 7
        }
        out.write(x.toInt())
        return out.toByteArray()
    }

    fun vi(n: Int, v: Long) = varint((n.toLong() shl 3)) + varint(v)

    fun len(n: Int, vararg parts: ByteArray): ByteArray {
        val body = parts.fold(ByteArray(0)) { a, b -> a + b }
        return varint((n.toLong() shl 3) or 2) + varint(body.size.toLong()) + body
    }

    fun str(n: Int, s: String) = len(n, s.toByteArray())

    /** XmlAttribute. Exactly one of [value], [bool] or [ref] is normally given; [value] may accompany the others. */
    fun attr(name: String, ns: String = "", value: String? = null, bool: Boolean? = null, ref: Long? = null): ByteArray {
        val parts = mutableListOf(str(1, ns), str(2, name))
        if (value != null) parts += str(3, value)
        if (bool != null) parts += len(6, len(7, vi(8, if (bool) 1 else 0)))
        if (ref != null) parts += len(6, len(1, vi(2, ref)))
        return len(4, *parts.toTypedArray())
    }

    fun el(
        name: String,
        ns: String = "",
        decls: List<Pair<String, String>> = emptyList(),
        attrs: List<ByteArray> = emptyList(),
        children: List<ByteArray> = emptyList(),
    ): ByteArray = len(
        1,
        *decls.map { len(1, str(1, it.first), str(2, it.second)) }.toTypedArray(),
        str(2, ns),
        str(3, name),
        *attrs.toTypedArray(),
        *children.map { len(5, it) }.toTypedArray(),
    )

    /** The root `XmlNode` is the element wrapped in field 1; [el] already returns that wrapping. */
    fun document(root: ByteArray): ByteArray = root

    fun androidAttr(name: String, value: String? = null, bool: Boolean? = null, ref: Long? = null) =
        attr(name, ManifestHygieneChecker.ANDROID_NS, value, bool, ref)

    /** A `resources.pb` with one package 0x7f and one xml type; each entry is (entry id, name, config values). */
    fun table(entries: List<Triple<Int, String, List<ByteArray>>>): ByteArray {
        val xmlEntries = entries.map { (id, name, configs) ->
            len(3, len(1, vi(1, id.toLong())), str(2, name), *configs.map { len(6, it) }.toTypedArray())
        }
        return len(2, len(1, vi(1, 127)), str(2, "com.furgo.launcher"), len(3, len(1, vi(1, 1)), str(2, "xml"), *xmlEntries.toTypedArray()))
    }

    fun fileValue(path: String, qualified: Boolean = false) = len(1, *(if (qualified) arrayOf(vi(2, 26)) else emptyArray())) +
        len(2, len(4, len(5, str(1, path), vi(2, 3))))

    fun refValue(id: Long) = len(1) + len(2, len(4, len(1, vi(2, id))))
}
