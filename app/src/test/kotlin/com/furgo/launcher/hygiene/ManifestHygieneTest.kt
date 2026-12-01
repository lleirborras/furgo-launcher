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


    private fun proto(name: String) = ProtoApk.open(File(fixtures, "proto/$name.pb.ap_"))

    private fun packaged(apk: ProtoApk, release: Boolean) =
        ManifestHygieneChecker(ApkResources(apk)).checkPackaged({ apk.manifest() }, release)

    private fun rules(violations: List<Violation>) = violations.map { it.rule }.toSet()

    private val nscPath = "res/xml/network_security_config.xml"
    private val extractionPath = "res/xml/data_extraction_rules.xml"

    private fun cert(src: String) = PbW.el("certificates", attrs = listOf(PbW.attr("src", value = src)))

    private fun anchors(vararg certs: ByteArray) = PbW.el("trust-anchors", children = certs.toList())

    private fun base(extraAttrs: List<ByteArray> = emptyList(), cert: ByteArray = cert("system")) = PbW.el(
        "base-config",
        attrs = listOf(PbW.attr("cleartextTrafficPermitted", bool = false)) + extraAttrs,
        children = listOf(anchors(cert)),
    )

    private val debugOverrides = PbW.el("debug-overrides", children = listOf(anchors(cert("system"), cert("user"))))

    private fun nscDoc(vararg parts: ByteArray) = PbW.el("network-security-config", children = parts.toList())

    private fun excludes(rootPath: String = ".") = ManifestHygieneChecker.DOMAINS.map { d ->
        PbW.el(
            "exclude",
            attrs = listOf(PbW.attr("domain", value = d), PbW.attr("path", value = if (d == "root") rootPath else ".")),
        )
    }

    private fun extractionDoc(rootPath: String = ".") = PbW.el(
        "data-extraction-rules",
        children = listOf(
            PbW.el("cloud-backup", children = excludes(rootPath)),
            PbW.el("device-transfer", children = excludes()),
        ),
    )

    private fun application(debuggable: Boolean? = null, cleartext: ByteArray = PbW.androidAttr("usesCleartextTraffic", bool = false)) =
        PbW.el(
            "manifest",
            children = listOf(
                PbW.el(
                    "application",
                    attrs = listOfNotNull(
                        PbW.androidAttr("allowBackup", bool = false),
                        cleartext,
                        PbW.androidAttr("networkSecurityConfig", ref = 0x7f010002),
                        PbW.androidAttr("dataExtractionRules", ref = 0x7f010001),
                        PbW.androidAttr("fullBackupContent", ref = 0x7f010000),
                        debuggable?.let { PbW.androidAttr("debuggable", bool = it) },
                    ),
                ),
            ),
        )

    @Test
    fun realCleanReleaseApkPasses() = assertEquals(emptyList<Violation>(), packaged(proto("clean-release"), release = true))

    @Test
    fun realCleanDebugApkPassesOnlyAsDebug() {
        assertEquals(emptyList<Violation>(), packaged(proto("clean-debug"), release = false))
        assertEquals(setOf(Rule.DEBUGGABLE_RELEASE), rules(packaged(proto("clean-debug"), release = true)))
    }

    @Test
    fun plantedCleanDocumentsPass() {
        val apk = proto("clean-release").with(nscPath, nscDoc(base(), debugOverrides)).with(extractionPath, extractionDoc())
        assertEquals(emptyList<Violation>(), packaged(apk, release = true))
    }

    @Test
    fun namespaceDeclarationCannotReparentAnElement() {
        val domain = PbW.el(
            "domain-config",
            decls = listOf("z" to "urn:z"),
            attrs = listOf(PbW.attr("cleartextTrafficPermitted", bool = false)),
            children = listOf(anchors(cert("user"))),
        )
        val apk = proto("clean-release").with(nscPath, nscDoc(base(), debugOverrides, domain))
        assertEquals(setOf(Rule.USER_CA_OUTSIDE_DEBUG, Rule.XML_FOREIGN_NAMESPACE), rules(packaged(apk, true)))
    }

    @Test
    fun newlineInAttributeValueCannotHideAUserCa() {
        val forged = listOf(PbW.attr("zz", value = "\nE: debug-overrides (line=1)"))
        val apk = proto("clean-release").with(nscPath, nscDoc(base(forged, cert("user")), debugOverrides))
        assertEquals(setOf(Rule.USER_CA_OUTSIDE_DEBUG), rules(packaged(apk, true)))
    }

    @Test
    fun newlineInAttributeValueCannotForgeARawValue() {
        val apk = proto("clean-release").with(extractionPath, extractionDoc("zz\" (Raw: \".\")\nq"))
        assertEquals(setOf(Rule.EXTRACTION_EXCLUDE_MISSING), rules(packaged(apk, true)))
    }

    @Test
    fun forgedLaterAttributeCannotOverrideTheRealOne() {
        val forged = listOf(PbW.attr("zz", value = "\nA: cleartextTrafficPermitted=false\nA: yy="))
        val apk = proto("clean-release").with(
            nscPath,
            nscDoc(
                PbW.el(
                    "base-config",
                    attrs = listOf(PbW.attr("cleartextTrafficPermitted", bool = true)) + forged,
                    children = listOf(anchors(cert("system"))),
                ),
                debugOverrides,
            ),
        )
        assertEquals(setOf(Rule.CLEARTEXT_CONFIG), rules(packaged(apk, true)))
    }

    @Test
    fun compiledBooleanIsReadNotTheSourceString() {
        val sourceSaysFalse = PbW.attr("cleartextTrafficPermitted", value = "false", bool = true)
        val apk = proto("clean-release").with(
            nscPath,
            nscDoc(PbW.el("base-config", attrs = listOf(sourceSaysFalse), children = listOf(anchors(cert("system")))), debugOverrides),
        )
        assertEquals(setOf(Rule.CLEARTEXT_CONFIG), rules(packaged(apk, true)))
    }

    @Test
    fun packagedManifestDebuggableFailsEvenWhenMergedTextIsClean() {
        val clean = proto("clean-release").with("AndroidManifest.xml", application())
        assertEquals(emptyList<Violation>(), packaged(clean, release = true))
        val debuggable = proto("clean-release").with("AndroidManifest.xml", application(debuggable = true))
        assertEquals(setOf(Rule.DEBUGGABLE_RELEASE), rules(packaged(debuggable, release = true)))
    }

    @Test
    fun packagedManifestWithBackupOrCleartextFails() {
        val apk = proto("clean-release")
            .with("AndroidManifest.xml", application(cleartext = PbW.androidAttr("usesCleartextTraffic", bool = true)))
        assertEquals(setOf(Rule.CLEARTEXT_MANIFEST), rules(packaged(apk, release = true)))
    }

    private fun entries(nsc: List<ByteArray>) = PbW.table(
        listOf(
            Triple(0, "backup_rules", listOf(PbW.fileValue("res/xml/backup_rules.xml"))),
            Triple(1, "data_extraction_rules", listOf(PbW.fileValue(extractionPath))),
            Triple(2, "network_security_config", nsc),
            Triple(3, "permissive", listOf(PbW.fileValue("res/xml/permissive.xml"))),
        ),
    )

    @Test
    fun aliasInPackagedTableIsRejected() {
        val apk = proto("clean-release").with("resources.pb", entries(listOf(PbW.refValue(0x7f010003))))
        assertEquals(setOf(Rule.RESOURCE_UNRESOLVED), rules(packaged(apk, release = true)))
    }

    @Test
    fun qualifiedConfigurationInPackagedTableIsRejected() {
        val two = listOf(PbW.fileValue(nscPath), PbW.fileValue("res/xml-v26/network_security_config.xml", qualified = true))
        val apk = proto("clean-release").with("resources.pb", entries(two))
        assertEquals(setOf(Rule.RESOURCE_UNRESOLVED), rules(packaged(apk, release = true)))
        val only = listOf(PbW.fileValue(nscPath, qualified = true))
        val apk2 = proto("clean-release").with("resources.pb", entries(only))
        assertEquals(setOf(Rule.RESOURCE_UNRESOLVED), rules(packaged(apk2, release = true)))
    }

    @Test
    fun resolvingByNameUsesTheSameTable() {
        val apk = proto("clean-release")
        val v = mutableListOf<Violation>()
        val resolution = ApkResources(apk).resolve("@xml/network_security_config", v)!!
        assertEquals("network_security_config", resolution.name)
        assertEquals(1, resolution.docs.size)
        assertEquals(emptyList<Violation>(), v)
    }

    @Test
    fun malformedProtobufIsRejected() {
        val truncated = byteArrayOf(0x0a, 0x7f)
        for (path in listOf(nscPath, extractionPath, "resources.pb", "AndroidManifest.xml")) {
            val apk = proto("clean-release").with(path, truncated)
            assertTrue("$path: ${packaged(apk, true)}", rules(packaged(apk, true)).contains(Rule.XML_REJECTED))
        }
    }

    @Test
    fun duplicateAttributeIsRejectedAndTextIsIgnored() {
        val dup = nscDoc(PbW.el("base-config", attrs = listOf(PbW.attr("a", value = "1"), PbW.attr("a", value = "2"))))
        assertEquals(setOf(Rule.XML_REJECTED), rules(packaged(proto("clean-release").with(nscPath, dup), true)))
        val withText = nscDoc(
            base(),
            debugOverrides,
            PbW.el("domain-config", children = listOf(PbW.el("domain", children = listOf(PbW.str(2, "example.com"))))),
        )
        assertEquals(emptyList<Violation>(), packaged(proto("clean-release").with(nscPath, withText), true))
    }

    @Test
    fun unsupportedWireTypeIsRejected() {
        try {
            Pb.parse(byteArrayOf(0x0b))
            org.junit.Assert.fail("expected ProtoException")
        } catch (e: ProtoException) {
            assertTrue(e.message!!.contains("wire type"))
        }
    }

    @Test
    fun missingAapt2AndMissingLinkedResourcesFailClosed() {
        for (path in listOf(null, "/nonexistent/aapt2")) {
            try {
                Aapt2.locate(path)
                org.junit.Assert.fail("expected AssertionError")
            } catch (e: AssertionError) {
                assertTrue(e.message!!.contains("aapt2 not found"))
            }
        }
        try {
            Aapt2.convert(File("/nonexistent/aapt2"), File("/nonexistent/x.ap_"))
            org.junit.Assert.fail("expected AssertionError")
        } catch (e: AssertionError) {
            assertTrue(e.message!!.contains("linked resources not found"))
        }
    }

    @Test
    fun releaseFlagComesFromTheBuildType() {
        assertEquals(false, Variant.parse("freeDebug", "false|/m|/a").release)
        assertEquals(true, Variant.parse("paidRelease", "true|/m|/a").release)
    }

    /** End to end on the real build: every variant AGP reports, with its packaged manifest and resources. */
    @Test
    fun everyBuiltVariantPasses() {
        val variants = System.getProperties().stringPropertyNames()
            .filter { it.startsWith("hygiene.variant.") }.sorted()
            .map { Variant.parse(it.removePrefix("hygiene.variant."), checkNotNull(System.getProperty(it))) }
        assertTrue("a release and a non-release variant must be reported", variants.any { it.release } && variants.any { !it.release })
        val aapt2 = Aapt2.locate(System.getProperty("hygiene.aapt2"))
        val failures = variants.associate { variant ->
            val apk = Aapt2.convert(aapt2, File(variant.resources))
            val checker = ManifestHygieneChecker(ApkResources(apk), srcDir)
            variant.name to (
                checker.check(File(variant.manifest), variant.release) +
                    checker.checkPackaged({ apk.manifest() }, variant.release)
                )
        }.filterValues { it.isNotEmpty() }
        assertEquals(emptyMap<String, List<Violation>>(), failures)
    }
}

/** One variant as passed by `androidComponents.onVariants`: `<release>|<merged manifest>|<linked .ap_>`. */
data class Variant(val name: String, val release: Boolean, val manifest: String, val resources: String) {
    companion object {
        fun parse(name: String, value: String): Variant {
            val (release, manifest, resources) = value.split('|')
            return Variant(name, release == "true", manifest, resources)
        }
    }
}
