package com.furgo.launcher.arch

import java.io.DataInputStream
import java.io.File
import java.util.zip.ZipFile

/**
 * ADR-0003 point 7: nothing in `com.furgo.launcher.core.*` touches `android.*` or `androidx.*`.
 *
 * Source scan: imports, fully qualified use and typealiases in `.kt` and `.java` files, with comments and string
 * literals masked. A local named `android` used as a receiver is reported too; rename it.
 * Class scan: constant-pool class and descriptor references in every compiled output on the test classpath.
 * Not caught: a class name assembled at run time and passed to reflection.
 * There is no exception list.
 */
object CorePackageRule {
    const val CORE_PACKAGE = "com.furgo.launcher.core"
    private const val CORE_PATH = "com/furgo/launcher/core/"
    val SOURCE_ROOTS = listOf("src/main/kotlin", "src/main/java", "src/debug", "src/release")

    data class Violation(val where: String, val line: Int, val detail: String) {
        override fun toString() = if (line > 0) "$where:$line: $detail" else "$where: $detail"
    }

    fun moduleDir(): File = File(requireNotNull(System.getProperty("coreguard.moduleDir")) { "coreguard.moduleDir not set by Gradle" })

    fun classpath(): List<File> =
        requireNotNull(System.getProperty("coreguard.classpath")) { "coreguard.classpath not set by Gradle" }
            .split(File.pathSeparator).filter { it.isNotEmpty() }.map(::File)

    fun scanSources(moduleDir: File): List<Violation> {
        val out = mutableListOf<Violation>()
        for (rel in SOURCE_ROOTS) {
            val root = File(moduleDir, rel)
            if (!root.isDirectory) continue
            root.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "java") }.sortedBy { it.path }
                .forEach { f ->
                    val path = "$rel/" + f.relativeTo(root).invariantSeparatorsPath
                    out += scanSource(path, f.readText(), f.extension == "kt")
                }
        }
        return out
    }

    fun scanSource(path: String, rawText: String, kotlin: Boolean): List<Violation> {
        val text = if (kotlin) rawText else decodeUnicodeEscapes(rawText)
        val code = Masker(text, kotlin, keepStrings = false).run().replace("`", "")
        val core = "/$path".contains("/$CORE_PATH") || declaredPackage(code)?.let {
            it == CORE_PACKAGE || it.startsWith("$CORE_PACKAGE.")
        } == true
        if (!core) return emptyList()
        val lines = text.lines()
        val found = mutableListOf<Violation>()
        fun at(index: Int, detail: String, source: String) {
            val line = source.take(index).count { it == '\n' } + 1
            found += Violation(path, line, "$detail: ${lines.getOrElse(line - 1) { "" }.trim()}")
        }
        for (m in ANDROID_NAME.findAll(code)) {
            val before = m.range.first - 1
            if (before >= 0 && (code[before].isLetterOrDigit() || code[before] == '_' || code[before] == '$' || code[before] == '.')) continue
            var p = before
            while (p >= 0 && code[p].isWhitespace()) p--
            if (p >= 0 && code[p] == '.') continue
            at(m.range.first, "Android reference", code)
        }
        val withStrings = Masker(text, kotlin, keepStrings = true).run().replace("`", "")
        for (m in REFLECTIVE.findAll(withStrings)) at(m.range.first, "Reflective load of an Android class", withStrings)
        return found
    }

    private val ANDROID_NAME = Regex("""(?:androidx|android)\s*\.""")
    private val REFLECTIVE = Regex("""(?:forName|loadClass)\s*\(\s*(?:\w+\s*=\s*)?"(?:androidx|android)(?:\.|")""")
    private val PACKAGE = Regex("""(?m)^\s*package\s+([\w.\s]+?)\s*(?:;|$)""")

    private fun declaredPackage(code: String): String? =
        PACKAGE.find(code)?.groupValues?.get(1)?.replace(Regex("""\s+"""), "")

    private fun decodeUnicodeEscapes(s: String): String =
        Regex("""\\u+([0-9a-fA-F]{4})""").replace(s) { it.groupValues[1].toInt(16).toChar().toString() }

    /** Same-length copy of the source with comments (and, unless [keepStrings], string and char literal text) blanked. */
    private class Masker(val src: String, val kotlin: Boolean, val keepStrings: Boolean) {
        private val out = src.toCharArray()
        private val n = src.length

        fun run(): String { code(0, false); return String(out) }

        private fun blank(from: Int, to: Int) {
            for (k in from until minOf(to, n)) if (out[k] != '\n') out[k] = ' '
        }

        private fun code(start: Int, template: Boolean): Int {
            var i = start
            var depth = 0
            while (i < n) {
                val c = src[i]
                when {
                    c == '/' && src.startsWith("//", i) -> {
                        val e = src.indexOf('\n', i).let { if (it < 0) n else it }
                        blank(i, e); i = e
                    }
                    c == '/' && src.startsWith("/*", i) -> {
                        var e = i + 2
                        var nest = 1
                        while (e < n && nest > 0) {
                            when {
                                kotlin && src.startsWith("/*", e) -> { nest++; e += 2 }
                                src.startsWith("*/", e) -> { nest--; e += 2 }
                                else -> e++
                            }
                        }
                        blank(i, e); i = e
                    }
                    c == '"' -> i = if (src.startsWith("\"\"\"", i)) raw(i) else string(i)
                    c == '\'' -> {
                        var j = i + 1
                        if (j < n && src[j] == '\\') j += 2 else j++
                        while (j < n && j < i + 12 && src[j] != '\'' && src[j] != '\n') j++
                        if (j < n && src[j] == '\'') { if (!keepStrings) blank(i + 1, j); i = j + 1 } else i++
                    }
                    c == '`' && kotlin -> {
                        val e = src.indexOf('`', i + 1)
                        i = if (e < 0) i + 1 else e + 1
                    }
                    c == '{' -> { depth++; i++ }
                    c == '}' -> { if (template && depth == 0) return i + 1; depth--; i++ }
                    else -> i++
                }
            }
            return n
        }

        private fun string(open: Int): Int {
            var j = open + 1
            while (j < n) {
                val c = src[j]
                when {
                    c == '\\' -> { if (!keepStrings) blank(j, j + 2); j += 2 }
                    c == '"' -> return j + 1
                    c == '\n' -> return j
                    kotlin && c == '$' && src.startsWith("\${", j) -> j = code(j + 2, true)
                    else -> { if (!keepStrings) blank(j, j + 1); j++ }
                }
            }
            return n
        }

        private fun raw(open: Int): Int {
            var j = open + 3
            while (j < n) {
                val c = src[j]
                when {
                    c == '"' && src.startsWith("\"\"\"", j) -> {
                        var e = j + 3
                        while (kotlin && e < n && src[e] == '"') e++
                        return e
                    }
                    !kotlin && c == '\\' -> { if (!keepStrings) blank(j, j + 2); j += 2 }
                    kotlin && c == '$' && src.startsWith("\${", j) -> j = code(j + 2, true)
                    else -> { if (!keepStrings) blank(j, j + 1); j++ }
                }
            }
            return n
        }
    }

    fun scanClasspath(entries: List<File>): List<Violation> {
        val out = mutableListOf<Violation>()
        for (e in entries) {
            when {
                e.isDirectory -> e.walkTopDown().filter { it.isFile && it.extension == "class" }.sortedBy { it.path }.forEach {
                    val name = it.relativeTo(e).invariantSeparatorsPath
                    if (name.startsWith(CORE_PATH)) out += scanClass(name, it.readBytes())
                }
                e.isFile && (e.extension == "jar" || e.extension == "zip") -> ZipFile(e).use { zip ->
                    zip.entries().asSequence().filter { it.name.startsWith(CORE_PATH) && it.name.endsWith(".class") }
                        .forEach { out += scanClass(it.name, zip.getInputStream(it).readBytes()) }
                }
            }
        }
        return out
    }

    private val DESCRIPTOR = Regex("""(?<![\w/$])L(?:androidx|android)/[\w/$]+[;<]""")
    private val ANDROID_CLASS_STRING = Regex("""(?:androidx|android)\.[A-Za-z_$][\w.$]*""")

    fun scanClass(entry: String, bytes: ByteArray): List<Violation> {
        val found = linkedSetOf<String>()
        DataInputStream(bytes.inputStream()).use { d ->
            require(d.readInt() == 0xCAFEBABE.toInt()) { "$entry is not a class file" }
            d.readUnsignedShort(); d.readUnsignedShort()
            val count = d.readUnsignedShort()
            val utf8 = arrayOfNulls<String>(count)
            val classRefs = mutableListOf<Int>()
            val stringRefs = mutableListOf<Int>()
            var i = 1
            while (i < count) {
                when (val tag = d.readUnsignedByte()) {
                    1 -> utf8[i] = d.readUTF()
                    3, 4, 9, 10, 11, 17, 18 -> d.skipNBytes(4)
                    5, 6 -> { d.skipNBytes(8); i++ }
                    7 -> classRefs += d.readUnsignedShort()
                    8 -> stringRefs += d.readUnsignedShort()
                    12 -> d.skipNBytes(4)
                    15 -> d.skipNBytes(3)
                    16, 19, 20 -> d.skipNBytes(2)
                    else -> error("$entry: unknown constant-pool tag $tag")
                }
                i++
            }
            for (idx in classRefs) {
                val name = utf8[idx] ?: continue
                if (!name.startsWith("[") && (name.startsWith("android/") || name.startsWith("androidx/"))) found += "class $name"
            }
            for (u in utf8) u?.let { s -> DESCRIPTOR.findAll(s).forEach { found += "type ${it.value.trimEnd(';', '<')}" } }
            val reflective = utf8.any { it == "forName" || it == "loadClass" }
            if (reflective) for (idx in stringRefs) {
                val s = utf8[idx] ?: continue
                if (ANDROID_CLASS_STRING.matches(s)) found += "reflective load of \"$s\""
            }
        }
        return found.map { Violation(entry, 0, "references $it") }
    }
}
