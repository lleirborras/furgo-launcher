package com.furgo.launcher.hygiene

import java.io.File
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document
import org.w3c.dom.Element

/** Source of the xml resources a manifest references by name (`@xml/<name>`). */
interface XmlResources {
    /**
     * Every xml document the name can resolve to (all configurations, aliases followed), or null
     * when the name resolves to nothing. Problems on the way are added to [out].
     */
    fun resolve(name: String, out: MutableList<Violation>): List<Element>?
}

/** Reads `<name>.xml` from the first directory that has it. Used for source files and fixtures. */
class DirResources(private val dirs: List<File>) : XmlResources {
    override fun resolve(name: String, out: MutableList<Violation>): List<Element>? {
        val file = dirs.map { File(it, "$name.xml") }.firstOrNull { it.isFile } ?: return null
        return listOfNotNull(SafeXml.parse(file, out)?.documentElement)
    }
}

/**
 * Reads what ships: resolves `xml/<name>` through the resource table of a linked `.ap_` with
 * `aapt2 dump resources`, requires exactly one configuration of type file (no alias and no
 * qualifier variants, so no library or extra-directory copy can differ), and decodes it with
 * `aapt2 dump xmltree`.
 * [run] executes aapt2 with the given arguments and returns its stdout.
 */
class ApkResources(private val apk: String, private val run: (List<String>) -> String) : XmlResources {
    private val table: Map<String, List<String>> by lazy { Aapt2.parseResourceTable(run(listOf("dump", "resources", apk))) }

    override fun resolve(name: String, out: MutableList<Violation>): List<Element>? {
        val resource = "xml/$name"
        val entries = table[resource] ?: return null
        val file = entries.singleOrNull()?.let { Aapt2.FILE.matchEntire(it)?.groupValues?.get(1) }
        if (file == null) {
            out += Violation(
                Rule.RESOURCE_UNRESOLVED,
                "$resource must have exactly one configuration of type file, found: ${entries.joinToString("; ")}",
            )
            return emptyList()
        }
        return try {
            listOf(Aapt2.parseXmlTree(run(listOf("dump", "xmltree", "--file", file, apk))))
        } catch (e: Exception) {
            out += Violation(Rule.XML_REJECTED, "$file: ${e.javaClass.simpleName}")
            emptyList()
        }
    }
}

object Aapt2 {
    val FILE = Regex("""\(file\) (\S+) type=XML""")

    private val RESOURCE = Regex("""^\s+resource 0x[0-9a-f]+ (\S+)$""")
    private val ENTRY = Regex("""^\s+\([^)]*\) (.*)$""")
    private val ELEMENT = Regex("""^(\s*)E: (\S+) \(line=\d+\)""")
    private const val RAW = " (Raw: \""

    /** `dump resources` text to `type/name` -> the value of each configuration. */
    fun parseResourceTable(text: String): Map<String, List<String>> {
        val table = linkedMapOf<String, MutableList<String>>()
        var current: MutableList<String>? = null
        for (line in text.lines()) {
            val header = RESOURCE.find(line)
            if (header != null) {
                current = table.getOrPut(header.groupValues[1]) { mutableListOf() }
                continue
            }
            val entry = ENTRY.find(line)
            if (entry != null && current != null) current += entry.groupValues[1].trim()
        }
        return table
    }

    /** `dump xmltree` text to a DOM tree. Attribute values are the raw string, else the typed value. */
    fun parseXmlTree(text: String): Element {
        val doc: Document = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument()
        val stack = ArrayDeque<Pair<Int, Element>>()
        var root: Element? = null
        for (line in text.lines()) {
            val element = ELEMENT.find(line)
            if (element != null) {
                val indent = element.groupValues[1].length
                val el = doc.createElementNS(null, element.groupValues[2])
                while (stack.isNotEmpty() && stack.last().first >= indent) stack.removeLast()
                val parent = stack.lastOrNull()?.second
                if (parent != null) parent.appendChild(el) else if (root == null) root = el
                stack.addLast(indent to el)
                continue
            }
            val attr = line.trim().takeIf { it.startsWith("A: ") }?.removePrefix("A: ") ?: continue
            val target = stack.lastOrNull()?.second ?: continue
            val eq = attr.indexOf('=')
            require(eq > 0) { "unparsable attribute line" }
            val left = attr.substring(0, eq).replace(Regex("""\(0x[0-9a-f]+\)$"""), "")
            val rawStart = attr.indexOf(RAW, eq)
            val value = if (rawStart >= 0) {
                attr.substring(rawStart + RAW.length).removeSuffix("\")")
            } else {
                attr.substring(eq + 1)
            }
            val colon = left.lastIndexOf(':')
            if (colon > 0 && left.startsWith("http")) {
                target.setAttributeNS(left.substring(0, colon), left.substring(colon + 1), value)
            } else {
                target.setAttributeNS(null, left, value)
            }
        }
        return checkNotNull(root) { "no element in xmltree dump" }
    }

    /** Highest-version `build-tools/<v>/aapt2` under [sdkDir]; fails closed when there is none. */
    fun locate(sdkDir: File?): File {
        val tools = sdkDir?.let { File(it, "build-tools") }
        val found = tools?.listFiles { f -> File(f, "aapt2").canExecute() }.orEmpty()
            .sortedWith(compareBy({ version(it.name).getOrElse(0) { 0 } }, { version(it.name).getOrElse(1) { 0 } }, { version(it.name).getOrElse(2) { 0 } }))
            .lastOrNull()
        if (found == null) {
            throw AssertionError(
                "aapt2 not found under ${tools ?: "the Android SDK (hygiene.sdkDir is unset)"}: install SDK build-tools. " +
                    "The manifest hygiene test needs it to read the packaged xml resources and does not skip.",
            )
        }
        return File(found, "aapt2")
    }

    private fun version(name: String) = name.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }

    fun runner(aapt2: File): (List<String>) -> String = { args ->
        val process = ProcessBuilder(listOf(aapt2.absolutePath) + args).redirectErrorStream(false).start()
        val text = process.inputStream.bufferedReader().readText()
        check(process.waitFor(60, TimeUnit.SECONDS) && process.exitValue() == 0) { "aapt2 ${args.take(2)} failed" }
        text
    }
}
