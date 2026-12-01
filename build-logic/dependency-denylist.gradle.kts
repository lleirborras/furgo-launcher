// Script plugin: fails the build when a denied group:artifact is declared or resolved (ADR-0012 point 4).
// Applied to every subproject by build.gradle.kts; the denylist file path comes from project.extra["dependencyDenylistFile"].
// settings.gradle.kts must publish the Settings object as gradle.extra["dependencyDenylistSettings"] (the check fails without it).
import java.util.Locale
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.repositories.FlatDirectoryArtifactRepository
import org.gradle.api.initialization.Settings

class DenyRule(val group: String, val artifact: String?) {
    fun matches(g: String?, a: String?): Boolean {
        val group = g?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val name = a?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (group != this.group && !group.startsWith(this.group + ".")) return false
        val rule = artifact ?: return true
        return if (rule.endsWith("*")) name.startsWith(rule.removeSuffix("*")) else name == rule
    }
    override fun toString() = if (artifact == null) group else "$group:$artifact"
}

val denyEntry = Regex("^[A-Za-z0-9_.-]+(:[A-Za-z0-9_.-]+\\*?)?$")

fun readDenylist(file: File): List<DenyRule> {
    if (!file.isFile) throw GradleException("Dependency denylist not found: $file")
    val rules = file.readLines(Charsets.UTF_8).map { it.trim { c -> c == ' ' || c == '\t' || c == '\r' } }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .map { line ->
            val group = line.substringBefore(':')
            val ok = denyEntry.matches(line) && !group.startsWith(".") && !group.endsWith(".") && !group.contains("..")
            if (!ok) throw GradleException("Invalid denylist entry '$line' in $file (expected group or group:artifact[*], ASCII letters, digits, '_', '.', '-')")
            val parts = line.lowercase(Locale.ROOT).split(":")
            DenyRule(parts[0], parts.getOrNull(1))
        }
    if (rules.isEmpty()) throw GradleException("Dependency denylist $file has no entries; refusing to pass")
    return rules
}

// File dependencies and non-module artifacts are refused on every configuration except this explicit set (AGP 9.5.3 creates both with an SDK file dependency: android.jar and the JDK image).
val exemptConfigurations = setOf("androidApis", "androidJdkImage")

val denylistFile = project.extra["dependencyDenylistFile"] as File

// Containers are kept, not snapshots: configurations that AGP or the build script create later are read at execution time.
val projectConfigurations = project.configurations
val buildscriptConfigurations = project.buildscript.configurations
val rootBuildscriptConfigurations = project.rootProject.buildscript.configurations
val settingsObject = gradle.extra.let { if (it.has("dependencyDenylistSettings")) it["dependencyDenylistSettings"] as Settings else null }
val projectPath = project.path

tasks.register("checkDependencyDenylist") {
    group = "verification"
    description = "Fails when a denylisted group:artifact is declared or resolved in any configuration (ADR-0012 point 4)."
    inputs.files(denylistFile).withPropertyName("denylist").withPathSensitivity(PathSensitivity.NONE)
    outputs.upToDateWhen { false }
    notCompatibleWithConfigurationCache("resolves every configuration of the project at execution time")
    doLast {
        val rules = readDenylist(denylistFile)
        val settings = settingsObject ?: throw GradleException("settings.gradle.kts must set gradle.extra[\"dependencyDenylistSettings\"] = settings so its classpaths and repositories are checked")
        // Project configurations plus the buildscript (plugin) classpaths of this project, the root project and the settings.
        val checkedConfigurations: List<Pair<String, Configuration>> =
            (
                projectConfigurations.map { it.name to it } +
                    buildscriptConfigurations.map { "buildscript $projectPath: ${it.name}" to it } +
                    rootBuildscriptConfigurations.map { "buildscript root: ${it.name}" to it } +
                    settings.buildscript.configurations.map { "buildscript settings: ${it.name}" to it }
                ).distinctBy { System.identityHashCode(it.second) }
        val violations = sortedSetOf<String>()
        // A flat directory repository has no coordinates, so nothing it serves can be checked.
        mapOf(
            "settings pluginManagement" to settings.pluginManagement.repositories,
            "settings dependencyResolutionManagement" to settings.dependencyResolutionManagement.repositories,
            "settings buildscript" to settings.buildscript.repositories,
        ).forEach { (where, repos) ->
            repos.filterIsInstance<FlatDirectoryArtifactRepository>().forEach { violations += "$where: declares flatDir repository '${it.name}', which cannot be checked" }
        }
        fun check(where: String, how: String, group: String?, name: String?) {
            val rule = rules.firstOrNull { it.matches(group, name) } ?: return
            violations += "$where: $how $group:$name (denylist entry '$rule')"
        }
        // Declared dependencies and constraints, on every configuration: independent of excludes, substitutions and transitivity flags.
        checkedConfigurations.forEach { (label, c) ->
            c.dependencies.forEach { check(label, "declares", it.group, it.name) }
            c.dependencyConstraints.forEach { check(label, "constrains", it.group, it.name) }
            // files(), fileTree() and flat directories carry no coordinates, so they cannot be checked: refuse them.
            if (c.name !in exemptConfigurations) c.dependencies.filterIsInstance<FileCollectionDependency>().forEach {
                violations += "$label: declares a file dependency (files/fileTree), which cannot be checked against the denylist"
            }
        }
        // The resolved graph of every resolvable configuration: variants, compile, runtime, test, platform/BOM, substitution.
        checkedConfigurations.filter { it.second.isCanBeResolved }.forEach { (label, c) ->
            val result = c.incoming.resolutionResult
            result.allComponents.forEach { comp ->
                val id = comp.id
                if (id is ModuleComponentIdentifier && id.group.isBlank()) {
                    violations += "$label: resolves ${id.module} without a group (flat directory repository), which cannot be checked"
                }
                check(label, "resolves", comp.moduleVersion?.group, comp.moduleVersion?.name)
                comp.variants.forEach { v ->
                    v.capabilities.filter { it.group != comp.moduleVersion?.group || it.name != comp.moduleVersion?.name }
                        .forEach { cap -> check(label, "provides capability", cap.group, cap.name) }
                }
            }
            result.allDependencies.forEach { d ->
                val sel = d.requested
                if (sel is ModuleComponentSelector) {
                    if (sel.group.isBlank()) violations += "$label: requests ${sel.module} without a group (flat directory), which cannot be checked"
                    check(label, "requests", sel.group, sel.module)
                }
            }
            // Artifacts that belong to neither a module nor a project (file collections, other opaque components).
            if (c.name !in exemptConfigurations) c.incoming.artifactView {
                isLenient = true
                componentFilter { it !is ModuleComponentIdentifier && it !is ProjectComponentIdentifier }
            }.artifacts.artifacts.forEach {
                violations += "$label: resolves artifact ${it.file.name} that is neither a module nor a project artifact"
            }
        }
        if (violations.isNotEmpty()) {
            throw GradleException(
                "Denylisted dependencies (ADR-0012 point 4, entries in $denylistFile):\n" + violations.joinToString("\n") { "  $it" },
            )
        }
    }
}
