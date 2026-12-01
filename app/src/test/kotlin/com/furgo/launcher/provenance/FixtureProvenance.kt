package com.furgo.launcher.provenance

import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Scanner for the provenance header of REQ-ENG-013. Format: see README.md in this directory. */
object FixtureProvenance {
    const val HEADER_LINES = 20
    val KINDS = setOf("synthetic", "captured", "recorded")
    private val SKIPPED_DIRS = setOf(".git", ".gradle", ".idea", ".kotlin", ".claude", "build", "node_modules")
    private val COMMENT_PREFIX = Regex("""^\s*(?:#|//|--|;|/\*|\*)+\s*""")
    private val FIELD = Regex("""^([a-z][a-z-]*)\s*:\s*(.*?)\s*(?:\*/)?$""")

    data class Violation(val file: String, val problem: String)

    fun scan(root: File): List<Violation> {
        val files = mutableListOf<File>()
        collect(root, inFixtures = false, files)
        collect(File(root, "tools/avd"), inFixtures = true, files)
        return files.distinct().sortedBy { it.path }.flatMap { check(it, root) }
    }

    private fun collect(dir: File, inFixtures: Boolean, out: MutableList<File>) {
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (child.isDirectory) {
                if (child.name in SKIPPED_DIRS) continue
                collect(child, inFixtures || child.name == "fixtures", out)
            } else if (inFixtures) {
                out += child
            }
        }
    }

    fun parse(lines: List<String>): Map<String, String> {
        val fields = mutableMapOf<String, String>()
        for (line in lines) {
            val match = FIELD.matchEntire(COMMENT_PREFIX.replace(line, "")) ?: continue
            fields.putIfAbsent(match.groupValues[1], match.groupValues[2])
        }
        return fields
    }

    fun check(file: File, root: File): List<Violation> {
        val name = file.relativeTo(root).invariantSeparatorsPath
        val fields = parse(file.useLines(Charsets.ISO_8859_1) { it.take(HEADER_LINES).toList() })
        val kind = fields["provenance"]
            ?: return listOf(Violation(name, "missing provenance header"))
        if (kind !in KINDS) return listOf(Violation(name, "provenance '$kind' is not one of $KINDS"))
        val problems = mutableListOf<String>()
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
                    problems += "'date' must be yyyy-MM-dd, was '$value'"
                }
            }
        }
        when (kind) {
            "synthetic" -> need("finding")
            "captured" -> {
                need("emulator-profile")
                needDate()
            }
            "recorded" -> {
                need("unit-model")
                if (fields["adapter"].isNullOrBlank() && fields["source"].isNullOrBlank()) {
                    problems += "recorded needs 'adapter' or 'source'"
                }
                needDate()
            }
        }
        return problems.map { Violation(name, it) }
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
