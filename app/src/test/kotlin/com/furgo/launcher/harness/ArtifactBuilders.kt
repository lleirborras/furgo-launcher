package com.furgo.launcher.harness

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.Adler32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Writers for the planted-violation tests: minimal but well-formed dex, binary XML, resource table and APK bytes. */
object ArtifactBuilders {
    private fun le(size: Int) = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)

    /** A dex file whose type table lists one class descriptor per dotted name. */
    fun dex(vararg classes: String): ByteArray {
        val descriptors = classes.map { "L" + it.replace('.', '/') + ";" }
        val n = descriptors.size
        val stringsOff = 0x70
        val typesOff = stringsOff + n * 4
        val dataOff = typesOff + n * 4
        val data = ByteArrayOutputStream()
        val offsets = ArrayList<Int>()
        for (d in descriptors) {
            offsets += dataOff + data.size()
            require(d.length < 128)
            data.write(d.length)
            data.write(d.toByteArray(Charsets.UTF_8))
            data.write(0)
        }
        val b = le(typesOff + n * 4 + data.size())
        b.put("dex\n035\u0000".toByteArray(Charsets.ISO_8859_1))
        b.position(0x20); b.putInt(b.capacity()); b.putInt(0x70); b.putInt(0x12345678)
        b.position(0x38); b.putInt(n); b.putInt(stringsOff); b.putInt(n); b.putInt(typesOff)
        b.position(stringsOff)
        offsets.forEach { b.putInt(it) }
        for (i in 0 until n) b.putInt(i)
        b.put(data.toByteArray())
        val bytes = b.array()
        val sha = MessageDigest.getInstance("SHA-1").digest(bytes.copyOfRange(32, bytes.size))
        System.arraycopy(sha, 0, bytes, 12, 20)
        val adler = Adler32().apply { update(bytes, 12, bytes.size - 12) }
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).putInt(8, adler.value.toInt())
        return bytes
    }

    fun stringPool(strings: List<String>, utf8: Boolean = false): ByteArray {
        val data = ByteArrayOutputStream()
        val offsets = ArrayList<Int>()
        for (s in strings) {
            offsets += data.size()
            if (utf8) {
                val raw = s.toByteArray(Charsets.UTF_8)
                fun len(n: Int) { if (n < 128) data.write(n) else { data.write((n shr 8) or 0x80); data.write(n and 0xff) } }
                len(s.length); len(raw.size); data.write(raw); data.write(0)
            } else {
                require(s.length < 0x8000)
                data.write(s.length and 0xff); data.write(s.length shr 8)
                s.forEach { data.write(it.code and 0xff); data.write(it.code shr 8) }
                data.write(0); data.write(0)
            }
        }
        while (data.size() % 4 != 0) data.write(0)
        val start = 28 + strings.size * 4
        val b = le(start + data.size())
        b.putShort(1); b.putShort(28); b.putInt(b.capacity()); b.putInt(strings.size); b.putInt(0)
        b.putInt(if (utf8) 0x100 else 0); b.putInt(start); b.putInt(0)
        offsets.forEach { b.putInt(it) }
        b.put(data.toByteArray())
        return b.array()
    }

    /** One element directly under `<manifest>`; the `name` attribute can be put in a wrong namespace or given a wrong resource id. */
    data class El(val tag: String, val name: String?, val nameNs: String? = ANDROID_NS, val nameResId: Int = 0x01010003, val rawDelta: Int = 0)

    fun axml(pkg: String?, elements: List<El>, utf8: Boolean = false, padding: List<String> = emptyList()): ByteArray {
        val strings = ArrayList<String>()
        fun s(v: String): Int = strings.indexOf(v).let { if (it >= 0) it else { strings += v; strings.size - 1 } }
        s("name")
        val nameIdx = 0
        val ns = s(ANDROID_NS)
        val manifest = s("manifest")
        val pkgName = s("package")
        val pkgValue = pkg?.let { s(it) }
        val rest = elements.map { Triple(s(it.tag), it.name?.let(::s), it.nameNs?.let(::s)) }
        padding.forEach(::s)
        val pool = stringPool(strings, utf8)
        val out = ByteArrayOutputStream()
        fun chunk(type: Int, header: Int, body: ByteBuffer) {
            val bytes = body.array()
            val b = le(8 + bytes.size)
            b.putShort(type.toShort()); b.putShort(header.toShort()); b.putInt(b.capacity()); b.put(bytes)
            out.write(b.array())
        }
        out.write(pool)
        val resIds = le(4).also { it.putInt(elements.firstOrNull { e -> e.nameNs == ANDROID_NS }?.nameResId ?: 0x01010003) }
        chunk(0x0180, 8, resIds)
        fun start(tagIdx: Int, attrs: List<IntArray>) {
            val b = le(8 + 20 + attrs.size * 20)
            b.putInt(1); b.putInt(-1) // line, comment
            b.putInt(-1); b.putInt(tagIdx); b.putShort(20); b.putShort(20); b.putShort(attrs.size.toShort()); b.putShort(0); b.putShort(0); b.putShort(0)
            attrs.forEach { a -> b.putInt(a[0]); b.putInt(a[1]); b.putInt(a[2] + (a.getOrNull(3) ?: 0)); b.putShort(8); b.put(0); b.put(3); b.putInt(a[2]) }
            chunk(0x0102, 16, b)
        }
        fun end(tagIdx: Int) { val b = le(16); b.putInt(1); b.putInt(-1); b.putInt(-1); b.putInt(tagIdx); chunk(0x0103, 16, b) }
        start(manifest, if (pkgValue != null) listOf(intArrayOf(-1, pkgName, pkgValue)) else emptyList())
        for ((i, e) in elements.withIndex()) {
            val (tag, nameVal, nsIdx) = rest[i]
            start(tag, if (nameVal != null) listOf(intArrayOf(nsIdx ?: -1, nameIdx, nameVal, elements[i].rawDelta)) else emptyList())
            end(tag)
        }
        end(manifest)
        val body = out.toByteArray()
        val b = le(8 + body.size)
        b.putShort(3); b.putShort(8); b.putInt(b.capacity()); b.put(body)
        return b.array()
    }

    /** A resources.arsc whose single package has the given resource names. */
    fun arsc(vararg keys: String): ByteArray {
        val global = stringPool(emptyList())
        val keyPool = stringPool(keys.toList())
        val pkg = le(288 + keyPool.size)
        pkg.putShort(0x0200); pkg.putShort(288); pkg.putInt(pkg.capacity()); pkg.putInt(0x7f)
        pkg.position(276); pkg.putInt(288)
        pkg.position(288); pkg.put(keyPool)
        val b = le(12 + global.size + pkg.capacity())
        b.putShort(2); b.putShort(12); b.putInt(b.capacity()); b.putInt(1)
        b.put(global); b.put(pkg.array())
        return b.array()
    }

    fun apk(file: File, entries: Map<String, ByteArray>): File {
        ZipOutputStream(file.outputStream()).use { z ->
            for ((name, bytes) in entries) { z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() }
        }
        return file
    }

    /** A clean release APK: one dex with first-party and library classes, a packaged manifest and a resource table. */
    fun cleanEntries(
        classes: List<String> = listOf("com.furgo.launcher.core.common.Clock", "kotlin.Unit"),
        elements: List<El> = listOf(El("activity", ".MainActivity")),
        keys: List<String> = listOf("app_name"),
    ): MutableMap<String, ByteArray> = linkedMapOf(
        "AndroidManifest.xml" to axml("com.furgo.launcher", elements),
        "classes.dex" to dex(*classes.toTypedArray()),
        "resources.arsc" to arsc(*keys.toTypedArray()),
    )
}
