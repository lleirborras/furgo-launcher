package com.furgo.launcher.provenance

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Scanner for the provenance header of REQ-ENG-013. Format: see README.md in this directory. */
object FixtureProvenance {
    const val HEADER_LINES = 20
    const val MAX_LINE_CHARS = 512
    const val MAX_READ_BYTES = 8192
    const val SIDECAR_EXTENSION = "provenance"
    const val PROFILE_EXTENSION = "profile"
    val KINDS = setOf("synthetic", "captured", "recorded")
    private val SKIPPED_DIRS = setOf(".git", ".gradle", ".idea", ".kotlin", ".claude", "node_modules")
    private val EXEMPT_FILES = setOf(".gitkeep", ".DS_Store")
    private val FIXTURE_DIRS = setOf("fixtures", "fixture", "testfixtures")
    private val KNOWN_FIELDS = setOf(
        "provenance", "finding", "emulator-profile", "unit-model", "adapter", "source", "date",
        "firmware-family", "vehicle",
    )
    private val COMMENT_PREFIX = Regex("^[ \\t]*(?:#|//|--|;|/\\*|\\*|<!--)+[ \\t]*")
    private val FIELD = Regex("^([a-z][a-z-]*)[ \\t]*[:=](.*)$", RegexOption.DOT_MATCHES_ALL)
    private val VIN = Regex("(?<![A-Za-z0-9])[A-HJ-NPR-Z0-9]{17}(?![A-Za-z0-9])")
    private val COORDINATES = Regex("-?\\d{1,3}\\.\\d{3,}[ \\t]*[,;/ ][ \\t]*-?\\d{1,3}\\.\\d{3,}")

    data class Violation(val file: String, val problem: String)

    class Header(val fields: Map<String, String>, val duplicates: List<String>, val sensitive: List<String>)

    private enum class Kind { FIXTURE, SIDECAR, PROFILE }

    fun scan(root: File): List<Violation> {
        val rootPath = root.toPath()
        val found = sortedMapOf<String, Kind>()
        val violations = mutableListOf<Violation>()
        Files.walkFileTree(rootPath, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                val rel = relative(rootPath, dir)
                if (rel.isEmpty()) return FileVisitResult.CONTINUE
                return if (inFixtures(rel) || !skipped(rel)) FileVisitResult.CONTINUE else FileVisitResult.SKIP_SUBTREE
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                val rel = relative(rootPath, file)
                if (attrs.isSymbolicLink && file.fileName.toString().lowercase() in FIXTURE_DIRS) {
                    violations += Violation(rel, "symlink is not followed")
                    return FileVisitResult.CONTINUE
                }
                val kind = classify(rel) ?: return FileVisitResult.CONTINUE
                when {
                    attrs.isSymbolicLink -> violations += Violation(rel, "symlink is not followed")
                    attrs.isRegularFile -> found[rel] = kind
                }
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                val rel = relative(rootPath, file)
                if (classify(rel) != null) violations += Violation(rel, "unreadable: ${exc.javaClass.simpleName}")
                return FileVisitResult.CONTINUE
            }
        })
        for ((rel, kind) in found) {
            val path = rootPath.resolve(rel)
            if (kind == Kind.SIDECAR) {
                val owner = rel.removeSuffix("." + SIDECAR_EXTENSION)
                if (found[owner] != Kind.FIXTURE) violations += Violation(rel, "sidecar has no matching fixture")
                continue
            }
            val sidecar = rel + "." + SIDECAR_EXTENSION
            val bySidecar = found[sidecar] == Kind.SIDECAR
            val source = if (bySidecar) rootPath.resolve(sidecar) else path
            violations += check(rel, source, profile = kind == Kind.PROFILE)
        }
        return violations.sortedWith(compareBy({ it.file }, { it.problem }))
    }

    private fun relative(root: Path, path: Path) = root.relativize(path).joinToString("/")

    private fun segments(rel: String) = rel.split('/')

    private fun inFixtures(rel: String) = segments(rel).any { it.lowercase() in FIXTURE_DIRS }

    private fun inProfiles(rel: String): Boolean {
        val s = segments(rel).map { it.lowercase() }
        return s.size >= 3 && s[0] == "tools" && s[1] == "avd"
    }

    private fun skipped(rel: String): Boolean {
        val s = segments(rel)
        val name = s.last()
        if (name in SKIPPED_DIRS) return true
        return name == "build" && s.size <= 2
    }

    /** Null when the path is not subject to the provenance rule. */
    private fun classify(rel: String): Kind? {
        val s = segments(rel)
        val name = s.last()
        val dirs = s.dropLast(1)
        if (dirs.any { it.lowercase() in FIXTURE_DIRS }) {
            if (name in EXEMPT_FILES) return null
            return if (name.endsWith("." + SIDECAR_EXTENSION)) Kind.SIDECAR else Kind.FIXTURE
        }
        if (inProfiles(rel) && name.endsWith("." + PROFILE_EXTENSION)) return Kind.PROFILE
        return null
    }

    fun parse(lines: List<String>, bare: Boolean = false): Header {
        val fields = mutableMapOf<String, String>()
        val duplicates = mutableListOf<String>()
        val sensitive = mutableListOf<String>()
        for (raw in lines.take(HEADER_LINES)) {
            val line = raw.take(MAX_LINE_CHARS)
            val prefix = COMMENT_PREFIX.find(line)
            if (prefix == null && !bare) continue
            val body = if (prefix == null) line.trim() else line.substring(prefix.range.last + 1)
            if (VIN.containsMatchIn(body)) sensitive += "header contains an unmasked VIN"
            if (COORDINATES.containsMatchIn(body)) sensitive += "header contains coordinates"
            val match = FIELD.matchEntire(body) ?: continue
            val key = match.groupValues[1]
            val value = match.groupValues[2].trim().removeSuffix("*/").removeSuffix("-->").trim()
            if (key in fields) {
                if (key in KNOWN_FIELDS) duplicates += key
            } else {
                fields[key] = value
            }
        }
        return Header(fields, duplicates, sensitive.distinct())
    }

    fun readHeaderLines(stream: InputStream): List<String> {
        val bytes = stream.readNBytes(MAX_READ_BYTES)
        return String(bytes, Charsets.UTF_8).removePrefix("\uFEFF").lines().take(HEADER_LINES)
    }

    private fun check(name: String, source: Path, profile: Boolean): List<Violation> {
        val lines = try {
            Files.newInputStream(source, LinkOption.NOFOLLOW_LINKS).use { readHeaderLines(it) }
        } catch (e: IOException) {
            return listOf(Violation(name, "unreadable: ${e.javaClass.simpleName}"))
        }
        return evaluate(parse(lines, bare = profile), allowProfileKinds = profile).map { Violation(name, it) }
    }

    fun evaluate(header: Header, allowProfileKinds: Boolean): List<String> {
        val fields = header.fields
        val problems = (header.sensitive + header.duplicates.map { "duplicate field '$it'" }).toMutableList()
        val kind = fields["provenance"] ?: return problems + "missing provenance header"
        val measured = allowProfileKinds && kind.startsWith("measured:")
        val allowed = kind in KINDS || (allowProfileKinds && kind == "hypothesis") || measured
        if (!allowed) {
            return problems + "provenance value is not one of ${if (allowProfileKinds) KINDS + setOf("hypothesis", "measured:<unit model>") else KINDS}"
        }
        fun need(field: String) {
            if (fields[field].isNullOrBlank()) problems += "$kind needs '$field'"
        }
        fun needDate() {
            val value = fields["date"]
            if (value.isNullOrBlank()) {
                problems += "$kind needs 'date'"
            } else {
                try {
                    LocalDate.parse(value)
                } catch (e: DateTimeParseException) {
                    problems += "'date' must be yyyy-MM-dd"
                }
            }
        }
        when {
            kind == "synthetic" -> need("finding")
            kind == "captured" -> {
                need("emulator-profile")
                needDate()
            }
            kind == "recorded" -> {
                need("unit-model")
                if (fields["adapter"].isNullOrBlank() && fields["source"].isNullOrBlank()) {
                    problems += "recorded needs 'adapter' or 'source'"
                }
                needDate()
            }
            measured -> if (kind.removePrefix("measured:").isBlank()) problems += "measured needs a unit model"
        }
        return problems
    }

    fun repositoryRoot(start: File = File("").absoluteFile): File {
        var dir: File? = start
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile) return dir
            dir = dir.parentFile
        }
        error("settings.gradle.kts not found above $start")
    }
}
