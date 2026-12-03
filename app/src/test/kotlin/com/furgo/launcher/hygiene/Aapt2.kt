package com.furgo.launcher.hygiene

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document
import org.w3c.dom.Element

/** A referenced xml resource: its resource [name] and every document the reference can resolve to. */
class Resolution(val name: String, val docs: List<Element>)

/** Source of the xml resources a manifest references (`@xml/<name>` or, packaged, `@0x7f010002`). */
interface XmlResources {
    /** Null when the reference resolves to nothing. Problems on the way are added to [out]. */
    fun resolve(ref: String, out: MutableList<Violation>): Resolution?
}

/** Reads `<name>.xml` from the first directory that has it. Used for source files and fixtures. */
class DirResources(private val dirs: List<File>) : XmlResources {
    override fun resolve(ref: String, out: MutableList<Violation>): Resolution? {
        val name = ref.takeIf { it.startsWith("@xml/") }?.removePrefix("@xml/") ?: return null
        val file = dirs.map { File(it, "$name.xml") }.firstOrNull { it.isFile } ?: return null
        return Resolution(name, listOfNotNull(SafeXml.parse(file, out)?.documentElement))
    }
}

/**
 * Reads what ships, from the proto form of a linked `.ap_` (`aapt2 convert --output-format proto`).
 * The resource table must give the xml resource exactly one configuration, unqualified, of type
 * file (no alias, no qualifier variants), so no library or extra-directory copy can differ.
 */
class ApkResources(private val apk: ProtoApk) : XmlResources {
    private val table: List<ResEntry> by lazy { ProtoTable.parse(apk.entry("resources.pb")) }

    override fun resolve(ref: String, out: MutableList<Violation>): Resolution? {
        val matches = try {
            when {
                ref.startsWith("@0x") -> {
                    val id = ref.removePrefix("@0x").toLong(16)
                    table.filter { it.type == "xml" && it.id == id }
                }
                ref.startsWith("@xml/") -> table.filter { it.type == "xml" && it.name == ref.removePrefix("@xml/") }
                else -> return null
            }
        } catch (e: Exception) {
            out += Violation(Rule.XML_REJECTED, "resources.pb: ${e.javaClass.simpleName}")
            return Resolution(ref, emptyList())
        }
        if (matches.isEmpty()) return null
        val entry = matches.singleOrNull()
        val config = entry?.configs?.singleOrNull()
        if (entry != null && entry.overlayable) {
            out += Violation(Rule.OVERLAYABLE_RESOURCE, "$ref is overlayable, so a runtime overlay could replace it")
        }
        if (entry == null || config == null || config.qualified || config.file == null || config.fileType != PROTO_XML) {
            out += Violation(
                Rule.RESOURCE_UNRESOLVED,
                "$ref must have exactly one unqualified configuration of type file; table has: " +
                    matches.joinToString("; ") { e -> e.configs.joinToString { it.describe() } },
            )
            return Resolution(matches.first().name, emptyList())
        }
        val bytes = apk.entries[config.file]
        if (bytes == null) {
            out += Violation(Rule.RESOURCE_UNRESOLVED, "$ref -> ${config.file} is not in the apk")
            return Resolution(entry.name, emptyList())
        }
        return try {
            Resolution(entry.name, listOf(XmlProto.decode(bytes)))
        } catch (e: Exception) {
            out += Violation(Rule.XML_REJECTED, "${config.file}: ${e.javaClass.simpleName}: ${e.message}")
            Resolution(entry.name, emptyList())
        }
    }

    private companion object {
        const val PROTO_XML = 3L
    }
}

class ProtoException(message: String) : Exception(message)

/** One field of a protobuf message. [varint] is set for wire type 0, [bytes] for wire type 2. */
class PbField(val number: Int, val wire: Int, val varint: Long, val bytes: ByteArray)

/** Minimal protobuf wire-format reader (no dependency, ADR-0012). Malformed input throws [ProtoException]. */
object Pb {
    fun parse(data: ByteArray): List<PbField> {
        val out = mutableListOf<PbField>()
        var i = 0
        fun varint(): Long {
            var result = 0L
            var shift = 0
            while (true) {
                if (i >= data.size || shift > 63) throw ProtoException("bad varint")
                val b = data[i++].toInt()
                result = result or ((b and 0x7f).toLong() shl shift)
                if (b and 0x80 == 0) return result
                shift += 7
            }
        }
        while (i < data.size) {
            val tag = varint()
            val number = (tag ushr 3)
            if (number < 1 || number > Int.MAX_VALUE) throw ProtoException("bad field number")
            when (val wire = (tag and 7).toInt()) {
                0 -> out += PbField(number.toInt(), wire, varint(), EMPTY)
                1 -> out += PbField(number.toInt(), wire, 0, take(data, i, 8).also { i += 8 })
                5 -> out += PbField(number.toInt(), wire, 0, take(data, i, 4).also { i += 4 })
                2 -> {
                    val len = varint()
                    if (len < 0 || len > data.size - i) throw ProtoException("bad length")
                    out += PbField(number.toInt(), wire, 0, take(data, i, len.toInt()).also { i += len.toInt() })
                }
                else -> throw ProtoException("unsupported wire type $wire")
            }
        }
        return out
    }

    private fun take(data: ByteArray, from: Int, n: Int): ByteArray {
        if (n > data.size - from) throw ProtoException("truncated field")
        return data.copyOfRange(from, from + n)
    }

    private val EMPTY = ByteArray(0)

    /** Fields numbered [n]; a known field with another wire type is malformed. */
    private fun List<PbField>.of(n: Int, wire: Int): List<PbField> {
        val all = filter { it.number == n }
        if (all.any { it.wire != wire }) throw ProtoException("field $n has an unexpected wire type")
        return all
    }

    /** The one occurrence of a singular field; a repeated singular field is malformed. */
    fun List<PbField>.single(n: Int, wire: Int): PbField? {
        val all = of(n, wire)
        if (all.size > 1) throw ProtoException("field $n is repeated")
        return all.firstOrNull()
    }

    fun List<PbField>.str(n: Int): String? = single(n, 2)?.let { f ->
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(f.bytes)).toString()
    }

    fun List<PbField>.msg(n: Int): List<PbField>? = single(n, 2)?.let { parse(it.bytes) }

    fun List<PbField>.msgs(n: Int): List<List<PbField>> = of(n, 2).map { parse(it.bytes) }

    fun List<PbField>.varint(n: Int): Long? = single(n, 0)?.varint
}

/** Decodes aapt2 proto `XmlNode` (Resources.proto) into a DOM tree. */
object XmlProto {
    private const val MAX_DEPTH = 64

    fun decode(bytes: ByteArray): Element {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument()
        val root = with(Pb) { Pb.parse(bytes).msg(1) } ?: throw ProtoException("no root element")
        return element(doc, root, 0)
    }

    private fun element(doc: Document, f: List<PbField>, depth: Int): Element = with(Pb) {
        if (depth > MAX_DEPTH) throw ProtoException("too deep")
        val name = f.str(3) ?: throw ProtoException("element without name")
        val el = doc.createElementNS(f.str(2)?.ifEmpty { null }, name)
        for (decl in f.msgs(1)) {
            val prefix = decl.str(1).orEmpty()
            el.setAttributeNS(
                ManifestHygieneChecker.XMLNS_NS,
                if (prefix.isEmpty()) "xmlns" else "xmlns:$prefix",
                decl.str(2).orEmpty(),
            )
        }
        val seen = mutableSetOf<Pair<String, String>>()
        for (a in f.msgs(4)) {
            val ns = a.str(1).orEmpty()
            val attrName = a.str(2) ?: throw ProtoException("attribute without name")
            if (!seen.add(ns to attrName)) throw ProtoException("duplicate attribute $attrName")
            val (value, stringOnly) = attributeValue(a)
            val uri = ns.ifEmpty { null }
            el.setAttributeNS(uri, qualified(ns, attrName), value)
            val node = el.getAttributeNodeNS(uri, attrName)
            if (stringOnly) node.setUserData(ManifestHygieneChecker.STRING_ONLY, true, null)
            a.varint(5)?.let { node.setUserData(ManifestHygieneChecker.RES_ID, it, null) }
        }
        for (child in f.msgs(5)) {
            val childEl = child.msg(1)
            // Text nodes (the host in <domain>) carry nothing the rules read, so they are dropped.
            if (childEl != null) el.appendChild(element(doc, childEl, depth + 1))
        }
        el
    }

    private fun qualified(ns: String, name: String) = when (ns) {
        "" -> name
        ManifestHygieneChecker.ANDROID_NS -> "android:$name"
        else -> "n${Integer.toHexString(ns.hashCode())}:$name"
    }

    /**
     * The value, and whether it is only a string. The platform reads a boolean attribute from the
     * compiled item and ignores a string, so a string never counts as `false`.
     */
    private fun attributeValue(a: List<PbField>): Pair<String, Boolean> = with(Pb) {
        val item = a.msg(6) ?: return (a.str(3).orEmpty()) to true
        item.msg(7)?.varint(8)?.let { return (if (it != 0L) "true" else "false") to false }
        item.msg(1)?.let { ref ->
            ref.varint(2)?.let { return "@0x%08x".format(it) to false }
            ref.str(3)?.let { return "@$it" to false }
        }
        item.msg(2)?.str(1)?.let { return it to true }
        "<compiled>" to false
    }
}

class ResConfig(val qualified: Boolean, val file: String?, val fileType: Long?) {
    fun describe() = (if (qualified) "qualified " else "") + (file?.let { "file $it" } ?: "non-file value")
}

class ResEntry(val id: Long, val type: String, val name: String, val configs: List<ResConfig>, val overlayable: Boolean)

/** Decodes the parts of aapt2 proto `ResourceTable` needed to resolve an xml resource. */
object ProtoTable {
    fun parse(bytes: ByteArray): List<ResEntry> = with(Pb) {
        val out = mutableListOf<ResEntry>()
        for (pkg in Pb.parse(bytes).msgs(2)) {
            val pid = pkg.msg(1)?.varint(1) ?: throw ProtoException("package without id")
            for (type in pkg.msgs(3)) {
                val tid = type.msg(1)?.varint(1) ?: 0L
                val tname = type.str(2) ?: throw ProtoException("type without name")
                for (entry in type.msgs(3)) {
                    val eid = entry.msg(1)?.varint(1) ?: 0L
                    val configs = entry.msgs(6).map { cv ->
                        val file = cv.msg(2)?.msg(4)?.msg(5)
                        ResConfig(
                            qualified = cv.single(1, 2)?.bytes?.isNotEmpty() == true,
                            file = file?.str(1),
                            fileType = file?.varint(2) ?: 0L,
                        )
                    }
                    out += ResEntry(
                        (pid shl 24) or (tid shl 16) or eid,
                        tname,
                        entry.str(2) ?: throw ProtoException("entry without name"),
                        configs,
                        entry.msg(5) != null,
                    )
                }
            }
        }
        out
    }
}

/** The files of a proto-format `.ap_`: `AndroidManifest.xml`, `resources.pb` and the files under `res`. */
class ProtoApk(val entries: Map<String, ByteArray>) {
    fun entry(name: String): ByteArray = entries[name] ?: throw ProtoException("$name is not in the apk")

    fun manifest(): Element = XmlProto.decode(entry("AndroidManifest.xml"))

    fun with(name: String, bytes: ByteArray) = ProtoApk(entries + (name to bytes))

    companion object {
        private const val MAX_ENTRIES = 2000
        private const val MAX_BYTES = 32L * 1024 * 1024

        /** Reads the zip with caps on entry count and total bytes (the input is build output, but be safe). */
        fun open(file: File): ProtoApk = ZipFile(file).use { zip ->
            val files = zip.entries().asSequence().filter { !it.isDirectory }.toList()
            if (files.size > MAX_ENTRIES) throw ProtoException("too many zip entries")
            var total = 0L
            ProtoApk(
                files.associate { entry ->
                    val bytes = zip.getInputStream(entry).use { input ->
                        val buffer = ByteArrayOutputStream()
                        val chunk = ByteArray(8192)
                        while (true) {
                            val n = input.read(chunk)
                            if (n < 0) break
                            total += n
                            if (total > MAX_BYTES) throw ProtoException("zip is too large")
                            buffer.write(chunk, 0, n)
                        }
                        buffer.toByteArray()
                    }
                    entry.name to bytes
                },
            )
        }
    }
}

object Aapt2 {
    /** The aapt2 that AGP itself uses (passed by Gradle as `hygiene.aapt2`); fails closed when absent. */
    fun locate(path: String?): File {
        val file = path?.let(::File)
        if (file == null || !file.canExecute()) {
            throw AssertionError(
                "aapt2 not found (hygiene.aapt2=$path). The manifest hygiene test needs AGP's aapt2 to read the " +
                    "packaged resources and does not skip.",
            )
        }
        return file
    }

    /** Converts a linked `.ap_` to proto format. Fails with a clear message when the `.ap_` is absent. */
    fun convert(aapt2: File, linked: File): ProtoApk {
        if (!linked.isFile) {
            throw AssertionError("linked resources not found: $linked (run the variant's process<Variant>Resources task)")
        }
        val out = File.createTempFile("hygiene", ".ap_")
        val err = File.createTempFile("hygiene", ".err")
        try {
            val process = ProcessBuilder(
                aapt2.absolutePath, "convert", "--output-format", "proto", "-o", out.absolutePath, linked.absolutePath,
            ).redirectErrorStream(true).redirectOutput(err).start()
            if (!process.waitFor(120, TimeUnit.SECONDS) || process.exitValue() != 0) {
                process.destroyForcibly()
                throw AssertionError("aapt2 convert failed for $linked: ${err.readText().take(500)}")
            }
            return ProtoApk.open(out)
        } finally {
            out.delete()
            err.delete()
        }
    }
}
