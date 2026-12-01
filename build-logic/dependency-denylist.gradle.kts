// Script plugin: fails the build when a denied group:artifact is declared or resolved (ADR-0012 point 4).
// Applied by app/build.gradle.kts; the denylist file path comes from project.extra["dependencyDenylistFile"].
import org.gradle.api.artifacts.component.ModuleComponentSelector

class DenyRule(val group: String, val artifact: String?) {
    fun matches(g: String?, a: String?): Boolean {
        val group = g?.trim()?.lowercase().orEmpty()
        val name = a?.trim()?.lowercase().orEmpty()
        if (group != this.group && !group.startsWith(this.group + ".")) return false
        val rule = artifact ?: return true
        return if (rule.endsWith("*")) name.startsWith(rule.removeSuffix("*")) else name == rule
    }
    override fun toString() = if (artifact == null) group else "$group:$artifact"
}

fun readDenylist(file: File): List<DenyRule> {
    if (!file.isFile) throw GradleException("Dependency denylist not found: $file")
    val rules = file.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.map { line ->
        val parts = line.lowercase().split(":")
        val ok = parts.size in 1..2 && parts.all { it.isNotBlank() && it.none(Char::isWhitespace) }
        if (!ok) throw GradleException("Invalid denylist entry '$line' in $file (expected group or group:artifact)")
        DenyRule(parts[0], parts.getOrNull(1))
    }
    if (rules.isEmpty()) throw GradleException("Dependency denylist $file has no entries; refusing to pass")
    return rules
}

val denylistFile = project.extra["dependencyDenylistFile"] as File
val allConfigurations = project.configurations

tasks.register("checkDependencyDenylist") {
    group = "verification"
    description = "Fails when a denylisted group:artifact is declared or resolved in any configuration (ADR-0012 point 4)."
    inputs.files(denylistFile).withPropertyName("denylist").withPathSensitivity(PathSensitivity.NONE)
    outputs.upToDateWhen { false }
    notCompatibleWithConfigurationCache("resolves every configuration of the project at execution time")
    doLast {
        val rules = readDenylist(denylistFile)
        val violations = sortedSetOf<String>()
        fun check(where: String, how: String, group: String?, name: String?) {
            val rule = rules.firstOrNull { it.matches(group, name) } ?: return
            violations += "$where: $how $group:$name (denylist entry '$rule')"
        }
        // Declared dependencies and constraints, on every configuration: independent of excludes, substitutions and transitivity flags.
        allConfigurations.forEach { c ->
            c.dependencies.forEach { check(c.name, "declares", it.group, it.name) }
            c.dependencyConstraints.forEach { check(c.name, "constrains", it.group, it.name) }
        }
        // The resolved graph of every resolvable configuration: variants, compile, runtime, test, platform/BOM, substitution.
        allConfigurations.filter { it.isCanBeResolved }.forEach { c ->
            val result = c.incoming.resolutionResult
            result.allComponents.forEach { comp ->
                check(c.name, "resolves", comp.moduleVersion?.group, comp.moduleVersion?.name)
                comp.variants.forEach { v ->
                    v.capabilities.filter { it.group != comp.moduleVersion?.group || it.name != comp.moduleVersion?.name }
                        .forEach { cap -> check(c.name, "provides capability", cap.group, cap.name) }
                }
            }
            result.allDependencies.forEach { d ->
                val sel = d.requested
                if (sel is ModuleComponentSelector) check(c.name, "requests", sel.group, sel.module)
            }
        }
        if (violations.isNotEmpty()) {
            throw GradleException(
                "Denylisted dependencies (ADR-0012 point 4, entries in $denylistFile):\n" + violations.joinToString("\n") { "  $it" },
            )
        }
    }
}
