package com.furgo.launcher.arch

import java.io.DataInputStream
import java.io.File
import java.util.zip.ZipFile

/**
 * ADR-0003 point 7 is the reference for the rule; this comment describes the mechanics and known gaps.
 *
 * `com.furgo.launcher.core.*` depends on nothing Android and on nothing outside `core` (`ui` and `platform` depend on
 * `core`, never the reverse). Core may reference `java`, `javax`, `kotlin`, `kotlinx`, the `org.jetbrains.annotations` that
 * Kotlin writes into class files, and itself. Every other package is a violation, first-party or dependency. The one
 * relaxation: core test classes (the test task's class directories) may use JUnit and Hamcrest.
 *
 * An allowed root is trusted by origin, not by package name:
 * - a class that this module compiles outside core is first-party whatever its package (`kotlinx.zz.Bridge` included), and a
 *   core reference to it fails; the module's classes are the non-core classes in the class directories handed over;
 * - a `javax`, `kotlin`, `kotlinx` or annotations class that core references must be a JDK runtime class or come from
 *   `kotlin-stdlib`; any other jar class (the real `kotlinx-coroutines-android` included) is scanned for platform
 *   references and what it references is followed, a class found nowhere fails as unresolved, and a class in a jar that
 *   holds `android.os.Build` (a platform jar) fails;
 * - `android`, `androidx`, `dalvik`, `com.android`, `org.json`, `org.xmlpull`, `org.apache.http`, `javax.microedition` and
 *   `kotlinx.coroutines.android` are denied by name in sources, class references, descriptors, signatures and string constants.
 *
 * Source scan, `.kt` and `.java` in `src/main/kotlin`, `src/main/java`, every other source set except `test*` and
 * `androidTest*`, and every Kotlin or Java source directory a variant compiles (a custom `srcDir`; Gradle hands these
 * over and the guard test fails if one is not read). Comments and literals are masked, the package line is found by
 * tokenising past file annotations (balanced parentheses, backticked names kept), imports are tokenised, and both run in
 * linear time. For core files the scan flags platform and denied names (imports, wildcard, fully qualified, typealias,
 * backticks, spaced dots), `com.furgo.launcher.<not core>`, every package the module declares outside core, imports outside
 * the allowed roots, string literals that are whole platform class names (array form `[Landroid.os.Build;` included),
 * `forName`/`loadClass` with a platform-prefixed string, and core sources outside `src/main`. `JvmPackageName` and
 * `INVISIBLE_` suppressions are flagged in EVERY non-test source, in code, in simple, raw and escaped string values. A
 * local named `android` used as a receiver is reported too; rename it.
 *
 * Class scan, in each classpath entry every class under `com/furgo/launcher/core/` and, in directories, every class whose
 * `kotlin.Metadata` `pn` names a core package (a `JvmPackageName` relocation, itself a violation). Class references,
 * descriptors and Signature, annotation and parameter-annotation entries get the full rules; every other Utf8 constant
 * (string values, names) gets only the platform deny, so `"Light/dark;"` is fine. Gradle hands over the class directories
 * of every variant (`coreguard.variant.<name>.classes`, public ScopedArtifacts API), two list files with the runtime jars
 * and the compiled source directories, and the test classes. AGP has no release unit-test task, so no
 * `testReleaseUnitTest` runs the guard: the debug test task scans every variant. Class entries are capped at 8 MB; jars
 * are read by name (core path) first.
 *
 * String constants such as `android.permission.CAMERA` are allowed: only a capitalised class segment that contains a
 * lowercase letter counts as a class name.
 *
 * Known gaps: a class name assembled at run time (non-constant concatenation, a file or resource) and passed to
 * reflection; a class name in capitals only (`"android.os.BUILD"`); service-interface action strings that look like class
 * names (`"android.view.InputMethod"`) are flagged, plain actions (`"android.intent.action.MAIN"`) are not; a fully
 * qualified third-party name in source without an import is found only by the class scan; a class in the default package
 * is seen only through class references; the module's classes inside a jar (the debug unit-test classpath holds the main
 * classes as `classes.jar`) are scanned as a dependency, not recognised as first-party, so the variant scans (directories)
 * are the authority; `INVISIBLE_` written so that the text never appears (a name built at run time by a plugin) is not
 * seen in source, the relocation check on `pn` is the backstop; Type annotations are not read; a dependency class's own
 * string constants are not checked; dependency classes are checked against the named platform packages only, not against
 * "any non-allowed package" (transitively); classes from other first-party modules (`:vehicle-obd`, `:plugin-sdk`) arrive
 * as jars and are treated as dependencies, so a `kotlinx.*` bridge class there is not caught as first-party.
 */
object CorePackageRule {
    const val CORE_PACKAGE = "com.furgo.launcher.core"
    private const val CORE_PATH = "com/furgo/launcher/core/"

    data class Violation(val where: String, val line: Int, val detail: String) {
        override fun toString() = if (line > 0) "$where:$line: $detail" else "$where: $detail"
    }

    /** [scanned] lists every core source or class the scan looked at, so tests can prove the scan is not vacuous. */
    class Report(
        val violations: List<Violation>,
        val scanned: List<String>,
        /** Every source file read (core or not) and every root walked, for source scans. */
        val files: List<String> = emptyList(),
        val roots: List<File> = emptyList(),
    )

    fun moduleDir(): File = File(requireNotNull(System.getProperty("coreguard.moduleDir")) { "coreguard.moduleDir not set by Gradle" })

    fun classpath(): List<File> = existing(
        requireNotNull(System.getProperty("coreguard.classpath")) { "coreguard.classpath not set by Gradle" }
            .split(File.pathSeparator).filter { it.isNotEmpty() }.map(::File),
    )

    /** Compiled output directories of every variant, keyed by variant name. */
    fun variantClassDirs(): Map<String, List<File>> = variantEntries(".classes")

    /** Jars of every variant's runtime classpath, keyed by variant name; Gradle passes a file that lists them. */
    fun variantJars(): Map<String, List<File>> = variantLists(".jars")

    /** Kotlin and Java source directories every variant compiles, keyed by variant name; Gradle passes a file that lists them. */
    fun variantSourceDirs(): Map<String, List<File>> = variantLists(".sources")

    /** The compiled test classes, which may use JUnit and Hamcrest. */
    fun testClassDirs(): List<File> = existing(
        requireNotNull(System.getProperty("coreguard.testClasses")) { "coreguard.testClasses not set by Gradle" }
            .split(File.pathSeparator).filter { it.isNotEmpty() }.map(::File),
    )

    private fun variantLists(suffix: String): Map<String, List<File>> =
        System.getProperties().stringPropertyNames().filter { it.startsWith("coreguard.variant.") && it.endsWith(suffix) }
            .associate { key ->
                key.removePrefix("coreguard.variant.").removeSuffix(suffix) to
                    existing(File(System.getProperty(key)).readLines().filter { it.isNotEmpty() }.map(::File))
            }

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

    /** [extraRoots]: source directories that a variant compiles outside the standard source sets (a custom `srcDir`). */
    fun scanSources(moduleDir: File, extraRoots: List<File> = emptyList()): Report {
        val violations = mutableListOf<Violation>()
        val scanned = mutableListOf<String>()
        class Source(val file: File, val path: String, val set: String, val text: String)
        val sources = mutableListOf<Source>()
        val seen = mutableSetOf<String>()
        val walked = mutableListOf<File>()
        fun walk(root: File, set: String) {
            walked += root
            root.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "java") }.sortedBy { it.path }.forEach { f ->
                if (!seen.add(f.canonicalPath)) return@forEach
                val inModule = f.canonicalPath.startsWith(moduleDir.canonicalPath + File.separator)
                val path = if (inModule) f.relativeTo(moduleDir).invariantSeparatorsPath else f.path
                sources += Source(f, path, set, f.readText())
            }
        }
        val src = File(moduleDir, "src")
        val sets = src.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }
        for (set in sets) {
            val name = set.name
            if (name.startsWith("test") || name.startsWith("androidTest")) continue
            val roots = if (name == "main") listOf(File(set, "kotlin"), File(set, "java")) else listOf(set)
            for (root in roots.filter { it.isDirectory }) walk(root, name)
        }
        for (root in extraRoots.filter { it.isDirectory }) walk(root, "outside:" + root.path)
        // Packages that the module declares outside core, so that a first-party package of any name is recognised as non-core.
        val firstParty = sources.mapNotNull { declaredPackage(maskedCode(it.text, it.file.extension == "kt")) }
            .filter { !isCorePackage(it) && !CORE_PACKAGE.startsWith("$it.") }
            // Longer names are cut to their first segments: a hostile package line cannot make the scan slow, and a cut name still matches.
            .map { it.split('.').take(MAX_PACKAGE_DEPTH).joinToString(".") }.toSet()
        for (s in sources) {
            val result = analyse(s.path, s.text, s.file.extension == "kt", firstParty)
            if (result.core) scanned += s.path
            violations += result.violations
            if (result.core && s.set != "main") {
                val where = if (s.set.startsWith("outside:")) s.set.removePrefix("outside:") else "src/${s.set}"
                violations += Violation(s.path, 1, "core sources must live under src/main, not $where")
            }
        }
        return Report(violations, scanned, sources.map { it.path }, walked)
    }

    private const val PLATFORM_SOURCE =
        """(?:androidx|android|dalvik)|com\s*\.\s*android|org\s*\.\s*(?:json|xmlpull)|org\s*\.\s*apache\s*\.\s*http|javax\s*\.\s*microedition|kotlinx\s*\.\s*coroutines\s*\.\s*android"""
    private const val PLATFORM_NAME =
        """(?:androidx|android|dalvik|com[./]android|org[./]json|org[./]xmlpull|org[./]apache[./]http|javax[./]microedition|kotlinx[./]coroutines[./]android)"""
    private val ANDROID_NAME = Regex("""(?:$PLATFORM_SOURCE)\s*\.""")
    private val NON_CORE_NAME = Regex("""com\s*\.\s*furgo\s*\.\s*launcher\s*\.\s*(?!core\b)""")
    private val REFLECTIVE = Regex("""(?:forName|loadClass)\s*\(\s*(?:\w+\s*=\s*)?"([^"\n]*)"""")
    private val PLATFORM_PREFIXED = Regex("""$PLATFORM_NAME(?:[./].*)?""")
    private val HIDDEN = Regex("""JvmPackageName|INVISIBLE_""")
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
        return Masker(text, kotlin, keepStrings = false).run()
    }

    /** True if the name at [m] is a fresh reference, not a member access such as `x.android.y`. */
    private fun freeStanding(code: String, m: MatchResult): Boolean = freeStandingAt(code, m.range.first)

    private const val MAX_PACKAGE_DEPTH = 16

    private fun freeStandingAt(code: String, start: Int): Boolean {
        val before = start - 1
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
        val masked = plain.run()
        val code = masked.replace("`", "")
        val core = "/$path".contains("/$CORE_PATH") || declaredPackage(masked)?.let(::isCorePackage) == true
        val lines = text.lines()
        val found = mutableListOf<Violation>()
        fun at(index: Int, detail: String, source: String) {
            val line = source.take(index).count { it == '\n' } + 1
            found += Violation(path, line, "$detail: ${lines.getOrElse(line - 1) { "" }.trim()}")
        }
        val kept = Masker(text, kotlin, keepStrings = true).run()
        // Simple, raw and escaped string values count here: `@file:Suppress("""INVISIBLE_MEMBER""")`, `"\u0049NVISIBLE_MEMBER"`.
        val hiddenText = decodeUnicodeEscapes(Masker(text, kotlin, keepStrings = true, keepRaw = true).run().replace("`", ""))
        for (m in HIDDEN.findAll(hiddenText)) at(m.range.first, "Package or visibility override", hiddenText)
        if (!core) return Analysis(false, found)
        for (m in ANDROID_NAME.findAll(code)) {
            if (freeStanding(code, m)) at(m.range.first, "Android reference", code)
        }
        for (m in NON_CORE_NAME.findAll(code)) at(m.range.first, "Reference outside core", code)
        if (firstParty.isNotEmpty()) {
            for ((start, segments) in dottedNames(code)) {
                val prefix = StringBuilder()
                for (k in 0 until minOf(segments.size - 1, MAX_PACKAGE_DEPTH)) {
                    if (k > 0) prefix.append('.')
                    prefix.append(segments[k])
                    if (prefix.toString() in firstParty && freeStandingAt(code, start)) { at(start, "Reference outside core", code); break }
                }
            }
        }
        for ((index, name) in imports(code)) {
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

    private fun isIdent(c: Char) = c.isLetterOrDigit() || c == '_' || c == '$'

    /**
     * The package of a masked source (comments and literals blanked, backticks kept): file annotations are skipped as
     * tokens, with balanced parentheses and brackets, then the first word must be `package`. Linear time.
     */
    private fun declaredPackage(code: String): String? {
        val n = code.length
        var i = 0
        fun skipWs() { while (i < n && code[i].isWhitespace()) i++ }
        fun skipTicks() { i = code.indexOf('`', i + 1).let { if (it < 0) n else it + 1 } }
        fun skipBalanced(open: Char, close: Char) {
            var depth = 0
            while (i < n) {
                val c = code[i]
                when {
                    c == '`' -> { skipTicks(); continue }
                    c == open -> depth++
                    c == close -> { depth--; if (depth == 0) { i++; return } }
                }
                i++
            }
        }
        while (true) {
            skipWs()
            if (i >= n) return null
            if (code[i] == '@') {
                i++
                while (i < n && (isIdent(code[i]) || code[i] == '.' || code[i] == ':' || code[i] == '`')) {
                    if (code[i] == '`') skipTicks() else i++
                }
                skipWs()
                if (i < n && code[i] == '[') skipBalanced('[', ']')
                skipWs()
                if (i < n && code[i] == '(') skipBalanced('(', ')')
                continue
            }
            val start = i
            while (i < n && isIdent(code[i])) i++
            if (i == start || code.substring(start, i) != "package") return null
            val name = StringBuilder()
            while (true) {
                skipWs()
                val s0 = i
                while (i < n && isIdent(code[i])) i++
                if (i == s0) break
                name.append(code, s0, i)
                val save = i
                skipWs()
                if (i < n && code[i] == '.') { i++; name.append('.') } else { i = save; break }
            }
            return name.toString().trimEnd('.').ifEmpty { null }
        }
    }

    /** Every chain of identifiers joined by dots (spaces allowed around the dots): start index and the first segments. Linear time. */
    private fun dottedNames(code: String): List<Pair<Int, List<String>>> {
        val n = code.length
        val out = mutableListOf<Pair<Int, List<String>>>()
        var i = 0
        while (i < n) {
            if (!isIdent(code[i])) { i++; continue }
            val start = i
            val segments = mutableListOf<String>()
            while (true) {
                val s0 = i
                while (i < n && isIdent(code[i])) i++
                if (segments.size <= MAX_PACKAGE_DEPTH) segments += code.substring(s0, i)
                var j = i
                while (j < n && code[j].isWhitespace()) j++
                if (j >= n || code[j] != '.') break
                j++
                while (j < n && code[j].isWhitespace()) j++
                if (j >= n || !isIdent(code[j])) break
                i = j
            }
            if (segments.size > 1) out += start to segments
        }
        return out
    }

    /** Import statements of a masked source with backticks removed: start index of the name and the name. Linear time. */
    private fun imports(code: String): List<Pair<Int, String>> {
        val n = code.length
        val out = mutableListOf<Pair<Int, String>>()
        var from = 0
        while (true) {
            val k = code.indexOf("import", from)
            if (k < 0) break
            from = k + 6
            if (k > 0 && (isIdent(code[k - 1]) || code[k - 1] == '.')) continue
            if (from >= n || !code[from].isWhitespace()) continue
            var i = from
            fun skipWs() { while (i < n && code[i].isWhitespace()) i++ }
            fun word(): String { val s0 = i; while (i < n && (isIdent(code[i]) || code[i] == '*')) i++; return code.substring(s0, i) }
            skipWs()
            val nameStart = i
            val name = StringBuilder()
            var first = true
            while (true) {
                skipWs()
                val w = word()
                if (w.isEmpty()) break
                if (first && w == "static") {
                    val save = i
                    skipWs()
                    if (i < n && code[i] != '.') { first = false; continue } else i = save
                }
                first = false
                name.append(w)
                val save = i
                skipWs()
                if (i < n && code[i] == '.') { i++; name.append('.') } else { i = save; break }
            }
            if (name.isNotEmpty()) out += nameStart to name.toString()
        }
        return out
    }

    private fun decodeUnicodeEscapes(s: String): String =
        Regex("""\\u+([0-9a-fA-F]{4})""").replace(s) { it.groupValues[1].toInt(16).toChar().toString() }

    /**
     * Same-length copy of the source with comments and raw-string bodies blanked, and, unless [keepStrings], the text
     * of string and char literals too. Whole simple string literals are collected in [literals] by start index.
     */
    private class Masker(val src: String, val kotlin: Boolean, val keepStrings: Boolean, val keepRaw: Boolean = false) {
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
                    !kotlin && c == '\\' -> { if (!keepRaw) blank(j, j + 2); j += 2 }
                    kotlin && c == '$' && src.startsWith("\${", j) -> { templated = true; j = code(j + 2, true) }
                    else -> { if (!keepRaw) blank(j, j + 1); j++ }
                }
            }
            return n
        }
    }

    /** Test frameworks may be referenced by the core test classes, and only by classes found in [testEntries]. */
    private val TEST_FRAMEWORK_PATHS = listOf("org/junit/", "junit/", "org/hamcrest/")
    private const val MAX_CLASS_BYTES = 8 * 1024 * 1024

    /**
     * [entries]: class directories (this module's own output, so every non-core class in them is first-party whatever
     * its package) and jars (dependencies; only core-path entries are read by name). [testEntries]: directories whose
     * core classes may use [TEST_FRAMEWORK_PATHS].
     */
    fun scanClasspath(entries: List<File>, testEntries: Collection<File> = emptyList()): Report =
        ClassScan(existing(entries), testEntries).use { it.run() }

    private fun readCapped(input: java.io.InputStream, what: String): ByteArray {
        val bytes = input.use { it.readNBytes(MAX_CLASS_BYTES + 1) }
        require(bytes.size <= MAX_CLASS_BYTES) { "$what is larger than $MAX_CLASS_BYTES bytes" }
        return bytes
    }

    private class ClassScan(val entries: List<File>, val testEntries: Collection<File>) : AutoCloseable {
        val violations = mutableListOf<Violation>()
        val scanned = mutableListOf<String>()
        private val ownPackages = mutableSetOf<String>()
        private val jars = entries.filter { it.isFile && (it.extension == "jar" || it.extension == "zip") }
        private val zips = mutableMapOf<File, ZipFile>()
        private val platformJars = mutableMapOf<File, Boolean>()
        private val resolved = mutableMapOf<String, String?>()
        private val pending = ArrayDeque<Pair<String, File>>()
        private val queued = mutableSetOf<String>()

        init {
            for (e in entries.filter { it.isDirectory }) {
                e.walkTopDown().filter { it.isFile && it.extension == "class" }.forEach {
                    val name = it.relativeTo(e).invariantSeparatorsPath
                    if (!name.startsWith(CORE_PATH)) name.substringBeforeLast('/', "").takeIf { p -> p.isNotEmpty() }?.let(ownPackages::add)
                }
            }
        }

        override fun close() = zips.values.forEach { it.close() }

        private fun zip(f: File) = zips.getOrPut(f) { ZipFile(f) }

        fun run(): Report {
            for (e in entries) {
                when {
                    e.isDirectory -> e.walkTopDown().filter { it.isFile && it.extension == "class" }.sortedBy { it.path }.forEach { f ->
                        val name = f.relativeTo(e).invariantSeparatorsPath
                        require(f.length() <= MAX_CLASS_BYTES) { "$name is larger than $MAX_CLASS_BYTES bytes" }
                        take(e, name, f.readBytes(), fromDir = true)
                    }
                    e in jars -> zip(e).let { zip ->
                        zip.entries().asSequence().filter { it.name.startsWith(CORE_PATH) && it.name.endsWith(".class") }.forEach { entry ->
                            take(e, entry.name, readCapped(zip.getInputStream(entry), entry.name), fromDir = false)
                        }
                    }
                }
            }
            while (pending.isNotEmpty()) {
                val (name, jar) = pending.removeFirst()
                val cf = parse(name, readCapped(zip(jar).let { it.getInputStream(it.getEntry("$name.class")) }, name))
                val found = linkedSetOf<String>()
                for (ref in references(cf)) {
                    PLATFORM_PATHS.firstOrNull { ref.startsWith(it) }?.let { found += "platform type $ref" }
                    resolveAllowed(ref)?.let { found += it }
                }
                found.forEach { violations += Violation("$name (${jar.name})", 0, "dependency of core references $it") }
            }
            return Report(violations, scanned)
        }

        private fun take(origin: File, name: String, bytes: ByteArray, fromDir: Boolean) {
            val inCore = name.startsWith(CORE_PATH)
            // Only Kotlin classes can carry a package override; skip the rest without parsing them.
            if (!inCore && !String(bytes, Charsets.ISO_8859_1).contains("kotlin/Metadata")) return
            val cf = parse(name, bytes)
            val pn = cf.pn
            val relocated = fromDir && !inCore && pn != null && isCorePackage(pn)
            if (!inCore && !relocated) return
            scanned += "${origin.path}!$name"
            violations += check(name, cf, if (origin in testEntries) TEST_FRAMEWORK_PATHS else emptyList())
            if (relocated) violations += Violation(name, 0, "declares Kotlin package $pn but sits outside core (JvmPackageName)")
        }

        /** Every type that [cf] names in a class reference or a descriptor or signature, not in a plain string constant. */
        private fun references(cf: ClassFile): List<String> {
            val out = mutableListOf<String>()
            for (idx in cf.classRefs) {
                val name = cf.utf8[idx] ?: continue
                if (name.startsWith("[")) out += structuralTypes(name) else out += name
            }
            for (idx in cf.descriptors) cf.utf8[idx]?.let { out += structuralTypes(it) }
            return out
        }

        private val platformLoader = ClassLoader::class.java.getMethod("getPlatformClassLoader").invoke(null) as ClassLoader

        private fun jdkHas(name: String) = platformLoader.getResource("$name.class") != null

        private fun isPlatformJar(f: File) = platformJars.getOrPut(f) { zip(f).getEntry("android/os/Build.class") != null }

        /**
         * For a class in an allowed root: null if it is a JDK class or trusted stdlib, a violation text if it is not
         * found anywhere or comes from a platform jar; any other jar class is queued so that its own references are scanned.
         */
        private fun resolveAllowed(name: String): String? {
            if (ALLOWED_PATHS.none { name.startsWith(it) } || name.startsWith("java/") || name.startsWith(CORE_PATH)) return null
            return resolved.getOrPut(name) {
                when {
                    jdkHas(name) -> null
                    else -> {
                        val jar = jars.firstOrNull { zip(it).getEntry("$name.class") != null }
                        when {
                            jar == null -> "unresolved class $name (not in the JDK and in no classpath jar)"
                            isPlatformJar(jar) -> "platform class $name (from ${jar.name})"
                            jar.name.startsWith("kotlin-stdlib") -> null
                            else -> { if (queued.add(name)) pending += name to jar; null }
                        }
                    }
                }
            }
        }

        private fun forbidden(name: String, extraAllowed: List<String>): String? = when {
            name.startsWith("android/") || name.startsWith("androidx/") -> "Android type $name"
            PLATFORM_PATHS.any { name.startsWith(it) } -> "platform type $name"
            name.startsWith(CORE_PATH) -> null
            name.substringBeforeLast('/', "") in ownPackages -> "first-party class outside core $name"
            extraAllowed.any { name.startsWith(it) } -> null
            name.startsWith("java/") -> null
            ALLOWED_PATHS.any { name.startsWith(it) } -> resolveAllowed(name)
            else -> "type outside core $name"
        }

        private fun check(entry: String, cf: ClassFile, extraAllowed: List<String>): List<Violation> {
            val found = linkedSetOf<String>()
            val structural = mutableSetOf<Int>()
            for (idx in cf.classRefs) {
                structural += idx
                val name = cf.utf8[idx] ?: continue
                if (name.startsWith("[")) structuralTypes(name).forEach { forbidden(it, extraAllowed)?.let { f -> found += f } }
                else forbidden(name, extraAllowed)?.let { found += it }
            }
            for (idx in cf.descriptors) {
                structural += idx
                cf.utf8[idx]?.let { s -> structuralTypes(s).forEach { forbidden(it, extraAllowed)?.let { f -> found += f } } }
            }
            // Everything else (string constants, annotation values, names) only gets the platform deny: it is data, not a type.
            cf.utf8.forEachIndexed { idx, s ->
                if (s != null && idx !in structural) {
                    looseTypes(s).forEach { name ->
                        if (name.startsWith("android/") || name.startsWith("androidx/")) found += "Android type $name"
                        else if (PLATFORM_PATHS.any { name.startsWith(it) }) found += "platform type $name"
                    }
                }
            }
            for (idx in cf.stringRefs) {
                val s = cf.utf8[idx] ?: continue
                if (CLASS_LITERAL.matches(unwrapArray(s))) found += "Android class name string \"$s\""
            }
            return found.map { Violation(entry, 0, "references $it") }
        }
    }

    private val FALLBACK_LOOSE = Regex("""(?<![\w/$])L([a-z_][\w$]*(?:/[\w$]+)+)[;<]""")
    private val FALLBACK_STRUCTURAL = Regex("""(?<![\w/$])L([\w$]+(?:/[\w$]+)*)[;<]""")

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

    /** Types in a descriptor or generic signature, which the compiler wrote itself: any name counts. */
    private fun structuralTypes(s: String): List<String> =
        (descriptorTypes(s) ?: emptyList()) + FALLBACK_STRUCTURAL.findAll(s).map { it.groupValues[1] }

    /** Types that a free-form string merely looks like it names: package-qualified, lower-case package only. */
    private fun looseTypes(s: String): List<String> = FALLBACK_LOOSE.findAll(s).map { it.groupValues[1] }.toList()

    private val PLATFORM_PATHS = listOf(
        "android/", "androidx/", "dalvik/", "com/android/", "org/json/", "org/xmlpull/", "org/apache/http/", "javax/microedition/",
        "kotlinx/coroutines/android/",
    )
    private val ALLOWED_PATHS = listOf(CORE_PATH, "java/", "javax/", "kotlin/", "kotlinx/", "org/jetbrains/annotations/")

    private class ClassFile(
        val utf8: Array<String?>,
        val classRefs: List<Int>,
        val stringRefs: List<Int>,
        /** Utf8 indices that hold a descriptor or a generic signature. */
        val descriptors: Set<Int>,
        val pn: String?,
    )

    private fun parse(entry: String, bytes: ByteArray): ClassFile {
        val stream = bytes.inputStream()
        DataInputStream(stream).use { d ->
            require(d.readInt() == 0xCAFEBABE.toInt()) { "$entry is not a class file" }
            d.readUnsignedShort(); d.readUnsignedShort()
            val count = d.readUnsignedShort()
            val utf8 = arrayOfNulls<String>(count)
            val classRefs = mutableListOf<Int>()
            val stringRefs = mutableListOf<Int>()
            val descriptors = mutableSetOf<Int>()
            var i = 1
            while (i < count) {
                when (val tag = d.readUnsignedByte()) {
                    1 -> utf8[i] = d.readUTF()
                    3, 4, 9, 10, 11, 17, 18 -> d.skipNBytes(4)
                    5, 6 -> { d.skipNBytes(8); i++ }
                    7 -> classRefs += d.readUnsignedShort()
                    8 -> stringRefs += d.readUnsignedShort()
                    12 -> { d.skipNBytes(2); descriptors += d.readUnsignedShort() }
                    15 -> d.skipNBytes(3)
                    16 -> descriptors += d.readUnsignedShort()
                    19, 20 -> d.skipNBytes(2)
                    else -> error("$entry: unknown constant-pool tag $tag")
                }
                i++
            }
            d.skipNBytes(6)
            d.skipNBytes(2L * d.readUnsignedShort())
            var pn: String? = null
            repeat(2) { // fields, then methods
                repeat(d.readUnsignedShort()) {
                    d.skipNBytes(4)
                    descriptors += d.readUnsignedShort()
                    readAttributes(d, stream, utf8, descriptors) { }
                }
            }
            readAttributes(d, stream, utf8, descriptors) { found -> if (pn == null) pn = found }
            return ClassFile(utf8, classRefs, stringRefs, descriptors, pn?.takeIf { it.isNotEmpty() })
        }
    }

    /** Reads the attributes that name types (Signature, annotations); each attribute is cut to its stated length. */
    private fun readAttributes(
        d: DataInputStream,
        stream: java.io.ByteArrayInputStream,
        utf8: Array<String?>,
        descriptors: MutableSet<Int>,
        onPn: (String) -> Unit,
    ) {
        repeat(d.readUnsignedShort()) {
            val name = utf8[d.readUnsignedShort()]
            val length = d.readInt().toLong()
            val start = stream.available()
            when (name) {
                "Signature" -> descriptors += d.readUnsignedShort()
                "RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations" ->
                    repeat(d.readUnsignedShort()) { readAnnotation(d, utf8, descriptors)?.let(onPn) }
                "RuntimeVisibleParameterAnnotations", "RuntimeInvisibleParameterAnnotations" ->
                    repeat(d.readUnsignedByte()) { repeat(d.readUnsignedShort()) { readAnnotation(d, utf8, descriptors) } }
            }
            val used = (start - stream.available()).toLong()
            require(used <= length) { "attribute $name overruns its length" }
            d.skipNBytes(length - used)
        }
    }

    /** The `pn` of a `kotlin.Metadata` annotation, else null; the whole annotation is consumed either way. */
    private fun readAnnotation(d: DataInputStream, utf8: Array<String?>, descriptors: MutableSet<Int>): String? {
        val typeIndex = d.readUnsignedShort()
        descriptors += typeIndex
        val type = utf8[typeIndex]
        var pn: String? = null
        repeat(d.readUnsignedShort()) {
            val name = utf8[d.readUnsignedShort()]
            val value = readElement(d, utf8, descriptors)
            if (type == "Lkotlin/Metadata;" && name == "pn") pn = value
        }
        return pn
    }

    private fun readElement(d: DataInputStream, utf8: Array<String?>, descriptors: MutableSet<Int>): String? {
        when (val tag = d.readUnsignedByte().toChar()) {
            's' -> return utf8[d.readUnsignedShort()]
            'e' -> { descriptors += d.readUnsignedShort(); d.skipNBytes(2) }
            'c' -> descriptors += d.readUnsignedShort()
            '@' -> readAnnotation(d, utf8, descriptors)
            '[' -> repeat(d.readUnsignedShort()) { readElement(d, utf8, descriptors) }
            'B', 'C', 'D', 'F', 'I', 'J', 'S', 'Z' -> d.skipNBytes(2)
            else -> error("unknown annotation element tag $tag")
        }
        return null
    }
}
