package com.furgo.launcher.hygiene

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-SYS-030; ADR-0003 points 2a and 4. */
class ManifestHygieneTest {
    private val moduleDir = File(checkNotNull(System.getProperty("hygiene.moduleDir")))
    private val srcDir = File(moduleDir, "src")
    private val mainXml = File(srcDir, "main/res/xml")
    private val fixtures = File(moduleDir, "src/test/resources/hygiene")

    private fun merged(variant: String) = File(
        moduleDir,
        "build/intermediates/merged_manifests/$variant/" +
            "process${variant.replaceFirstChar { it.uppercase() }}Manifest/AndroidManifest.xml",
    )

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
    fun cleanDebugManifestPasses() {
        val v = ManifestHygieneChecker(listOf(mainXml), srcDir).check(merged("debug"), release = false)
        assertEquals(emptyList<Violation>(), v)
    }

    @Test
    fun cleanReleaseManifestPasses() {
        val v = ManifestHygieneChecker(listOf(mainXml), srcDir).check(merged("release"), release = true)
        assertEquals(emptyList<Violation>(), v)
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
        assertEquals(Rule.entries.toSet(), covered)
    }

    @Test
    fun missingNetworkConfigHasItsOwnRule() = assertFails("network_config_missing", Rule.NETWORK_CONFIG_MISSING)

    @Test
    fun includeAtRootOfExtractionRulesFails() = assertFails("extraction_include_root", Rule.EXTRACTION_INCLUDE)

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
    fun nonDebugVariantIsTreatedAsRelease() {
        val variants = ManifestHygieneChecker.variants(File(fixtures, "variant_bench/merged_manifests"))
        assertEquals(setOf("bench"), variants.keys)
        assertTrue(ManifestHygieneChecker.isRelease("bench"))
        val v = ManifestHygieneChecker(listOf(File(fixtures, "clean/res/xml")))
            .check(variants.getValue("bench"), ManifestHygieneChecker.isRelease("bench"))
        assertEquals(setOf(Rule.DEBUGGABLE_RELEASE), v.map { it.rule }.toSet())
    }

    @Test
    fun everyBuiltVariantPasses() {
        val variants = ManifestHygieneChecker.variants(File(moduleDir, "build/intermediates/merged_manifests"))
        assertTrue("debug and release must be merged", variants.keys.containsAll(listOf("debug", "release")))
        for ((name, manifest) in variants) {
            val v = ManifestHygieneChecker(listOf(mainXml), srcDir)
                .check(manifest, ManifestHygieneChecker.isRelease(name))
            assertEquals("variant $name", emptyList<Violation>(), v)
        }
    }
}
