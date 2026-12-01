import com.android.build.api.artifact.SingleArtifact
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

// CorePackageRule reads the main sources and every compiled output on the test classpath; the paths come from here, not the working directory.
// Classpath entries that Gradle lists but no compiler created (no Java test sources) are dropped here; the guard fails on any other missing path.
tasks.withType<Test>().configureEach {
    val moduleDir = projectDir.absolutePath
    jvmArgumentProviders.add(
        CommandLineArgumentProvider { listOf("-Dcoreguard.moduleDir=$moduleDir", "-Dcoreguard.classpath=${classpath.files.filter { it.exists() }.joinToString(File.pathSeparator)}") },
    )
    inputs.files(
        fileTree(layout.projectDirectory.dir("src")) { include("main/**", "debug/**", "release/**") },
    ).withPropertyName("coreGuardSources").withPathSensitivity(PathSensitivity.RELATIVE)
}

// AGP has no release unit-test task, so the compiled classes of every variant are handed to the guard separately.
// The compile task names are AGP-internal: recheck them on every AGP upgrade. Directories a compiler did not create
// (no Java sources) are left out here; the guard fails on any other missing path.
androidComponents {
    onVariants { variant ->
        val name = variant.name
        val cap = name.replaceFirstChar { it.uppercase() }
        tasks.withType<Test>().configureEach {
            val compiled = provider {
                listOf("compile${cap}Kotlin", "compile${cap}JavaWithJavac").map { tasks.named(it).get().outputs.files }
            }
            inputs.files(compiled).withPropertyName("coreGuardClasses$cap").withPathSensitivity(PathSensitivity.RELATIVE)
            jvmArgumentProviders.add(
                CommandLineArgumentProvider {
                    val dirs = compiled.get().flatMap { it.files }.filter { it.isDirectory }
                    listOf("-Dcoreguard.variant.$name.classes=" + dirs.joinToString(File.pathSeparator) { it.absolutePath })
                },
            )
        }
    }
}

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
extra["dependencyDenylistFile"] = rootProject.file("build-logic/dependency-denylist.txt")
apply(from = rootProject.file("build-logic/dependency-denylist.gradle.kts"))
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn("checkDependencyDenylist") }
// DependencyDenylistTest runs the script above in nested Gradle builds from this Gradle distribution.
val denylistFileForTests = rootProject.file("build-logic/dependency-denylist.txt")
val denylistScriptForTests = rootProject.file("build-logic/dependency-denylist.gradle.kts")
val denylistGradleHome = gradle.gradleHomeDir
val denylistTmp = layout.buildDirectory.dir("tmp/denylist")
// The build tasks whose dependency closure contains the check, read from the real task graph.
val denylistWiring = provider {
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
}
tasks.withType<Test>().configureEach {
    inputs.files(denylistFileForTests, denylistScriptForTests).withPropertyName("denylistBuildLogic").withPathSensitivity(PathSensitivity.NONE)
    inputs.property("denylistWiring", denylistWiring)
    jvmArgumentProviders.add(
        CommandLineArgumentProvider {
            listOfNotNull(
                "-Ddenylist.file=${denylistFileForTests.absolutePath}",
                "-Ddenylist.script=${denylistScriptForTests.absolutePath}",
                "-Ddenylist.tmpDir=${denylistTmp.get().asFile.absolutePath}",
                "-Ddenylist.wiring=${denylistWiring.get()}",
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
val apkSizeWiring = provider {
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
}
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
