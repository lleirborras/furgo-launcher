package com.furgo.launcher.harness

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Runs only through `:app:checkReleaseHarnessFree` (testDebugUnitTest excludes it so that a unit-test run does not build release).
 * Gradle passes, per release-like variant (every build type except debug): the built APK directory, the merged manifest,
 * the resolved runtime classpath, the application id and the minify state; and once: the rule file, the namespace and the task wiring.
 * Covers REQ-ENG-014.
 */
class ReleaseHarnessFreeTest {
    private fun prop(name: String): String = System.getProperty(name) ?: throw AssertionError("system property $name is not set; run :app:checkReleaseHarnessFree")

    private val variants: List<String> by lazy { prop("harness.variants").split(',').filter { it.isNotEmpty() } }
    private val rules by lazy { RuleSet.fromProperty().withAidlOuters(AidlSources.outers(File(prop("harness.moduleDir"), "src"))) }
    private val sideOutputs = setOf("output-metadata.json", "baselineProfiles")

    @Test fun atLeastOneReleaseLikeVariantIsChecked() {
        assertTrue("no release-like variant reported by Gradle", variants.isNotEmpty())
        assertTrue("debug must not be listed: $variants", "debug" !in variants)
    }

    @Test fun builtReleaseApksContainNoHarness() {
        val failures = ArrayList<Finding>()
        val namespace = prop("harness.namespace")
        val src = File(prop("harness.moduleDir"), "src")

        val sources = SourceSetManifests.debugOnlyComponents(src, namespace)
        assertTrue("main source-set manifest was not read (read ${sources.setsRead})", "main" in sources.setsRead)
        val resources = SourceResources.scan(src, rules)
        assertTrue("no first-party resource or asset file was scanned", resources.filesScanned >= 1)
        failures += resources.findings
        // A source package outside com.furgo. would escape the runtime-package exemption of the name rule.
        val packages = SourcePackages.scan(src)
        assertTrue("no first-party source file was scanned", packages.filesScanned >= 1)
        failures += packages.findings

        for (v in variants) {
            val applicationId = prop("harness.variant.$v.applicationId")
            val apkDir = File(prop("harness.variant.$v.apkDir"))
            assertTrue("APK directory of $v is missing: $apkDir", apkDir.isDirectory)
            val files = apkDir.listFiles().orEmpty()
            val apks = files.filter { it.name.endsWith(".apk") }
            assertTrue("no APK for variant $v in $apkDir (found ${files.map { it.name }})", apks.isNotEmpty())
            val unknown = files.filter { !it.name.endsWith(".apk") && it.name !in sideOutputs }
            assertTrue("unexpected files next to the APK of $v: ${unknown.map { it.name }}", unknown.isEmpty())

            val merged = File(prop("harness.variant.$v.manifest"))
            assertTrue("merged manifest of $v is missing: $merged", merged.isFile)
            val mergedInfo = ManifestXml.read(merged.readBytes(), merged.path)
            assertEquals("merged manifest package of $v", applicationId, mergedInfo.pkg)
            failures += ManifestRules.check("$v merged manifest", mergedInfo, sources.debugOnly, rules)

            val minified = prop("harness.variant.$v.minified")
            assertTrue("minified must be true or false, was '$minified'", minified == "true" || minified == "false")
            for (apk in apks) {
                val scan = ReleaseApkScanner.scan(apk, sources.debugOnly, rules)
                assertTrue("${apk.name}: no dex file was scanned", scan.dexFiles >= 1)
                // With R8 the dex has renamed classes; the first-party count then comes from the mapping file below.
                assertTrue("${apk.name}: no first-party class was scanned", scan.firstPartyClasses >= 1 || minified == "true")
                assertTrue("${apk.name}: no resource name was scanned", scan.resourceNames >= 1)
                assertEquals("${apk.name}: packaged manifest package", applicationId, scan.manifest.pkg)
                assertEquals(
                    "${apk.name}: packaged manifest and merged manifest declare different components",
                    mergedInfo.components.toSet(), scan.manifest.components.toSet(),
                )
                failures += scan.findings
            }

            // R8 renames and inlines classes, which blinds the class-name rules. With minify on, the original names from the mapping file are checked;
            // without a mapping file the check fails.
            if (minified == "true") {
                val mapping = prop("harness.variant.$v.mapping")
                assertTrue("variant $v is minified but has no R8 mapping file: the name rules cannot see original class names", mapping.isNotEmpty() && File(mapping).isFile)
                val originals = MappingFile.originalClasses(File(mapping).readText())
                assertTrue("mapping file of $v lists no first-party class", originals.any { it.startsWith(FIRST_PARTY_PREFIX) })
                originals.forEach { c -> rules.classProblem(c)?.let { failures += Finding("$v mapping", "original class $c $it") } }
            }

            // The module's own compile output: a first-party class outside com/furgo/ would escape the runtime-package exemption.
            val compiled = prop("coreguard.variant.$v.classes").split(File.pathSeparator).filter { it.isNotEmpty() }.map { File(it) }
            val own = CompiledClasses.scan(compiled)
            assertTrue("no compiled first-party class was found for $v in $compiled", own.classes >= 1)
            failures += own.findings

            val facts = ClasspathFacts.decode(File(prop("harness.variant.$v.classpath")).readText())
            val vacuous = ClasspathFacts.nonVacuity(facts)
            assertTrue("runtime classpath of $v looks empty: $vacuous", vacuous.isEmpty())
            failures += ClasspathFacts.check("$v runtime classpath", facts, rules)
        }
        assertTrue("harness code reaches a release build:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
