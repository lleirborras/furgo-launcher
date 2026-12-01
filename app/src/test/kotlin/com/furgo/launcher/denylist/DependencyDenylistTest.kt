package com.furgo.launcher.denylist

import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
        val r = mainRun
        assertTrue("$name must fail.\n${r.output}", r.failed(name))
        coords.forEach { assertTrue("$name message lacks $it:\n${r.message(name)}", r.message(name).contains(it)) }
    }

    private fun assertClean(name: String) {
        assertTrue("$name must pass.\n${mainRun.output}", mainRun.passed(name))
    }

    private val mainRun get() = sharedRun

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

    @Test fun denylistIsReadFromTheFileOnly() {
        val before = custom("""org.example:clean-lib""", "clean_project")
        assertTrue(before.output, before.failed("clean_project"))
        assertTrue(before.message("clean_project"), before.message("clean_project").contains("org.example:clean-lib"))
        val glob = custom("""org.example:clean-*""", "clean_project")
        assertTrue(glob.output, glob.failed("clean_project"))
        val other = custom("""org.other""", "clean_project")
        assertTrue(other.output, other.passed("clean_project"))
    }

    @Test fun missingEmptyOrMalformedDenylistFailsClosed() {
        custom(null, "clean_project").let { assertTrue(it.output, it.message("clean_project").contains("not found")) }
        custom("# only a comment\n", "clean_project").let { assertTrue(it.output, it.message("clean_project").contains("no entries")) }
        custom("a:b:c\n", "clean_project").let { assertTrue(it.output, it.message("clean_project").contains("Invalid denylist entry")) }
    }

    @Test fun realDenylistNamesTheAdrGroups() {
        val entries = File(Companion.denylistFile).readLines().map { it.trim().lowercase() }
        listOf("com.google.android.gms", "com.google.firebase").forEach { assertTrue(it, it in entries) }
        assertFalse(entries.isEmpty())
    }

    private fun custom(list: String?, project: String): Run {
        val dir = Files.createTempDirectory("denylist-custom").toFile()
        try {
            val file = File(dir, "denylist.txt")
            if (list != null) file.writeText(list)
            return Companion.runGradle(dir, Companion.writeProjects(dir, only = listOf(project)), file.path)
        } finally {
            dir.deleteRecursively()
        }
    }

    companion object {
        private val denylistFile: String = requireNotNull(System.getProperty("denylist.file")) { "denylist.file not set" }
        private val script: String = requireNotNull(System.getProperty("denylist.script")) { "denylist.script not set" }
        private val gradleHome: String = requireNotNull(System.getProperty("denylist.gradleHome")) { "denylist.gradleHome not set" }

        private class P(val name: String, val deps: String, val extra: String = "")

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
            P("lookalike", """implementation("com.google.firebasefoo:thing:1.0")
                implementation("com.google.android.gmsfoo:thing:1.0")"""),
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
            P("platform_versioned", """implementation(platform("org.example:bom:1.0"))
                implementation("com.google.firebase:firebase-analytics")"""),
            P("bom_dependencies", """implementation("org.example:bom-deps:1.0")"""),
            P("platform_only_manages", """implementation(platform("org.example:bom:1.0"))
                implementation("org.example:clean-lib")"""),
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
        )

        private fun pom(group: String, artifact: String, version: String = "1.0", body: String = "", packaging: String = "jar") {
            val dir = File(repo, "${group.replace('.', '/')}/$artifact/$version").also { it.mkdirs() }
            File(dir, "$artifact-$version.pom").writeText(
                """<project><modelVersion>4.0.0</modelVersion><groupId>$group</groupId><artifactId>$artifact</artifactId>
                <version>$version</version><packaging>$packaging</packaging>$body</project>""",
            )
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

        private lateinit var repo: File
        private lateinit var mainDir: File

        private fun writeRepo(dir: File) {
            repo = File(dir, "repo")
            pom("org.example", "clean-lib")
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

        fun writeProjects(dir: File, only: List<String>? = null): File {
            val root = File(dir, "build").also { it.mkdirs() }
            writeRepo(dir)
            val chosen = projects.filter { only == null || it.name in only }
            File(root, "settings.gradle.kts").writeText(
                """
                rootProject.name = "fx"
                dependencyResolutionManagement {
                    repositories { maven { url = uri("${repo.toURI()}"); metadataSources { mavenPom(); gradleMetadata() } } }
                    versionCatalogs { create("libs") { library("fb", "com.google.firebase", "firebase-analytics").version("1.0") } }
                }
                include(":libdenied", ${chosen.joinToString { "\":${it.name}\"" }})
                """.trimIndent(),
            )
            File(root, "build.gradle.kts").writeText("")
            File(root, "libdenied").mkdirs()
            File(root, "libdenied/build.gradle.kts").writeText(
                """
                plugins { `java-library` }
                dependencies { api("com.google.android.gms:play-services-base:1.0") }
                """.trimIndent(),
            )
            chosen.forEach { p ->
                File(root, p.name).mkdirs()
                File(root, "${p.name}/build.gradle.kts").writeText(
                    """
                    plugins { `java-library` }
                    extra["dependencyDenylistFile"] = file(property("denylist.file") as String)
                    apply(from = file(property("denylist.script") as String))
                    ${p.extra}
                    dependencies {
                        ${p.deps}
                    }
                    """.trimIndent(),
                )
            }
            return root
        }

        fun runGradle(scratch: File, root: File, denylist: String): Run {
            val pb = ProcessBuilder(
                "$gradleHome/bin/gradle", "--no-daemon", "--offline", "--console=plain", "--continue",
                "-p", root.path, "-Pdenylist.file=$denylist", "-Pdenylist.script=$script", "checkDependencyDenylist",
            ).redirectErrorStream(true)
            pb.environment()["JAVA_HOME"] = System.getProperty("java.home")
            pb.environment().remove("GRADLE_OPTS")
            val log = File(scratch, "nested.log")
            pb.redirectOutput(log)
            val p = pb.start()
            if (!p.waitFor(10, TimeUnit.MINUTES)) {
                p.destroyForcibly()
                error("nested Gradle timed out:\n${log.readText()}")
            }
            return Run(log.readText())
        }

        val sharedRun: Run by lazy {
            val dir = Files.createTempDirectory("denylist-main").toFile()
            try {
                runGradle(dir, writeProjects(dir), denylistFile)
            } finally {
                dir.deleteRecursively()
            }
        }
    }
}
