// Script plugin: fails the build when a denied group:artifact is declared or resolved (ADR-0012 point 4).
// Applied to every subproject by build.gradle.kts; the denylist file path comes from project.extra["dependencyDenylistFile"].
// settings.gradle.kts must publish the Settings object as gradle.extra["dependencyDenylistSettings"] (the check fails without it).
import java.util.Locale
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.repositories.FlatDirectoryArtifactRepository
import org.gradle.api.artifacts.repositories.UrlArtifactRepository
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
// The exemption holds only for project configurations (not buildscript or settings ones) and only for files under <sdk>/platforms of the one SDK directory AGP uses.
val exemptConfigurations = setOf("androidApis", "androidJdkImage")

val denylistFile = project.extra["dependencyDenylistFile"] as File

// Containers are kept, not snapshots: configurations that AGP or the build script create later are read at execution time.
val projectConfigurations = project.configurations
val buildscriptConfigurations = project.buildscript.configurations
val rootBuildscriptConfigurations = project.rootProject.buildscript.configurations
val projectRepositories = project.repositories
val buildscriptRepositories = project.buildscript.repositories
val rootBuildscriptRepositories = project.rootProject.buildscript.repositories
val denylistRootDir = project.rootProject.projectDir
val settingsObject = gradle.extra.let { if (it.has("dependencyDenylistSettings")) it["dependencyDenylistSettings"] as Settings else null }
val projectPath = project.path

tasks.register("checkDependencyDenylist") {
    group = "verification"
    description = "Fails when a denylisted group:artifact is declared or resolved in any configuration (ADR-0012 point 4)."
    inputs.files(denylistFile).withPropertyName("denylist").withPathSensitivity(PathSensitivity.NONE)
    outputs.upToDateWhen { false }
    outputs.cacheIf { false }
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
        // A flat directory repository has no coordinates, so nothing it serves can be checked. Project and buildscript repositories
        // also refuse file: URLs (maven, ivy, mavenLocal): local files bypass the checksum and metadata rules. Settings repositories may use file: URLs.
        mapOf(
            "settings pluginManagement" to (settings.pluginManagement.repositories to false),
            "settings dependencyResolutionManagement" to (settings.dependencyResolutionManagement.repositories to false),
            "settings buildscript" to (settings.buildscript.repositories to false),
            "project $projectPath" to (projectRepositories to true),
            "buildscript $projectPath" to (buildscriptRepositories to true),
            "buildscript root" to (rootBuildscriptRepositories to true),
        ).forEach { (where, entry) ->
            val (repos, refuseFileUrls) = entry
            repos.forEach { r ->
                if (r is FlatDirectoryArtifactRepository) violations += "$where: declares flatDir repository '${r.name}', which cannot be checked"
                if (refuseFileUrls && r is UrlArtifactRepository && r.url.scheme.equals("file", ignoreCase = true)) {
                    violations += "$where: declares file: repository '${r.name}' (${r.url}), which cannot be checked"
                }
            }
        }
        val trustedRoots: List<java.nio.file.Path> = run {
            val props = java.util.Properties()
            File(denylistRootDir, "local.properties").takeIf { it.isFile }?.inputStream()?.use { props.load(it) }
            // The one SDK directory AGP uses (sdk.dir, then ANDROID_HOME, then ANDROID_SDK_ROOT), and only its platforms/ folder: android.jar and
            // core-for-system-modules.jar live there; extras/ (Play services, Google Repository) must not be trusted.
            val sdk = listOf(props.getProperty("sdk.dir"), System.getenv("ANDROID_HOME"), System.getenv("ANDROID_SDK_ROOT")).firstOrNull { !it.isNullOrBlank() }
            // The JDK home is trusted only when the nested-test fixture sets this property.
            val jdk = if (System.getProperty("denylist.trustJavaHome") == "true") System.getProperty("java.home") else null
            listOfNotNull(sdk?.let { File(it, "platforms").path }, jdk).map { File(it).canonicalFile.toPath() }
        }
        fun outsideTrustedRoots(f: File) = trustedRoots.none { f.canonicalFile.toPath().startsWith(it) }
        // Only a project configuration with an exempt name is exempt; same-named buildscript or settings configurations are not.
        fun isExempt(c: Configuration) = c.name in exemptConfigurations && projectConfigurations.any { it === c }
        fun check(where: String, how: String, group: String?, name: String?) {
            val rule = rules.firstOrNull { it.matches(group, name) } ?: return
            violations += "$where: $how $group:$name (denylist entry '$rule')"
        }
        // Declared dependencies and constraints, on every configuration: independent of excludes, substitutions and transitivity flags.
        checkedConfigurations.forEach { (label, c) ->
            c.dependencies.forEach { check(label, "declares", it.group, it.name) }
            c.dependencyConstraints.forEach { check(label, "constrains", it.group, it.name) }
            // files(), fileTree() and flat directories carry no coordinates, so they cannot be checked: refuse them.
            // allDependencies includes what the configuration inherits through extendsFrom, so extending an exempt configuration is not a way around the check.
            c.allDependencies.filterIsInstance<FileCollectionDependency>().forEach { fd ->
                if (!isExempt(c)) {
                    violations += "$label: declares a file dependency (files/fileTree), which cannot be checked against the denylist"
                } else {
                    fd.files.files.filter(::outsideTrustedRoots).forEach {
                        violations += "$label: exempt configuration declares file $it outside <sdk>/platforms"
                    }
                }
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
            c.incoming.artifactView {
                isLenient = true
                componentFilter { it !is ModuleComponentIdentifier && it !is ProjectComponentIdentifier }
            }.artifacts.artifacts.forEach {
                if (!isExempt(c)) {
                    violations += "$label: resolves artifact ${it.file.name} that is neither a module nor a project artifact"
                } else if (outsideTrustedRoots(it.file)) {
                    violations += "$label: exempt configuration resolves ${it.file} outside <sdk>/platforms"
                }
            }
        }
        if (violations.isNotEmpty()) {
            throw GradleException(
                "Denylisted dependencies (ADR-0012 point 4, entries in $denylistFile):\n" + violations.joinToString("\n") { "  $it" },
            )
        }
    }
}
