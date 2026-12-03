package com.furgo.launcher.denylist

import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Covers REQ-SYS-200 and REQ-SYS-220 (ADR-0012 point 4).
 *
 * Runs the real build-logic script (the one `:app` applies, with the real denylist file) in nested Gradle
 * builds over planted projects whose dependencies come from a local file repository of generated POMs.
 * No TestKit and no extra dependency: Gradle is started as a process from the running distribution.
 */
class DependencyDenylistTest {
    /** Result of one nested build: output per sub-project, and which tasks failed. */
    class Run(val output: String) {
        private val failures: Map<String, String> = Regex("""Execution failed for task ':(\w+):checkDependencyDenylist'""")
            .findAll(output).associate { m ->
                val start = m.range.first
                val next = output.indexOf("\n* ", start + 1).let { if (it < 0) output.length else it }
                m.groupValues[1] to output.substring(start, next)
            }
        fun failed(name: String) = failures.containsKey(name)
        fun message(name: String) = failures[name].orEmpty()
        fun passed(name: String) = !failed(name) && output.contains("> Task :$name:checkDependencyDenylist")
    }

    private fun assertDenied(name: String, vararg coords: String) {
        val r = sharedRun
        assertTrue("$name must fail.\n${r.output}", r.failed(name))
        coords.forEach { assertTrue("$name message lacks $it:\n${r.message(name)}", r.message(name).contains(it)) }
    }

    private fun assertClean(name: String) {
        assertTrue("$name must pass.\n${sharedRun.output}", sharedRun.passed(name))
    }

    /** The rejection text itself: the "cannot tell" message contains the shorter phrase too, so it must be excluded. */
    private fun assertTracked(m: String) {
        assertTrue(m, m.contains("is tracked by git; it must stay untracked"))
        assertFalse(m, m.contains("cannot tell"))
    }

    private fun assertInvalidList(name: String) = assertDenied(name, "Invalid denylist entry")

    @Test fun cleanProjectPasses() = assertClean("clean_project")

    @Test fun declaredFirebasePlayServicesAndGroupsFail() {
        assertDenied("declared_firebase", "com.google.firebase:firebase-analytics")
        assertDenied("declared_gms", "com.google.android.gms:play-services-base")
    }

    @Test fun transitiveDependencyFails() {
        assertDenied("transitive_gms", "com.google.android.gms:play-services-base")
        assertDenied("deep_transitive", "COM.Google.FireBase:Firebase-Core")
    }

    @Test fun transitiveThroughProjectDependencyFails() =
        assertDenied("via_project", "com.google.android.gms:play-services-base")

    @Test fun subgroupMatchesByPrefix() = assertDenied("subgroup", "com.google.android.gms.ads:ads-lite")

    @Test fun matchingIsCaseInsensitive() = assertDenied("mixed_case", "COM.Google.FireBase:Firebase-Core")

    @Test fun otherCategoriesFail() {
        assertDenied("analytics_sdk", "com.appsflyer:af-android-sdk")
        assertDenied("crash_reporting", "io.sentry:sentry-android")
        assertDenied("advertising", "com.applovin:applovin-sdk")
    }

    @Test fun lookalikeGroupIsNotDenied() = assertClean("lookalike")

    @Test fun everyConfigurationIsChecked() {
        assertDenied("custom_variant_runtime", "com.google.firebase:firebase-analytics")
        assertDenied("test_scope", "com.google.firebase:firebase-analytics")
        assertDenied("compile_only", "com.google.android.gms:play-services-base")
    }

    @Test fun transitiveDependencyInTestAndCompileOnlyScopeFails() {
        assertDenied("test_scope_transitive", "testRuntimeClasspath: resolves com.google.android.gms:play-services-base")
        assertDenied("compile_only_transitive", "compileClasspath: resolves com.google.android.gms:play-services-base")
    }

    @Test fun deniedCapabilityOnAnOtherwiseCleanModuleFails() =
        assertDenied("capability_only", "provides capability com.google.firebase:hidden")

    @Test fun versionCatalogAliasFails() = assertDenied("catalog_alias", "com.google.firebase:firebase-analytics")

    @Test fun dependencyConstraintFails() = assertDenied("constraint", "constrains com.google.firebase:firebase-analytics")

    @Test fun denialDoesNotDependOnBomOrPlatform() {
        assertDenied("platform_versioned", "com.google.firebase:firebase-analytics")
        assertDenied("bom_dependencies", "com.google.firebase:firebase-analytics")
    }

    @Test fun platformThatOnlyManagesVersionsShipsNothing() = assertClean("platform_only_manages")

    @Test fun substitutionDoesNotHideDeclaredOrRequested() {
        assertDenied("substituted_declared", "declares com.google.firebase:firebase-analytics")
        assertDenied("substituted_transitive", "requests com.google.android.gms:play-services-base")
    }

    @Test fun excludeCannotHideADeclaredDependency() {
        assertDenied("exclude_on_declared", "declares com.google.firebase:firebase-analytics")
        assertDenied("exclude_global_declared", "declares com.google.firebase:firebase-analytics")
        assertDenied("non_transitive", "declares com.google.firebase:firebase-analytics")
    }

    @Test fun excludingATransitiveDeniedArtifactIsTheRemedy() = assertClean("exclude_transitive_remedy")

    @Test fun unresolvableDeniedDependencyFails() = assertDenied("unresolved", "com.google.firebase:firebase-analytics")

    @Test fun fileDependenciesFail() {
        assertDenied("files_dependency", "file dependency")
        assertDenied("file_tree_dependency", "file dependency")
        assertDenied("files_runtime_only", "file dependency")
    }

    @Test fun fileDependenciesFailOnEveryConfigurationExceptTheExemptSet() {
        assertDenied("desugaring_files", "coreLibraryDesugaring: declares a file dependency")
        assertDenied("lint_checks_files", "lintChecks: declares a file dependency")
        assertDenied("custom_config_files", "customTool: declares a file dependency", "customTool: resolves artifact local.jar")
        assertClean("exempt_jdk_image")
        assertClean("exempt_android_apis")
        assertClean("exempt_sdk_platforms")
    }

    @Test fun exemptConfigurationRejectsSdkExtras() =
        assertDenied("exempt_sdk_extras", "androidApis: exempt configuration declares file", "outside <sdk>/platforms")

    @Test fun exemptConfigurationsAcceptOnlySdkAndJdkFilesOnProjectConfigurations() {
        assertDenied("exempt_outside_sdk", "androidApis: exempt configuration declares file", "outside <sdk>/platforms")
        assertDenied("exempt_extended", "viaApis: declares a file dependency")
        assertDenied("exempt_buildscript_classpath", "buildscript :exempt_buildscript_classpath: classpath: declares a file dependency")
    }

    @Test fun flatDirAndFileRepositoriesFailOnProjectAndBuildscriptRepositories() {
        assertDenied("project_flat_repo", "project :project_flat_repo: declares flatDir repository")
        assertDenied("project_file_repo", "project :project_file_repo: declares file: repository")
        assertDenied("buildscript_flat_repo", "buildscript :buildscript_flat_repo: declares flatDir repository")
        val r = rootRepositoriesRun
        val m = r.message("root_repo_user")
        assertTrue(r.output, r.failed("root_repo_user"))
        assertTrue(m, m.contains("buildscript root: declares flatDir repository"))
        assertTrue(m, m.contains("buildscript root: declares file: repository"))
        val s = settingsBuildscriptFlatDirRun
        assertTrue(s.output, s.failed("settings_flat_user"))
        assertTrue(s.message("settings_flat_user"), s.message("settings_flat_user").contains("settings buildscript: declares flatDir repository"))
    }

    @Test fun fileLocationsInIvyPatternsAndMavenArtifactUrlsFail() {
        assertDenied("project_ivy_artifact_pattern_repo", "declares file: repository", "pattern file:/nonexistent/ivy")
        assertDenied("project_ivy_ivy_pattern_repo", "declares file: repository", "pattern file:/nonexistent/ivy/[module]")
        assertDenied("project_maven_artifact_url_repo", "declares file: repository", "artifactUrl file:/nonexistent/m2")
        assertClean("project_remote_pattern_repos")
    }

    @Test fun chinaMarketAndTelemetryGroupsFail() {
        newGroups.forEachIndexed { i, (g, a) -> assertDenied("new_group_$i", "$g:$a") }
        assertClean("new_group_sibling")
    }

    @Test fun jdkHomeIsNeverTrustedForTheExemption() =
        assertDenied("exempt_jdk_home", "androidJdkImage: exempt configuration declares file", "outside <sdk>/platforms")

    @Test fun relativeSdkDirIsTakenFromTheRootProject() {
        val r = sdkRelativeRun
        assertTrue(r.output, r.passed("exempt_sdk_platforms"))
        assertTrue(r.output, r.failed("exempt_sdk_extras"))
        assertTrue(r.message("exempt_sdk_extras"), r.message("exempt_sdk_extras").contains("outside <sdk>/platforms"))
    }

    @Test fun sdkFromAndroidHomeAndAndroidSdkRootIsTrustedWhenThereIsNoSdkDir() {
        listOf(sdkAndroidHomeRun, sdkAndroidSdkRootRun).forEach { r ->
            assertTrue(r.output, r.passed("exempt_sdk_platforms"))
            assertTrue(r.output, r.failed("exempt_sdk_extras"))
            assertTrue(r.message("exempt_sdk_extras"), r.message("exempt_sdk_extras").contains("outside <sdk>/platforms"))
        }
    }

    @Test fun androidDirIsAnUntrustedSdkSource() {
        val m = androidDirRun.message("exempt_sdk_platforms")
        assertTrue(m, m.contains("local.properties sets android.dir"))
    }

    @Test fun sdkRootOrFolderInsideTheProjectIsRejected() {
        val root = sdkAtFilesystemRootRun.message("exempt_sdk_platforms")
        assertTrue(root, root.contains("is a filesystem root"))
        val inside = sdkInsideProjectRun.message("exempt_sdk_platforms")
        assertTrue(inside, inside.contains("overlaps the project"))
        assumeFalse(windows)
        listOf(platformsSymlinkIntoProjectRun, projectUnderPlatformsRun).forEach {
            assertTrue(it.output, it.message("exempt_sdk_platforms").contains("overlaps the project"))
        }
    }

    @Test fun trackedLocalPropertiesIsRejected() {
        val m = trackedLocalPropertiesRun.message("exempt_sdk_platforms")
        assertTracked(m)
    }

    @Test fun trackedLocalPropertiesWithOtherCaseIsRejected() {
        val dir = Files.createTempDirectory("denylist-case").toFile()
        try {
            val root = writeBuild(dir, sdkProbes, withLibDenied = false)
            assumeTrue("filesystem is case-insensitive", File(root, "LOCAL.PROPERTIES").isFile)
            // Rename so the index records the other case; adding a differently cased name of the existing file is a no-op.
            File(root, "local.properties").renameTo(File(root, "tmp.properties"))
            File(root, "tmp.properties").renameTo(File(root, "Local.properties"))
            val m = trackLocalProperties(dir, root, "Local.properties").message("exempt_sdk_platforms")
            assertTracked(m)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun trackedSeparateFileWithOtherCaseIsRejected() {
        val dir = Files.createTempDirectory("denylist-case-sep").toFile()
        try {
            val root = writeBuild(dir, sdkProbes, withLibDenied = false)
            assumeFalse("filesystem is case-insensitive", File(root, "LOCAL.PROPERTIES").isFile)
            File(root, "Local.properties").writeText("sdk.dir=elsewhere")
            val m = trackLocalProperties(dir, root, "Local.properties").message("exempt_sdk_platforms")
            assertTracked(m)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun trackedUnicodeAliasOfLocalPropertiesIsRejected() {
        val dir = Files.createTempDirectory("denylist-alias").toFile()
        try {
            val root = writeBuild(dir, sdkProbes, withLibDenied = false)
            val alias = "local.propertie\u017f"
            assumeTrue("filesystem does not fold U+017F", File(root, alias).isFile)
            File(root, "local.properties").renameTo(File(root, "tmp.properties"))
            File(root, "tmp.properties").renameTo(File(root, alias))
            val m = trackLocalProperties(dir, root, alias).message("exempt_sdk_platforms")
            assertTracked(m)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun trackedSymlinkToLocalPropertiesUnderAnotherNameIsRejected() {
        assumeFalse(windows)
        val dir = Files.createTempDirectory("denylist-symlink").toFile()
        try {
            val root = writeBuild(dir, sdkProbes, withLibDenied = false)
            Files.createSymbolicLink(File(root, "alias.cfg").toPath(), File("local.properties").toPath())
            assertTracked(trackLocalProperties(dir, root, "alias.cfg").message("exempt_sdk_platforms"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun trackedHardLinkToLocalPropertiesUnderAnotherNameIsRejected() {
        assumeFalse(windows)
        val dir = Files.createTempDirectory("denylist-hardlink").toFile()
        try {
            val root = writeBuild(dir, sdkProbes, withLibDenied = false)
            Files.createLink(File(root, "alias.cfg").toPath(), File(root, "local.properties").toPath())
            assertTracked(trackLocalProperties(dir, root, "alias.cfg").message("exempt_sdk_platforms"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun trackedSeparateFileWithFoldedCharacterIsRejected() {
        val dir = Files.createTempDirectory("denylist-fold").toFile()
        try {
            val root = writeBuild(dir, sdkProbes, withLibDenied = false)
            listOf("local.propertie\u017f", "local.propert\u0131es").forEach { name ->
                assumeFalse("filesystem folds $name onto local.properties", File(root, name).isFile)
            }
            File(root, "local.propertie\u017f").writeText("sdk.dir=elsewhere")
            assertTracked(trackLocalProperties(dir, root, "local.propertie\u017f").message("exempt_sdk_platforms"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun trackedSymlinkLoopFailsClosedInsideARepository() {
        assumeFalse(windows)
        val dir = Files.createTempDirectory("denylist-loop").toFile()
        try {
            val root = writeBuild(dir, sdkProbes, withLibDenied = false)
            Files.createSymbolicLink(File(root, "loop").toPath(), java.nio.file.Paths.get("loop"))
            val m = trackLocalProperties(dir, root, "loop").message("exempt_sdk_platforms")
            assertTrue(m, m.contains("cannot tell whether local.properties is tracked by git (cannot compare loop)"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun trackedFileMissingFromTheWorkingTreeIsNoAlias() {
        val dir = Files.createTempDirectory("denylist-gone").toFile()
        try {
            val root = writeBuild(dir, sdkProbes, withLibDenied = false)
            File(root, "gone.txt").writeText("x")
            git(dir, root, "init", "-q")
            git(dir, root, "add", "-f", "gone.txt")
            check(File(root, "gone.txt").delete())
            val r = runGradle(dir, root)
            assertTrue(r.output, r.passed("exempt_sdk_platforms"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun gitEnvironmentIsScrubbed() {
        val m = gitEnvironmentRun.message("exempt_sdk_platforms")
        assertTracked(m)
    }

    @Test fun gitFailingInsideARepositoryIsAViolation() {
        assumeFalse(windows)
        val m = failingGitRun.message("exempt_sdk_platforms")
        assertTrue(m, m.contains("cannot tell whether local.properties is tracked by git (git exited with 2)"))
    }

    @Test fun gitTimeoutInsideARepositoryIsAViolation() {
        assumeFalse(windows)
        val m = hangingGitRun.message("exempt_sdk_platforms")
        assertTrue(m, m.contains("cannot tell whether local.properties is tracked by git (git timed out)"))
    }

    @Test fun ciValuesOtherThanFalseOrZeroCountAsCi() {
        assumeFalse(windows)
        listOf("yes", "1").forEach { v ->
            val on = noGitRun(mapOf("CI" to v))
            assertTrue("CI=$v\n${on.output}", on.message("exempt_sdk_platforms").contains("cannot tell whether local.properties is tracked by git"))
        }
        listOf("False", "0", "").forEach { v ->
            val r = noGitRun(mapOf("CI" to v))
            assertTrue("CI=$v\n${r.output}", r.passed("exempt_sdk_platforms"))
        }
    }

    @Test fun missingGitSkipsTheTrackedCheckWithAWarningUnlessCi() {
        assumeFalse(windows)
        val ok = noGitRun(emptyMap())
        assertTrue(ok.output, ok.passed("exempt_sdk_platforms"))
        assertTrue(ok.output, ok.output.contains("tracked-local.properties check skipped (git is not available)"))
        val ci = noGitRun(mapOf("CI" to "true"))
        assertTrue(ci.output, ci.message("exempt_sdk_platforms").contains("cannot tell whether local.properties is tracked by git (git is not available)"))
    }

    @Test fun platformsFolderWithoutParentIsRejected() {
        assumeFalse(windows)
        val m = platformsAtFilesystemRootRun.message("exempt_sdk_platforms")
        assertTrue(m, m.contains("has no parent directory"))
    }

    @Test fun flatDirectoryModulesFail() = assertDenied("flat_dir", "without a group")

    @Test fun artifactsThatAreNeitherModuleNorProjectFail() =
        assertDenied("files_dependency", "neither a module nor a project artifact")

    @Test fun denylistIsReadFromTheFile() {
        assertDenied("list_exact", "org.example:clean-lib")
        assertDenied("list_glob", "org.example:clean-lib")
        assertClean("list_other")
        assertDenied("list_upper_case_entry", "org.example:clean-lib")
    }

    @Test fun artifactRuleSparesASiblingArtifact() {
        assertClean("list_sibling")
        assertDenied("list_exact", "org.example:clean-lib")
    }

    @Test fun missingOrEmptyDenylistFailsClosed() {
        assertDenied("list_missing", "not found")
        assertDenied("list_empty", "no entries")
    }

    @Test fun malformedDenylistEntriesFail() {
        assertInvalidList("list_three_parts")
        assertInvalidList("list_inline_comment")
        assertInvalidList("list_group_wildcard")
        assertInvalidList("list_trailing_dot")
        assertInvalidList("list_leading_dot")
        assertInvalidList("list_double_dot")
        assertInvalidList("list_bom")
        assertInvalidList("list_non_ascii")
        assertInvalidList("list_kelvin_sign")
        assertInvalidList("list_embedded_space")
        assertInvalidList("list_artifact_wildcard_inside")
        assertInvalidList("list_empty_artifact")
    }

    @Test fun buildscriptClasspathOfProjectAndRootIsChecked() {
        assertDenied("buildscript_classpath", "buildscript :buildscript_classpath: classpath", "com.google.firebase:firebase-analytics")
        val r = rootBuildscriptRun
        assertTrue(r.output, r.failed("root_buildscript_user"))
        assertTrue(r.message("root_buildscript_user"), r.message("root_buildscript_user").contains("buildscript root: classpath"))
    }

    @Test fun settingsClasspathAndFlatDirRepositoriesAreChecked() {
        val classpath = settingsBuildscriptRun
        assertTrue(classpath.output, classpath.failed("settings_user"))
        assertTrue(classpath.message("settings_user"), classpath.message("settings_user").contains("buildscript settings: classpath"))
        assertTrue(classpath.message("settings_user"), classpath.message("settings_user").contains("com.google.firebase:firebase-analytics"))
        listOf("pluginManagement", "dependencyResolutionManagement").forEach { section ->
            val r = settingsFlatDirRuns.getValue(section)
            assertTrue(r.output, r.failed("flat_user"))
            assertTrue(r.message("flat_user"), r.message("flat_user").contains("settings $section: declares flatDir repository"))
        }
    }

    @Test fun missingSettingsRegistrationFailsClosed() {
        val r = noSettingsRun
        assertTrue(r.output, r.failed("no_settings_user"))
        assertTrue(r.message("no_settings_user"), r.message("no_settings_user").contains("dependencyDenylistSettings"))
    }

    @Test fun checkIsWiredIntoEveryBuildPath() {
        val wired = System.getProperty("denylist.wiring").orEmpty().split(",").toSet()
        assertEquals(setOf("assembleDebug", "assembleRelease", "lint", "testDebugUnitTest"), wired)
    }

    @Test fun realDenylistIsStrictlyFormattedAndNamesTheAdrGroups() {
        val lines = File(denylistFile).readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val strict = Regex("^[A-Za-z0-9_.-]+(:[A-Za-z0-9_.-]+\\*?)?$")
        lines.forEach { assertTrue(it, strict.matches(it)) }
        val entries = lines.map { it.lowercase() }
        listOf(
            "com.google.android.gms", "com.google.firebase", "com.google.gms", "io.appmetrica", "com.yandex.android:mobmetricalib*",
            "com.microsoft.clarity", "io.sentry", "com.bytedance.sdk", "net.hockeyapp.android",
            "com.umeng", "com.tencent.bugly", "cn.jiguang", "com.baidu.mobstat", "com.getui",
            "com.mapbox.mapboxsdk:mapbox-android-telemetry", "com.mapbox.common",
        ).forEach { assertTrue(it, it in entries) }
        assertEquals(entries.size, entries.toSet().size)
    }

    @Test fun checkTaskIsEnabledHasActionsAndReadsTheCanonicalList() {
        val state = System.getProperty("denylist.taskState").orEmpty().split(",", limit = 5).associate { it.substringBefore('=') to it.substringAfter('=') }
        assertEquals("task state: $state", "true", state["enabled"])
        assertEquals("task has an onlyIf: $state", "false", state["onlyIf"])
        assertTrue("task has no actions: $state", (state["actions"]?.toIntOrNull() ?: 0) > 0)
        assertEquals("task is not in the task graph (excluded with -x?): $state", "true", state["inGraph"])
        val canonical = File("..", "build-logic/dependency-denylist.txt").canonicalPath
        assertEquals(canonical, state["list"])
        assertEquals(canonical, File(denylistFile).canonicalPath)
    }

    companion object {
        private val denylistFile: String = System.getProperty("denylist.file").orEmpty()
        private val script: String = System.getProperty("denylist.script").orEmpty()

        /** A file inside the JDK home: never trusted, whatever property the nested build gets. */
        private val jdkFile: String = File(System.getProperty("java.home"), "release").path.replace('\\', '/')

        private const val DEFAULT = "\u0000default"
        private const val MISSING = "\u0000missing"

        /** [list] is the denylist text for this project: [DEFAULT] is the real file, [MISSING] a file that does not exist. */
        private class P(
            val name: String,
            val deps: String,
            val extra: String = "",
            val head: String = "",
            val list: String = DEFAULT,
        )

        private fun cleanWith(name: String, list: String) = P(name, """implementation("org.example:clean-lib:1.0")""", list = list)

        /** China-market and telemetry groups added to the real list (issue 285 item 5): group, an artifact in it. */
        private val newGroups = listOf(
            "com.umeng" to "umsdk", "com.tencent.bugly" to "crashreport", "cn.jiguang" to "jpush", "com.baidu.mobstat" to "mtj-sdk",
            "com.getui" to "push", "com.mapbox.mapboxsdk" to "mapbox-android-telemetry", "com.mapbox.common" to "common",
        )

        private val projects = listOf(
            P("clean_project", """implementation("org.example:clean-lib:1.0")"""),
            P("declared_firebase", """implementation("com.google.firebase:firebase-analytics:1.0")"""),
            P("declared_gms", """implementation("com.google.android.gms:play-services-base:1.0")"""),
            P("transitive_gms", """implementation("org.example:uses-gms:1.0")"""),
            P("deep_transitive", """implementation("org.example:deep-a:1.0")"""),
            P("via_project", """implementation(project(":libdenied"))"""),
            P("subgroup", """implementation("com.google.android.gms.ads:ads-lite:1.0")"""),
            P("mixed_case", """implementation("COM.Google.FireBase:Firebase-Core:1.0")"""),
            P("analytics_sdk", """implementation("com.appsflyer:af-android-sdk:1.0")"""),
            P("crash_reporting", """runtimeOnly("io.sentry:sentry-android:1.0")"""),
            P("advertising", """implementation("com.applovin:applovin-sdk:1.0")"""),
            P(
                "lookalike",
                """implementation("com.google.firebasefoo:thing:1.0")
                implementation("com.google.android.gmsfoo:thing:1.0")""",
            ),
            P(
                "custom_variant_runtime", "",
                """val debug by sourceSets.creating
                dependencies { "debugRuntimeOnly"("com.google.firebase:firebase-analytics:1.0") }""",
            ),
            P("test_scope", """testImplementation("com.google.firebase:firebase-analytics:1.0")"""),
            P("compile_only", """compileOnly("com.google.android.gms:play-services-base:1.0")"""),
            P("test_scope_transitive", """testImplementation("org.example:uses-gms:1.0")"""),
            P("compile_only_transitive", """compileOnly("org.example:uses-gms:1.0")"""),
            P("capability_only", """implementation("org.example:capable:1.0")"""),
            P("catalog_alias", "implementation(libs.fb)"),
            P(
                "constraint", """implementation("org.example:clean-lib:1.0")""",
                """dependencies { constraints { implementation("com.google.firebase:firebase-analytics:1.0") } }""",
            ),
            P(
                "platform_versioned",
                """implementation(platform("org.example:bom:1.0"))
                implementation("com.google.firebase:firebase-analytics")""",
            ),
            P("bom_dependencies", """implementation("org.example:bom-deps:1.0")"""),
            P(
                "platform_only_manages",
                """implementation(platform("org.example:bom:1.0"))
                implementation("org.example:clean-lib")""",
            ),
            P(
                "substituted_declared", """implementation("com.google.firebase:firebase-analytics:1.0")""",
                """configurations.all { resolutionStrategy.dependencySubstitution {
                    substitute(module("com.google.firebase:firebase-analytics")).using(module("org.example:clean-lib:1.0")) } }""",
            ),
            P(
                "substituted_transitive", """implementation("org.example:uses-gms:1.0")""",
                """configurations.all { resolutionStrategy.dependencySubstitution {
                    substitute(module("com.google.android.gms:play-services-base")).using(module("org.example:clean-lib:1.0")) } }""",
            ),
            P(
                "exclude_on_declared",
                """implementation("com.google.firebase:firebase-analytics:1.0") { exclude(group = "org.other"); exclude(module = "x") }""",
            ),
            P(
                "exclude_global_declared", """implementation("com.google.firebase:firebase-analytics:1.0")""",
                """configurations.all { exclude(group = "com.google.firebase") }""",
            ),
            P("non_transitive", """implementation("com.google.firebase:firebase-analytics:1.0") { isTransitive = false }"""),
            P(
                "exclude_transitive_remedy",
                """implementation("org.example:uses-gms:1.0") { exclude(group = "com.google.android.gms") }""",
            ),
            P("unresolved", """implementation("com.google.firebase:firebase-analytics:9.9.9")"""),
            P("files_dependency", """implementation(files("libs/local.jar"))"""),
            P("file_tree_dependency", """implementation(fileTree("libs"))"""),
            P("files_runtime_only", """runtimeOnly(files("libs/local.jar"))"""),
            P("desugaring_files", """"coreLibraryDesugaring"(files())""", """configurations.create("coreLibraryDesugaring")"""),
            P("lint_checks_files", """"lintChecks"(files())""", """configurations.create("lintChecks")"""),
            P(
                "custom_config_files", """"customTool"(files("libs/local.jar"))""",
                """configurations.create("customTool") { isCanBeResolved = true; isCanBeConsumed = false }""",
            ),
            P("exempt_android_apis", """"androidApis"(files("SDKDIR/platforms/android-1/android.jar"))""", """configurations.create("androidApis")"""),
            P("exempt_jdk_image", """"androidJdkImage"(files("SDKDIR/platforms/android-1/android.jar"))""", """configurations.create("androidJdkImage")"""),
            P("exempt_jdk_home", """"androidJdkImage"(files("$jdkFile"))""", """configurations.create("androidJdkImage")"""),
            P("exempt_sdk_platforms", """"androidApis"(files("SDKDIR/platforms/android-1/android.jar"))""", """configurations.create("androidApis")"""),
            P("exempt_sdk_extras", """"androidApis"(files("SDKDIR/extras/google/m2repository/play.jar"))""", """configurations.create("androidApis")"""),
            P("exempt_outside_sdk", """"androidApis"(files("libs/local.jar"))""", """configurations.create("androidApis")"""),
            P(
                "exempt_extended", """"androidApis"(files("SDKDIR/platforms/android-1/android.jar"))""",
                """configurations.create("androidApis")
                configurations.create("viaApis") { extendsFrom(configurations["androidApis"]) }""",
            ),
            P(
                "exempt_buildscript_classpath", "",
                head = """buildscript { dependencies { classpath(files("SDKDIR/platforms/android-1/android.jar")) } }""",
            ),
            P("project_flat_repo", "", """repositories { flatDir { dirs("../flat") } }"""),
            P(
                "project_file_repo", "",
                """repositories { maven { url = uri("file:///nonexistent/m2") }; ivy { url = uri("file:///nonexistent/ivy") } }""",
            ),
            P(
                "project_ivy_artifact_pattern_repo", "",
                """repositories { ivy { url = uri("https://example.invalid/ivy"); artifactPattern("file:///nonexistent/ivy/[artifact]-[revision].[ext]") } }""",
            ),
            P(
                "project_ivy_ivy_pattern_repo", "",
                """repositories { ivy { url = uri("https://example.invalid/ivy"); ivyPattern("/nonexistent/ivy/[module]-[revision].xml") } }""",
            ),
            P(
                "project_maven_artifact_url_repo", "",
                """repositories { maven { url = uri("https://example.invalid/m2"); artifactUrls("file:///nonexistent/m2") } }""",
            ),
            P(
                "project_remote_pattern_repos", "",
                """repositories {
                    ivy { url = uri("https://example.invalid/ivy"); artifactPattern("https://example.invalid/a/[artifact].[ext]"); ivyPattern("https://example.invalid/i/[module].xml") }
                    maven { url = uri("https://example.invalid/m2"); artifactUrls("https://example.invalid/more") }
                }""",
            ),
            P("buildscript_flat_repo", "", head = """buildscript { repositories { flatDir { dirs("../flat") } } }"""),
            P(
                "flat_dir", """implementation(":flatlib:1.0")""",
                """repositories { flatDir { dirs("../flat") } }""",
            ),
            P(
                "buildscript_classpath", "",
                head = """buildscript {
                    repositories { maven { url = uri("REPO") } }
                    dependencies { classpath("com.google.firebase:firebase-analytics:1.0") }
                }""",
            ),
            P("new_group_sibling", """implementation("com.mapbox.mapboxsdk:mapbox-android-core:1.0")"""),
            *newGroups.mapIndexed { i, (g, a) -> P("new_group_$i", """implementation("$g:$a:1.0")""") }.toTypedArray(),
            cleanWith("list_exact", "org.example:clean-lib"),
            cleanWith("list_glob", "org.example:clean-*"),
            cleanWith("list_other", "org.other"),
            cleanWith("list_upper_case_entry", "ORG.EXAMPLE:CLEAN-LIB"),
            P("list_sibling", """implementation("org.example:sibling-lib:1.0")""", list = "org.example:clean-lib"),
            cleanWith("list_missing", MISSING),
            cleanWith("list_empty", "# only a comment\n\n"),
            cleanWith("list_three_parts", "a:b:c"),
            cleanWith("list_inline_comment", "org.other#note"),
            cleanWith("list_group_wildcard", "org.ex*"),
            cleanWith("list_trailing_dot", "org.other."),
            cleanWith("list_leading_dot", ".org.other"),
            cleanWith("list_double_dot", "org..other"),
            cleanWith("list_bom", "﻿org.other"),
            cleanWith("list_non_ascii", "org.äther"),
            cleanWith("list_kelvin_sign", "org.Kochava"),
            cleanWith("list_embedded_space", "org.other :x"),
            cleanWith("list_artifact_wildcard_inside", "org.other:a*b"),
            cleanWith("list_empty_artifact", "org.other:"),
        )

        private lateinit var repo: File

        private fun jar(file: File) {
            ZipOutputStream(file.outputStream()).use { }
        }

        private fun pom(group: String, artifact: String, version: String = "1.0", body: String = "", packaging: String = "jar") {
            val dir = File(repo, "${group.replace('.', '/')}/$artifact/$version").also { it.mkdirs() }
            File(dir, "$artifact-$version.pom").writeText(
                """<project><modelVersion>4.0.0</modelVersion><groupId>$group</groupId><artifactId>$artifact</artifactId>
                <version>$version</version><packaging>$packaging</packaging>$body</project>""",
            )
            if (packaging == "jar") jar(File(dir, "$artifact-$version.jar"))
        }

        private fun dep(g: String, a: String, v: String = "1.0") =
            "<dependency><groupId>$g</groupId><artifactId>$a</artifactId><version>$v</version></dependency>"

        /** Gradle module metadata: an innocent-looking module that also provides a denied capability. */
        private fun writeCapableModule() {
            val dir = File(repo, "org/example/capable/1.0").also { it.mkdirs() }
            File(dir, "capable-1.0.pom").writeText(
                """<!-- do_not_remove: published-with-gradle-metadata -->
                <project><modelVersion>4.0.0</modelVersion><groupId>org.example</groupId><artifactId>capable</artifactId>
                <version>1.0</version></project>""",
            )
            val caps = """[{"group":"org.example","name":"capable","version":"1.0"},{"group":"com.google.firebase","name":"hidden","version":"1.0"}]"""
            fun variant(name: String, usage: String) =
                """{"name":"$name","attributes":{"org.gradle.category":"library","org.gradle.usage":"$usage"},"capabilities":$caps}"""
            File(dir, "capable-1.0.module").writeText(
                """{"formatVersion":"1.1","component":{"group":"org.example","module":"capable","version":"1.0"},
                "variants":[${variant("apiElements", "java-api")},${variant("runtimeElements", "java-runtime")}]}""",
            )
        }

        private fun writeRepo(dir: File) {
            repo = File(dir, "repo")
            pom("org.example", "clean-lib")
            pom("org.example", "sibling-lib")
            pom("com.mapbox.mapboxsdk", "mapbox-android-core")
            newGroups.forEach { (g, a) -> pom(g, a) }
            pom("com.google.android.gms", "play-services-base")
            pom("com.google.android.gms.ads", "ads-lite")
            pom("com.google.firebase", "firebase-analytics")
            pom("COM.Google.FireBase", "Firebase-Core")
            pom("com.appsflyer", "af-android-sdk")
            pom("io.sentry", "sentry-android")
            pom("com.applovin", "applovin-sdk")
            pom("com.google.firebasefoo", "thing")
            pom("com.google.android.gmsfoo", "thing")
            pom("org.example", "uses-gms", body = "<dependencies>${dep("com.google.android.gms", "play-services-base")}</dependencies>")
            writeCapableModule()
            pom("org.example", "deep-b", body = "<dependencies>${dep("COM.Google.FireBase", "Firebase-Core")}</dependencies>")
            pom("org.example", "deep-a", body = "<dependencies>${dep("org.example", "deep-b")}</dependencies>")
            pom(
                "org.example", "bom", packaging = "pom",
                body = "<dependencyManagement><dependencies>${dep("com.google.firebase", "firebase-analytics")}" +
                    "${dep("org.example", "clean-lib")}</dependencies></dependencyManagement>",
            )
            pom("org.example", "bom-deps", packaging = "pom", body = "<dependencies>${dep("com.google.firebase", "firebase-analytics")}</dependencies>")
        }

        private fun path(f: File) = f.path.replace('\\', '/')

        private fun writeBuild(
            dir: File,
            chosen: List<P>,
            rootScript: String = "",
            withLibDenied: Boolean = true,
            settingsHead: String = "",
            settingsExtra: String = "",
            registerSettings: Boolean = true,
            localProperties: String? = "sdk.dir=SDKDIR",
        ): File {
            val root = File(dir, "build").also { it.mkdirs() }
            writeRepo(dir)
            // Fake SDK: platforms/ is the only trusted folder, extras/ stands for Play services and the Google Repository.
            listOf("platforms/android-1/android.jar", "extras/google/m2repository/play.jar").forEach {
                File(dir, "sdk/$it").also { f -> f.parentFile.mkdirs() }.let(::jar)
            }
            val sdkDir = path(File(dir, "sdk"))
            localProperties?.let { File(root, "local.properties").writeText(it.replace("SDKDIR", sdkDir)) }
            File(dir, "flat").mkdirs()
            File(root, "flat").mkdirs()
            File(root, "flat/flatlib-1.0.jar").also { jar(it) }
            val lists = File(dir, "lists").also { it.mkdirs() }
            File(root, "settings.gradle.kts").writeText(
                """
                ${settingsHead.replace("REPO", path(repo))}
                ${if (registerSettings) "gradle.extra[\"dependencyDenylistSettings\"] = settings" else ""}
                rootProject.name = "fx"
                ${settingsExtra.replace("REPO", path(repo))}
                dependencyResolutionManagement {
                    repositories { maven { url = uri("${repo.toURI()}"); metadataSources { mavenPom(); gradleMetadata() } } }
                    versionCatalogs { create("libs") { library("fb", "com.google.firebase", "firebase-analytics").version("1.0") } }
                }
                ${if (withLibDenied) "include(\":libdenied\")" else ""}
                include(${chosen.joinToString { "\":${it.name}\"" }})
                """.trimIndent(),
            )
            File(root, "build.gradle.kts").writeText(rootScript.replace("REPO", path(repo)))
            if (withLibDenied) {
                File(root, "libdenied").mkdirs()
                File(root, "libdenied/build.gradle.kts").writeText(
                    """
                    plugins { `java-library` }
                    dependencies { api("com.google.android.gms:play-services-base:1.0") }
                    """.trimIndent(),
                )
            }
            chosen.forEach { p ->
                val list = when (p.list) {
                    DEFAULT -> File(denylistFile)
                    MISSING -> File(lists, "${p.name}-does-not-exist.txt")
                    else -> File(lists, "${p.name}.txt").also { it.writeText(p.list, Charsets.UTF_8) }
                }
                File(root, p.name).mkdirs()
                File(root, "${p.name}/build.gradle.kts").writeText(
                    """
                    ${p.head.replace("REPO", path(repo)).replace("SDKDIR", sdkDir)}
                    plugins { `java-library` }
                    extra["dependencyDenylistFile"] = file("${path(list)}")
                    apply(from = file("${path(File(script))}"))
                    ${p.extra.replace("SDKDIR", sdkDir)}
                    dependencies {
                        ${p.deps.replace("SDKDIR", sdkDir)}
                    }
                    """.trimIndent(),
                )
            }
            return root
        }

        private fun gradleHome(): File {
            val home = System.getProperty("denylist.gradleHome")
            check(!home.isNullOrBlank()) { "Gradle distribution directory is unknown (gradle.gradleHomeDir is null); the nested builds cannot start" }
            return File(home)
        }

        private fun runGradle(scratch: File, root: File, env: Map<String, String> = emptyMap(), gitTimeoutSeconds: Int? = null): Run {
            val windows = System.getProperty("os.name").lowercase().startsWith("windows")
            val launcher = File(gradleHome(), if (windows) "bin/gradle.bat" else "bin/gradle")
            check(launcher.isFile) { "Gradle launcher not found: $launcher" }
            val tmp = File(System.getProperty("denylist.tmpDir").orEmpty().ifBlank { scratch.path }).also { it.mkdirs() }
            val pb = ProcessBuilder(
                launcher.path, "--no-daemon", "--offline", "--console=plain", "--continue",
                // The removed JDK-trust switch must stay inert: exempt_jdk_home fails although it is set.
                "-Ddenylist.trustJavaHome=true", *listOfNotNull(gitTimeoutSeconds?.let { "-Ddenylist.gitTimeoutSeconds=$it" }).toTypedArray(),
                "--gradle-user-home", File(tmp, "gradle-user-home").path,
                "-p", root.path, "checkDependencyDenylist",
            ).redirectErrorStream(true)
            // Minimal environment: nothing from the developer's or CI's shell leaks into the nested build.
            pb.environment().clear()
            pb.environment()["JAVA_HOME"] = System.getProperty("java.home")
            pb.environment().putAll(env)
            // Gradle on Windows needs these; TEMP/TMP point at the scratch folder so nothing lands in the user's profile temp.
            listOf("PATH", "SystemRoot", "USERPROFILE").forEach { n -> System.getenv(n)?.let { pb.environment().putIfAbsent(n, it) } }
            pb.environment()["TEMP"] = tmp.path
            pb.environment()["TMP"] = tmp.path
            val log = File(scratch, "nested.log")
            pb.redirectOutput(log)
            val p = pb.start()
            var timeout: IllegalStateException? = null
            try {
                if (!p.waitFor(10, TimeUnit.MINUTES)) timeout = IllegalStateException("nested Gradle timed out:\n${log.readText()}")
            } finally {
                try {
                    killDescendants(p)
                } catch (e: Exception) {
                    // A cleanup failure must not hide the timeout.
                    if (timeout == null) throw e
                    timeout.addSuppressed(e)
                } finally {
                    p.destroyForcibly()
                }
            }
            timeout?.let { throw it }
            return Run(log.readText())
        }

        /** Gradle starts a launcher and a JVM; destroying only the launcher would leave the build running. Reflection: the unit-test classpath has no Java 9 API. */
        private fun killDescendants(p: Process) {
            val handleClass = Class.forName("java.lang.ProcessHandle")
            val handle = Process::class.java.getMethod("toHandle").invoke(p)
            val all = handleClass.getMethod("descendants").invoke(handle) as java.util.stream.Stream<*>
            all.forEach { handleClass.getMethod("destroyForcibly").invoke(it) }
        }

        private fun nested(prefix: String, build: (File) -> File): Run {
            val dir = Files.createTempDirectory(prefix).toFile()
            try {
                return runGradle(dir, build(dir))
            } finally {
                dir.deleteRecursively()
            }
        }

        private fun settingsRun(prefix: String, user: String, head: String = "", extra: String = "", register: Boolean = true) =
            nested(prefix) {
                writeBuild(
                    it, listOf(P(user, """implementation("org.example:clean-lib:1.0")""")),
                    withLibDenied = false, settingsHead = head, settingsExtra = extra, registerSettings = register,
                )
            }

        val settingsBuildscriptRun: Run by lazy {
            settingsRun(
                "denylist-settings", "settings_user",
                head = """buildscript {
                    repositories { maven { url = uri("REPO") } }
                    dependencies { classpath("com.google.firebase:firebase-analytics:1.0") }
                }""",
            )
        }

        val settingsFlatDirRuns: Map<String, Run> by lazy {
            mapOf(
                "pluginManagement" to settingsRun(
                    "denylist-flat-pm", "flat_user",
                    head = """pluginManagement { repositories { flatDir { dirs("flat") } } }""",
                ),
                "dependencyResolutionManagement" to settingsRun(
                    "denylist-flat-drm", "flat_user",
                    extra = """dependencyResolutionManagement { repositories { flatDir { dirs("flat") } } }""",
                ),
            )
        }

        val settingsBuildscriptFlatDirRun: Run by lazy {
            settingsRun("denylist-settings-flat", "settings_flat_user", head = """buildscript { repositories { flatDir { dirs("flat") } } }""")
        }

        val rootRepositoriesRun: Run by lazy {
            nested("denylist-root-repos") {
                writeBuild(
                    it, listOf(P("root_repo_user", """implementation("org.example:clean-lib:1.0")""")),
                    rootScript = """buildscript { repositories { flatDir { dirs("flat") }; maven { url = uri("file:///nonexistent/m2") } } }""",
                    withLibDenied = false,
                )
            }
        }

        private val sdkProbes = listOf(
            P("exempt_sdk_platforms", """"androidApis"(files("SDKDIR/platforms/android-1/android.jar"))""", """configurations.create("androidApis")"""),
            P("exempt_sdk_extras", """"androidApis"(files("SDKDIR/extras/google/m2repository/play.jar"))""", """configurations.create("androidApis")"""),
        )

        private fun sdkRun(prefix: String, localProperties: String?, prepare: (File, File) -> Unit = { _, _ -> }, env: (File) -> Map<String, String>): Run {
            val dir = Files.createTempDirectory(prefix).toFile()
            try {
                val root = writeBuild(dir, sdkProbes, withLibDenied = false, localProperties = localProperties)
                prepare(dir, root)
                return runGradle(dir, root, env(File(dir, "sdk")))
            } finally {
                // deleteRecursively follows a directory symlink: remove the platforms link first (it may point at dir or at /).
                File(dir, "sdk/platforms").toPath().let { if (Files.isSymbolicLink(it)) Files.delete(it) }
                dir.deleteRecursively()
            }
        }

        /** sdk.dir written relative to the root project; the nested build starts in another working directory. */
        val sdkRelativeRun: Run by lazy { sdkRun("denylist-sdk-rel", "sdk.dir=../sdk") { emptyMap() } }
        val sdkAndroidHomeRun: Run by lazy { sdkRun("denylist-sdk-home", null) { mapOf("ANDROID_HOME" to path(it)) } }
        val sdkAndroidSdkRootRun: Run by lazy { sdkRun("denylist-sdk-root", null) { mapOf("ANDROID_SDK_ROOT" to path(it)) } }

        val windows = System.getProperty("os.name").lowercase().startsWith("windows")

        private fun git(dir: File, root: File, vararg args: String) {
            val pb = ProcessBuilder(listOf("git", "-c", "core.hooksPath=/dev/null") + args).directory(root).redirectErrorStream(true)
            pb.environment().clear()
            System.getenv("PATH")?.let { pb.environment()["PATH"] = it }
            pb.environment()["HOME"] = dir.path
            val log = File(dir, "git.log")
            pb.redirectOutput(log)
            val g = pb.start()
            if (!g.waitFor(60, TimeUnit.SECONDS)) {
                g.destroyForcibly()
                error("git ${args.joinToString(" ")} timed out")
            }
            check(g.exitValue() == 0) { "git ${args.joinToString(" ")} failed: ${log.readText()}" }
        }

        private fun trackLocalProperties(dir: File, root: File, name: String): Run {
            git(dir, root, "init", "-q")
            git(dir, root, "add", "-f", name)
            return runGradle(dir, root)
        }

        /** PATH made of links to every tool on the current PATH except git; [fakeGit] is the body of a replacement git script. */
        private fun noGitRun(env: Map<String, String>, fakeGit: String? = null, gitTimeoutSeconds: Int? = null, beforeRun: (File, File) -> Unit = { _, _ -> }): Run {
            val dir = Files.createTempDirectory("denylist-nogit").toFile()
            try {
                // The no-git warning is only reachable outside a checkout; a temp folder inside one would test something else.
                assertFalse("temp dir $dir is inside a git checkout", generateSequence(dir.canonicalFile) { it.parentFile }.any { File(it, ".git").exists() })
                val root = writeBuild(dir, sdkProbes, withLibDenied = false)
                beforeRun(dir, root)
                val bin = File(dir, "bin").also { it.mkdirs() }
                System.getenv("PATH").orEmpty().split(File.pathSeparator).filter { it.isNotEmpty() }.forEach { d ->
                    File(d).listFiles()?.filter { it.name != "git" && it.canExecute() && !it.isDirectory }?.forEach {
                        try { Files.createSymbolicLink(File(bin, it.name).toPath(), it.toPath()) } catch (e: java.io.IOException) { /* first entry on PATH wins */ }
                    }
                }
                fakeGit?.let { File(bin, "git").apply { writeText("#!/bin/sh\n$it\n"); setExecutable(true) } }
                return runGradle(dir, root, env + ("PATH" to bin.path), gitTimeoutSeconds)
            } finally {
                dir.deleteRecursively()
            }
        }

        /** Real git makes the fixture a repository; the nested build then sees only the fake git. */
        private fun fakeGitInRepository(script: String, gitTimeoutSeconds: Int? = null) = noGitRun(emptyMap(), script, gitTimeoutSeconds) { dir, root -> git(dir, root, "init", "-q") }

        val failingGitRun: Run by lazy { fakeGitInRepository("exit 2") }
        val hangingGitRun: Run by lazy { fakeGitInRepository("exec sleep 300", gitTimeoutSeconds = 2) }

        val gitEnvironmentRun: Run by lazy {
            val dir = Files.createTempDirectory("denylist-gitenv").toFile()
            try {
                val root = writeBuild(dir, sdkProbes, withLibDenied = false)
                git(dir, root, "init", "-q")
                git(dir, root, "add", "-f", "local.properties")
                // Neither an empty index nor another repository makes git fail, but each changes what ls-files lists; the script's git must read the real one.
                val decoy = File(dir, "decoy").also { it.mkdirs() }
                git(dir, decoy, "init", "-q")
                runGradle(dir, root, mapOf("GIT_INDEX_FILE" to File(dir, "empty-index").path, "GIT_DIR" to File(decoy, ".git").path))
            } finally {
                dir.deleteRecursively()
            }
        }

        val platformsSymlinkIntoProjectRun: Run by lazy {
            sdkRun("denylist-sdk-link-in", "sdk.dir=../sdk", prepare = { dir, root ->
                File(root, "inner").mkdirs()
                File(dir, "sdk/platforms").deleteRecursively()
                Files.createSymbolicLink(File(dir, "sdk/platforms").toPath(), File(root, "inner").toPath())
            }) { emptyMap() }
        }
        val projectUnderPlatformsRun: Run by lazy {
            sdkRun("denylist-sdk-link-out", "sdk.dir=../sdk", prepare = { dir, _ ->
                File(dir, "sdk/platforms").deleteRecursively()
                Files.createSymbolicLink(File(dir, "sdk/platforms").toPath(), dir.toPath())
            }) { emptyMap() }
        }
        val platformsAtFilesystemRootRun: Run by lazy {
            sdkRun("denylist-platforms-fsroot", "sdk.dir=../sdk", prepare = { dir, _ ->
                File(dir, "sdk/platforms").deleteRecursively()
                // Only a link to a filesystem root has no parent; sdkRun unlinks it before cleanup, so nothing under / is ever walked.
                Files.createSymbolicLink(File(dir, "sdk/platforms").toPath(), File.listRoots().first().toPath())
            }) { emptyMap() }
        }
        val androidDirRun: Run by lazy { sdkRun("denylist-android-dir", "sdk.dir=SDKDIR\nandroid.dir=elsewhere") { emptyMap() } }
        val sdkAtFilesystemRootRun: Run by lazy { sdkRun("denylist-sdk-fsroot", "sdk.dir=${path(File.listRoots().first())}") { emptyMap() } }
        val sdkInsideProjectRun: Run by lazy { sdkRun("denylist-sdk-inside", "sdk.dir=.") { emptyMap() } }
        val trackedLocalPropertiesRun: Run by lazy {
            val dir = Files.createTempDirectory("denylist-tracked").toFile()
            try {
                trackLocalProperties(dir, writeBuild(dir, sdkProbes, withLibDenied = false), "local.properties")
            } finally {
                dir.deleteRecursively()
            }
        }

        val noSettingsRun: Run by lazy { settingsRun("denylist-nosettings", "no_settings_user", register = false) }

        val sharedRun: Run by lazy { nested("denylist-main") { writeBuild(it, projects) } }

        /** A denied artifact on the root project's buildscript classpath, seen from an unrelated sub-project. */
        val rootBuildscriptRun: Run by lazy {
            nested("denylist-root") {
                writeBuild(
                    it, listOf(P("root_buildscript_user", """implementation("org.example:clean-lib:1.0")""")),
                    rootScript = """buildscript {
                        repositories { maven { url = uri("REPO") } }
                        dependencies { classpath("com.google.firebase:firebase-analytics:1.0") }
                    }""",
                    withLibDenied = false,
                )
            }
        }
    }
}
