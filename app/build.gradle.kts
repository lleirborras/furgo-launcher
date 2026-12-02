import com.android.build.api.artifact.SingleArtifact
import org.gradle.api.attributes.Attribute
import java.security.MessageDigest
import org.gradle.process.CommandLineArgumentProvider

plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.furgo.launcher"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.furgo.launcher"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation(libs.junit)
}

// The hygiene test reads what ships: each current variant's merged manifest and linked resources.
// The linked_resources_binary_format path below is AGP-internal and tied to the AGP version: recheck it on every AGP upgrade.
androidComponents {
    onVariants { variant ->
        val name = variant.name
        val cap = name.replaceFirstChar { it.uppercase() }
        // Every build type except debug is a release build, whatever its isDebuggable flag says.
        val release = variant.buildType != "debug"
        val manifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        val resources = layout.buildDirectory.file(
            "intermediates/linked_resources_binary_format/$name/process${cap}Resources/linked-resources-binary-format-$name.ap_",
        )
        tasks.withType<Test>().configureEach {
            dependsOn("process${cap}Resources")
            inputs.file(manifest).withPropertyName("hygieneManifest$cap").withPathSensitivity(PathSensitivity.NONE)
            inputs.file(resources).withPropertyName("hygieneResources$cap").withPathSensitivity(PathSensitivity.NONE)
            jvmArgumentProviders.add(
                CommandLineArgumentProvider {
                    listOf(
                        "-Dhygiene.variant.$name.release=$release",
                        "-Dhygiene.variant.$name.manifest=${manifest.get().asFile.absolutePath}",
                        "-Dhygiene.variant.$name.resources=${resources.get().asFile.absolutePath}",
                    )
                },
            )
        }
    }
}

// AGP's own aapt2 (Maven artifact, already in verification-metadata.xml), not one from the SDK.
val aapt2 = androidComponents.sdkComponents.aapt2.flatMap { it.executable }

tasks.withType<Test>().configureEach {
    // Not a task input (the absolute path would defeat relative path sensitivity); the files read are declared below.
    val moduleDir = projectDir.absolutePath
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Dhygiene.moduleDir=$moduleDir") })
    jvmArgumentProviders.add(
        CommandLineArgumentProvider {
            listOf("-Dhygiene.aapt2=${aapt2.get().asFile.absolutePath}")
        },
    )
    inputs.file(aapt2).withPropertyName("hygieneAapt2").withPathSensitivity(PathSensitivity.NONE)
    // The hygiene test also scans source-set resources, so edits there must rerun it.
    inputs.files(
        fileTree(layout.projectDirectory.dir("src")) { include("*/res/xml*/**", "*/res/values*/**") },
    ).withPropertyName("hygieneSourceRes").withPathSensitivity(PathSensitivity.RELATIVE)
}

// CorePackageRule reads every source set except test* and androidTest* and every compiled output on the test classpath; the paths come from here, not the working directory.
// Classpath entries that Gradle lists but no compiler created (no Java test sources) are dropped here, so the guard never sees a missing path; the tests' non-vacuity assertions fail instead.
// Only the AGP unit-test tasks get the guard's arguments and inputs; checkReleaseHarnessFree is a Test task too and does not need them.
val coreGuardTestName = Regex("test.+UnitTest")
val coreGuardInCi = !System.getenv("CI").isNullOrEmpty() || !System.getenv("GITHUB_ACTIONS").isNullOrEmpty()
tasks.withType<Test>().matching { it.name.matches(coreGuardTestName) }.configureEach {
    val moduleDir = projectDir.absolutePath
    jvmArgumentProviders.add(
        CommandLineArgumentProvider { listOf("-Dcoreguard.moduleDir=$moduleDir", "-Dcoreguard.classpath=${classpath.files.filter { it.exists() }.joinToString(File.pathSeparator)}", "-Dcoreguard.testClasses=${testClassesDirs.files.filter { it.exists() }.joinToString(File.pathSeparator)}") },
    )
    // In CI a cache hit would be a result that another run wrote, and verifyCoreGuardResults rejects it: the guard tests run there.
    if (coreGuardInCi) outputs.doNotCacheIf("core guard must run in CI") { true }
    inputs.files(
        fileTree(layout.projectDirectory.dir("src")) { include("*/**"); exclude("test*/**", "androidTest*/**") },
    ).withPropertyName("coreGuardSources").withPathSensitivity(PathSensitivity.RELATIVE)
}

// AGP has no release unit-test task, so the compiled classes of every variant are handed to the guard separately, through the public
// ScopedArtifacts API (PROJECT scope, CLASSES): the module's final class directories, without incremental caches. The jars of the
// variant's runtime classpath and every Kotlin and Java source directory that the variant compiles (a custom srcDir included) are
// written to two list files, so release-only dependencies and sources outside src/* are scanned and no long argument is passed.
abstract class CoreGuardClasses : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val dirs: ListProperty<Directory>
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val jars: ListProperty<RegularFile>
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val sourceDirs: ListProperty<Directory>
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY) abstract val dependencyJars: ConfigurableFileCollection
    // The jars of the Gradle component org.jetbrains.kotlin:kotlin-stdlib (by component id, never by file name); a subset of dependencyJars.
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY) abstract val stdlibJars: ConfigurableFileCollection
    @get:OutputFile abstract val jarList: RegularFileProperty
    @get:OutputFile abstract val stdlibList: RegularFileProperty
    @get:OutputFile abstract val sourceList: RegularFileProperty

    @TaskAction fun write() {
        val all = jars.get().map { it.asFile } + dependencyJars.files.filter { it.isFile }
        jarList.get().asFile.writeText(all.joinToString("\n") { it.absolutePath } + "\n")
        stdlibList.get().asFile.writeText(stdlibJars.files.filter { it.isFile }.joinToString("\n") { it.absolutePath } + "\n")
        sourceList.get().asFile.writeText(sourceDirs.get().map { it.asFile }.filter { it.isDirectory }.joinToString("\n") { it.absolutePath } + "\n")
    }
}
androidComponents {
    onVariants { variant ->
        val name = variant.name
        val cap = name.replaceFirstChar { it.uppercase() }
        val holder = tasks.register<CoreGuardClasses>("coreGuardClasses$cap") {
            dependencyJars.from(
                variant.runtimeConfiguration.incoming.artifactView {
                    attributes { attribute(Attribute.of("artifactType", String::class.java), "android-classes-jar") }
                }.files,
            )
            stdlibJars.from(
                variant.runtimeConfiguration.incoming.artifactView {
                    attributes { attribute(Attribute.of("artifactType", String::class.java), "android-classes-jar") }
                    componentFilter { id ->
                        id is org.gradle.api.artifacts.component.ModuleComponentIdentifier && id.group == "org.jetbrains.kotlin" && id.module == "kotlin-stdlib"
                    }
                }.files,
            )
            listOfNotNull(variant.sources.kotlin, variant.sources.java).forEach { sourceDirs.addAll(it.all) }
            jarList.set(layout.buildDirectory.file("coreguard/$name-jars.txt"))
            stdlibList.set(layout.buildDirectory.file("coreguard/$name-stdlib.txt"))
            sourceList.set(layout.buildDirectory.file("coreguard/$name-sources.txt"))
        }
        variant.artifacts.forScope(com.android.build.api.variant.ScopedArtifacts.Scope.PROJECT)
            .use(holder).toGet(com.android.build.api.artifact.ScopedArtifact.CLASSES, CoreGuardClasses::jars, CoreGuardClasses::dirs)
        // Providers, not the task: the argument provider must not hold the task object.
        val classDirs = holder.flatMap { it.dirs }
        val jarListFile = holder.flatMap { it.jarList }
        val stdlibListFile = holder.flatMap { it.stdlibList }
        val sourceListFile = holder.flatMap { it.sourceList }
        // Not limited to the unit-test tasks: checkReleaseHarnessFree reads coreguard.variant.<name>.classes (ReleaseHarnessFreeTest).
        tasks.withType<Test>().configureEach {
            dependsOn(holder)
            inputs.files(holder.map { it.dirs }, holder.map { it.jars }, holder.map { it.sourceDirs }, holder.map { it.dependencyJars }, holder.map { it.stdlibJars })
                .withPropertyName("coreGuardInputs$cap").withPathSensitivity(PathSensitivity.RELATIVE)
            jvmArgumentProviders.add(
                CommandLineArgumentProvider {
                    val dirs = classDirs.get().map { it.asFile }.filter { it.isDirectory }
                    listOf(
                        "-Dcoreguard.variant.$name.classes=" + dirs.joinToString(File.pathSeparator) { it.absolutePath },
                        "-Dcoreguard.variant.$name.jars=" + jarListFile.get().asFile.absolutePath,
                        "-Dcoreguard.variant.$name.stdlib=" + stdlibListFile.get().asFile.absolutePath,
                        "-Dcoreguard.variant.$name.sources=" + sourceListFile.get().asFile.absolutePath,
                    )
                },
            )
        }
    }
}

// Runs after the unit tests, pass or fail (it finalizes every unit-test task, assembleRelease, bundleRelease, packageRelease and check): CorePackageRuleTest must have produced a result file
// whose testcases are exactly the @Test methods of its source, the five real* ones pinned by name, none failed, errored or skipped. The unit-test tasks must have run (or be up to date or
// from the cache) and carry no filter, exclude or ignoreFailures of their own. It depends on the unit-test tasks, so a plain `assembleRelease` (the CI release step) runs them too.
// This cannot be turned off silently ONLY while CI asserts that this task's line ran: the ci.yml release-step loop must list verifyCoreGuardResults (owner .github step); until then
// `-x verifyCoreGuardResults`, `enabled = false` or a deleted finalizedBy line passes CI.
// A `--tests` filter on the command line alone (no check, assembleRelease, bundleRelease or packageRelease in the same run) is a focused developer run and is not verified; never when the CI env var is set.
val coreGuardTestSource = layout.projectDirectory.file("src/test/kotlin/com/furgo/launcher/arch/CorePackageRuleTest.kt")
val coreGuardUnitTests = tasks.withType<Test>().matching { it.name.matches(coreGuardTestName) }
// The one exclude that the unit-test tasks carry on purpose: the harness check runs as its own task (T-006 block below).
val coreGuardAllowedExcludes = setOf("com.furgo.launcher.harness.ReleaseHarnessFreeTest")
// Same algorithm as CorePackageRule.runStamp (the test prints it into the result XML): the sorted coreguard.* properties, the content of the list files, the hashes of the rule and test sources.
fun coreGuardStamp(props: Map<String, String>): String {
    val module = props.getValue("coreguard.moduleDir")
    fun norm(v: String) = v.replace(module, "<module>")
    fun sha(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    val text = buildString {
        for (key in props.keys.sorted()) {
            append(key).append('=').append(norm(props.getValue(key))).append('\n')
            if (key.endsWith(".jars") || key.endsWith(".stdlib") || key.endsWith(".sources")) append(key).append(".content=").append(norm(File(props.getValue(key)).readText())).append('\n')
        }
        for (f in listOf("CorePackageRule.kt", "CorePackageRuleTest.kt")) append(f).append('=').append(sha(File(module, "src/test/kotlin/com/furgo/launcher/arch/$f").readText())).append('\n')
    }
    return sha(text)
}
val verifyCoreGuardResults = tasks.register("verifyCoreGuardResults") {
    description = "Verifies that CorePackageRuleTest ran in every unit-test task (every test, the real* ones by name, no failure or skip)."
    outputs.upToDateWhen { false }
    inputs.file(coreGuardTestSource).withPropertyName("coreGuardTestSource")
    dependsOn(coreGuardUnitTests)
    doLast {
        val unitTests = coreGuardUnitTests.toList()
        if (unitTests.isEmpty()) throw GradleException("no unit-test task found for the core import guard")
        // Method names of the @Test functions, one per line start: a string such as "@org.junit.Test" inside a line is not one.
        val declared = Regex("""(?m)^[ \t]*@Test(?:\([^)\n]*\))?[ \t]+fun[ \t]+(\w+)[ \t]*\(""").findAll(coreGuardTestSource.asFile.readText()).map { it.groupValues[1] }.toList()
        if (declared.isEmpty() || declared.toSet().size != declared.size) throw GradleException("cannot read the @Test methods of $coreGuardTestSource (found ${declared.size})")
        val real = declared.filter { it.startsWith("real") }
        // The tests that scan the real module are pinned by name (all five); any later real* test is required as well, like every declared test.
        val pinned = listOf("realCoreSourcesHaveNoAndroidReference", "realCompiledCoreClassesHaveNoAndroidReference", "realClassesOfEveryVariantAreScanned", "realCoreClassesComeFromSourcesTheScanTreatedAsCore", "realKotlinStdlibIsIdentifiedByComponentIdInEveryVariant")
        if (!real.containsAll(pinned)) throw GradleException("$coreGuardTestSource no longer declares the real tests ${pinned.filter { it !in real }}")
        val graph = gradle.taskGraph
        val focused = System.getenv("CI").isNullOrEmpty() && unitTests.any { (it.filter as org.gradle.api.internal.tasks.testing.filter.DefaultTestFilter).commandLineIncludePatterns.isNotEmpty() } && !graph.hasTask(":app:check") && !listOf("assembleRelease", "bundleRelease", "packageRelease").any { graph.hasTask(":app:$it") }
        if (focused) { logger.lifecycle("verifyCoreGuardResults: command-line --tests filter without check or assembleRelease; the core import guard is not verified"); return@doLast }
        for (t in unitTests) {
            val state = t.state
            // FROM-CACHE is a result that another run wrote; CI must run the guard itself (use --no-build-cache or rerun the task).
            if (state.skipped && state.skipMessage == "FROM-CACHE" && coreGuardInCi) throw GradleException("${t.name} was restored from the build cache in CI; the core import guard did not run here")
            val ran = if (state.skipped) state.skipMessage in setOf("UP-TO-DATE", "FROM-CACHE") else state.executed
            if (!ran) throw GradleException("${t.name} did not run (skipMessage=${state.skipMessage}); the core import guard is off")
            val f = t.filter
            if (!t.enabled || t.ignoreFailures || f.includePatterns.isNotEmpty() || !coreGuardAllowedExcludes.containsAll(f.excludePatterns) ||(f as org.gradle.api.internal.tasks.testing.filter.DefaultTestFilter).commandLineIncludePatterns.isNotEmpty() || t.includes.isNotEmpty() || t.excludes.isNotEmpty()) {
                throw GradleException("${t.name} is filtered or lenient (enabled=${t.enabled}, ignoreFailures=${t.ignoreFailures}, filter include=${f.includePatterns}, exclude=${f.excludePatterns}, cli=${(f as org.gradle.api.internal.tasks.testing.filter.DefaultTestFilter).commandLineIncludePatterns}, includes=${t.includes}, excludes=${t.excludes}); the core import guard is off")
            }
            val xml = File(t.reports.junitXml.outputLocation.get().asFile, "TEST-com.furgo.launcher.arch.CorePackageRuleTest.xml")
            if (!xml.isFile) throw GradleException("${t.name} produced no result file for CorePackageRuleTest ($xml)")
            val root = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                .newDocumentBuilder().parse(xml).documentElement
            fun n(a: String) = root.getAttribute(a).toIntOrNull() ?: throw GradleException("$xml has no numeric '$a'")
            if (n("tests") != declared.size || n("failures") != 0 || n("errors") != 0 || n("skipped") != 0) {
                throw GradleException("${t.name}: CorePackageRuleTest tests=${n("tests")} (the source declares ${declared.size}), failures=${n("failures")}, errors=${n("errors")}, skipped=${n("skipped")}")
            }
            // The result must belong to this run: the guard test prints a value derived from the arguments that this task passes to its JVM.
            val expectedStamp = coreGuardStamp(t.jvmArgumentProviders.flatMap { it.asArguments() }.filter { it.startsWith("-Dcoreguard.") }.associate { it.removePrefix("-D").substringBefore('=') to it.substringAfter('=') })
            val outs = root.getElementsByTagName("system-out")
            val stamps = (0 until outs.length).flatMap { outs.item(it).textContent.lines() }.filter { it.startsWith("coreguard-stamp=") }.map { it.removePrefix("coreguard-stamp=").trim() }
            if (stamps != listOf(expectedStamp)) throw GradleException("${t.name}: the result file $xml does not carry this run's stamp (found $stamps, expected $expectedStamp); stale or from another input set: rerun with --rerun-tasks")
            val cases = root.getElementsByTagName("testcase")
            val clean = mutableSetOf<String>()
            for (k in 0 until cases.length) {
                val c = cases.item(k) as org.w3c.dom.Element
                if (listOf("failure", "error", "skipped").all { c.getElementsByTagName(it).length == 0 }) clean += c.getAttribute("name")
            }
            val missing = declared.filter { it !in clean }
            if (missing.isNotEmpty()) throw GradleException("${t.name}: CorePackageRuleTest has no clean result for $missing (the real* tests are $real)")
        }
    }
}
coreGuardUnitTests.configureEach { finalizedBy(verifyCoreGuardResults) }
tasks.matching { it.name in setOf("assembleRelease", "bundleRelease", "packageRelease", "check") }.configureEach { finalizedBy(verifyCoreGuardResults) }

// FixtureProvenanceTest scans files outside the module; declare them as inputs so that a
// fixture-only change re-runs the unit tests instead of being served from the build cache.
tasks.withType<Test>().configureEach {
    inputs.files(
        fileTree(rootDir) {
            include(
                "**/fixtures/**", "**/Fixtures/**", "**/fixture/**", "**/Fixture/**", "**/testFixtures/**",
                "**/*.provenance", "tools/avd/**", "tools/AVD/**",
            )
            exclude(".git/**", ".gradle/**", ".claude/**", ".idea/**", ".kotlin/**", "build/**", "*/build/**", "**/node_modules/**")
        },
    ).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("fixtureProvenanceScan")
}

// BEGIN T-005 dependency denylist (ADR-0012 point 4). Own block: keep edits from other slices outside it.
// The check task is applied and wired by the root build.gradle.kts (T-005 block) for every subproject.
// DependencyDenylistTest runs the script above in nested Gradle builds from this Gradle distribution.
val denylistFileForTests = rootProject.file("build-logic/dependency-denylist.txt")
val denylistScriptForTests = rootProject.file("build-logic/dependency-denylist.gradle.kts")
val denylistGradleHome = gradle.gradleHomeDir
val denylistTmp = layout.buildDirectory.dir("tmp/denylist")
// The build tasks whose dependency closure contains the check, read from the real task graph.
// Computed once when the task graph is ready (see the T-006 block): walking assemble<Variant> later fails once the APK artifact is realized.
val denylistWiring = lazy {
    fun reachesCheck(start: String): Boolean {
        val todo = ArrayDeque<Task>().apply { tasks.findByName(start)?.let { add(it) } }
        val seen = mutableSetOf<Task>()
        while (todo.isNotEmpty()) {
            val t = todo.removeFirst()
            if (!seen.add(t)) continue
            if (t.project == project && t.name == "checkDependencyDenylist") return true
            todo.addAll(t.taskDependencies.getDependencies(t))
        }
        return false
    }
    listOf("assembleDebug", "assembleRelease", "lint", "testDebugUnitTest").filter(::reachesCheck).joinToString(",")
}.let { l -> provider { l.value } }
// State of the check task itself, read when the task graph is ready: a disabled task, an onlyIf or a missing action keeps the edges above green.
val denylistOnlyIfBaseline = tasks.register("denylistOnlyIfBaseline") { description = "No-op reference for DependencyDenylistTest; never runs." }
val denylistTaskState = lazy {
    val t = tasks.getByName("checkDependencyDenylist")
    // Gradle adds its own specs to every task's onlyIf, so compare with a freshly registered no-op task instead of testing for an empty spec.
    // This reads Gradle internals by reflection (CompositeSpec.getSpecs): a Gradle upgrade must re-verify it (the mutation checks in docs/dev-setup.md).
    fun onlyIfSpecs(task: Task): Int {
        val spec = (task as org.gradle.api.internal.TaskInternal).onlyIf
        val getSpecs = org.gradle.api.specs.CompositeSpec::class.java.getDeclaredMethod("getSpecs").apply { isAccessible = true }
        return (getSpecs.invoke(spec) as Collection<*>).size
    }
    val hasOnlyIf = onlyIfSpecs(t) != onlyIfSpecs(denylistOnlyIfBaseline.get())
    "enabled=${t.enabled},onlyIf=$hasOnlyIf,actions=${t.actions.size},inGraph=${gradle.taskGraph.hasTask(t)}," +
        "list=${t.inputs.files.files.joinToString("|") { it.canonicalPath }}"
}.let { l -> provider { l.value } }
tasks.withType<Test>().configureEach {
    inputs.files(denylistFileForTests, denylistScriptForTests).withPropertyName("denylistBuildLogic").withPathSensitivity(PathSensitivity.NONE)
    inputs.property("denylistWiring", denylistWiring)
    inputs.property("denylistTaskState", denylistTaskState)
    jvmArgumentProviders.add(
        CommandLineArgumentProvider {
            listOfNotNull(
                "-Ddenylist.file=${denylistFileForTests.absolutePath}",
                "-Ddenylist.script=${denylistScriptForTests.absolutePath}",
                "-Ddenylist.tmpDir=${denylistTmp.get().asFile.absolutePath}",
                "-Ddenylist.wiring=${denylistWiring.get()}",
                "-Ddenylist.taskState=${denylistTaskState.get()}",
                denylistGradleHome?.let { "-Ddenylist.gradleHome=${it.absolutePath}" },
            )
        },
    )
}
// END T-005 dependency denylist

// BEGIN T-007 release APK size check (REQ-ENG-028). Own block: keep edits from other slices outside it.
// Measures the APK file AGP packages for each non-debug variant (SingleArtifact.APK, public API), unsigned or signed as built.
val apkSizeBudgetFile = rootProject.file("build-logic/apk-size-budget.properties")
val apkSizeScript = rootProject.file("build-logic/apk-size-check.gradle.kts")
androidComponents {
    onVariants { variant ->
        if (variant.buildType == "debug") return@onVariants
        val cap = variant.name.replaceFirstChar { it.uppercase() }
        extra["apkSizeBudgetFile"] = apkSizeBudgetFile
        extra["apkSizeApkDir"] = variant.artifacts.get(SingleArtifact.APK)
        extra["apkSizeTaskName"] = "check${cap}ApkSize"
        apply(from = apkSizeScript)
        // package<Variant> builds the APK and assemble<Variant> depends on it, so this covers both.
        tasks.matching { it.name == "package$cap" }.configureEach { finalizedBy("check${cap}ApkSize") }
        tasks.matching { it.name == "check" }.configureEach { dependsOn("check${cap}ApkSize") }
    }
}
// ApkSizeCheckTest runs the script above in a nested Gradle build and reads the wiring from the real task graph.
val apkSizeGradleHome = gradle.gradleHomeDir
val apkSizeTmp = layout.buildDirectory.dir("tmp/apk-size")
val apkSizeNfr = rootProject.file("docs/specs/non-functional.md")
val apkSizeArch = rootProject.file("docs/specs/architecture.md")
// One entry per check<Variant>ApkSize task: name, whether assemble<Variant> and `check` reach it, and its input paths.
// Computed once when the task graph is ready (see the T-006 block).
val apkSizeWiring = lazy {
    fun reaches(start: String, target: Task): Boolean {
        val todo = ArrayDeque<Task>().apply { tasks.findByName(start)?.let { add(it) } }
        val seen = mutableSetOf<Task>()
        while (todo.isNotEmpty()) {
            val t = todo.removeFirst()
            if (!seen.add(t)) continue
            if (t === target) return true
            todo.addAll(t.taskDependencies.getDependencies(t))
            todo.addAll(t.finalizedBy.getDependencies(t))
        }
        return false
    }
    val root = rootProject.projectDir.toPath()
    // Relative to the repository root, so the value (a test input) does not depend on the checkout location.
    fun rel(f: File) = root.relativize(f.toPath()).toString().replace('\\', '/')
    // Entries are separated by "@@", fields by "##". The test reads them; see ApkSizeCheckTest.
    tasks.matching { Regex("check.+ApkSize").matches(it.name) }.sortedBy { it.name }.joinToString("@@") { t ->
        val cap = t.name.removePrefix("check").removeSuffix("ApkSize")
        // onlyIf has no public getter: TaskInternal is Gradle-internal, so it is read by reflection. Any failure reports
        // "unknown", which the test rejects, so a Gradle upgrade fails a test and not the build.
        val runs = runCatching {
            val spec = t.javaClass.methods.first { it.name == "getOnlyIf" && it.parameterCount == 0 }.invoke(t)
            @Suppress("UNCHECKED_CAST")
            (spec as org.gradle.api.specs.Spec<Task>).isSatisfiedBy(t).toString()
        }.getOrDefault("unknown")
        listOf(
            "name=${t.name}",
            "assemble=${reaches("assemble$cap", t)}",
            "package=${reaches("package$cap", t)}",
            "check=${reaches("check", t)}",
            "enabled=${t.enabled}",
            "runs=$runs",
            // Action.displayName is Gradle-internal (ContextAwareTaskAction), read by reflection; a failure reports the class name, which the test rejects.
            "actions=" + t.actions.joinToString("|") { a ->
                runCatching { a.javaClass.methods.first { it.name == "getDisplayName" && it.parameterCount == 0 }.apply { isAccessible = true }.invoke(a).toString() }
                    .getOrElse { "unknown:" + a.javaClass.name }
            },
            "class=${t.javaClass.name}",
            "excluded=${gradle.startParameter.excludedTaskNames.joinToString("|")}",
            "inputs=" + t.inputs.files.files.joinToString("|") { rel(it) },
        ).joinToString("##")
    }
}.let { l -> provider { l.value } }
// Only the unit-test tasks: other Test tasks (a later harness-free check, for one) must not be invalidated by these inputs.
tasks.withType<Test>().matching { it.name.matches(Regex("test.+UnitTest")) }.configureEach {
    inputs.files(apkSizeBudgetFile, apkSizeScript, apkSizeNfr, apkSizeArch).withPropertyName("apkSizeBuildLogic").withPathSensitivity(PathSensitivity.NONE)
    inputs.property("apkSizeWiring", apkSizeWiring)
    jvmArgumentProviders.add(
        CommandLineArgumentProvider {
            listOfNotNull(
                "-Dapksize.budget=${apkSizeBudgetFile.absolutePath}",
                "-Dapksize.script=${apkSizeScript.absolutePath}",
                "-Dapksize.nfr=${apkSizeNfr.absolutePath}",
                "-Dapksize.arch=${apkSizeArch.absolutePath}",
                "-Dapksize.tmpDir=${apkSizeTmp.get().asFile.absolutePath}",
                "-Dapksize.wiring=${apkSizeWiring.get()}",
                apkSizeGradleHome?.let { "-Dapksize.gradleHome=${it.absolutePath}" },
            )
        },
    )
}
// END T-007 release APK size check

// BEGIN T-006 harness-free release (REQ-ENG-014). Own block: keep edits from other slices outside it.
// checkReleaseHarnessFree inspects what ships: the built APK of every build type except debug (dex classes, packaged manifest,
// resource table, assets and entry names), the merged manifest, the source-set manifests, first-party resource names and the resolved
// runtime classpath. The rules are in build-logic/harness-rules.txt (human-reviewed); the code is in the test source set
// (harness/ReleaseHarnessScanner.kt). The task runs only ReleaseHarnessFreeTest on real artifacts and checks its own wiring.
val harnessRulesFile = rootProject.file("build-logic/harness-rules.txt")
val harnessVariantNames = mutableListOf<String>()
val harnessUnitTestTaskNames = mutableListOf<String>()
val harnessFactSources = linkedMapOf<String, Provider<String>>()
val harnessFactsDir = layout.buildDirectory.dir("harness")
val harnessSrcDir = layout.projectDirectory.dir("src")
val harnessCheckName = "checkReleaseHarnessFree"
val harnessUnitTestName = Regex("test.+UnitTest")

// AGP creates the unit-test task after this script is evaluated, so it is looked up lazily, by variant (not by the name testDebugUnitTest).
val harnessUnitTest = provider {
    val name = harnessUnitTestTaskNames.sorted().firstOrNull() ?: throw GradleException("AGP reported no variant with a unit-test component; the harness check has no test classpath")
    tasks.getByName(name) as Test
}

// Wiring of the check, read from the real task graph when the graph is ready (see the end of this block; same idea as T-005 denylistWiring).
val harnessWiring = lazy {
    val checkTask = tasks.getByName(harnessCheckName)
    fun reaches(name: String): Boolean {
        val todo = ArrayDeque<Task>().apply { tasks.findByName(name)?.let { add(it) } }
        val seen = mutableSetOf<Task>()
        while (todo.isNotEmpty()) {
            val t = todo.removeFirst()
            if (!seen.add(t)) continue
            if (t === checkTask) return@reaches true
            todo.addAll(t.taskDependencies.getDependencies(t))
            todo.addAll(t.finalizedBy.getDependencies(t))
        }
        return@reaches false
    }
    val lines = mutableListOf<String>()
    for (v in harnessVariantNames.sorted()) {
        val cap = v.replaceFirstChar { it.uppercase() }
        listOf("assemble$cap", "package$cap", "bundle$cap").forEach { lines += "reaches.$it=${reaches(it)}" }
    }
    lines += "reaches.check=${reaches("check")}"
    lines += "task.enabled=${checkTask.enabled}"
    val onlyIf = (checkTask as org.gradle.api.internal.TaskInternal).onlyIf
    lines += "task.onlyIf=" + onlyIf.javaClass.name + ":" + ((onlyIf as? org.gradle.api.specs.CompositeSpec<*>)?.specs?.joinToString(",") { it.javaClass.name } ?: "")
    lines += "task.actions=" + checkTask.actions.joinToString(";") { it.javaClass.name }
    lines += "task.class=" + checkTask.javaClass.name
    lines += "task.isTest=${checkTask is Test}"
    lines += "task.ignoreFailures=${(checkTask as Test).ignoreFailures}"
    lines += "task.includes=" + checkTask.filter.includePatterns.sorted().joinToString(",")
    lines += "task.excludes=" + checkTask.filter.excludePatterns.sorted().joinToString(",")
    // Read when the graph is ready, before compilation: only the configured directories are known; verifyHarnessResults proves the tests ran.
    lines += "task.testClassesDirsNonEmpty=${checkTask.testClassesDirs.files.isNotEmpty()}"
    lines += "task.maxHeap=${checkTask.maxHeapSize}"
    // The finalizer that reads the result files is pinned too: finalizer of the check, enabled, built-in onlyIf only, one plain action.
    val verify = tasks.getByName("verifyHarnessResults")
    lines += "verify.finalizerOfCheck=${checkTask.finalizedBy.getDependencies(checkTask).contains(verify)}"
    lines += "verify.enabled=${verify.enabled}"
    lines += "verify.onlyIf=" + (verify as org.gradle.api.internal.TaskInternal).onlyIf.javaClass.name + ":" + ((verify.onlyIf as? org.gradle.api.specs.CompositeSpec<*>)?.specs?.joinToString(",") { it.javaClass.name } ?: "")
    lines += "verify.class=" + verify.javaClass.name
    lines += "verify.actions=" + verify.actions.joinToString(";") { it.javaClass.name }
    lines += "unitTestTask.found=${harnessUnitTestTaskNames.isNotEmpty()}"
    lines.joinToString("\n")
}.let { l -> provider { l.value } }

// Facts about a resolved runtime classpath, one line each; the format is documented in ClasspathFacts.
// The runtime configuration is resolved when Gradle snapshots the task inputs, so a changed dependency reruns the check.
fun harnessClasspathFacts(configuration: Configuration): List<String> {
    fun idOf(id: org.gradle.api.artifacts.component.ComponentIdentifier): String = when (id) {
        is org.gradle.api.artifacts.component.ProjectComponentIdentifier -> "project ${id.projectPath}"
        is org.gradle.api.artifacts.component.ModuleComponentIdentifier -> "${id.group}:${id.module}:${id.version}"
        else -> id.displayName
    }
    val facts = mutableListOf<String>()
    val result = configuration.incoming.resolutionResult
    facts += "root:" + idOf(result.root.id)
    for (component in result.allComponents) {
        val id = idOf(component.id)
        facts += "component:$id"
        for (variant in component.variants) {
            facts += "variant:$id|${variant.displayName}"
            variant.capabilities.forEach { facts += "capability:$id|${it.group}:${it.name}:${it.version}" }
        }
    }
    configuration.incoming.artifactView { lenient(false) }.artifacts.artifacts.forEach { facts += "artifact:${idOf(it.id.componentIdentifier)}|${it.file.name}" }
    for (dependency in configuration.allDependencies) {
        val id = when (dependency) {
            is ProjectDependency -> "project ${dependency.path}"
            else -> "${dependency.group.orEmpty()}:${dependency.name}"
        }
        val capabilities = (dependency as? ModuleDependency)?.requestedCapabilities.orEmpty()
        if (capabilities.isEmpty()) facts += "declared:$id|" else capabilities.forEach { facts += "declared:$id|${it.group}:${it.name}" }
        (dependency as? ModuleDependency)?.artifacts?.forEach { a -> a.classifier?.let { facts += "declared:$id|$it" } }
    }
    return facts
}

// Writes the resolved classpath and the wiring as files, so that no JVM argument carries them (one argument is limited to about 128 KB on Linux).
val writeHarnessFacts = tasks.register("writeHarnessFacts") {
    description = "Writes the release runtime classpath facts and the check wiring for $harnessCheckName."
    notCompatibleWithConfigurationCache("resolves configurations and reads the task graph at execution time")
    val dir = harnessFactsDir
    outputs.dir(dir)
    inputs.property("harnessWiring", harnessWiring)
    // Always runs (every release build task and every unit-test task depends on it), so the checks below see every invocation.
    outputs.upToDateWhen { false }
    val results = layout.buildDirectory.dir("test-results/$harnessCheckName")
    doLast {
        // A release build task without the check in the graph (-x checkReleaseHarnessFree, also abbreviated) fails here, live, not from a cached string.
        val releaseTasks = harnessVariantNames.flatMap { v -> val cap = v.replaceFirstChar { it.uppercase() }; listOf("assemble$cap", "package$cap", "bundle$cap") }.toSet()
        val graph = gradle.taskGraph
        if (graph.allTasks.any { it.name in releaseTasks } && !graph.hasTask(tasks.getByName(harnessCheckName))) {
            throw GradleException("A release build task is scheduled but $harnessCheckName is not (excluded with -x?). Refusing to build a release without the harness check.")
        }
        // Stale result files from an earlier run must not be readable by verifyHarnessResults.
        results.get().asFile.deleteRecursively()
        val out = dir.get().asFile.also { it.deleteRecursively(); it.mkdirs() }
        harnessFactSources.forEach { (name, text) -> File(out, "classpath-$name.txt").writeText(text.get()) }
        File(out, "wiring.txt").writeText(harnessWiring.get())
    }
}

// Runs after the check, pass or fail, and reads its result files: a check that ignored failures, ran no test or was filtered still fails here.
val verifyHarnessResults = tasks.register("verifyHarnessResults") {
    description = "Verifies the result files of $harnessCheckName (tests ran, none failed or skipped)."
    val results = layout.buildDirectory.dir("test-results/$harnessCheckName")
    inputs.dir(results).optional()
    outputs.upToDateWhen { false }
    doLast {
        // The check must have run, or be legitimately up to date or restored from the cache; a skipped (disabled, onlyIf) or unscheduled check fails.
        val state = tasks.getByName(harnessCheckName).state
        val ran = if (state.skipped) state.skipMessage in setOf("UP-TO-DATE", "FROM-CACHE") else state.executed
        if (!ran) throw GradleException("$harnessCheckName did not run (executed=${state.executed}, skipped=${state.skipped}, skipMessage=${state.skipMessage}); refusing to pass")
        val dir = results.get().asFile
        val expected = mapOf("com.furgo.launcher.harness.ReleaseHarnessFreeTest" to 2, "com.furgo.launcher.harness.HarnessWiringTest" to 1)
        for ((cls, min) in expected) {
            val f = File(dir, "TEST-$cls.xml")
            if (!f.isFile) throw GradleException("$harnessCheckName produced no result file for $cls ($f)")
            val root = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                .newDocumentBuilder().parse(f).documentElement
            fun n(a: String) = root.getAttribute(a).toIntOrNull() ?: throw GradleException("$f has no numeric '$a'")
            if (n("tests") < min || n("failures") != 0 || n("errors") != 0 || n("skipped") != 0) {
                throw GradleException("$cls: tests=${n("tests")} (need >= $min), failures=${n("failures")}, errors=${n("errors")}, skipped=${n("skipped")}")
            }
        }
    }
}

tasks.register<Test>(harnessCheckName) {
    finalizedBy(verifyHarnessResults)
    group = "verification"
    description = "Fails when test harness, fixtures, the fault plugin or debug-only components reach a release build (REQ-ENG-014)."
    dependsOn(writeHarnessFacts)
    testClassesDirs = files(harnessUnitTest.map { it.testClassesDirs })
    classpath = files(harnessUnitTest.map { it.classpath })
    javaLauncher.set(harnessUnitTest.flatMap { it.javaLauncher })
    filter {
        includeTestsMatching("com.furgo.launcher.harness.ReleaseHarnessFreeTest")
        includeTestsMatching("com.furgo.launcher.harness.HarnessWiringTest")
        isFailOnNoMatchingTests = true
    }
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    maxHeapSize = "1g"
    // Always runs, never cached: the CI release step requires this guard's plain task line, not FROM-CACHE or UP-TO-DATE.
    outputs.upToDateWhen { false }
    outputs.cacheIf { false }
    inputs.files(fileTree(harnessSrcDir) { include("*/AndroidManifest.xml") }).withPropertyName("harnessSourceManifests").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(fileTree(harnessSrcDir) { include("*/res/**", "*/assets/**", "*/kotlin/**/*.kt", "*/java/**/*.java") }).withPropertyName("harnessSourceResources").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(harnessFactsDir).withPropertyName("harnessFacts").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.property("harnessVariants", provider { harnessVariantNames.sorted() })
    val moduleDir = projectDir.absolutePath
    jvmArgumentProviders.add(
        CommandLineArgumentProvider {
            listOf(
                "-Dharness.moduleDir=$moduleDir",
                "-Dharness.variants=${harnessVariantNames.sorted().joinToString(",")}",
                "-Dharness.wiring=${harnessFactsDir.get().asFile.resolve("wiring.txt").absolutePath}",
            )
        },
    )
}
// Every Test task reads the rules (the planted-violation tests use them too). Declared, so an edit to the file reruns them.
tasks.withType<Test>().configureEach {
    inputs.file(harnessRulesFile).withPropertyName("harnessRules").withPathSensitivity(PathSensitivity.NONE)
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Dharness.rules=${harnessRulesFile.absolutePath}") })
}
// The unit-test run covers the planted violations and the wiring of the check; building release belongs to the check task.
// Reading the wiring here means a disabled, excluded or conditional check is noticed by a task that still runs.
tasks.withType<Test>().matching { it.name.matches(harnessUnitTestName) }.configureEach {
    filter { excludeTestsMatching("com.furgo.launcher.harness.ReleaseHarnessFreeTest") }
    dependsOn(writeHarnessFacts)
    inputs.files(harnessFactsDir.map { it.file("wiring.txt") }).withPropertyName("harnessWiringFile").withPathSensitivity(PathSensitivity.NONE)
    jvmArgumentProviders.add(
        CommandLineArgumentProvider {
            listOf("-Dharness.variants=${harnessVariantNames.sorted().joinToString(",")}", "-Dharness.wiring=${harnessFactsDir.get().asFile.resolve("wiring.txt").absolutePath}")
        },
    )
}
tasks.matching { it.name == "check" }.configureEach { dependsOn(harnessCheckName) }

androidComponents {
    onVariants { variant ->
        (variant as? com.android.build.api.variant.HasUnitTest)?.unitTest?.let { harnessUnitTestTaskNames += "test" + it.name.replaceFirstChar { c -> c.uppercase() } }
        // Every build type except debug is a release build, whatever its isDebuggable flag says.
        if (variant.buildType == "debug") return@onVariants
        val name = variant.name
        val cap = name.replaceFirstChar { it.uppercase() }
        harnessVariantNames += name
        val apkDir = variant.artifacts.get(SingleArtifact.APK)
        val mergedManifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        val mapping = variant.artifacts.get(SingleArtifact.OBFUSCATION_MAPPING_FILE)
        val namespace = variant.namespace
        val applicationId = variant.applicationId
        val minified = provider { (variant as com.android.build.api.variant.ApplicationVariant).isMinifyEnabled }
        val runtime = variant.runtimeConfiguration
        val facts = provider { harnessClasspathFacts(runtime).joinToString("\n") }
        harnessFactSources[name] = facts
        writeHarnessFacts.configure { inputs.property("harnessClasspath$cap", facts) }
        tasks.named<Test>(harnessCheckName).configure {
            dependsOn("assemble$cap")
            inputs.dir(apkDir).withPropertyName("harnessApk$cap").withPathSensitivity(PathSensitivity.RELATIVE)
            inputs.file(mergedManifest).withPropertyName("harnessMergedManifest$cap").withPathSensitivity(PathSensitivity.NONE)
            inputs.property("harnessNamespace$cap", namespace)
            inputs.property("harnessApplicationId$cap", applicationId)
            inputs.property("harnessMinified$cap", minified)
            inputs.files(mapping).withPropertyName("harnessMapping$cap").withPathSensitivity(PathSensitivity.NONE).optional()
            jvmArgumentProviders.add(
                CommandLineArgumentProvider {
                    listOf(
                        "-Dharness.namespace=${namespace.get()}",
                        "-Dharness.variant.$name.apkDir=${apkDir.get().asFile.absolutePath}",
                        "-Dharness.variant.$name.manifest=${mergedManifest.get().asFile.absolutePath}",
                        "-Dharness.variant.$name.applicationId=${applicationId.get()}",
                        "-Dharness.variant.$name.classpath=${harnessFactsDir.get().asFile.resolve("classpath-$name.txt").absolutePath}",
                        "-Dharness.variant.$name.minified=${minified.get()}",
                        "-Dharness.variant.$name.mapping=${mapping.orNull?.asFile?.absolutePath.orEmpty()}",
                    )
                },
            )
        }
        // Building a release APK or bundle runs the check afterwards, so none of them can succeed with harness inside. They depend on writeHarnessFacts
        // so that its live task-graph check also runs when the check itself was excluded.
        tasks.matching { it.name == "assemble$cap" || it.name == "package$cap" || it.name == "bundle$cap" }.configureEach { finalizedBy(harnessCheckName); dependsOn(writeHarnessFacts) }
    }
}
// The three wiring strings (T-005, T-007, T-006) walk assemble<Variant>'s dependencies. That walk throws "Cannot convert .../outputs/apk/release to a task"
// once the APK artifact has been read in the same build (order-dependent), so it is done here, before any task runs, and cached.
gradle.taskGraph.whenReady {
    denylistWiring.get()
    denylistTaskState.get()
    apkSizeWiring.get()
    harnessWiring.get()
}
// END T-006 harness-free release
