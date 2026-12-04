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
 * - a `java`, `javax`, `kotlin`, `kotlinx` or annotations class that core references is looked up in the runtime jars first,
 *   then in the host JDK. A JDK class is trusted; so is a class in the jar that Gradle identified by component id as
 *   `org.jetbrains.kotlin:kotlin-stdlib` (the `stdlibJars` argument; never a jar file name). Every other class, whatever its
 *   package, is read and what it references is checked the same way (a chain through a non-allowed package is followed to
 *   the end); a class found nowhere fails as unresolved, and a class only in a jar that holds `android.os.Build` (a platform
 *   jar) fails. A jar class in a package owned by a JDK module of the running VM (`java.*` included) shadows a JDK name and
 *   fails, a class that two jars define fails (the module's `R` classes, in `classes.jar` and `R.jar` of the unit-test
 *   classpath, excepted), and a classpath entry that is not a directory, `.jar` or `.zip` fails. A platform jar on the
 *   classpath fails too; only the caller of the unit-test classpath (`allowPlatformJars`, for the mockable android.jar that
 *   re-declares JDK names) leaves it out of the shadow and duplicate checks, never a variant's runtime jars. A core class in `META-INF/versions/<n>/com/furgo/launcher/core/` of a
 *   jar is scanned as core. Not covered: other multi-release entries when a dependency class is followed, jars nested in jars;
 * - `android`, `androidx`, `dalvik`, `com.android`, `org.json`, `org.xmlpull`, `org.apache.http`, `javax.microedition` and
 *   `kotlinx.coroutines.android` are denied by name in sources, class references, descriptors, signatures and string constants.
 *
 * Source scan, `.kt` and `.java` in `src/main/kotlin`, `src/main/java`, every other source set except `test*` and
 * `androidTest*`, and every Kotlin or Java source directory a variant compiles (a custom `srcDir`; Gradle hands these
 * over and the guard test fails if one is not read). Comments and literals are masked, the package line is found by
 * tokenising past file annotations (balanced parentheses, brackets and type arguments, a name or target split over lines or
 * spaced, backticked names and package segments kept, a leading `#!` line blanked), imports are tokenised, and both run in
 * linear time. `org.jetbrains.annotations` is allowed in class files only: in core source an import and a fully qualified use
 * both fail. Sources under `<module>/build/generated/` are scanned but their location is not a violation. [checkCoreClassSources]
 * cross-checks the source scan against the classes: a top-level core class from a source the scan did not treat as core fails. For core files the scan flags platform and denied names (imports, wildcard, fully qualified, typealias,
 * backticks, spaced dots), `com.furgo.launcher.<not core>`, every package the module declares outside core, imports outside
 * the allowed roots, string literals that are whole platform class names (array form `[Landroid.os.Build;` included),
 * `forName`/`loadClass` with a platform-prefixed string, and core sources outside `src/main`. `JvmPackageName` and
 * `INVISIBLE_` suppressions are flagged in EVERY non-test source, in code, in simple, raw and escaped string values. A
 * local named `android` used as a receiver is reported too; rename it.
 *
 * Followed dependency classes get the same string-constant checks as core classes, best effort (a string that is a whole platform class
 * name, a platform-prefixed type name or a signature that names one in any other Utf8 text such as a local-variable table or an
 * `AnnotationDefault`). There is no exemption. The classes of the `kotlin-stdlib` component are trusted and not read, so their own
 * `"android.os.Build$VERSION"` probe is not seen. kotlinx-coroutines-core 1.10.2 would trip this check on two probes in
 * `FastServiceLoader`/`FastServiceLoaderKt` if it ever became a dependency that core reaches (a known future false positive: the owner
 * decides then). Generic signatures are read token by token (identifiers, nesting depth, inner-class chain and name count are capped). A structural
 * descriptor or signature that the tokeniser rejects is a violation (a compiler never writes one, and the pattern misses a name after a
 * primitive); free text keeps the names read before it broke, plus the pattern. The patterns are non-recursive, so a 64k-character chain cannot overflow the stack. A name after a primitive array in a
 * type argument (`Ljava/util/Map<[ILx/Y;>;`) is seen. In free text that is not a well-formed signature, a platform-prefixed name is also
 * looked for anywhere after an `L`, so a cap or a stray character cannot hide it.
 *
 * Result binding, `CorePackageRuleTest` prints `coreguard-stamp=<sha256>` (an `@AfterClass`) into its result XML. The hash covers the
 * `coreguard.*` values (paths), the content of the list files they name (paths) and the hashes of the rule and test sources
 * ([runStamp]); it does NOT cover the bytes of the scanned classes, jars or sources (those rely on Gradle's input snapshots and its
 * up-to-date checks). `verifyCoreGuardResults` computes the same value from the arguments of the unit-test task and fails on a
 * missing, extra or different stamp, and, when `CI` or `GITHUB_ACTIONS` is set, on a task restored FROM-CACHE (the build script also
 * makes the guard's unit-test tasks non-cacheable there). A stale result or one from other inputs fails; a hand-written one that
 * runs the same algorithm does not (the stamp is not a secret).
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
 * seen in source, the relocation check on `pn` is the backstop; Type annotations are not read as types (their Utf8 text only gets the platform
 * deny); service files (`META-INF/services`) are not read; every class that core reaches through a dependency is followed whatever its package and checked for the named platform
 * packages, and one found nowhere fails (so a bridge chain is caught), but a dependency class that merely uses a non-allowed package
 * that is itself clean is not a violation; classes from other first-party modules (`:vehicle-obd`, `:plugin-sdk`) arrive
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

    /** Jars of every variant's runtime classpath that Gradle identified as `org.jetbrains.kotlin:kotlin-stdlib` by component id. */
    fun variantStdlibJars(): Map<String, List<File>> = variantLists(".stdlib")

    /** Kotlin and Java source directories every variant compiles, keyed by variant name; Gradle passes a file that lists them. */
    fun variantSourceDirs(): Map<String, List<File>> = variantLists(".sources")

    /** The compiled test classes, which may use JUnit and Hamcrest. */
    fun testClassDirs(): List<File> = existing(
        requireNotNull(System.getProperty("coreguard.testClasses")) { "coreguard.testClasses not set by Gradle" }
            .split(File.pathSeparator).filter { it.isNotEmpty() }.map(::File),
    )

    /** Prefix of the line that the guard test prints into its result XML; `verifyCoreGuardResults` in `app/build.gradle.kts` computes the same value. */
    const val STAMP_PREFIX = "coreguard-stamp="

    /**
     * Binds a result XML to the run that wrote it: SHA-256 (hex) of the sorted `coreguard.*` system properties of this JVM (the
     * module directory replaced by `<module>`), the content of the list files that the `.jars`, `.stdlib` and `.sources`
     * properties name, and the hashes of the rule and test sources. It does not cover the bytes of the scanned classes, jars or sources. A result
     * file from another input set (stale, from a different classpath, or hand-written without the build script's algorithm)
     * does not carry the value the verifier computes. It is not a secret: whoever can run the build script's algorithm can forge it.
     */
    fun runStamp(props: Map<String, String> = System.getProperties().stringPropertyNames().associateWith { System.getProperty(it)!! }): String {
        val module = requireNotNull(props["coreguard.moduleDir"]) { "coreguard.moduleDir not set by Gradle" }
        fun norm(v: String) = v.replace(module, "<module>")
        fun sha(text: String) = java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
        val arch = "src/test/kotlin/com/furgo/launcher/arch"
        val text = buildString {
            for (key in props.keys.filter { it.startsWith("coreguard.") }.sorted()) {
                append(key).append('=').append(norm(props.getValue(key))).append('\n')
                if (key.endsWith(".jars") || key.endsWith(".stdlib") || key.endsWith(".sources")) {
                    append(key).append(".content=").append(norm(File(props.getValue(key)).readText())).append('\n')
                }
            }
            for (f in listOf("CorePackageRule.kt", "CorePackageRuleTest.kt")) append(f).append('=').append(sha(File(module, "$arch/$f").readText())).append('\n')
        }
        return sha(text)
    }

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
        val generated = File(moduleDir, "build/generated").canonicalPath + File.separator
        for (root in extraRoots.filter { it.isDirectory }) {
            // Generated sources (KSP, AIDL) are scanned like any other; only their location is not a violation.
            walk(root, (if ((root.canonicalPath + File.separator).startsWith(generated)) "generated:" else "outside:") + root.path)
        }
        // Packages that the module declares outside core, so that a first-party package of any name is recognised as non-core.
        val firstParty = sources.mapNotNull { declaredPackage(maskedCode(it.text, it.file.extension == "kt")) }
            .filter { !isCorePackage(it) && !CORE_PACKAGE.startsWith("$it.") }
            // Longer names are cut to their first segments: a hostile package line cannot make the scan slow, and a cut name still matches.
            .map { it.split('.').take(MAX_PACKAGE_DEPTH).joinToString(".") }.toSet()
        for (s in sources) {
            val result = analyse(s.path, s.text, s.file.extension == "kt", firstParty)
            if (result.core) scanned += s.path
            violations += result.violations
            if (result.core && s.set != "main" && !s.set.startsWith("generated:")) {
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

    /** A Kotlin file may start with a `#!` line; it is blanked first, so an opening comment or quote on it hides nothing. */
    private fun withoutShebang(kotlin: Boolean, text: String): String {
        val start = if (text.startsWith("﻿")) 1 else 0
        if (!kotlin || !text.startsWith("#!", start)) return text
        val e = (start until text.length).firstOrNull { text[it] == '\n' || text[it] == '\r' } ?: text.length
        return text.substring(0, start) + " ".repeat(e - start) + text.substring(e)
    }

    private fun maskedCode(rawText: String, kotlin: Boolean): String {
        val bomless = withoutShebang(kotlin, rawText).removePrefix("﻿")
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
        val bomless = withoutShebang(kotlin, rawText).removePrefix("﻿")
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
        // org.jetbrains.annotations is allowed in class files only (Kotlin writes it): an import is a violation, so a fully qualified use is too.
        for ((start, segments) in dottedNames(code)) {
            if (segments.size >= 3 && segments[0] == "org" && segments[1] == "jetbrains" && segments[2] == "annotations" && freeStandingAt(code, start)) {
                at(start, "Reference to org.jetbrains.annotations in source", code)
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
                // Use-site target and annotation name: segments joined by `:` or `.`, white space (also a newline) allowed around them.
                while (true) {
                    skipWs()
                    if (i >= n || code[i] == '[') break
                    val before = i
                    if (code[i] == '`') skipTicks() else while (i < n && isIdent(code[i])) i++
                    if (i == before) break
                    skipWs()
                    if (i < n && (code[i] == ':' || code[i] == '.')) i++ else break
                }
                skipWs()
                if (i < n && code[i] == '<') skipBalanced('<', '>')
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
                if (i < n && code[i] == '`') {
                    skipTicks()
                    name.append(code, s0 + 1, maxOf(s0 + 1, i - 1))
                } else {
                    while (i < n && isIdent(code[i])) i++
                    if (i == s0) break
                    name.append(code, s0, i)
                }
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
    fun scanClasspath(
        entries: List<File>,
        testEntries: Collection<File> = emptyList(),
        stdlibJars: Collection<File> = emptyList(),
        allowPlatformJars: Boolean = false,
    ): Report = ClassScan(existing(entries), testEntries, stdlibJars, allowPlatformJars).use { it.run() }

    /**
     * Cross-check of the source scan: every class under `com/furgo/launcher/core/` in the class directories [classDirs] must come
     * from a source file (by its `SourceFile` attribute) that the source scan treated as core ([coreSources], the `scanned` list of
     * [scanSources]). A core class from a file that the source scan took for non-core means the package line was misread. Top-level
     * classes only, and the match is by file name, so a non-core file named like a real core file is not caught by this check.
     */
    fun checkCoreClassSources(classDirs: List<File>, coreSources: Collection<String>): List<Violation> {
        val names = coreSources.map { it.substringAfterLast('/') }.toSet()
        val out = mutableListOf<Violation>()
        for (dir in existing(classDirs).filter { it.isDirectory }) {
            dir.walkTopDown().filter { it.isFile && it.extension == "class" }.sortedBy { it.path }.forEach { f ->
                val name = f.relativeTo(dir).invariantSeparatorsPath
                if (!name.startsWith(CORE_PATH)) return@forEach
                require(f.length() <= MAX_CLASS_BYTES) { "$name is larger than $MAX_CLASS_BYTES bytes" }
                val cf = parse(name, f.readBytes())
                // A `$` class is skipped only if it carries an InnerClasses attribute: inlined stdlib lambdas (`$$inlined$sortedBy$1`) carry the
                // stdlib's SourceFile (`Comparisons.kt`). Edge: a nested class of a non-core file is skipped too; its top-level class is checked.
                if (name.substringAfterLast('/').contains('$') && cf.hasInnerClasses) return@forEach
                val source = cf.sourceFile
                when {
                    source == null -> out += Violation(name, 0, "core class has no SourceFile attribute, so its source cannot be matched")
                    source !in names -> out += Violation(name, 0, "core class comes from $source, which the source scan did not treat as core")
                }
            }
        }
        return out
    }

    private fun readCapped(input: java.io.InputStream, what: String): ByteArray {
        val bytes = input.use { it.readNBytes(MAX_CLASS_BYTES + 1) }
        require(bytes.size <= MAX_CLASS_BYTES) { "$what is larger than $MAX_CLASS_BYTES bytes" }
        return bytes
    }

    /** A core class inside a multi-release jar (`META-INF/versions/N/com/furgo/launcher/core/...`) is core too. */
    private fun isCoreEntry(name: String): Boolean {
        if (name.startsWith(CORE_PATH)) return true
        val v = "META-INF/versions/"
        if (!name.startsWith(v)) return false
        val slash = name.indexOf('/', v.length)
        return slash > v.length && name.substring(v.length, slash).all { it.isDigit() } && name.startsWith(CORE_PATH, slash + 1)
    }

    /** Packages that the JDK modules of the running VM own (`java.*` too): a jar class in one of them shadows a JDK name. */
    private val JDK_PACKAGES: Set<String> by lazy {
        ModuleLayer.boot().modules().flatMap { it.packages }.map { it.replace('.', '/') }.toSet()
    }

    /** AGP puts the module's `R` classes into both `classes.jar` and `R.jar` of the unit-test classpath; that overlap is not a duplicate. */
    private val AGP_R_CLASS = Regex("""com/furgo/launcher/R(?:[$][A-Za-z0-9_]+)*""")

    private fun packageOf(name: String) = name.substringBeforeLast('/', "")

    private fun jdkOwned(name: String) = name.startsWith("java/") || packageOf(name) in JDK_PACKAGES

    private class ClassScan(
        val entries: List<File>,
        val testEntries: Collection<File>,
        stdlibJars: Collection<File>,
        val allowPlatformJars: Boolean,
    ) : AutoCloseable {
        val violations = mutableListOf<Violation>()
        val scanned = mutableListOf<String>()
        private val ownPackages = mutableSetOf<String>()
        private val jars = entries.filter { it.isFile }
        private val dirs = entries.filter { it.isDirectory }
        private val stdlib = stdlibJars.map { it.canonicalFile }.toSet()
        private val zips = mutableMapOf<File, ZipFile>()
        private val platformJars = mutableMapOf<File, Boolean>()
        private val resolved = mutableMapOf<String, String?>()
        private val pending = ArrayDeque<Pair<String, File>>()
        private val queued = mutableSetOf<String>()

        init {
            // A file the guard cannot read as a jar would be skipped silently otherwise.
            val unreadable = jars.filter { it.extension != "jar" && it.extension != "zip" }
            require(unreadable.isEmpty()) { "classpath entries that are neither a directory nor a .jar/.zip file: $unreadable" }
            for (e in entries.filter { it.isDirectory }) {
                e.walkTopDown().filter { it.isFile && it.extension == "class" }.forEach {
                    val name = it.relativeTo(e).invariantSeparatorsPath
                    if (!name.startsWith(CORE_PATH)) name.substringBeforeLast('/', "").takeIf { p -> p.isNotEmpty() }?.let(ownPackages::add)
                }
            }
        }

        override fun close() = zips.values.forEach { it.close() }

        private fun zip(f: File) = zips.getOrPut(f) { ZipFile(f) }

        /**
         * One pass over the jar entries: a class that shadows a JDK name, or that two jars define, is a violation. A platform jar (it holds
         * `android/os/Build`) is a violation too, unless [allowPlatformJars]: the unit-test classpath carries the mockable android.jar, which
         * re-declares JDK names, and only then is it left out of these checks. A runtime jar of a variant is never allowed to be one, so a
         * dependency cannot use the exemption to hide a shadow.
         */
        private fun checkJarNames() {
            val owner = mutableMapOf<String, File>()
            for (jar in jars) {
                if (isPlatformJar(jar)) {
                    if (allowPlatformJars) continue
                    violations += Violation(jar.name, 0, "platform jar on the classpath (it holds android/os/Build)")
                }
                for (entry in zip(jar).entries()) {
                    val n = entry.name
                    if (!n.endsWith(".class") || n.startsWith("META-INF/") || n == "module-info.class" || entry.isDirectory) continue
                    val cls = n.removeSuffix(".class")
                    if (jdkOwned(cls)) violations += Violation("$n (${jar.name})", 0, "jar class $cls shadows a JDK name (package ${packageOf(cls)})")
                    val first = owner.putIfAbsent(cls, jar)
                    if (first != null && first != jar && !AGP_R_CLASS.matches(cls)) violations += Violation("$n (${jar.name})", 0, "class $cls is defined in more than one jar (${first.name}, ${jar.name})")
                }
            }
        }

        fun run(): Report {
            checkJarNames()
            for (e in entries) {
                when {
                    e.isDirectory -> e.walkTopDown().filter { it.isFile && it.extension == "class" }.sortedBy { it.path }.forEach { f ->
                        val name = f.relativeTo(e).invariantSeparatorsPath
                        require(f.length() <= MAX_CLASS_BYTES) { "$name is larger than $MAX_CLASS_BYTES bytes" }
                        take(e, name, f.readBytes(), fromDir = true)
                    }
                    else -> zip(e).let { zip ->
                        zip.entries().asSequence().filter { isCoreEntry(it.name) && it.name.endsWith(".class") }.forEach { entry ->
                            take(e, entry.name, readCapped(zip.getInputStream(entry), entry.name), fromDir = false)
                        }
                    }
                }
            }
            // Every class that core reaches, whatever its package, is read: what it references is checked the same way.
            while (pending.isNotEmpty()) {
                val (name, origin) = pending.removeFirst()
                val bytes = if (origin.isDirectory) readCapped(File(origin, "$name.class").inputStream(), name)
                else readCapped(zip(origin).let { it.getInputStream(it.getEntry("$name.class")) }, name)
                val cf = parse(name, bytes)
                val found = linkedSetOf<String>()
                for (ref in references(cf, found)) {
                    PLATFORM_PATHS.firstOrNull { ref.startsWith(it) }?.let { found += "platform type $ref" }
                    resolveClass(ref)?.let { found += it }
                }
                found += constantHits(cf)
                found.forEach { violations += Violation("$name (${origin.name})", 0, "dependency of core references $it") }
            }
            return Report(violations, scanned)
        }

        private fun take(origin: File, name: String, bytes: ByteArray, fromDir: Boolean) {
            val inCore = isCoreEntry(name)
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
        private fun references(cf: ClassFile, problems: MutableCollection<String>): List<String> {
            val out = mutableListOf<String>()
            for (idx in cf.classRefs) {
                val name = cf.utf8[idx] ?: continue
                out += classRefTypes(name, problems)
            }
            for (idx in cf.descriptors) cf.utf8[idx]?.let { out += structuralTypes(it, problems) }
            return out
        }

        private val platformLoader = ClassLoader::class.java.getMethod("getPlatformClassLoader").invoke(null) as ClassLoader

        private fun jdkHas(name: String) = platformLoader.getResource("$name.class") != null

        private fun isPlatformJar(f: File) = platformJars.getOrPut(f) { zip(f).getEntry("android/os/Build.class") != null }

        /**
         * Looks [name] up in the runtime jars first, then in the JDK, whatever its package: null for a core class, the JDK and the
         * stdlib jar given by component id; a violation text for a class found nowhere or only in a platform jar. Any other class
         * (jar, or a class directory) is queued so that what it references is checked too. Shadowing and duplicates: [checkJarNames].
         */
        private fun resolveClass(name: String): String? {
            if (isCoreEntry("$name.class")) return null
            return resolved.getOrPut(name) {
                val inJars = jars.filter { zip(it).getEntry("$name.class") != null }
                val plain = inJars.filter { !isPlatformJar(it) }
                when {
                    plain.isNotEmpty() -> follow(name, plain.first())
                    jdkHas(name) -> null
                    inJars.isNotEmpty() -> "platform class $name (from ${inJars.first().name})"
                    else -> dirs.firstOrNull { File(it, "$name.class").isFile }?.let { follow(name, it) }
                        ?: "unresolved class $name (not in the runtime jars and not in the JDK)"
                }
            }
        }

        private fun follow(name: String, origin: File): String? {
            if (origin.canonicalFile in stdlib) return null
            if (queued.add(name)) pending += name to origin
            return null
        }

        private fun forbidden(name: String, extraAllowed: List<String>): String? = when {
            name.startsWith("android/") || name.startsWith("androidx/") -> "Android type $name"
            PLATFORM_PATHS.any { name.startsWith(it) } -> "platform type $name"
            name.startsWith(CORE_PATH) -> null
            name.substringBeforeLast('/', "") in ownPackages -> "first-party class outside core $name"
            extraAllowed.any { name.startsWith(it) } -> null
            ALLOWED_PATHS.any { name.startsWith(it) } -> resolveClass(name)
            else -> "type outside core $name"
        }

        /**
         * Everything that is not a type reference (string constants, annotation values, names, local-variable tables, `AnnotationDefault`)
         * only gets the platform deny, so `"Light/dark;"` is fine; a string that is a whole platform class name is flagged too.
         * Applied to core classes and to every followed dependency class.
         */
        private fun constantHits(cf: ClassFile): Set<String> {
            val found = linkedSetOf<String>()
            val structural = cf.classRefs.toSet() + cf.descriptors
            cf.utf8.forEachIndexed { idx, s ->
                if (s != null && idx !in structural) {
                    val read = readSignature(s)
                    // A string that is not a well-formed signature may hide a name right after a primitive (`[ILandroid/os/Bundle;`), where the anchored pattern cannot match.
                    val unread = if (read.ok) emptyList() else platformAnywhere(s)
                    (looseTypes(s) + read.names + unread).forEach { name ->
                        if (name.startsWith("android/") || name.startsWith("androidx/")) found += "Android type $name"
                        else if (PLATFORM_PATHS.any { name.startsWith(it) }) found += "platform type $name"
                    }
                }
            }
            for (idx in cf.stringRefs) {
                val s = cf.utf8[idx] ?: continue
                if (CLASS_LITERAL.matches(unwrapArray(s))) found += "Android class name string \"$s\""
            }
            return found
        }

        private fun check(entry: String, cf: ClassFile, extraAllowed: List<String>): List<Violation> {
            val found = linkedSetOf<String>()
            for (idx in cf.classRefs) {
                val name = cf.utf8[idx] ?: continue
                classRefTypes(name, found).forEach { forbidden(it, extraAllowed)?.let { f -> found += f } }
            }
            for (idx in cf.descriptors) {
                cf.utf8[idx]?.let { s -> structuralTypes(s, found).forEach { forbidden(it, extraAllowed)?.let { f -> found += f } } }
            }
            found += constantHits(cf)
            return found.map { Violation(entry, 0, "references $it") }
        }
    }

    private val PLATFORM_ANYWHERE_PREFIX = java.util.regex.Pattern.compile(
        "L(?:androidx|android|dalvik|com/android|org/json|org/xmlpull|org/apache/http|javax/microedition|kotlinx/coroutines/android)/",
    )

    private fun isRunChar(c: Char) = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_' || c == '$' || c == '/'

    /**
     * Platform names after any `L`, even right after another word character (`[ILandroid/os/Bundle;`, `xLandroid/os/Build.VERSION;`),
     * ended by `;`, `<` or `.` (the inner-class form). Each `[\w$/]` run is scanned once, so hostile text stays linear: a pattern
     * that restarts at every `L` inside one long run is quadratic.
     */
    internal fun platformAnywhere(s: String): List<String> {
        val out = mutableListOf<String>()
        val m = PLATFORM_ANYWHERE_PREFIX.matcher(s)
        var i = 0
        while (i < s.length) {
            if (!isRunChar(s[i])) { i++; continue }
            var j = i
            while (j < s.length && isRunChar(s[j])) j++
            if (j < s.length && s[j] in ";<.") {
                m.region(i, j)
                if (m.find() && m.end() < j) out += s.substring(m.start() + 1, j)
            }
            i = j
        }
        return out
    }
    private val FALLBACK_LOOSE = Regex("""(?<![\w/$])L([a-z_][\w$]*+/[\w$/]++)[;<]""")
    private val FALLBACK_STRUCTURAL = Regex("""(?<![\w/$])L([\w$/]++)[;<]""")

    /** A class name as the JVMS writes it (4.7.9.1): none of `. ; [ < > :`, no space or `(`, no leading, trailing or doubled `/`. */
    private fun validClassName(name: String): Boolean =
        name.isNotEmpty() && name.none { it in ".;[<>: (" } && !name.startsWith("/") && !name.endsWith("/") && !name.contains("//")

    /** Object types named by a method or field descriptor; null if [s] is not a plain descriptor (a name that breaks the rule above makes it not one). */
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
                    if (!validClassName(name)) return null
                    out += name
                    i = e + 1
                }
                else -> return null
            }
        }
        return out
    }

    /**
     * Class types named by a generic signature (JVMS 4.7.9.1: class, method or field signature), read token by token. Returns a
     * [SignatureRead]: `ok = false` (malformed, or past a cap) with the names read so far. A type variable (`TT;`) names no class; an inner class of a parameterised type (`Lp/O<TT;>.I;`) names `p/O` and `p/O$I`.
     */
    internal fun readSignature(s: String): SignatureRead {
        val out = mutableListOf<String>()
        var i = 0
        var depth = 0
        // An identifier holds none of `. ; [ / < > :` (JVMS 4.7.9.1); a package path (`/`) is allowed in a class name only.
        fun ident(stop: String, path: Boolean): String? {
            val start = i
            while (i < s.length && s[i] !in stop) {
                if (s[i] in ".;[<>:" || (!path && s[i] == '/')) return null
                i++
            }
            if (i == start || i >= s.length) return null
            val name = s.substring(start, i)
            return if (path && (name.startsWith("/") || name.endsWith("/") || name.contains("//"))) null else name
        }
        fun refType(): Boolean {
            if (++depth > MAX_SIGNATURE_DEPTH || out.size > MAX_SIGNATURE_NAMES) return false
            try {
                while (i < s.length && s[i] == '[') i++
                if (i >= s.length) return false
                when (s[i]) {
                    'B', 'C', 'D', 'F', 'I', 'J', 'S', 'Z' -> { i++; return true }
                    'T' -> { i++; if (ident(";", false) == null) return false; i++; return true }
                    'L' -> {
                        i++
                        val outer = ident("<;.", true) ?: return false
                        out += outer
                        var name = outer
                        var inner = 0
                        while (true) {
                            when (s.getOrNull(i)) {
                                '<' -> {
                                    i++
                                    if (s.getOrNull(i) == '>') return false
                                    while (s.getOrNull(i) != '>') {
                                        when (s.getOrNull(i)) {
                                            null -> return false
                                            '*' -> i++
                                            '+', '-' -> { i++; if (!refType()) return false }
                                            else -> if (!refType()) return false
                                        }
                                    }
                                    i++
                                }
                                '.' -> {
                                    i++
                                    if (++inner > MAX_SIGNATURE_DEPTH) return false
                                    name = name + "$" + (ident("<;.", false) ?: return false)
                                    out += name
                                }
                                ';' -> { i++; return true }
                                else -> return false
                            }
                        }
                    }
                    else -> return false
                }
            } finally { depth-- }
        }
        if (s.startsWith("<")) {
            i++
            if (s.getOrNull(i) == '>') return SignatureRead(out, false)
            while (s.getOrNull(i) != '>') {
                if (ident(":", false) == null) return SignatureRead(out, false)
                if (s.getOrNull(i) != ':') return SignatureRead(out, false)
                while (s.getOrNull(i) == ':') {
                    i++
                    if (s.getOrNull(i) != ':' && !refType()) return SignatureRead(out, false)
                }
            }
            i++
        }
        while (i < s.length) {
            when (s[i]) {
                '(', ')' -> i++
                '^' -> { i++; if (!refType()) return SignatureRead(out, false) }
                'V' -> i++
                else -> if (!refType()) return SignatureRead(out, false)
            }
        }
        return SignatureRead(out, true)
    }

    /** [names]: the class names read so far (all of them when [ok]); a cap or a malformed signature makes [ok] false and keeps the partial list. */
    internal class SignatureRead(val names: List<String>, val ok: Boolean)

    internal fun signatureTypes(s: String): List<String>? = readSignature(s).takeIf { it.ok }?.names

    private const val MAX_SIGNATURE_DEPTH = 64
    private const val MAX_SIGNATURE_NAMES = 10_000

    /**
     * Types in a descriptor or generic signature, which the compiler wrote itself: any name counts. Anything that a compiler never writes
     * (malformed, past the tokeniser's caps) adds [UNREADABLE] to [problems]: it fails instead of being read by pattern, because the
     * pattern misses a name that follows a primitive (`[ILx/Y;`).
     */
    private fun structuralTypes(s: String, problems: MutableCollection<String>): List<String> {
        descriptorTypes(s)?.let { return it }
        val read = readSignature(s)
        if (!read.ok) problems += "$UNREADABLE: ${s.take(60)}"
        return (read.names + FALLBACK_STRUCTURAL.findAll(s).map { it.groupValues[1] }).distinct()
    }

    /**
     * A plain `CONSTANT_Class` name: JVMS 4.2.1 forbids `. ; [` and `/` in the wrong place (leading, trailing or doubled); space and `(` are legal
     * (Kotlin names the classes of a backticked function after it). `<`, `>` and `:` are rejected as well: neither compiler writes them.
     */
    private fun validPlainClassName(name: String): Boolean =
        name.isNotEmpty() && name.none { it in ".;[<>:" } && !name.startsWith("/") && !name.endsWith("/") && !name.contains("//")

    /** The types of a `CONSTANT_Class` name: an array form is structural; a plain name that breaks [validPlainClassName] is unreadable and is still checked by name. */
    private fun classRefTypes(name: String, problems: MutableCollection<String>): List<String> {
        if (name.startsWith("[")) return structuralTypes(name, problems)
        if (!validPlainClassName(name)) problems += "$UNREADABLE: ${name.take(60)}"
        return listOf(name)
    }

    private const val UNREADABLE = "signature too large or malformed to read"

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
        val sourceFile: String?,
        val hasInnerClasses: Boolean,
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
            var sourceFile: String? = null
            var inner = false
            repeat(2) { // fields, then methods
                repeat(d.readUnsignedShort()) {
                    d.skipNBytes(4)
                    descriptors += d.readUnsignedShort()
                    readAttributes(d, stream, utf8, descriptors, { }, { }) { }
                }
            }
            readAttributes(d, stream, utf8, descriptors, { sourceFile = it }, { inner = true }) { found -> if (pn == null) pn = found }
            return ClassFile(utf8, classRefs, stringRefs, descriptors, pn?.takeIf { it.isNotEmpty() }, sourceFile, inner)
        }
    }

    /** Reads the attributes that name types (Signature, annotations); each attribute is cut to its stated length. */
    private fun readAttributes(
        d: DataInputStream,
        stream: java.io.ByteArrayInputStream,
        utf8: Array<String?>,
        descriptors: MutableSet<Int>,
        onSourceFile: (String) -> Unit,
        onInnerClasses: () -> Unit,
        onPn: (String) -> Unit,
    ) {
        repeat(d.readUnsignedShort()) {
            val name = utf8[d.readUnsignedShort()]
            val length = d.readInt().toLong()
            val start = stream.available()
            when (name) {
                "Signature" -> descriptors += d.readUnsignedShort()
                "SourceFile" -> utf8[d.readUnsignedShort()]?.let(onSourceFile)
                "InnerClasses" -> onInnerClasses()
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
