package com.furgo.launcher.arch

import java.io.DataInputStream
import java.io.File
import java.util.zip.ZipFile

/**
 * ADR-0003 point 7 and architecture.md section 3: `com.furgo.launcher.core.*` depends on nothing Android and on
 * nothing outside `core` (`ui` and `platform` depend on `core`, never the reverse). There is no exception list.
 *
 * Source scan, `.kt` and `.java` in `src/main/kotlin`, `src/main/java` and every source set except `test*` and
 * `androidTest*`: comments and string literals are masked, then the scan flags
 * - `android.` / `androidx.` use (imports, wildcard, fully qualified, typealias, backticks, spaced dots);
 * - `com.furgo.launcher.<anything but core>` use;
 * - any string literal that is a whole Android class name, and `forName`/`loadClass` with an `android` string;
 * - `JvmPackageName` and any `INVISIBLE_REFERENCE` / `INVISIBLE_MEMBER` suppression;
 * - core sources outside `src/main` (the debug and release variants must not carry their own core logic).
 * A local named `android` used as a receiver is reported too; rename it.
 *
 * Class scan, every class under `com/furgo/launcher/core/` in each classpath entry: constant-pool class names,
 * method and field descriptors (tokenised) and signatures, and string constants that are whole Android class names.
 * Release classes are scanned through the `coreguard.variant.*.classes` directories, because AGP has no release
 * unit-test task (so no `testReleaseUnitTest` runs the guard). The class scan also covers core-package classes from
 * `src/test` (the fakes), which the source scan skips.
 *
 * String constants such as `android.permission.CAMERA` are allowed: only a capitalised class segment that contains a
 * lowercase letter counts as a class name.
 *
 * Known gaps: a class name assembled at run time (concatenation of non-constants, reading a file or resource) and
 * passed to reflection; a class placed outside `com/furgo/launcher/core/` by `JvmPackageName` (banned in source, not
 * detected in bytecode); the class scan selects classes by path only.
 */
object CorePackageRule {
    const val CORE_PACKAGE = "com.furgo.launcher.core"
    private const val CORE_PATH = "com/furgo/launcher/core/"
    private const val ROOT_PATH = "com/furgo/launcher/"

    data class Violation(val where: String, val line: Int, val detail: String) {
        override fun toString() = if (line > 0) "$where:$line: $detail" else "$where: $detail"
    }

    /** [scanned] lists every core source or class the scan looked at, so tests can prove the scan is not vacuous. */
    class Report(val violations: List<Violation>, val scanned: List<String>)

    fun moduleDir(): File = File(requireNotNull(System.getProperty("coreguard.moduleDir")) { "coreguard.moduleDir not set by Gradle" })

    fun classpath(): List<File> = existing(
        requireNotNull(System.getProperty("coreguard.classpath")) { "coreguard.classpath not set by Gradle" }
            .split(File.pathSeparator).filter { it.isNotEmpty() }.map(::File),
    )

    /** Compiled output directories of every variant, keyed by variant name. */
    fun variantClassDirs(): Map<String, List<File>> =
        System.getProperties().stringPropertyNames().filter { it.startsWith("coreguard.variant.") && it.endsWith(".classes") }
            .associate { key ->
                key.removePrefix("coreguard.variant.").removeSuffix(".classes") to
                    existing(System.getProperty(key)!!.split(File.pathSeparator).filter { it.isNotEmpty() }.map(::File))
            }

    private fun existing(files: List<File>): List<File> {
        val missing = files.filter { !it.exists() }
        require(missing.isEmpty()) { "classpath entries do not exist: $missing" }
        return files
    }

    fun scanSources(moduleDir: File): Report {
        val violations = mutableListOf<Violation>()
        val scanned = mutableListOf<String>()
        val src = File(moduleDir, "src")
        val sets = src.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }
        for (set in sets) {
            val name = set.name
            if (name.startsWith("test") || name.startsWith("androidTest")) continue
            val roots = if (name == "main") listOf(File(set, "kotlin"), File(set, "java")) else listOf(set)
            for (root in roots.filter { it.isDirectory }) {
                root.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "java") }.sortedBy { it.path }
                    .forEach { f ->
                        val path = f.relativeTo(moduleDir).invariantSeparatorsPath
                        val (core, found) = analyse(path, f.readText(), f.extension == "kt")
                        if (core) scanned += path
                        violations += found
                        if (core && name != "main") {
                            violations += Violation(path, 1, "core sources must live under src/main, not src/$name")
                        }
                    }
            }
        }
        return Report(violations, scanned)
    }

    fun scanSource(path: String, rawText: String, kotlin: Boolean): List<Violation> = analyse(path, rawText, kotlin).second

    private val ANDROID_NAME = Regex("""(?:androidx|android)\s*\.""")
    private val NON_CORE_NAME = Regex("""com\s*\.\s*furgo\s*\.\s*launcher\s*\.\s*(?!core\b)""")
    private val REFLECTIVE = Regex("""(?:forName|loadClass)\s*\(\s*(?:\w+\s*=\s*)?"((?:androidx|android)(?:\.[^"\n]*)?)"""")
    private val HIDDEN = Regex("""JvmPackageName|INVISIBLE_(?:REFERENCE|MEMBER)""")
    private val PACKAGE = Regex("""(?m)^\s*package\s+([\w.\s]+?)\s*(?:;|$)""")
    private val CLASS_LITERAL = Regex(
        """(?:androidx|android)[./](?:[a-z_][a-z0-9_]*[./])*(?:R|[A-Z][A-Za-z0-9_]*[a-z][A-Za-z0-9_]*)(?:[$][A-Za-z0-9_]+)*""",
    )

    private fun analyse(path: String, rawText: String, kotlin: Boolean): Pair<Boolean, List<Violation>> {
        val bomless = rawText.removePrefix("\uFEFF")
        val text = if (kotlin) bomless else decodeUnicodeEscapes(bomless)
        val plain = Masker(text, kotlin, keepStrings = false)
        val code = plain.run().replace("`", "")
        val core = "/$path".contains("/$CORE_PATH") || declaredPackage(code)?.let {
            it == CORE_PACKAGE || it.startsWith("$CORE_PACKAGE.")
        } == true
        if (!core) return false to emptyList()
        val lines = text.lines()
        val found = mutableListOf<Violation>()
        fun at(index: Int, detail: String, source: String) {
            val line = source.take(index).count { it == '\n' } + 1
            found += Violation(path, line, "$detail: ${lines.getOrElse(line - 1) { "" }.trim()}")
        }
        for (m in ANDROID_NAME.findAll(code)) {
            val before = m.range.first - 1
            if (before >= 0 && (code[before].isLetterOrDigit() || code[before] == '_' || code[before] == '$')) continue
            var p = before
            while (p >= 0 && code[p].isWhitespace()) p--
            // A single dot is member access; `..` is a range operator, so the name after it is a fresh reference.
            if (p >= 0 && code[p] == '.' && !(p >= 1 && code[p - 1] == '.')) continue
            at(m.range.first, "Android reference", code)
        }
        for (m in NON_CORE_NAME.findAll(code)) at(m.range.first, "Reference outside core", code)
        for (m in HIDDEN.findAll(Masker(text, kotlin, keepStrings = true).run())) {
            at(m.range.first, "Package or visibility override", text)
        }
        for ((index, literal) in plain.literals) {
            val value = decodeUnicodeEscapes(literal)
            if (CLASS_LITERAL.matches(value)) at(index, "Android class name as a string", text)
        }
        val withStrings = Masker(text, kotlin, keepStrings = true).run().replace("`", "")
        for (m in REFLECTIVE.findAll(withStrings)) {
            if (!CLASS_LITERAL.matches(m.groupValues[1])) at(m.range.first, "Reflective load of an Android class", withStrings)
        }
        return true to found
    }

    private fun declaredPackage(code: String): String? =
        PACKAGE.find(code)?.groupValues?.get(1)?.replace(Regex("""\s+"""), "")

    private fun decodeUnicodeEscapes(s: String): String =
        Regex("""\\u+([0-9a-fA-F]{4})""").replace(s) { it.groupValues[1].toInt(16).toChar().toString() }

    /**
     * Same-length copy of the source with comments and raw-string bodies blanked, and, unless [keepStrings], the text
     * of string and char literals too. Whole simple string literals are collected in [literals] by start index.
     */
    private class Masker(val src: String, val kotlin: Boolean, val keepStrings: Boolean) {
        private val out = src.toCharArray()
        private val n = src.length
        val literals = mutableListOf<Pair<Int, String>>()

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
            var templated = false
            while (j < n) {
                val c = src[j]
                when {
                    c == '\\' -> { if (!keepStrings) blank(j, j + 2); j += 2 }
                    c == '"' -> { if (!templated) literals += open to src.substring(open + 1, j); return j + 1 }
                    c == '\n' -> return j
                    kotlin && c == '$' && src.startsWith("\${", j) -> { templated = true; j = code(j + 2, true) }
                    else -> { if (!keepStrings) blank(j, j + 1); j++ }
                }
            }
            return n
        }

        private fun raw(open: Int): Int {
            var j = open + 3
            var templated = false
            while (j < n) {
                val c = src[j]
                when {
                    c == '"' && src.startsWith("\"\"\"", j) -> {
                        if (!templated) literals += open to src.substring(open + 3, j)
                        var e = j + 3
                        while (kotlin && e < n && src[e] == '"') e++
                        return e
                    }
                    !kotlin && c == '\\' -> { blank(j, j + 2); j += 2 }
                    kotlin && c == '$' && src.startsWith("\${", j) -> { templated = true; j = code(j + 2, true) }
                    else -> { blank(j, j + 1); j++ }
                }
            }
            return n
        }
    }

    fun scanClasspath(entries: List<File>): Report {
        val violations = mutableListOf<Violation>()
        val scanned = mutableListOf<String>()
        fun take(origin: File, name: String, bytes: () -> ByteArray) {
            scanned += "${origin.path}!$name"
            violations += scanClass(name, bytes())
        }
        for (e in existing(entries)) {
            when {
                e.isDirectory -> e.walkTopDown().filter { it.isFile && it.extension == "class" }.sortedBy { it.path }.forEach {
                    val name = it.relativeTo(e).invariantSeparatorsPath
                    if (name.startsWith(CORE_PATH)) take(e, name) { it.readBytes() }
                }
                e.isFile && (e.extension == "jar" || e.extension == "zip") -> ZipFile(e).use { zip ->
                    zip.entries().asSequence().filter { it.name.startsWith(CORE_PATH) && it.name.endsWith(".class") }
                        .forEach { entry -> take(e, entry.name) { zip.getInputStream(entry).readBytes() } }
                }
            }
        }
        return Report(violations, scanned)
    }

    private val FALLBACK_TYPE = Regex("""(?<![/$])L([\w/$]+)[;<]""")

    /** Object types named by a method or field descriptor; null if [s] is not a plain descriptor. */
    private fun descriptorTypes(s: String): List<String>? {
        val out = mutableListOf<String>()
        var i = 0
        while (i < s.length) {
            when (s[i]) {
                '(', ')', '[', 'B', 'C', 'D', 'F', 'I', 'J', 'S', 'Z', 'V' -> i++
                'L' -> {
                    val e = s.indexOf(';', i)
                    if (e < 0) return null
                    val name = s.substring(i + 1, e)
                    if (name.isEmpty() || name.any { it == '<' || it == '>' || it == ':' || it == '(' || it == ' ' }) return null
                    out += name
                    i = e + 1
                }
                else -> return null
            }
        }
        return out
    }

    /** Descriptor tokens plus a loose scan, so generic signatures such as `<T:Landroid/os/Bundle;>` are covered too. */
    private fun typeRefs(s: String): List<String> =
        (descriptorTypes(s) ?: emptyList()) + FALLBACK_TYPE.findAll(s).map { it.groupValues[1] }

    private fun forbidden(name: String): String? = when {
        name.startsWith("android/") || name.startsWith("androidx/") -> "Android type $name"
        name.startsWith(ROOT_PATH) && !name.startsWith(CORE_PATH) -> "type outside core $name"
        else -> null
    }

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
                if (!name.startsWith("[")) forbidden(name)?.let { found += it }
            }
            for (u in utf8) u?.let { s -> typeRefs(s).forEach { name -> forbidden(name)?.let { found += it } } }
            for (idx in stringRefs) {
                val s = utf8[idx] ?: continue
                if (CLASS_LITERAL.matches(s)) found += "Android class name string \"$s\""
            }
        }
        return found.map { Violation(entry, 0, "references $it") }
    }
}
