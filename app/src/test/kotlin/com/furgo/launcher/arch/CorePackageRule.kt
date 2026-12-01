package com.furgo.launcher.arch

import java.io.DataInputStream
import java.io.File
import java.util.zip.ZipFile

/**
 * ADR-0003 point 7 and architecture.md section 3: `com.furgo.launcher.core.*` depends on nothing Android and on
 * nothing outside `core` (`ui` and `platform` depend on `core`, never the reverse). The one relaxation: core test classes may use JUnit and Hamcrest.
 * Core may reference `java`, `javax`, `kotlin`, `kotlinx` (and the `org.jetbrains.annotations` that Kotlin writes into
 * class files) and itself; every other package is a violation, whether first-party or a dependency.
 *
 * Source scan, `.kt` and `.java` in `src/main/kotlin`, `src/main/java` and every source set except `test*` and
 * `androidTest*`: comments and string literals are masked (comments first, so a commented decoy cannot hide a package
 * line), then for core files the scan flags
 * - `android.` / `androidx.` / `dalvik.` / `com.android.` / `org.json.` / `org.xmlpull.` / `org.apache.http.` use
 *   (imports, wildcard, fully qualified, typealias, backticks, spaced dots);
 * - `com.furgo.launcher.<anything but core>` use, any package declared by a non-core source of the module, and any
 *   import outside the allowed roots;
 * - any string literal that is a whole platform class name (array form `[Landroid.os.Build;` included), and
 *   `forName`/`loadClass` with a platform-prefixed string;
 * - core sources outside `src/main` (no variant may carry its own core logic).
 * `JvmPackageName` and any `INVISIBLE_REFERENCE` / `INVISIBLE_MEMBER` suppression are flagged in EVERY non-test source.
 * A local named `android` used as a receiver is reported too; rename it.
 *
 * Class scan, in each classpath entry every class under `com/furgo/launcher/core/` and every class whose
 * `kotlin.Metadata` `pn` names a core package (a `JvmPackageName` relocation, itself a violation): constant-pool class
 * names, method and field descriptors (tokenised) and signatures, and string constants that are whole platform class
 * names. Gradle hands over the class directories of every variant (`coreguard.variant.<name>.classes`, from the public
 * ScopedArtifacts API) and the jars of its runtime classpath (`coreguard.variant.<name>.jars`), because AGP has no
 * release unit-test task, so no `testReleaseUnitTest` runs the guard. The class scan also covers core-package classes
 * from `src/test` (the fakes), which the source scan skips.
 *
 * String constants such as `android.permission.CAMERA` are allowed: only a capitalised class segment that contains a
 * lowercase letter counts as a class name.
 *
 * Known gaps: a class name assembled at run time (concatenation of non-constants, reading a file or resource) and
 * passed to reflection; a class name written in capitals only (`"android.os.BUILD"`) is not seen as a class name;
 * service-interface action strings that look like class names (`"android.view.InputMethod"`) are flagged, plain action
 * strings (`"android.intent.action.MAIN"`) are not; a fully qualified third-party name used in source without an import
 * is caught only by the class scan; a class in the default package is seen only through its class references.
 */
object CorePackageRule {
    const val CORE_PACKAGE = "com.furgo.launcher.core"
    private const val CORE_PATH = "com/furgo/launcher/core/"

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
    fun variantClassDirs(): Map<String, List<File>> = variantEntries(".classes")

    /** Jars of every variant's runtime classpath, keyed by variant name. */
    fun variantJars(): Map<String, List<File>> = variantEntries(".jars")

    private fun variantEntries(suffix: String): Map<String, List<File>> =
        System.getProperties().stringPropertyNames().filter { it.startsWith("coreguard.variant.") && it.endsWith(suffix) }
            .associate { key ->
                key.removePrefix("coreguard.variant.").removeSuffix(suffix) to
                    existing(System.getProperty(key)!!.split(File.pathSeparator).filter { it.isNotEmpty() }.map(::File))
            }

    private fun existing(files: List<File>): List<File> {
        val missing = files.filter { !it.exists() }
        require(missing.isEmpty()) { "classpath entries do not exist: $missing" }
        return files
    }

    private fun isCorePackage(p: String) = p == CORE_PACKAGE || p.startsWith("$CORE_PACKAGE.")

    fun scanSources(moduleDir: File): Report {
        val violations = mutableListOf<Violation>()
        val scanned = mutableListOf<String>()
        class Source(val file: File, val path: String, val set: String, val text: String)
        val sources = mutableListOf<Source>()
        val src = File(moduleDir, "src")
        val sets = src.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }
        for (set in sets) {
            val name = set.name
            if (name.startsWith("test") || name.startsWith("androidTest")) continue
            val roots = if (name == "main") listOf(File(set, "kotlin"), File(set, "java")) else listOf(set)
            for (root in roots.filter { it.isDirectory }) {
                root.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "java") }.sortedBy { it.path }
                    .forEach { f -> sources += Source(f, f.relativeTo(moduleDir).invariantSeparatorsPath, name, f.readText()) }
            }
        }
        // Packages that the module declares outside core, so that a first-party package of any name is recognised as non-core.
        val firstParty = sources.mapNotNull { declaredPackage(maskedCode(it.text, it.file.extension == "kt")) }
            .filter { !isCorePackage(it) && !CORE_PACKAGE.startsWith("$it.") }.toSet()
        for (s in sources) {
            val result = analyse(s.path, s.text, s.file.extension == "kt", firstParty)
            if (result.core) scanned += s.path
            violations += result.violations
            if (result.core && s.set != "main") {
                violations += Violation(s.path, 1, "core sources must live under src/main, not src/${s.set}")
            }
        }
        return Report(violations, scanned)
    }

    fun scanSource(path: String, rawText: String, kotlin: Boolean): List<Violation> = analyse(path, rawText, kotlin, emptySet()).violations

    private const val PLATFORM_SOURCE =
        """(?:androidx|android|dalvik)|com\s*\.\s*android|org\s*\.\s*(?:json|xmlpull)|org\s*\.\s*apache\s*\.\s*http"""
    private const val PLATFORM_NAME = """(?:androidx|android|dalvik|com[./]android|org[./]json|org[./]xmlpull|org[./]apache[./]http)"""
    private val ANDROID_NAME = Regex("""(?:$PLATFORM_SOURCE)\s*\.""")
    private val NON_CORE_NAME = Regex("""com\s*\.\s*furgo\s*\.\s*launcher\s*\.\s*(?!core\b)""")
    private val REFLECTIVE = Regex("""(?:forName|loadClass)\s*\(\s*(?:\w+\s*=\s*)?"([^"\n]*)"""")
    private val PLATFORM_PREFIXED = Regex("""$PLATFORM_NAME(?:[./].*)?""")
    private val HIDDEN = Regex("""JvmPackageName|INVISIBLE_(?:REFERENCE|MEMBER)""")
    private val PACKAGE = Regex("""(?m)(?<![\w.$])package\s+([\w.\s]+?)\s*(?:;|$)""")
    private val IMPORT = Regex("""(?m)(?<![\w.$])import\s+(?:static\s+)?([\w.\s*]+?)(?:\s+as\s+\w+)?\s*(?:;|$)""")
    private val ALLOWED_IMPORT_ROOTS = listOf("java.", "javax.", "kotlin.", "kotlinx.", "$CORE_PACKAGE.")
    private val CLASS_LITERAL = Regex(
        """$PLATFORM_NAME[./](?:[a-z_][a-z0-9_]*[./])*(?:R|[A-Z][A-Za-z0-9_]*[a-z][A-Za-z0-9_]*)(?:[$][A-Za-z0-9_]+)*""",
    )

    /**
     * `[Landroid.os.Build;` as `android.os.Build`: the leading `[` and `L` and the trailing `;` of an array of objects.
     * A bare `Lx.y.Z;` loses its `L` and `;` too; a prefix cut off by string concatenation (`[Landroid.`) keeps working.
     */
    private fun unwrapArray(s: String): String {
        val t = s.trimStart('[')
        val array = t.length != s.length
        return when {
            array && t.startsWith("L") -> t.substring(1).removeSuffix(";")
            !array && t.length > 2 && t.startsWith("L") && t.endsWith(";") -> t.substring(1, t.length - 1)
            else -> t
        }
    }

    private class Analysis(val core: Boolean, val violations: List<Violation>)

    private fun maskedCode(rawText: String, kotlin: Boolean): String {
        val bomless = rawText.removePrefix("﻿")
        val text = if (kotlin) bomless else decodeUnicodeEscapes(bomless)
        return Masker(text, kotlin, keepStrings = false).run().replace("`", "")
    }

    /** True if the name at [m] is a fresh reference, not a member access such as `x.android.y`. */
    private fun freeStanding(code: String, m: MatchResult): Boolean {
        val before = m.range.first - 1
        if (before >= 0 && (code[before].isLetterOrDigit() || code[before] == '_' || code[before] == '$')) return false
        var p = before
        while (p >= 0 && code[p].isWhitespace()) p--
        // A single dot is member access; `..` is a range operator, so the name after it is a fresh reference.
        return !(p >= 0 && code[p] == '.' && !(p >= 1 && code[p - 1] == '.'))
    }

    private fun analyse(path: String, rawText: String, kotlin: Boolean, firstParty: Set<String>): Analysis {
        val bomless = rawText.removePrefix("﻿")
        val text = if (kotlin) bomless else decodeUnicodeEscapes(bomless)
        val plain = Masker(text, kotlin, keepStrings = false)
        val code = plain.run().replace("`", "")
        val core = "/$path".contains("/$CORE_PATH") || declaredPackage(code)?.let(::isCorePackage) == true
        val lines = text.lines()
        val found = mutableListOf<Violation>()
        fun at(index: Int, detail: String, source: String) {
            val line = source.take(index).count { it == '\n' } + 1
            found += Violation(path, line, "$detail: ${lines.getOrElse(line - 1) { "" }.trim()}")
        }
        val kept = Masker(text, kotlin, keepStrings = true).run()
        for (m in HIDDEN.findAll(kept)) at(m.range.first, "Package or visibility override", text)
        if (!core) return Analysis(false, found)
        for (m in ANDROID_NAME.findAll(code)) {
            if (freeStanding(code, m)) at(m.range.first, "Android reference", code)
        }
        for (m in NON_CORE_NAME.findAll(code)) at(m.range.first, "Reference outside core", code)
        if (firstParty.isNotEmpty()) {
            val names = firstParty.sortedByDescending { it.length }.joinToString("|") { p ->
                p.split('.').joinToString("""\s*\.\s*""") { Regex.escape(it) }
            }
            for (m in Regex("""(?:$names)\s*\.""").findAll(code)) {
                if (freeStanding(code, m)) at(m.range.first, "Reference outside core", code)
            }
        }
        for (m in IMPORT.findAll(code)) {
            val name = m.groupValues[1].replace(Regex("""\s+"""), "")
            val index = m.groups[1]!!.range.first
            // An import that an earlier rule already reported on its line is not reported twice.
            if (ALLOWED_IMPORT_ROOTS.none { name.startsWith(it) } && found.none { it.line == code.take(index).count { c -> c == '\n' } + 1 }) {
                at(index, "Import outside java, javax, kotlin, kotlinx and core", code)
            }
        }
        for ((index, literal) in plain.literals) {
            val value = unwrapArray(decodeUnicodeEscapes(literal))
            if (CLASS_LITERAL.matches(value)) at(index, "Android class name as a string", text)
        }
        val withStrings = kept.replace("`", "")
        for (m in REFLECTIVE.findAll(withStrings)) {
            val value = unwrapArray(m.groupValues[1])
            if (PLATFORM_PREFIXED.matches(value) && !CLASS_LITERAL.matches(value)) {
                at(m.range.first, "Reflective load of an Android class", withStrings)
            }
        }
        return Analysis(true, found)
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

    /** Test frameworks may be referenced by the core test classes, and only by classes found in [testEntries]. */
    private val TEST_FRAMEWORK_PATHS = listOf("org/junit/", "junit/", "org/hamcrest/")

    fun scanClasspath(entries: List<File>, testEntries: Collection<File> = emptyList()): Report {
        val violations = mutableListOf<Violation>()
        val scanned = mutableListOf<String>()
        fun take(origin: File, name: String, read: () -> ByteArray) {
            val bytes = read()
            val inCore = name.startsWith(CORE_PATH)
            // Only Kotlin classes can carry a package override; skip the rest without parsing them.
            if (!inCore && !String(bytes, Charsets.ISO_8859_1).contains("kotlin/Metadata")) return
            val cf = parse(name, bytes)
            val pn = cf.pn
            val relocated = !inCore && pn != null && isCorePackage(pn)
            if (!inCore && !relocated) return
            scanned += "${origin.path}!$name"
            violations += check(name, cf, if (origin in testEntries) TEST_FRAMEWORK_PATHS else emptyList())
            if (relocated) violations += Violation(name, 0, "declares Kotlin package $pn but sits outside core (JvmPackageName)")
        }
        for (e in existing(entries)) {
            when {
                e.isDirectory -> e.walkTopDown().filter { it.isFile && it.extension == "class" }.sortedBy { it.path }.forEach {
                    take(e, it.relativeTo(e).invariantSeparatorsPath) { it.readBytes() }
                }
                e.isFile && (e.extension == "jar" || e.extension == "zip") -> ZipFile(e).use { zip ->
                    zip.entries().asSequence().filter { it.name.endsWith(".class") }
                        .forEach { entry -> take(e, entry.name) { zip.getInputStream(entry).readBytes() } }
                }
            }
        }
        return Report(violations, scanned)
    }

    private val FALLBACK_TYPE = Regex("""(?<![\w/$])L([a-z_][\w$]*(?:/[\w$]+)+)[;<]""")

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

    /**
     * Descriptor tokens plus a loose scan, so generic signatures such as `<T:Landroid/os/Bundle;>` are covered too.
     * Only package-qualified names count: a bare `LOADING;` in a string constant is not a type.
     */
    private fun typeRefs(s: String): List<String> =
        ((descriptorTypes(s) ?: emptyList()) + FALLBACK_TYPE.findAll(s).map { it.groupValues[1] }).filter { '/' in it }

    private val PLATFORM_PATHS = listOf("android/", "androidx/", "dalvik/", "com/android/", "org/json/", "org/xmlpull/", "org/apache/http/")
    private val ALLOWED_PATHS = listOf(CORE_PATH, "java/", "javax/", "kotlin/", "kotlinx/", "org/jetbrains/annotations/")

    private fun forbidden(name: String, extraAllowed: List<String> = emptyList()): String? = when {
        name.startsWith("android/") || name.startsWith("androidx/") -> "Android type $name"
        PLATFORM_PATHS.any { name.startsWith(it) } -> "platform type $name"
        ALLOWED_PATHS.any { name.startsWith(it) } || extraAllowed.any { name.startsWith(it) } -> null
        else -> "type outside core $name"
    }

    private class ClassFile(val utf8: Array<String?>, val classRefs: List<Int>, val stringRefs: List<Int>, val pn: String?)

    private fun parse(entry: String, bytes: ByteArray): ClassFile {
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
            d.skipNBytes(6)
            d.skipNBytes(2L * d.readUnsignedShort())
            repeat(2) { // fields, then methods
                repeat(d.readUnsignedShort()) {
                    d.skipNBytes(6)
                    repeat(d.readUnsignedShort()) { d.skipNBytes(2); d.skipNBytes(d.readInt().toLong()) }
                }
            }
            var pn: String? = null
            repeat(d.readUnsignedShort()) {
                val name = utf8[d.readUnsignedShort()]
                val length = d.readInt().toLong()
                if (name == "RuntimeVisibleAnnotations" || name == "RuntimeInvisibleAnnotations") {
                    repeat(d.readUnsignedShort()) { readAnnotation(d, utf8)?.let { found -> if (pn == null) pn = found } }
                } else {
                    d.skipNBytes(length)
                }
            }
            return ClassFile(utf8, classRefs, stringRefs, pn?.takeIf { it.isNotEmpty() })
        }
    }

    /** The `pn` of a `kotlin.Metadata` annotation, else null; the whole annotation is consumed either way. */
    private fun readAnnotation(d: DataInputStream, utf8: Array<String?>): String? {
        val type = utf8[d.readUnsignedShort()]
        var pn: String? = null
        repeat(d.readUnsignedShort()) {
            val name = utf8[d.readUnsignedShort()]
            val value = readElement(d, utf8)
            if (type == "Lkotlin/Metadata;" && name == "pn") pn = value
        }
        return pn
    }

    private fun readElement(d: DataInputStream, utf8: Array<String?>): String? {
        when (val tag = d.readUnsignedByte().toChar()) {
            's' -> return utf8[d.readUnsignedShort()]
            'e' -> d.skipNBytes(4)
            '@' -> readAnnotation(d, utf8)
            '[' -> repeat(d.readUnsignedShort()) { readElement(d, utf8) }
            'B', 'C', 'D', 'F', 'I', 'J', 'S', 'Z', 'c' -> d.skipNBytes(2)
            else -> error("unknown annotation element tag $tag")
        }
        return null
    }

    fun scanClass(entry: String, bytes: ByteArray): List<Violation> = check(entry, parse(entry, bytes), emptyList())

    private fun check(entry: String, cf: ClassFile, extraAllowed: List<String>): List<Violation> {
        val found = linkedSetOf<String>()
        for (idx in cf.classRefs) {
            val name = cf.utf8[idx] ?: continue
            if (name.startsWith("[")) typeRefs(name).forEach { forbidden(it, extraAllowed)?.let { f -> found += f } } else forbidden(name, extraAllowed)?.let { found += it }
        }
        for (u in cf.utf8) u?.let { s -> typeRefs(s).forEach { name -> forbidden(name, extraAllowed)?.let { found += it } } }
        for (idx in cf.stringRefs) {
            val s = cf.utf8[idx] ?: continue
            if (CLASS_LITERAL.matches(unwrapArray(s))) found += "Android class name string \"$s\""
        }
        return found.map { Violation(entry, 0, "references $it") }
    }
}
