package com.furgo.launcher.harness

import java.io.File

/** Thrown for input the scanner cannot read with certainty. A malformed artifact or rule file is never treated as clean. */
class ScanRejected(message: String) : RuntimeException(message)

object Names {
    private val camel1 = Regex("([a-z0-9])([A-Z])")
    private val camel2 = Regex("([A-Z]+)([A-Z][a-z])")
    private val letterDigit = Regex("([A-Za-z])([0-9])")
    private val digitLetter = Regex("([0-9])([A-Za-z])")

    /** Lower-case words of a name: split at separators, camel-case, and letter/digit boundaries (Fake2Elm -> fake, 2, elm). */
    fun tokens(name: String): List<String> =
        name.replace(camel1, "$1 $2").replace(camel2, "$1 $2").replace(letterDigit, "$1 $2").replace(digitLetter, "$1 $2")
            .split(Regex("[^A-Za-z0-9]+")).filter { it.isNotEmpty() }.map { it.lowercase() }

    private val aidlStub = Regex("\\\$Stub(\\\$Proxy)?(?=\\\$|\$)")

    val aidlStubRegex get() = aidlStub

    private val debugOrTest = setOf("debug", "test", "tests", "testing", "androidtest", "testfixtures")

    /** Source sets that never ship in a release build. Matches words, not substrings: `latest` and `contest` are ordinary sets. */
    fun isDebugOrTestSet(name: String): Boolean = tokens(name).any { it in debugOrTest }
}

/** The harness rules, parsed from build-logic/harness-rules.txt. Strict: anything unexpected throws ScanRejected. */
class RuleSet private constructor(private val entries: Map<String, List<String>>, private val aidlOuters: Set<String> = emptySet()) {
    val words = entries.getValue("word").toSet()
    val phrases = entries.getValue("phrase").map { it.split('+') }
    val prefixes = entries.getValue("prefix")
    val projectWords = entries.getValue("project-word").toSet()
    val libraryGroups = entries.getValue("library-group")
    val libraryPackages = entries.getValue("library-package")
    val libraryPaths = entries.getValue("library-path")
    val runtimePackages = entries.getValue("runtime-package")
    private val allow = entries["allow"].orEmpty()

    /**
     * AIDL generates `IFoo$Stub` and `IFoo$Stub$Proxy` (ADR-0001, ADR-0010). A nested `Stub` is not the word `stub` only when its outer class
     * has a `.aidl` file in the sources (dotted outer names, from `src/<set>/aidl`).
     */
    fun withAidlOuters(outers: Set<String>) = RuleSet(entries, outers)

    private fun stubless(name: String): String =
        if (aidlOuters.isEmpty()) name else Names.aidlStubRegex.replace(name) { m -> if (name.substring(0, m.range.first) in aidlOuters) "" else m.value }

    fun isAllowed(name: String): Boolean = allow.any { if (it.endsWith("*")) name.startsWith(it.removeSuffix("*")) else name == it }

    /** The harness word or phrase in a name (class, path, resource or component), or null. */
    fun harnessWord(name: String): String? {
        if (isAllowed(name)) return null
        val tokens = Names.tokens(stubless(name))
        tokens.firstOrNull { it in words }?.let { return it }
        for (p in phrases) {
            if (tokens.contains(p.joinToString(""))) return p.joinToString("+")
            if (tokens.windowed(p.size).any { it == p }) return p.joinToString("+")
        }
        return null
    }

    /** A lower-case package segment (not the class name) that starts with a harness word. */
    fun harnessPrefix(dotted: String): String? {
        if (isAllowed(dotted)) return null
        val n = stubless(dotted)
        for (s in n.split('.').dropLast(1)) {
            if (!Regex("[a-z0-9_]+").matches(s)) continue
            prefixes.firstOrNull { s.startsWith(it) }?.let { return "$it* (package segment '$s')" }
        }
        // The first word of a class name and of every nested name (Elm$Fakereply): Fakeelm, Faker, Mocker, Stubby are one token for the word rule.
        for (part in n.substringAfterLast('.').split('$').map { it.lowercase() }) {
            prefixes.firstOrNull { part.startsWith(it) }?.let { return "$it* (class name part '$part')" }
        }
        return null
    }

    private fun packageMatch(dotted: String, list: List<String>): String? = list.firstOrNull { dotted == it || dotted.startsWith("$it.") || dotted.startsWith("$it$") }

    fun libraryPackage(dotted: String): String? = packageMatch(dotted.lowercase(), libraryPackages)

    fun libraryCoordinate(group: String, artifact: String): String? {
        val g = group.lowercase()
        val a = artifact.lowercase()
        return libraryGroups.firstOrNull { rule ->
            val rg = rule.substringBefore(':')
            val ra = rule.substringAfter(':', "")
            (g == rg || g.startsWith("$rg.")) && (ra.isEmpty() || if (ra.endsWith("*")) a.startsWith(ra.removeSuffix("*")) else a == ra)
        }
    }

    fun libraryPath(name: String): String? = name.lowercase().let { n -> libraryPaths.firstOrNull { n.contains(it) } }

    /** One dex class, dotted. Library classes fail anywhere; platform and runtime packages are exempt from the word rule only. */
    fun classProblem(dotted: String): String? {
        libraryPackage(dotted)?.let { return "belongs to test or debug library '$it'" }
        if (dotted.startsWith(FIRST_PARTY_PREFIX) && dotted.any { it.code > 126 }) return "has a non-ASCII first-party name"
        if (isAllowed(dotted) || runtimePackages.any { dotted == it || dotted.startsWith("$it.") }) return null
        harnessWord(dotted)?.let { return "name has harness word '$it'" }
        harnessPrefix(dotted)?.let { return "name has harness package $it" }
        return null
    }

    companion object {
        private val required = setOf("word", "phrase", "prefix", "project-word", "library-group", "library-package", "library-path", "runtime-package")
        private val shapes = mapOf(
            "word" to Regex("[a-z0-9]+"),
            "phrase" to Regex("[a-z0-9]+(\\+[a-z0-9]+)+"),
            "prefix" to Regex("[a-z]+"),
            "project-word" to Regex("[a-z0-9]+"),
            "library-group" to Regex("[a-z0-9_.-]+(:[a-z0-9_.-]+\\*?)?"),
            "library-package" to Regex("[A-Za-z0-9_.$]+"),
            "library-path" to Regex("[a-z0-9_./-]+"),
            "runtime-package" to Regex("[A-Za-z0-9_.$]+"),
            "allow" to Regex("[A-Za-z0-9_.$/-]+\\*?"),
        )

        fun parse(text: String, origin: String): RuleSet {
            fun bad(line: Int, why: String): Nothing = throw ScanRejected("$origin:$line: $why")
            val map = LinkedHashMap<String, MutableList<String>>()
            val seen = HashSet<String>()
            text.split('\n').forEachIndexed { i, raw ->
                val n = i + 1
                val line = raw.trimEnd('\r')
                if (line.any { it.code > 126 || (it.code < 32 && it != '\t') }) bad(n, "non-ASCII or control character")
                if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
                val m = Regex("([a-z-]+) (\\S+)").matchEntire(line) ?: bad(n, "expected 'kind value'")
                val kind = m.groupValues[1]
                val value = m.groupValues[2]
                val shape = shapes[kind] ?: bad(n, "unknown kind '$kind'")
                if (!shape.matches(value)) bad(n, "malformed $kind value")
                if (kind.startsWith("library-package") || kind == "runtime-package") if (value.startsWith(".") || value.endsWith(".") || value.contains("..")) bad(n, "malformed $kind value")
                if (value.contains('*') && !value.endsWith("*")) bad(n, "'*' is allowed only at the end")
                if (kind == "runtime-package" && ("$FIRST_PARTY_PREFIX".startsWith("$value.") || value.startsWith("com.furgo"))) bad(n, "runtime-package must not cover first-party code ($FIRST_PARTY_PREFIX)")
                if (kind == "allow" && value.endsWith("*") && value.removeSuffix("*").trimEnd('.').split('.').size < 4) bad(n, "an allow wildcard needs at least 4 package segments before the '*'")
                if (kind == "allow" && ("$FIRST_PARTY_PREFIX".startsWith(value.removeSuffix("*")) || value == "*")) bad(n, "allow must not cover all first-party code")
                if (!seen.add("$kind $value")) bad(n, "duplicate entry")
                map.getOrPut(kind) { ArrayList() } += value
            }
            val missing = required.filter { map[it].isNullOrEmpty() }
            if (missing.isNotEmpty()) throw ScanRejected("$origin: no entries for $missing; refusing to pass")
            return RuleSet(map)
        }

        fun load(file: File): RuleSet {
            if (!file.isFile) throw ScanRejected("harness rules not found: $file")
            return parse(file.readText(Charsets.UTF_8), file.path)
        }

        /** The rule file path comes from Gradle (-Dharness.rules); there is no default. */
        fun fromProperty(): RuleSet = load(File(System.getProperty("harness.rules") ?: throw ScanRejected("system property harness.rules is not set")))
    }
}
