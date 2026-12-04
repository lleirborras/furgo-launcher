// Script plugin: fails the build when a denied group:artifact is declared or resolved (ADR-0012 point 4).
// Applied to every subproject by build.gradle.kts; the denylist file path comes from project.extra["dependencyDenylistFile"].
// settings.gradle.kts must publish the Settings object as gradle.extra["dependencyDenylistSettings"] (the check fails without it).
import java.util.Locale
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.repositories.FlatDirectoryArtifactRepository
import org.gradle.api.artifacts.repositories.IvyArtifactRepository
import org.gradle.api.artifacts.repositories.MavenArtifactRepository
import org.gradle.api.artifacts.repositories.UrlArtifactRepository
import org.gradle.api.internal.artifacts.repositories.ResolutionAwareRepository
import org.gradle.api.internal.artifacts.repositories.descriptor.IvyRepositoryDescriptor
import org.gradle.api.internal.artifacts.repositories.resolver.ResourcePattern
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
                ).let { all -> java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Configuration, Boolean>()).let { seen -> all.filter { seen.add(it.second) } } }
        val violations = sortedSetOf<String>()
        // A flat directory repository has no coordinates, so nothing it serves can be checked. Project and buildscript repositories
        // also refuse local files (maven, ivy, mavenLocal): they bypass the checksum and metadata rules. That covers the repository url,
        // maven artifactUrls and every ivy artifact/metadata pattern. Settings repositories may use file: URLs.
        fun isLocalLocation(location: String): Boolean {
            val head = location.trim().substringBefore('[').substringBefore('(')
            val scheme = Regex("^([A-Za-z][A-Za-z0-9+.-]*):").find(head)?.groupValues?.get(1)
            // No scheme, "file", or a one-letter scheme (a Windows drive) all mean a path on this machine.
            return scheme == null || scheme.length == 1 || scheme.equals("file", ignoreCase = true)
        }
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
                if (!refuseFileUrls) return@forEach
                fun local(what: String, location: String) {
                    violations += "$where: declares file: repository '${r.name}' ($what $location), which cannot be checked"
                }
                if (r is UrlArtifactRepository && r.url != null && r.url.scheme.equals("file", ignoreCase = true)) local("url", r.url.toString())
                if (r is MavenArtifactRepository) r.artifactUrls.filter { isLocalLocation(it.toString()) }.forEach { local("artifactUrl", it.toString()) }
                if (r is IvyArtifactRepository) {
                    // Ivy has no public getter for its patterns; the internal descriptor lists the ones in effect (url + layout + artifactPattern/ivyPattern).
                    val d = (r as? ResolutionAwareRepository)?.descriptor as? IvyRepositoryDescriptor
                    if (d == null) violations += "$where: ivy repository '${r.name}' patterns cannot be read, so cannot be checked"
                    else listOf("getArtifactResources", "getMetadataResources").flatMap { getter ->
                        // Reflection: the lists are Guava types, which the script classpath does not expose.
                        (IvyRepositoryDescriptor::class.java.getMethod(getter).invoke(d) as Iterable<*>).map { (it as ResourcePattern).pattern }
                    }.filter(::isLocalLocation).forEach { local("pattern", it) }
                }
            }
        }
        val props = java.util.Properties()
        File(denylistRootDir, "local.properties").takeIf { it.isFile }?.inputStream()?.use { props.load(it) }
        // A committed local.properties could widen the SDK exemption for everyone who checks it out. Bare `git` is resolved from PATH.
        // Tracked names are compared as files, not as strings: a case-insensitive or normalising filesystem (APFS, NTFS, trailing dot or space)
        // lets another spelling reach the same file. A tracked top-level entry whose name equals local.properties ignoring case (including U+017F and U+0131) is refused too,
        // as a separate file it matters once the checkout moves to such a filesystem. The guarantee holds in a git checkout or under CI; a source
        // copy outside git without CI only gets a warning.
        val localPropertiesFile = File(denylistRootDir, "local.properties")
        if (localPropertiesFile.isFile) {
            val ciValue = System.getenv("CI")?.trim().orEmpty()
            val ci = ciValue.isNotEmpty() && !ciValue.equals("false", ignoreCase = true) && ciValue != "0"
            val insideGit = generateSequence(denylistRootDir.canonicalFile) { it.parentFile }.any { File(it, ".git").exists() }
            // Unknown answer: a violation when a repository is there or CI runs; otherwise the check is skipped with a warning.
            fun unknown(why: String) {
                if (ci || insideGit) violations += "cannot tell whether local.properties is tracked by git ($why)"
                else logger.warn("checkDependencyDenylist: tracked-local.properties check skipped ($why)")
            }
            // Invariant: an alias can only select the SDK if it exists on disk and resolves to local.properties, so an entry that is
            // missing from the working tree (NoSuchFileException) is no alias. Any other failure to compare is an unknown answer.
            fun aliasesLocalProperties(entry: String): Boolean {
                // equals(ignoreCase) also folds U+017F and U+0131, which lowercase(Locale.ROOT) leaves alone.
                if (entry.lowercase(Locale.ROOT) == "local.properties" || entry.equals("local.properties", ignoreCase = true)) return true
                return try {
                    java.nio.file.Files.isSameFile(File(denylistRootDir, entry).toPath(), localPropertiesFile.toPath())
                } catch (e: java.nio.file.NoSuchFileException) {
                    false
                } catch (e: java.io.IOException) {
                    unknown("cannot compare $entry")
                    false
                } catch (e: java.nio.file.InvalidPathException) {
                    unknown("cannot compare $entry")
                    false
                }
            }
            // Test-only knob: a lower value can only cause more failures (floor 1 s, ceiling 30 s).
            val gitTimeoutSeconds = System.getProperty("denylist.gitTimeoutSeconds")?.toLongOrNull()?.coerceIn(1L, 30L) ?: 30L
            try {
                val out = File.createTempFile("denylist-git", ".out")
                try {
                    val pb = ProcessBuilder("git", "-c", "safe.bareRepository=explicit", "ls-files", "-z")
                        .directory(denylistRootDir).redirectError(ProcessBuilder.Redirect.DISCARD).redirectOutput(out)
                    pb.environment().keys.removeIf { it.startsWith("GIT_", ignoreCase = true) }
                    val p = pb.start()
                    if (!p.waitFor(gitTimeoutSeconds, java.util.concurrent.TimeUnit.SECONDS)) {
                        p.destroyForcibly()
                        unknown("git timed out")
                    } else when (val code = p.exitValue()) {
                        0 -> {
                            val entries = out.readBytes().toString(Charsets.UTF_8).split('\u0000').filter { it.isNotEmpty() && !it.contains('/') }
                            if (entries.any(::aliasesLocalProperties)) {
                                violations += "local.properties is tracked by git; it must stay untracked because it selects the trusted SDK"
                            }
                        }
                        else -> unknown("git exited with $code")
                    }
                } finally {
                    out.delete()
                }
            } catch (e: java.io.IOException) {
                unknown("git is not available")
            }
        }
        // AGP also takes the SDK from android.dir (platform source trees); only sdk.dir, ANDROID_HOME and ANDROID_SDK_ROOT are trusted sources.
        if (props.getProperty("android.dir") != null) violations += "local.properties sets android.dir, an SDK source that is not trusted"
        val trustedRoots: List<java.nio.file.Path> = run {
            // The one SDK directory AGP uses (sdk.dir, then ANDROID_HOME, then ANDROID_SDK_ROOT; AGP 9.5.3 reads all three and fails when the
            // environment ones differ), and only its platforms/ folder: android.jar and core-for-system-modules.jar live there; extras/ (Play
            // services, Google Repository) must not be trusted. A relative path is taken from the root project, as AGP does. No JDK path is trusted.
            val sdk = listOf(props.getProperty("sdk.dir"), System.getenv("ANDROID_HOME"), System.getenv("ANDROID_SDK_ROOT")).firstOrNull { !it.isNullOrBlank() }
            val sdkDir = sdk?.let { File(it.trim()).let { f -> if (f.isAbsolute) f else File(denylistRootDir, it.trim()) } }?.canonicalFile
            if (sdkDir != null) {
                // A filesystem root would trust every file on the machine. A folder inside the project is refused below, through the platforms overlap check.
                if (sdkDir.parentFile == null) violations += "trusted SDK directory $sdkDir is a filesystem root"
            }
            listOfNotNull(sdkDir?.let { File(it, "platforms") }).map { it.canonicalFile.toPath() }.onEach { platforms ->
                // Either containing the other is refused: a platforms folder inside the project, or the project inside platforms (also through symlinks).
                if (platforms.parent == null) violations += "trusted SDK folder $platforms has no parent directory"
                val project = denylistRootDir.canonicalFile.toPath()
                if (platforms.startsWith(project) || project.startsWith(platforms)) violations += "trusted SDK folder $platforms overlaps the project $project"
            }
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
