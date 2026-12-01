package com.furgo.launcher.harness

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.zip.Adler32
import java.util.zip.ZipFile
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

data class Finding(val where: String, val what: String) {
    override fun toString() = "$where: $what"
}

data class ComponentRef(val tag: String, val name: String)

data class ManifestInfo(val pkg: String?, val components: List<ComponentRef>, val instrumentation: List<String>)

/** What a scan looked at, so that callers can reject a scan that saw nothing. */
data class ApkScan(
    val findings: List<Finding>,
    val entries: Int,
    val dexFiles: Int,
    val classes: Int,
    val firstPartyClasses: Int,
    val manifest: ManifestInfo,
    val resourceNames: Int,
)

const val FIRST_PARTY_PREFIX = "com.furgo."
const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

/** Bounds-checked little-endian reads. Every out-of-range access is a ScanRejected, never an index exception. Offsets are Long so sums cannot wrap. */
internal class Bin(val bytes: ByteArray, private val origin: String) {
    val size: Long get() = bytes.size.toLong()
    fun reject(why: String): Nothing = throw ScanRejected("$origin: $why")
    private fun check(o: Long, n: Long) { if (o < 0 || n < 0 || o + n > size) reject("read of $n bytes at $o is outside the data (size $size)") }
    fun u8(o: Long): Int { check(o, 1); return bytes[o.toInt()].toInt() and 0xff }
    fun u16(o: Long): Int { check(o, 2); return u8(o) or (u8(o + 1) shl 8) }
    fun i32(o: Long): Int { check(o, 4); return ByteBuffer.wrap(bytes, o.toInt(), 4).order(ByteOrder.LITTLE_ENDIAN).getInt() }
    fun u32(o: Long): Long = i32(o).toLong() and 0xffffffffL
    fun slice(o: Long, n: Long): ByteArray { check(o, n); return bytes.copyOfRange(o.toInt(), (o + n).toInt()) }

    /** Strict UTF-8: malformed input is rejected instead of replaced. */
    fun utf8(o: Long, n: Long): String {
        check(o, n)
        val dec = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
        try { return dec.decode(ByteBuffer.wrap(bytes, o.toInt(), n.toInt())).toString() } catch (e: CharacterCodingException) { reject("malformed UTF-8 string at $o") }
    }
}

object DexReader {
    /** Descriptors of every type in the type table, as dotted class names; array and primitive types are skipped. */
    fun classNames(bytes: ByteArray, origin: String): List<String> {
        val b = Bin(bytes, "dex $origin")
        if (bytes.size < 0x70) b.reject("shorter than the header")
        val magicOk = b.u8(0) == 'd'.code && b.u8(1) == 'e'.code && b.u8(2) == 'x'.code && b.u8(3) == '\n'.code && b.u8(7) == 0 && (4L..6L).all { b.u8(it) in '0'.code..'9'.code }
        if (!magicOk) b.reject("bad magic")
        if (b.i32(0x24) != 0x70 || b.i32(0x28) != 0x12345678) b.reject("bad header size or endian tag")
        if (b.u32(0x20) != b.size) b.reject("file size field differs from the file")
        val adler = Adler32().apply { update(bytes, 12, bytes.size - 12) }
        if (b.u32(8) != adler.value) b.reject("checksum mismatch")
        val sha = MessageDigest.getInstance("SHA-1").digest(bytes.copyOfRange(32, bytes.size))
        if (!sha.contentEquals(bytes.copyOfRange(12, 32))) b.reject("signature mismatch")
        val strings = b.u32(0x38)
        val stringsOff = b.u32(0x3c)
        val types = b.u32(0x40)
        val typesOff = b.u32(0x44)
        if (stringsOff + strings * 4 > b.size || typesOff + types * 4 > b.size) b.reject("table outside the file")
        fun string(index: Long): String {
            if (index < 0 || index >= strings) b.reject("string index out of range")
            var p = b.u32(stringsOff + index * 4)
            while (b.u8(p) and 0x80 != 0) p++ // skip the uleb128 length
            p++
            val start = p
            while (b.u8(p) != 0) p++
            return b.utf8(start, p - start)
        }
        val out = ArrayList<String>()
        for (i in 0 until types) {
            val d = string(b.u32(typesOff + i * 4))
            if (d.length > 2 && d.startsWith("L") && d.endsWith(";")) out += d.substring(1, d.length - 1).replace('/', '.')
        }
        return out
    }
}

/** Reads a string pool chunk that starts at `start` (shared by binary XML and resources.arsc). */
internal object StringPools {
    fun read(b: Bin, start: Long, limit: Long, what: String): List<String> {
        fun reject(why: String): Nothing = b.reject("$what string pool $why")
        if (start < 0 || start + 28 > limit) reject("outside its chunk")
        if (b.u16(start) != 0x0001) reject("has the wrong chunk type")
        val end = start + b.u32(start + 4)
        if (end > limit || end < start + 28) reject("size outside its chunk")
        val count = b.u32(start + 8)
        if (count > (end - start) / 4) reject("has a bad string count")
        val utf8 = b.u32(start + 16) and 0x100L != 0L
        val base = start + b.u32(start + 20)
        return (0 until count).map { i ->
            var p = base + b.u32(start + 28 + i * 4)
            if (p < start || p >= end) reject("string outside the pool")
            if (utf8) {
                if (b.u8(p++) and 0x80 != 0) p++ // character count, not needed
                var n = b.u8(p++).toLong()
                if (n and 0x80L != 0L) n = ((n and 0x7f) shl 8) or b.u8(p++).toLong()
                if (p + n > end) reject("string outside the pool")
                b.utf8(p, n)
            } else {
                var n = b.u16(p).toLong()
                p += 2
                if (n and 0x8000L != 0L) { n = ((n and 0x7fff) shl 16) or b.u16(p).toLong(); p += 2 }
                if (p + n * 2 > end) reject("string outside the pool")
                String(CharArray(n.toInt()) { b.u16(p + it * 2L).toChar() })
            }
        }
    }
}

/** Reads Android binary XML (the packaged AndroidManifest.xml). Attributes are found by resource id; namespaces are validated. */
object AxmlReader {
    private const val ATTR_NAME_ID = 0x01010003
    private const val TYPE_STRING = 3

    val componentTags = setOf("activity", "activity-alias", "service", "receiver", "provider")

    /** Elements whose android:name is checked when present: the Application class and shared libraries (android.test.*). */
    val optionalNameTags = setOf("application", "uses-library")

    fun qualify(name: String, pkg: String?): String = when {
        name.startsWith(".") -> (pkg ?: "") + name
        !name.contains('.') && pkg != null -> "$pkg.$name"
        else -> name
    }

    fun qualifyFor(tag: String, name: String, pkg: String?): String = if (tag == "uses-library") name else qualify(name, pkg)

    fun read(bytes: ByteArray): ManifestInfo {
        val b = Bin(bytes, "AndroidManifest.xml (binary)")
        if (bytes.size < 8) b.reject("too short")
        if (b.u16(0) != 0x0003 || b.u32(4) != b.size) b.reject("not an XML chunk of the file size")
        var pool: List<String>? = null
        var ids: List<Int>? = null
        var pkg: String? = null
        val comps = ArrayList<Pair<String, String>>()
        val instr = ArrayList<String>()
        var rootSeen = false
        var depth = 0
        var p = b.u16(2).toLong()
        while (p < b.size) {
            val type = b.u16(p)
            val size = b.u32(p + 4)
            if (size < 8 || p + size > b.size) b.reject("bad chunk size")
            val end = p + size
            when (type) {
                0x0001 -> { if (pool != null) b.reject("two string pools"); pool = StringPools.read(b, p, end, "AndroidManifest.xml") }
                0x0180 -> ids = (0 until (size - 8) / 4).map { b.i32(p + 8 + it * 4) }
                0x0102 -> {
                    val pl = pool ?: b.reject("element before string pool")
                    if (p + 36 > end) b.reject("short element chunk")
                    val base = p + 16
                    val tag = pl.getOrNull(b.i32(base + 4)) ?: b.reject("bad element name")
                    val attrStart = b.u16(base + 8).toLong()
                    val attrSize = b.u16(base + 10)
                    val attrCount = b.u16(base + 12)
                    if (attrSize != 20 || base + attrStart + attrCount * 20L > end) b.reject("bad attribute table")
                    var name: String? = null
                    for (i in 0 until attrCount) {
                        val a = base + attrStart + i * 20L
                        val nsIdx = b.i32(a)
                        val nameIdx = b.i32(a + 4)
                        val local = pl.getOrNull(nameIdx) ?: b.reject("bad attribute name")
                        val ns = if (nsIdx == -1) null else pl.getOrNull(nsIdx) ?: b.reject("bad attribute namespace")
                        val resId = ids?.getOrNull(nameIdx)
                        val raw = b.i32(a + 8)
                        val dataType = b.u8(a + 15)
                        val data = b.i32(a + 16)
                        val value = if (dataType == TYPE_STRING) {
                            if (raw != data) b.reject("attribute '$local' has raw string index $raw but typed data $data")
                            pl.getOrNull(data) ?: b.reject("bad string value")
                        } else null
                        if (resId == ATTR_NAME_ID) {
                            if (ns != ANDROID_NS || local != "name") b.reject("attribute with resource id 0x01010003 is '$local' in namespace $ns")
                            name = value ?: b.reject("android:name is not a string")
                        } else if (local == "name" && ns != null) {
                            b.reject(if (ns == ANDROID_NS) "android:name without resource id 0x01010003" else "name attribute in namespace $ns")
                        }
                        if (depth == 0 && tag == "manifest" && local == "package" && ns == null) pkg = value
                    }
                    if (!rootSeen) { if (tag != "manifest") b.reject("root element is '$tag'"); rootSeen = true }
                    if (tag in componentTags) comps += tag to (name ?: b.reject("<$tag> without android:name"))
                    else if (tag in optionalNameTags && name != null) comps += tag to name
                    if (tag == "instrumentation") instr += name ?: "(unnamed)"
                    depth++
                }
                0x0103 -> depth--
            }
            p = end
        }
        if (pool == null || !rootSeen) b.reject("no string pool or no root element")
        return ManifestInfo(pkg, comps.map { ComponentRef(it.first, qualifyFor(it.first, it.second, pkg)) }, instr.map { qualify(it, pkg) })
    }
}

/** Reads a manifest in text form (merged manifest or source-set manifest) with the same namespace discipline as the binary reader. */
object ManifestXml {
    fun read(bytes: ByteArray, origin: String, defaultPackage: String? = null): ManifestInfo {
        val f = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            isXIncludeAware = false
            isExpandEntityReferences = false
        }
        val doc = try { f.newDocumentBuilder().parse(ByteArrayInputStream(bytes)) } catch (e: Exception) { throw ScanRejected("$origin: not well-formed XML (${e.javaClass.simpleName})") }
        val root = doc.documentElement
        if (root.namespaceURI != null || root.localName != "manifest") throw ScanRejected("$origin: root element is not an unqualified <manifest>")
        val pkg = root.getAttributeNode("package")?.value ?: defaultPackage
        val comps = ArrayList<ComponentRef>()
        val instr = ArrayList<String>()
        fun nameOf(e: Element): String? {
            var found: String? = null
            for (i in 0 until e.attributes.length) {
                val a = e.attributes.item(i)
                if (a.localName != "name") continue
                if (a.namespaceURI == ANDROID_NS) found = a.nodeValue
                else if (a.namespaceURI != null || a.nodeName.startsWith("android:")) throw ScanRejected("$origin: name attribute '${a.nodeName}' is not in the android namespace")
            }
            return found
        }
        fun walk(e: Element) {
            val tag = e.localName
            if (e.namespaceURI == null && tag in AxmlReader.componentTags) {
                comps += ComponentRef(tag, AxmlReader.qualify(nameOf(e) ?: throw ScanRejected("$origin: <$tag> without android:name"), pkg))
            } else if (e.namespaceURI == null && tag in AxmlReader.optionalNameTags) {
                nameOf(e)?.let { comps += ComponentRef(tag, AxmlReader.qualifyFor(tag, it, pkg)) }
            }
            if (e.namespaceURI == null && tag == "instrumentation") instr += AxmlReader.qualify(nameOf(e) ?: "(unnamed)", pkg)
            var c = e.firstChild
            while (c != null) { if (c is Element) walk(c); c = c.nextSibling }
        }
        walk(root)
        return ManifestInfo(pkg, comps, instr)
    }
}

/** Components declared in debug or test source sets and in no other source set, from `src/<set>/AndroidManifest.xml`. */
object SourceSetManifests {
    class Result(val debugOnly: Set<String>, val setsRead: List<String>)

    fun debugOnlyComponents(srcDir: File, namespace: String): Result {
        val sets = srcDir.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }
        val debug = HashSet<String>()
        val other = HashSet<String>()
        val read = ArrayList<String>()
        for (s in sets) {
            val m = File(s, "AndroidManifest.xml")
            if (!m.isFile) continue
            read += s.name
            val names = ManifestXml.read(m.readBytes(), m.path, namespace).components.map { it.name }
            if (Names.isDebugOrTestSet(s.name)) debug += names else other += names
        }
        return Result(debug - other, read)
    }
}

/** First-party resource and asset names: the files under `src/<set>/res` and `src/<set>/assets` of every set that can ship. */
object SourceResources {
    class Result(val findings: List<Finding>, val filesScanned: Int)

    fun scan(srcDir: File, rules: RuleSet): Result {
        val findings = ArrayList<Finding>()
        var n = 0
        for (set in srcDir.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }) {
            if (Names.isDebugOrTestSet(set.name)) continue
            for (top in listOf("res", "assets")) {
                val root = File(set, top)
                if (!root.isDirectory) continue
                root.walkTopDown().filter { it.isFile }.forEach { f ->
                    n++
                    val rel = top + "/" + f.relativeTo(root).invariantSeparatorsPath
                    rules.harnessWord(rel)?.let { findings += Finding("src/${set.name}/$rel", "first-party resource or asset name has harness word '$it'") }
                }
            }
        }
        return Result(findings, n)
    }
}

/** Original class names from an R8 mapping file (`original.Name -> obfuscated:`). Any other non-comment, non-member line is rejected. */
object MappingFile {
    private val classLine = Regex("^([A-Za-z0-9_.$\\-]+) -> [^ :]+:$")

    fun originalClasses(text: String): List<String> {
        val out = ArrayList<String>()
        text.split('\n').forEachIndexed { i, raw ->
            val line = raw.trimEnd('\r')
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(" ") || line.startsWith("\t")) return@forEachIndexed
            val m = classLine.matchEntire(line) ?: throw ScanRejected("mapping file line ${i + 1} is not a class mapping, comment or member: '${line.take(80)}'")
            out += m.groupValues[1]
        }
        return out
    }
}

/** `.aidl` files in the sources: the dotted names of the outer classes AIDL generates (`IFoo` for `IFoo.aidl`). */
object AidlSources {
    fun outers(srcDir: File): Set<String> {
        val out = HashSet<String>()
        for (set in srcDir.listFiles { f -> f.isDirectory }.orEmpty()) {
            if (Names.isDebugOrTestSet(set.name)) continue
            val root = File(set, "aidl")
            if (!root.isDirectory) continue
            root.walkTopDown().filter { it.isFile && it.name.endsWith(".aidl") }.forEach { out += it.relativeTo(root).invariantSeparatorsPath.removeSuffix(".aidl").replace('/', '.') }
        }
        return out
    }
}

/**
 * Declared packages of the first-party sources (`src/<set>/kotlin|java`). A package outside com.furgo. would escape the runtime-package exemption.
 * Comments are stripped first (Kotlin comments nest, Java comments do not), so a commented decoy `package` cannot hide the real one.
 */
object SourcePackages {
    class Result(val findings: List<Finding>, val filesScanned: Int)

    private val pkg = Regex("(?<![A-Za-z0-9_.])package\\s+`?([A-Za-z0-9_.]+)`?")
    private val forbidden = Regex("JvmPackageName|INVISIBLE_REFERENCE|INVISIBLE_MEMBER")

    fun stripComments(src: String, nested: Boolean): String {
        val sb = StringBuilder()
        var i = 0
        while (i < src.length) {
            if (src.startsWith("//", i)) {
                while (i < src.length && src[i] != '\n') i++
            } else if (src.startsWith("/*", i)) {
                var depth = 1
                i += 2
                while (i < src.length && depth > 0) {
                    if (nested && src.startsWith("/*", i)) { depth++; i += 2 } else if (src.startsWith("*/", i)) { depth--; i += 2 } else i++
                }
                sb.append(' ')
            } else {
                sb.append(src[i]); i++
            }
        }
        return sb.toString()
    }

    fun scan(srcDir: File): Result {
        val findings = ArrayList<Finding>()
        var n = 0
        for (set in srcDir.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }) {
            if (Names.isDebugOrTestSet(set.name)) continue
            for (lang in listOf("kotlin", "java")) {
                val root = File(set, lang)
                if (!root.isDirectory) continue
                root.walkTopDown().filter { it.isFile && (it.name.endsWith(".kt") || it.name.endsWith(".java")) }.forEach { f ->
                    n++
                    val rel = "src/${set.name}/$lang/" + f.relativeTo(root).invariantSeparatorsPath
                    val text = f.readText(Charsets.UTF_8)
                    forbidden.find(text)?.let { findings += Finding(rel, "source uses '${it.value}', which can move a class out of its declared package or hide a member") }
                    val declared = pkg.find(stripComments(text, nested = f.name.endsWith(".kt")))?.groupValues?.get(1)
                    if (declared == null) findings += Finding(rel, "source has no package declaration")
                    else if (!(declared + ".").startsWith(FIRST_PARTY_PREFIX)) findings += Finding(rel, "source package '$declared' is outside $FIRST_PARTY_PREFIX")
                }
            }
        }
        return Result(findings, n)
    }
}

/** Compiled first-party classes (the module's own compile output): every class must sit under com/furgo/. */
object CompiledClasses {
    class Result(val findings: List<Finding>, val classes: Int)

    fun scan(dirs: List<File>): Result {
        val findings = ArrayList<Finding>()
        var n = 0
        for (d in dirs) {
            if (!d.isDirectory) throw ScanRejected("compiled-class directory is missing: $d")
            d.walkTopDown().filter { it.isFile && it.name.endsWith(".class") }.forEach { f ->
                n++
                val rel = f.relativeTo(d).invariantSeparatorsPath
                if (!rel.startsWith("com/furgo/")) findings += Finding(d.name + "/" + rel, "compiled first-party class is outside com/furgo/")
            }
        }
        return Result(findings, n)
    }
}

object ManifestRules {
    fun check(where: String, m: ManifestInfo, debugOnly: Set<String>, rules: RuleSet): List<Finding> {
        val out = ArrayList<Finding>()
        m.instrumentation.forEach { out += Finding(where, "<instrumentation> $it is declared") }
        for (c in m.components) {
            if (c.name in debugOnly) out += Finding(where, "<${c.tag}> ${c.name} is declared only in a debug or test source set")
            if (c.tag == "uses-library") {
                if (c.name.startsWith("android.test.")) out += Finding(where, "<uses-library> ${c.name} is a test library")
            } else {
                rules.classProblem(c.name)?.let { out += Finding(where, "<${c.tag}> ${c.name} $it") }
            }
        }
        return out
    }
}

/**
 * Facts that Gradle gives the test about a variant's runtime classpath (see app/build.gradle.kts), one line each:
 * `root:<id>`, `component:<id>`, `variant:<id>|<displayName>`, `capability:<id>|<group:name:version>`,
 * `artifact:<id>|<file name>` and `declared:<id>|<requested capability or empty>`. An id is `project :path` or `group:name[:version]`.
 */
object ClasspathFacts {
    fun decode(text: String): List<String> = text.split('\n').filter { it.isNotEmpty() }

    private val testFixtures = Regex("(?i)test-?fixtures")

    fun check(where: String, facts: List<String>, rules: RuleSet): List<Finding> {
        val out = ArrayList<Finding>()
        fun add(what: String) { out += Finding(where, what) }
        for (f in facts) {
            val kind = f.substringBefore(':')
            val rest = f.substringAfter(':')
            val id = rest.substringBefore('|')
            val extra = rest.substringAfter('|', "")
            when (kind) {
                "root" -> Unit
                "component", "declared" -> {
                    if (id.startsWith("project ")) {
                        for (seg in id.removePrefix("project ").split(':').filter { it.isNotEmpty() }) {
                            (rules.harnessWord(seg) ?: Names.tokens(seg).firstOrNull { it in rules.projectWords })?.let { add("$kind $id: project path segment '$seg' has harness word '$it'") }
                        }
                    } else {
                        val group = id.substringBefore(':')
                        val module = id.substringAfter(':').substringBefore(':')
                        rules.libraryCoordinate(group, module)?.let { add("$kind $id is in test or debug library '$it'") }
                        rules.harnessWord(module)?.let { add("$kind $id: artifact name has harness word '$it'") }
                    }
                    if (testFixtures.containsMatchIn(id) || testFixtures.containsMatchIn(extra)) add("$kind $id is or requests a test-fixtures artifact ($extra)")
                }
                "capability" -> if (testFixtures.containsMatchIn(extra)) add("$id provides the test-fixtures capability $extra")
                "variant" -> if (testFixtures.containsMatchIn(extra) || rules.harnessWord(extra) != null) add("$id resolved to a harness variant ($extra)")
                "artifact" -> {
                    val base = extra.substringBeforeLast('.')
                    rules.harnessWord(base)?.let { add("artifact $extra of $id has harness word '$it'") }
                    rules.libraryPath(extra)?.let { add("artifact $extra of $id looks like a test or debug library ('$it')") }
                }
                else -> throw ScanRejected("$where: unknown classpath fact '$f'")
            }
        }
        return out
    }

    fun nonVacuity(facts: List<String>): List<String> = buildList {
        if (facts.none { it.startsWith("root:") }) add("no resolved root component")
        if (facts.none { it.startsWith("component:") }) add("no resolved component")
    }
}

object ReleaseApkScanner {
    private const val MAX_ENTRY = 64L * 1024 * 1024
    private const val MAX_TOTAL = 256L * 1024 * 1024

    /** Replaceable so that a test can simulate running out of memory. */
    internal var entryReader: (java.io.InputStream, Long) -> ByteArray = { s, max -> s.readNBytes((max + 1).toInt()) }
    private val dexName = Regex("classes\\d*\\.dex")

    private fun isDex(b: ByteArray) = b.size >= 4 && b[0] == 'd'.code.toByte() && b[1] == 'e'.code.toByte() && b[2] == 'x'.code.toByte() && b[3] == '\n'.code.toByte()
    private fun isZip(b: ByteArray) = b.size >= 4 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte() && b[2].toInt() == 3 && b[3].toInt() == 4
    private fun isClassFile(b: ByteArray) = b.size >= 4 && (b[0].toInt() and 0xff) == 0xCA && (b[1].toInt() and 0xff) == 0xFE && (b[2].toInt() and 0xff) == 0xBA && (b[3].toInt() and 0xff) == 0xBE

    /** Reads at most MAX_ENTRY bytes whatever the entry header declares. */
    private fun readBounded(zip: ZipFile, e: java.util.zip.ZipEntry, where: String, max: Long): ByteArray {
        val bytes = try { zip.getInputStream(e).use { entryReader(it, max) } } catch (oom: OutOfMemoryError) { throw ScanRejected("$where: entry '${e.name}' does not fit in memory") }
        if (bytes.size.toLong() > max) throw ScanRejected("$where: entry '${e.name}' is larger than $max bytes")
        return bytes
    }

    fun scan(apk: File, debugOnly: Set<String>, rules: RuleSet, maxEntry: Long = MAX_ENTRY, maxTotal: Long = MAX_TOTAL): ApkScan {
        val where = apk.name
        val findings = ArrayList<Finding>()
        var entries = 0
        var dexFiles = 0
        var classes = 0
        var firstParty = 0
        var manifest: ManifestInfo? = null
        var resourceNames = 0
        var total = 0L
        val seen = HashSet<String>()
        try {
            ZipFile(apk).use { zip ->
                for (e in zip.entries()) {
                    val name = e.name
                    if (name.startsWith("/") || name.split('/').contains("..") || name.contains('\\')) throw ScanRejected("$where: unsafe entry name '$name'")
                    if (!seen.add(name)) throw ScanRejected("$where: duplicate entry '$name'")
                    if (e.isDirectory) continue
                    entries++
                    val bytes = readBounded(zip, e, where, maxEntry)
                    total += bytes.size
                    if (total > maxTotal) throw ScanRejected("$where: unpacked size is larger than $maxTotal bytes")
                    val at = "$where!$name"
                    when {
                        name == "AndroidManifest.xml" -> {
                            if (manifest != null) throw ScanRejected("$where: two manifests")
                            manifest = AxmlReader.read(bytes).also { m -> findings += ManifestRules.check(at, m, debugOnly, rules) }
                        }
                        isDex(bytes) || dexName.matches(name) -> {
                            dexFiles++
                            for (c in DexReader.classNames(bytes, at)) {
                                classes++
                                if (c.startsWith(FIRST_PARTY_PREFIX)) firstParty++
                                rules.classProblem(c)?.let { findings += Finding(at, "class $c $it") }
                            }
                        }
                        isClassFile(bytes) || name.endsWith(".class") -> findings += Finding(at, "a .class file ships in the APK")
                        isZip(bytes) || name.endsWith(".jar") || name.endsWith(".aar") || name.endsWith(".apk") || name.endsWith(".zip") ->
                            findings += Finding(at, "a nested archive ships in the APK and is not inspected")
                        name == "resources.arsc" -> for (key in ArscKeys.keys(bytes, at)) {
                            resourceNames++
                            // The table has no origin (library and first-party keys are mixed), so only library markers apply; source names are checked by SourceResources.
                            rules.libraryPath(key)?.let { findings += Finding(at, "resource name '$key' names test or debug library '$it'") }
                        }
                    }
                    // res/ entry names are shortened by AGP in release builds and carry no origin; every other entry (assets, META-INF, dex, root) is checked.
                    if (name != "AndroidManifest.xml" && name != "resources.arsc" && !name.startsWith("res/")) {
                        rules.harnessWord(name)?.let { findings += Finding(at, "entry path has harness word '$it'") }
                    }
                    rules.libraryPath(name)?.let { findings += Finding(at, "entry path names test or debug library '$it'") }
                }
            }
        } catch (e: java.io.IOException) {
            throw ScanRejected("$where: unreadable archive (${e.javaClass.simpleName}: ${e.message})")
        } catch (e: java.util.zip.ZipException) {
            throw ScanRejected("$where: unreadable archive (${e.message})")
        }
        val m = manifest ?: throw ScanRejected("$where: no AndroidManifest.xml")
        return ApkScan(findings, entries, dexFiles, classes, firstParty, m, resourceNames)
    }
}

/** Resource names (the key string pool) of a resources.arsc. */
object ArscKeys {
    fun keys(bytes: ByteArray, origin: String): List<String> {
        val b = Bin(bytes, "resources.arsc $origin")
        if (bytes.size < 12) b.reject("too short")
        if (b.u16(0) != 0x0002 || b.u32(4) != b.size) b.reject("not a resource table of the file size")
        val out = ArrayList<String>()
        var p = b.u16(2).toLong()
        while (p < b.size) {
            val size = b.u32(p + 4)
            if (size < 8 || p + size > b.size) b.reject("bad chunk size")
            if (b.u16(p) == 0x0200) {
                if (size < 288) b.reject("short package chunk")
                out += StringPools.read(b, p + b.u32(p + 276), p + size, "resources.arsc key")
            }
            p += size
        }
        return out
    }
}
