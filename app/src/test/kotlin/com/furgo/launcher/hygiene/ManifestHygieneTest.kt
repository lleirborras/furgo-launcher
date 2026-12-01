package com.furgo.launcher.hygiene

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-SYS-030; ADR-0003 points 2a and 4. */
class ManifestHygieneTest {
    private val moduleDir = File(checkNotNull(System.getProperty("hygiene.moduleDir")))
    private val srcDir = File(moduleDir, "src")
    private val fixtures = File(moduleDir, "src/test/resources/hygiene")

    private fun fixture(name: String, release: Boolean = false): List<Violation> {
        val dir = File(fixtures, name)
        assertTrue("missing fixture $name", File(dir, "AndroidManifest.xml").isFile)
        return ManifestHygieneChecker(
            listOf(File(dir, "res/xml"), File(fixtures, "clean/res/xml")),
            File(dir, "src"),
        ).check(File(dir, "AndroidManifest.xml"), release)
    }

    private fun assertFails(name: String, rule: Rule, release: Boolean = false) {
        val rules = fixture(name, release).map { it.rule }.toSet()
        assertEquals("fixture $name", setOf(rule), rules)
    }

    @Test
    fun cleanFixturePasses() = assertEquals(emptyList<Violation>(), fixture("clean"))

    @Test
    fun recordAudioFails() = assertFails("record_audio", Rule.RECORD_AUDIO)

    @Test
    fun systemAlertWindowFails() = assertFails("system_alert_window", Rule.SYSTEM_ALERT_WINDOW)

    @Test
    fun receiveBootCompletedFails() = assertFails("receive_boot_completed", Rule.RECEIVE_BOOT_COMPLETED)

    @Test
    fun foregroundServiceFails() = assertFails("foreground_service", Rule.FOREGROUND_SERVICE)

    @Test
    fun foregroundServiceTypeFails() = assertFails("foreground_service_type", Rule.FOREGROUND_SERVICE)

    @Test
    fun allowBackupTrueFails() = assertFails("allow_backup_true", Rule.ALLOW_BACKUP)

    @Test
    fun allowBackupMissingFails() = assertFails("allow_backup_missing", Rule.ALLOW_BACKUP)

    @Test
    fun cleartextInManifestFails() = assertFails("cleartext_manifest", Rule.CLEARTEXT_MANIFEST)

    @Test
    fun cleartextInConfigFails() = assertFails("cleartext_config", Rule.CLEARTEXT_CONFIG)

    @Test
    fun userCaInBaseConfigFails() = assertFails("user_ca_base", Rule.USER_CA_OUTSIDE_DEBUG)

    @Test
    fun missingNetworkConfigFileFails() = assertFails("network_config_missing", Rule.NETWORK_CONFIG_MISSING)

    @Test
    fun missingExtractionRulesFileFails() = assertFails("extraction_file_missing", Rule.BACKUP_FILE_MISSING)

    @Test
    fun missingFullBackupFileFails() = assertFails("full_backup_file_missing", Rule.BACKUP_FILE_MISSING)

    @Test
    fun extractionWithoutCloudBackupFails() = assertFails("extraction_no_cloud", Rule.EXTRACTION_SECTION_MISSING)

    @Test
    fun extractionWithoutDeviceTransferFails() =
        assertFails("extraction_no_transfer", Rule.EXTRACTION_SECTION_MISSING)

    @Test
    fun extractionWithIncludeFails() = assertFails("extraction_include", Rule.EXTRACTION_INCLUDE)

    @Test
    fun extractionMissingDomainFails() = assertFails("extraction_missing_domain", Rule.EXTRACTION_EXCLUDE_MISSING)

    @Test
    fun fullBackupWithIncludeFails() = assertFails("full_backup_include", Rule.FULL_BACKUP_INCLUDE)

    @Test
    fun fullBackupMissingDomainFails() =
        assertFails("full_backup_missing_domain", Rule.FULL_BACKUP_EXCLUDE_MISSING)

    @Test
    fun debuggableReleaseFails() = assertFails("debuggable_release", Rule.DEBUGGABLE_RELEASE, release = true)

    @Test
    fun debuggableIsIgnoredForDebugVariant() =
        assertEquals(emptyList<Violation>(), fixture("debuggable_release", release = false))

    @Test
    fun everyRuleHasAFailingFixture() {
        val covered = fixtures.listFiles { f ->
            f.isDirectory && f.name != "clean" && File(f, "AndroidManifest.xml").isFile
        }!!.flatMap { fixture(it.name, release = true).map { v -> v.rule } }.toSet()
        // RESOURCE_UNRESOLVED needs aapt2 dump text, so brokenAliasIsUnresolved covers it.
        assertEquals(Rule.entries.toSet() - Rule.RESOURCE_UNRESOLVED, covered)
    }

    @Test
    fun includeAtRootOfExtractionRulesFails() {
        val rules = fixture("extraction_include_root").map { it.rule }.toSet()
        assertEquals(setOf(Rule.EXTRACTION_INCLUDE, Rule.EXTRACTION_SECTION_UNKNOWN), rules)
    }

    @Test
    fun duplicateExtractionSectionFails() =
        assertFails("extraction_duplicate_cloud", Rule.EXTRACTION_SECTION_DUPLICATE)

    @Test
    fun releaseSourceSetOverlayFails() = assertFails("shadow_release_overlay", Rule.SHADOWED_XML_RESOURCE)

    @Test
    fun qualifierDirOverlayFails() = assertFails("shadow_qualifier_dir", Rule.SHADOWED_XML_RESOURCE)

    @Test
    fun doctypeIsRejectedWithoutReadingFiles() {
        val v = fixture("xml_doctype")
        assertEquals(setOf(Rule.XML_REJECTED), v.map { it.rule }.toSet())
        assertTrue(v.none { it.detail.contains("SENTINEL") })
    }

    @Test
    fun valuesAliasInSourceSetFails() = assertFails("shadow_values_alias", Rule.SHADOWED_XML_RESOURCE)

    @Test
    fun unrelatedQualifierXmlIsNotFlagged() = assertEquals(emptyList<Violation>(), fixture("shadow_unrelated_name"))

    @Test
    fun testSourceSetsAreNotScanned() = assertEquals(emptyList<Violation>(), fixture("shadow_test_source_set"))

    private fun text(path: String) = File(fixtures, path).readText()

    private fun fakeApk(table: String, trees: Map<String, String>) = ApkResources("fake.ap_") { args ->
        when (args[1]) {
            "resources" -> text("aapt2/$table")
            else -> text("aapt2/" + trees.getValue(args[3]))
        }
    }

    private val cleanTrees = mapOf(
        "res/xml/network_security_config.xml" to "xmltree_network_security_config.txt",
        "res/xml/data_extraction_rules.xml" to "xmltree_data_extraction_rules.txt",
        "res/xml/backup_rules.xml" to "xmltree_backup_rules.txt",
    )

    private fun checkApk(apk: ApkResources) =
        ManifestHygieneChecker(apk).check(File(fixtures, "clean/AndroidManifest.xml"), release = true)

    @Test
    fun decodedPackagedResourcesOfCleanBuildPass() =
        assertEquals(emptyList<Violation>(), checkApk(fakeApk("resources_clean.txt", cleanTrees)))

    @Test
    fun aliasInPackagedResourcesIsRejected() {
        val trees = cleanTrees + ("res/xml/permissive.xml" to "xmltree_permissive.txt")
        val rules = checkApk(fakeApk("resources_alias.txt", trees)).map { it.rule }.toSet()
        assertEquals(setOf(Rule.RESOURCE_UNRESOLVED), rules)
    }

    @Test
    fun multipleConfigurationsInPackagedResourcesAreRejected() {
        val trees = cleanTrees + ("res/xml-v26/network_security_config.xml" to "xmltree_permissive.txt")
        val rules = checkApk(fakeApk("resources_multi_config.txt", trees)).map { it.rule }.toSet()
        assertEquals(setOf(Rule.RESOURCE_UNRESOLVED), rules)
    }

    @Test
    fun permissiveFileInPackagedResourcesIsDecodedAndFails() {
        val trees = cleanTrees + ("res/xml/permissive.xml" to "xmltree_permissive.txt")
        val rules = checkApk(fakeApk("resources_permissive_direct.txt", trees)).map { it.rule }.toSet()
        assertEquals(setOf(Rule.CLEARTEXT_CONFIG, Rule.USER_CA_OUTSIDE_DEBUG), rules)
    }

    @Test
    fun debuggableWithOddCaseOrWhitespaceFails() {
        assertFails("debuggable_release_spaced", Rule.DEBUGGABLE_RELEASE, release = true)
        assertFails("debuggable_release_upper", Rule.DEBUGGABLE_RELEASE, release = true)
    }

    @Test
    fun cleartextWithOddCaseOrWhitespaceFails() {
        assertFails("cleartext_domain_upper", Rule.CLEARTEXT_CONFIG)
        assertFails("cleartext_domain_spaced", Rule.CLEARTEXT_CONFIG)
    }

    @Test
    fun crossPlatformTransferSectionFails() =
        assertFails("extraction_cross_platform", Rule.EXTRACTION_SECTION_UNKNOWN)

    @Test
    fun prefixedIncludeIsStillAnIncludeAndForeign() {
        val rules = fixture("foreign_ns_include").map { it.rule }.toSet()
        assertEquals(setOf(Rule.FULL_BACKUP_INCLUDE, Rule.XML_FOREIGN_NAMESPACE), rules)
    }

    @Test
    fun prefixedAttributeIsForeign() = assertFails("foreign_ns_attribute", Rule.XML_FOREIGN_NAMESPACE)

    @Test
    fun brokenAliasIsUnresolved() {
        val trees = cleanTrees - "res/xml/network_security_config.xml"
        val v = checkApk(fakeApk("resources_alias.txt", trees))
        assertTrue(v.any { it.rule == Rule.RESOURCE_UNRESOLVED && it.detail.contains("@xml/permissive") })
    }

    @Test
    fun xmltreeDecodingKeepsStructureAndAttributes() {
        val root = Aapt2.parseXmlTree(text("aapt2/xmltree_network_security_config.txt"))
        assertEquals("network-security-config", root.tagName)
        val base = root.getElementsByTagName("base-config").item(0) as org.w3c.dom.Element
        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"))
        assertEquals(1, base.getElementsByTagName("certificates").length)
        assertEquals(3, root.getElementsByTagName("certificates").length)
    }

    @Test
    fun missingAapt2FailsClosed() {
        val empty = java.nio.file.Files.createTempDirectory("sdk").toFile()
        try {
            Aapt2.locate(empty)
            org.junit.Assert.fail("expected AssertionError")
        } catch (e: AssertionError) {
            assertTrue(e.message!!.contains("aapt2 not found"))
        }
        try {
            Aapt2.locate(null)
            org.junit.Assert.fail("expected AssertionError")
        } catch (e: AssertionError) {
            assertTrue(e.message!!.contains("aapt2 not found"))
        }
    }

    @Test
    fun flavoredDebugVariantIsNotMisclassified() {
        assertEquals(false, Variant.parse("freeDebug", "true|/m|/a").release)
        assertEquals(true, Variant.parse("paidRelease", "false|/m|/a").release)
    }

    /** End to end on the real build: every variant AGP reports, its merged manifest and its packaged resources. */
    @Test
    fun everyBuiltVariantPasses() {
        val variants = System.getProperties().stringPropertyNames()
            .filter { it.startsWith("hygiene.variant.") }.sorted()
            .map { Variant.parse(it.removePrefix("hygiene.variant."), checkNotNull(System.getProperty(it))) }
        assertTrue("debug and release must be reported", variants.map { it.name }.containsAll(listOf("debug", "release")))
        val aapt2 = Aapt2.locate(System.getProperty("hygiene.sdkDir")?.let(::File))
        val failures = variants.associate { variant ->
            val apk = ApkResources(variant.resources, Aapt2.runner(aapt2))
            variant.name to ManifestHygieneChecker(apk, srcDir).check(File(variant.manifest), variant.release)
        }.filterValues { it.isNotEmpty() }
        assertEquals(emptyMap<String, List<Violation>>(), failures)
    }
}

/** One variant as passed by `androidComponents.onVariants`: `<debuggable>|<merged manifest>|<linked .ap_>`. */
data class Variant(val name: String, val release: Boolean, val manifest: String, val resources: String) {
    companion object {
        fun parse(name: String, value: String): Variant {
            val (debuggable, manifest, resources) = value.split('|')
            return Variant(name, debuggable != "true", manifest, resources)
        }
    }
}
