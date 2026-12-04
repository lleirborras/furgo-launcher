package com.furgo.launcher.hygiene

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Planted manifests are not named AndroidManifest.xml: CodeQL's java/android/debuggable-attribute-enabled
 * matches that file name and would flag the planted debuggable fixtures.
 */
private const val FIXTURE_MANIFEST = "merged-manifest.xml"

/** REQ-SYS-030; ADR-0003 points 2a and 4. */
class ManifestHygieneTest {
    private val moduleDir = File(checkNotNull(System.getProperty("hygiene.moduleDir")))
    private val srcDir = File(moduleDir, "src")
    private val fixtures = File(moduleDir, "src/test/resources/hygiene")

    private fun fixture(name: String, release: Boolean = false): List<Violation> {
        val dir = File(fixtures, name)
        assertTrue("missing fixture $name", File(dir, FIXTURE_MANIFEST).isFile)
        return ManifestHygieneChecker(
            listOf(File(dir, "res/xml"), File(fixtures, "clean/res/xml")),
            File(dir, "src"),
        ).check(File(dir, FIXTURE_MANIFEST), release)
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
    fun queryAllPackagesFails() = assertFails("query_all_packages", Rule.QUERY_ALL_PACKAGES)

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
            f.isDirectory && f.name != "clean" && File(f, FIXTURE_MANIFEST).isFile
        }!!.flatMap { fixture(it.name, release = true).map { v -> v.rule } }.toSet()
        // RESOURCE_UNRESOLVED and OVERLAYABLE_RESOURCE come from the resource table, which only
        // proto fixtures can express; see aliasInPackagedTableIsRejected, overlayableResourceIsRejected and
        // prvAttributeFirstCannotShadowTheAndroidOne (MANIFEST_ATTRIBUTE_ID_MISMATCH) and
        // packagedPermissionNameThatIsAReferenceFails (PERMISSION_NAME_NOT_LITERAL, a compiled value).
        val protoOnly = setOf(
            Rule.RESOURCE_UNRESOLVED,
            Rule.OVERLAYABLE_RESOURCE,
            Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH,
            Rule.PERMISSION_NAME_NOT_LITERAL,
        )
        assertEquals(Rule.entries.toSet() - protoOnly, covered)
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

    private fun bound(id: String, what: String, entry: String = "AllowedComponent(id, permission)") =
        Violation(Rule.SYSTEM_BOUND_COMPONENT_NOT_ALLOWED, "$id $what; add a reviewed $entry to ALLOWED_COMPONENTS")

    private fun assertOnly(violations: List<Violation>, rule: Rule, detail: String) =
        assertEquals(listOf(Violation(rule, detail)), violations)

    @Test
    fun homeActivityWithItsPinnedFilterPasses() = assertEquals(emptyList<Violation>(), fixture("home_pinned"))

    @Test
    fun homeActivityOutsideItsPinnedShapeIsRejected() {
        for (name in listOf(
            "home_extra_action", "home_no_affinity", "home_second_filter", "home_data",
            "home_extra_category", "home_missing_category", "home_empty_second_filter",
            "home_browsable_no_launcher", "home_duplicate_launcher",
        )) {
            assertEquals(name, listOf(Rule.HOME_FILTER_NOT_PINNED), fixture(name).map { it.rule })
        }
    }

    @Test
    fun homeActivityWithoutTaskAffinityReportsItInTheDetail() = assertOnly(
        fixture("home_no_affinity"),
        Rule.HOME_FILTER_NOT_PINNED,
        "${ManifestHygieneChecker.HOME_ID} actions=[android.intent.action.MAIN] " +
            "categories=[android.intent.category.HOME, android.intent.category.DEFAULT, android.intent.category.LAUNCHER] " +
            "data=false taskAffinity=null",
    )

    @Test
    fun allowedPermissionsAndInternalComponentsPass() = assertEquals(emptyList<Violation>(), fixture("permissions_allowed"))

    @Test
    fun permissionOutsideTheAllowlistFails() =
        assertOnly(fixture("permission_not_allowed"), Rule.PERMISSION_NOT_ALLOWED, "android.permission.READ_SMS")

    @Test
    fun sdkMPermissionOutsideTheAllowlistFails() =
        assertOnly(fixture("permission_sdk_m_not_allowed"), Rule.PERMISSION_NOT_ALLOWED, "android.permission.READ_SMS")

    @Test
    fun permissionWithoutANameFails() =
        assertOnly(fixture("permission_no_name"), Rule.PERMISSION_NOT_ALLOWED, "<uses-permission> has no android:name")

    @Test
    fun adrGatedInternetPermissionFails() =
        assertOnly(fixture("permission_internet"), Rule.PERMISSION_NOT_ALLOWED, "android.permission.INTERNET")

    @Test
    fun adrGatedRequestInstallPackagesFails() =
        assertOnly(fixture("permission_request_install"), Rule.PERMISSION_NOT_ALLOWED, "android.permission.REQUEST_INSTALL_PACKAGES")

    @Test
    fun sharedUserIdFails() {
        val violations = fixture("shared_user_id")
        assertEquals(
            listOf(
                Violation(Rule.SHARED_USER_ID, "<manifest> android:sharedUserId"),
                Violation(Rule.SHARED_USER_ID, "<manifest> android:sharedUserMaxSdkVersion"),
            ),
            violations,
        )
    }

    @Test
    fun deviceAdminPermissionFails() =
        assertOnly(fixture("bind_device_admin_permission"), Rule.ACCESSIBILITY_OR_DEVICE_ADMIN, "receiver:com.example.lib.Admin")

    @Test
    fun accessibilityActionFails() =
        assertOnly(fixture("accessibility_action"), Rule.ACCESSIBILITY_OR_DEVICE_ADMIN, "service:com.example.lib.Acc")

    @Test
    fun exportedActivityAliasFails() =
        assertOnly(fixture("exported_activity_alias"), Rule.EXPORTED_COMPONENT_NOT_ALLOWED, "activity-alias:com.example.lib.Alias")

    @Test
    fun emptyExportedValueFailsClosed() =
        assertOnly(fixture("exported_empty"), Rule.EXPORTED_COMPONENT_NOT_ALLOWED, "activity:com.example.lib.Empty")

    @Test
    fun permissionReferenceOnAComponentFails() = assertOnly(
        fixture("permission_reference"),
        Rule.BINDING_NOT_LITERAL,
        "service:com.example.lib.Svc android:permission is not a literal (@string/p)",
    )

    @Test
    fun actionReferenceOnAComponentFails() = assertOnly(
        fixture("action_reference"),
        Rule.BINDING_NOT_LITERAL,
        "service:com.example.lib.Svc action name is not a literal (@string/a)",
    )

    @Test
    fun accessibilityMetaDataFails() =
        assertOnly(fixture("meta_accessibility"), Rule.ACCESSIBILITY_OR_DEVICE_ADMIN, "meta-data:android.accessibilityservice")

    @Test
    fun deviceAdminMetaDataFails() =
        assertOnly(fixture("meta_device_admin"), Rule.ACCESSIBILITY_OR_DEVICE_ADMIN, "meta-data:android.app.device_admin")

    @Test
    fun nonExportedSystemBoundServiceFails() =
        assertEquals(listOf(bound("service:com.example.lib.Ime", "permission=android.permission.BIND_INPUT_METHOD (own)")), fixture("bind_input_method"))

    @Test
    fun systemBindingActionWithoutPermissionFails() =
        assertEquals(
            listOf(bound("service:com.example.lib.Dream", "permission=none (system-binding action android.service.dreams.DreamService)")),
            fixture("bound_action_without_permission"),
        )

    private fun listenerViolations(allowed: Set<AllowedComponent>): List<Violation> {
        val dir = File(fixtures, "exported_listener")
        return ManifestHygieneChecker(DirResources(listOf(File(fixtures, "clean/res/xml"))), File(dir, "src"), allowed)
            .check(File(dir, FIXTURE_MANIFEST), release = false)
    }

    private val listener = "service:com.furgo.launcher.Listener"
    private val listenerPermission = "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"

    @Test
    fun reviewedComponentMustMatchNameAndPermissionTogether() {
        assertEquals(
            listOf(
                bound(listener, "permission=$listenerPermission (own)"),
                Violation(Rule.EXPORTED_COMPONENT_NOT_ALLOWED, listener),
            ),
            listenerViolations(emptySet()),
        )
        assertEquals(emptyList<Violation>(), listenerViolations(setOf(AllowedComponent(listener, listenerPermission))))
        val both = listOf(
            bound(listener, "permission=$listenerPermission (own)"),
            Violation(Rule.EXPORTED_COMPONENT_NOT_ALLOWED, listener),
        )
        assertEquals(both, listenerViolations(setOf(AllowedComponent(listener, "android.permission.BIND_INPUT_METHOD"))))
        assertEquals(both, listenerViolations(setOf(AllowedComponent(listener, null))))
    }

    @Test
    fun applicationPermissionIsTheEffectivePermissionOfEveryComponent() = assertEquals(
        listOf(bound("service:com.example.lib.Ime", "permission=android.permission.BIND_INPUT_METHOD (inherited from <application>)")),
        fixture("app_permission_bind"),
    )

    @Test
    fun applicationPermissionThatIsAReferenceFails() = assertOnly(
        fixture("app_permission_reference"),
        Rule.BINDING_NOT_LITERAL,
        "application android:permission is not a literal (@string/p)",
    )

    @Test
    fun componentPermissionReplacesTheApplicationOne() = assertOnly(
        fixture("component_permission_overrides_app"),
        Rule.BINDING_NOT_LITERAL,
        "service:com.example.lib.Ime android:permission is not a literal (@string/own)",
    )

    @Test
    fun reviewedComponentMatchesOnTheInheritedPermission() {
        val dir = File(fixtures, "app_permission_bind")
        fun run(allowed: Set<AllowedComponent>) =
            ManifestHygieneChecker(DirResources(listOf(File(fixtures, "clean/res/xml"))), File(dir, "src"), allowed)
                .check(File(dir, FIXTURE_MANIFEST), release = false)
        val ime = "service:com.example.lib.Ime"
        assertEquals(emptyList<Violation>(), run(setOf(AllowedComponent(ime, "android.permission.BIND_INPUT_METHOD"))))
        assertEquals(
            listOf(bound(ime, "permission=android.permission.BIND_INPUT_METHOD (inherited from <application>)")),
            run(setOf(AllowedComponent(ime, null))),
        )
    }

    private fun withAllowlist(name: String, allowed: Set<AllowedComponent>): List<Violation> {
        val dir = File(fixtures, name)
        return ManifestHygieneChecker(DirResources(listOf(File(fixtures, "clean/res/xml"))), File(dir, "src"), allowed)
            .check(File(dir, FIXTURE_MANIFEST), release = false)
    }

    @Test
    fun activityAliasDoesNotInheritTheApplicationPermission() {
        val alias = "activity-alias:com.example.lib.Alias"
        val exported = listOf(Violation(Rule.EXPORTED_COMPONENT_NOT_ALLOWED, alias))
        assertEquals(exported, fixture("alias_with_app_permission"))
        assertEquals(exported, withAllowlist("alias_with_app_permission", setOf(AllowedComponent(alias, "com.example.lib.P"))))
        assertEquals(emptyList<Violation>(), withAllowlist("alias_with_app_permission", setOf(AllowedComponent(alias, null))))
    }

    private val prov = "provider:com.example.lib.Prov"
    private val NEXT = ManifestHygieneChecker.URI_GRANT_NEXT_STEP
    private val P = "AllowedComponent(provider:com.example.lib.Prov, "

    private fun provider(fixture: String, vararg allowed: AllowedComponent) = withAllowlist(fixture, allowed.toSet())

    @Test
    fun providerReadAndWritePermissionsNeedAReviewedEntry() {
        val failure = listOf(bound(prov, "read=com.example.R (own), write=com.example.W (own)", "AllowedComponent(provider:com.example.lib.Prov, \"com.example.R\", \"com.example.W\")"))
        assertEquals(failure, fixture("provider_permissions"))
        assertEquals(failure, provider("provider_permissions", AllowedComponent(prov, null)))
        assertEquals(failure, provider("provider_permissions", AllowedComponent(prov, "com.example.R")))
        assertEquals(failure, provider("provider_permissions", AllowedComponent(prov, "com.example.R,com.example.W")))
        assertEquals(emptyList<Violation>(), provider("provider_permissions", AllowedComponent(prov, "com.example.R", "com.example.W")))
    }

    @Test
    fun providerPermissionAloneGuardsReadAndWrite() {
        val failure = listOf(bound(prov, "permission=com.example.P (own)"))
        assertEquals(failure, fixture("provider_permission_only"))
        assertEquals(failure, provider("provider_permission_only", AllowedComponent(prov, "com.example.P", null)))
        assertEquals(failure, provider("provider_permission_only", AllowedComponent(prov, null, "com.example.P")))
        assertEquals(emptyList<Violation>(), provider("provider_permission_only", AllowedComponent(prov, "com.example.P")))
    }

    @Test
    fun providerReadPermissionAloneLeavesWriteUnguardedAndIsAnotherKey() {
        val failure = listOf(bound(prov, "read=com.example.P (own), write=none", "AllowedComponent(provider:com.example.lib.Prov, \"com.example.P\", null)"))
        assertEquals(failure, fixture("provider_read_only"))
        assertEquals(failure, provider("provider_read_only", AllowedComponent(prov, "com.example.P")))
        assertEquals(failure, provider("provider_read_only", AllowedComponent(prov, null, "com.example.P")))
        assertEquals(emptyList<Violation>(), provider("provider_read_only", AllowedComponent(prov, "com.example.P", null)))
    }

    @Test
    fun providerReadAndWriteSwapIsAnotherKey() {
        val failure = listOf(bound(prov, "read=com.example.W (own), write=com.example.R (own)", "AllowedComponent(provider:com.example.lib.Prov, \"com.example.W\", \"com.example.R\")"))
        assertEquals(failure, fixture("provider_swapped"))
        assertEquals(failure, provider("provider_swapped", AllowedComponent(prov, "com.example.R", "com.example.W")))
        assertEquals(emptyList<Violation>(), provider("provider_swapped", AllowedComponent(prov, "com.example.W", "com.example.R")))
    }

    @Test
    fun providerSpecificPermissionsWinOverPermissionWhenAllThreeAreSet() {
        val failure = listOf(bound(prov, "read=com.example.R (own), write=com.example.W (own)", "AllowedComponent(provider:com.example.lib.Prov, \"com.example.R\", \"com.example.W\")"))
        assertEquals(failure, fixture("provider_all_three"))
        assertEquals(failure, provider("provider_all_three", AllowedComponent(prov, "com.example.P")))
        assertEquals(failure, provider("provider_all_three", AllowedComponent(prov, "com.example.R", "com.example.P")))
        assertEquals(emptyList<Violation>(), provider("provider_all_three", AllowedComponent(prov, "com.example.R", "com.example.W")))
    }

    @Test
    fun providerWriteInheritsTheApplicationPermissionAndTheLabelSaysSo() {
        val failure = listOf(bound(prov, "read=com.example.R (own), write=com.example.A (inherited from <application>)", "AllowedComponent(provider:com.example.lib.Prov, \"com.example.R\", \"com.example.A\")"))
        assertEquals(failure, fixture("provider_inherited_write"))
        assertEquals(failure, provider("provider_inherited_write", AllowedComponent(prov, "com.example.R", null)))
        assertEquals(emptyList<Violation>(), provider("provider_inherited_write", AllowedComponent(prov, "com.example.R", "com.example.A")))
    }

    @Test
    fun aCommaInAPermissionNameCannotMergeTwoPermissions() {
        val failure = listOf(bound(prov, "read=com.example.A,com.example.B (own), write=none", "AllowedComponent(provider:com.example.lib.Prov, \"com.example.A,com.example.B\", null)"))
        assertEquals(failure, fixture("provider_comma_name"))
        assertEquals(failure, provider("provider_comma_name", AllowedComponent(prov, "com.example.A", "com.example.B")))
        assertEquals(failure, provider("provider_comma_name", AllowedComponent(prov, "com.example.A,com.example.B")))
        assertEquals(emptyList<Violation>(), provider("provider_comma_name", AllowedComponent(prov, "com.example.A,com.example.B", null)))
    }

    @Test
    fun permissionWithALeadingSpaceIsNotALiteral() = assertOnly(
        fixture("permission_leading_space"),
        Rule.BINDING_NOT_LITERAL,
        "service:com.example.lib.Svc android:permission is not a literal ( @string/p)",
    )

    @Test
    fun permissionThatIsAThemeAttributeReferenceIsNotALiteral() = assertOnly(
        fixture("permission_attr_reference"),
        Rule.BINDING_NOT_LITERAL,
        "service:com.example.lib.Svc android:permission is not a literal (?attr/p)",
    )

    @Test
    fun packagedSharedUserMaxSdkVersionAloneFails() {
        val max = PbW.attr("sharedUserMaxSdkVersion", ns = ManifestHygieneChecker.ANDROID_NS, value = "32", id = 0x0101064d)
        assertEquals(
            listOf(Violation(Rule.SHARED_USER_ID, "<manifest> android:sharedUserMaxSdkVersion")),
            packaged(manifestApk { appWithAttrs(listOf(max), emptyList()) }, true),
        )
    }

    @Test
    fun providerEmptyReadPermissionIsUnguardedEvenWithPermissionSet() {
        val failure = listOf(bound(prov, "read=none, write=com.example.P (own)", "${P}null, \"com.example.P\")"))
        assertEquals(failure, fixture("provider_empty_read"))
        assertEquals(failure, provider("provider_empty_read", AllowedComponent(prov, "com.example.P")))
        assertEquals(emptyList<Violation>(), provider("provider_empty_read", AllowedComponent(prov, null, "com.example.P")))
    }

    @Test
    fun providerEmptyWritePermissionIsUnguardedEvenWithPermissionSet() {
        val failure = listOf(bound(prov, "read=com.example.P (own), write=none", "${P}\"com.example.P\", null)"))
        assertEquals(failure, fixture("provider_empty_write"))
        assertEquals(failure, provider("provider_empty_write", AllowedComponent(prov, "com.example.P")))
        assertEquals(emptyList<Violation>(), provider("provider_empty_write", AllowedComponent(prov, "com.example.P", null)))
    }

    @Test
    fun providerEmptyPermissionDoesNotInheritTheApplicationPermission() {
        assertEquals(emptyList<Violation>(), fixture("provider_empty_permission_under_app"))
    }

    @Test
    fun packagedProviderEmptyReadPermissionIsUnguarded() {
        val perm = PbW.attr("permission", ns = ManifestHygieneChecker.ANDROID_NS, value = "com.example.P", id = 0x01010006)
        val read = PbW.attr("readPermission", ns = ManifestHygieneChecker.ANDROID_NS, value = "", id = 0x01010007)
        val write = PbW.attr("writePermission", ns = ManifestHygieneChecker.ANDROID_NS, value = "com.example.W", id = 0x01010008)
        val el = PbW.el("provider", attrs = listOf(literalName("com.example.lib.Prov"), perm, read, write))
        assertEquals(
            listOf(bound("provider:com.example.lib.Prov", "read=none, write=com.example.W (own)", "${P}null, \"com.example.W\")")),
            packaged(manifestApk { appWith(el) }, true),
        )
    }

    private val androidNs = ManifestHygieneChecker.ANDROID_NS

    private fun packagedProvider(vararg attrs: ByteArray) = packaged(
        manifestApk { appWith(PbW.el("provider", attrs = listOf(literalName("com.example.lib.Prov")) + attrs.toList())) },
        true,
    )

    @Test
    fun packagedProviderPermissionAttributesNeedTheirFrameworkIds() {
        val wrongRead = PbW.attr("readPermission", ns = androidNs, value = "com.example.R", id = 0x01010008)
        assertEquals(
            listOf(
                Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "attribute android:readPermission on <provider> carries resource id 0x01010008 reserved for android:writePermission"),
                Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "android:readPermission has resource id 16842760, expected 16842759"),
                bound("provider:com.example.lib.Prov", "read=com.example.R (own), write=none", "${P}\"com.example.R\", null)"),
            ),
            packagedProvider(wrongRead),
        )
        val noWriteId = PbW.attr("writePermission", ns = androidNs, value = "com.example.W")
        assertEquals(
            listOf(
                Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "android:writePermission has resource id null, expected 16842760"),
                bound("provider:com.example.lib.Prov", "read=none, write=com.example.W (own)", "${P}null, \"com.example.W\")"),
            ),
            packagedProvider(noWriteId),
        )
    }

    @Test
    fun packagedForeignAttributeCannotCarryAProviderPermissionOrGrantId() {
        for ((id, owner) in listOf(0x01010007L to "readPermission", 0x01010008L to "writePermission", 0x0101001bL to "grantUriPermissions")) {
            val label = PbW.attr("label", ns = androidNs, value = "x", id = id)
            assertEquals(
                "reserved for $owner",
                listOf(Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "attribute android:label on <provider> carries resource id 0x%08x reserved for android:$owner".format(id))),
                packagedProvider(label),
            )
        }
    }

    @Test
    fun packagedProviderGrantUriPermissionsTrueFails() = assertEquals(
        listOf(Violation(Rule.PROVIDER_URI_GRANT, "$prov android:grantUriPermissions (true)$NEXT")),
        packagedProvider(PbW.attr("grantUriPermissions", ns = androidNs, bool = true, id = 0x0101001b)),
    )

    @Test
    fun packagedProviderGrantUriPermissionsStringFalseFailsClosed() = assertEquals(
        listOf(Violation(Rule.PROVIDER_URI_GRANT, "$prov android:grantUriPermissions (false)$NEXT")),
        packagedProvider(PbW.attr("grantUriPermissions", ns = androidNs, value = "false", id = 0x0101001b)),
    )

    @Test
    fun packagedProviderGrantUriPermissionsNeedsItsFrameworkId() {
        assertEquals(
            listOf(Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "android:grantUriPermissions has resource id null, expected 16842779")),
            packagedProvider(PbW.attr("grantUriPermissions", ns = androidNs, bool = false)),
        )
        assertEquals(
            listOf(Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "android:grantUriPermissions has resource id 16842780, expected 16842779")),
            packagedProvider(PbW.attr("grantUriPermissions", ns = androidNs, bool = false, id = 0x0101001c)),
        )
    }

    @Test
    fun providerUriGrantNestedInsideAnotherElementStillFails() = assertEquals(
        listOf(
            Violation(Rule.PROVIDER_URI_GRANT, "$prov <path-permission>$NEXT"),
            Violation(Rule.PROVIDER_URI_GRANT, "$prov <grant-uri-permission>$NEXT"),
        ),
        fixture("provider_nested_uri_grant"),
    )

    @Test
    fun providerGrantUriPermissionsTrueFails() = assertOnly(
        fixture("provider_grant_uri_permissions"),
        Rule.PROVIDER_URI_GRANT,
        "$prov android:grantUriPermissions (true)$NEXT",
    )

    @Test
    fun providerGrantUriPermissionsFalsePasses() = assertEquals(emptyList<Violation>(), fixture("provider_grant_uri_false"))

    @Test
    fun providerPathPermissionFails() =
        assertOnly(fixture("provider_path_permission"), Rule.PROVIDER_URI_GRANT, "$prov <path-permission>$NEXT")

    @Test
    fun providerGrantUriPermissionChildFails() =
        assertOnly(fixture("provider_grant_uri_child"), Rule.PROVIDER_URI_GRANT, "$prov <grant-uri-permission>$NEXT")

    @Test
    fun packagedProviderGrantUriPermissionsFalseBooleanPasses() {
        val grant = PbW.attr("grantUriPermissions", ns = ManifestHygieneChecker.ANDROID_NS, bool = false, id = 0x0101001b)
        val el = PbW.el("provider", attrs = listOf(literalName("com.example.lib.Prov"), grant))
        assertEquals(emptyList<Violation>(), packaged(manifestApk { appWith(el) }, true))
    }

    @Test
    fun providerPermissionThatIsAReferenceFails() = assertOnly(
        fixture("provider_permission_reference"),
        Rule.BINDING_NOT_LITERAL,
        "provider:com.example.lib.Prov android:readPermission is not a literal (@string/r)",
    )

    @Test
    fun mediaBrowserActionIsSystemBound() =
        assertEquals(
            listOf(bound("service:com.example.lib.Media", "permission=none (system-binding action android.media.browse.MediaBrowserService)")),
            fixture("media_browser_action"),
        )

    @Test
    fun metaDataNameThatIsAReferenceFails() =
        assertOnly(fixture("meta_reference"), Rule.BINDING_NOT_LITERAL, "meta-data android:name is not a literal (@string/m)")

    @Test
    fun anyComponentPermissionOutsideTheReviewedListFails() =
        assertEquals(
            listOf(bound("service:com.example.lib.Svc", "permission=com.example.lib.CUSTOM (own)")),
            fixture("component_custom_permission"),
        )

    @Test
    fun packagedComponentPermissionThatIsAReferenceFails() {
        val svc = PbW.el(
            "service",
            attrs = listOf(
                literalName("com.example.lib.Svc"),
                PbW.androidAttr("permission", ref = 0x7f0b0002),
                PbW.attr("exported", ns = ManifestHygieneChecker.ANDROID_NS, bool = false, id = 0x01010010),
            ),
        )
        assertEquals(
            listOf(Violation(Rule.BINDING_NOT_LITERAL, "service:com.example.lib.Svc android:permission is not a literal (@0x7f0b0002)")),
            packaged(manifestApk { appWith(svc) }, true),
        )
    }

    private fun appWith(vararg children: ByteArray) = appWithAttrs(emptyList(), emptyList(), *children)

    private fun appWithAttrs(rootAttrs: List<ByteArray>, appAttrs: List<ByteArray>, vararg children: ByteArray) = PbW.el(
        "manifest",
        attrs = rootAttrs,
        children = listOf(
            PbW.el(
                "application",
                attrs = listOf(
                    PbW.androidAttr("allowBackup", bool = false),
                    PbW.androidAttr("usesCleartextTraffic", bool = false),
                    PbW.androidAttr("networkSecurityConfig", ref = 0x7f010002),
                    PbW.androidAttr("dataExtractionRules", ref = 0x7f010001),
                    PbW.androidAttr("fullBackupContent", ref = 0x7f010000),
                ) + appAttrs,
                children = children.toList(),
            ),
        ),
    )

    private fun serviceWith(vararg attrs: ByteArray) = PbW.el("service", attrs = listOf(literalName("com.example.lib.Svc")) + attrs.toList())

    @Test
    fun packagedExportedAttributeWithTheWrongIdFails() {
        val wrong = PbW.attr("exported", ns = ManifestHygieneChecker.ANDROID_NS, bool = false, id = 0x01010011)
        assertEquals(
            listOf(Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "android:exported has resource id 16842769, expected 16842768")),
            packaged(manifestApk { appWith(serviceWith(wrong)) }, true),
        )
    }

    @Test
    fun packagedExportedAttributeWithoutAnIdFails() {
        val none = PbW.attr("exported", ns = ManifestHygieneChecker.ANDROID_NS, bool = false)
        assertEquals(
            listOf(Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "android:exported has resource id null, expected 16842768")),
            packaged(manifestApk { appWith(serviceWith(none)) }, true),
        )
    }

    @Test
    fun packagedNoNamespaceAttributeCarryingAReservedIdFails() {
        val plain = PbW.attr("exported", bool = true, id = 0x01010010)
        assertEquals(
            listOf(Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "attribute exported on <service> carries resource id 0x01010010 reserved for android:exported")),
            packaged(manifestApk { appWith(serviceWith(plain)) }, true),
        )
    }

    @Test
    fun packagedAndroidAttributeCarryingAnotherAttributesIdFails() {
        val label = PbW.attr("label", ns = ManifestHygieneChecker.ANDROID_NS, value = "x", id = 0x01010010)
        assertEquals(
            listOf(Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "attribute android:label on <service> carries resource id 0x01010010 reserved for android:exported")),
            packaged(manifestApk { appWith(serviceWith(label)) }, true),
        )
    }

    private val notExported = PbW.attr("exported", ns = ManifestHygieneChecker.ANDROID_NS, bool = false, id = 0x01010010)

    @Test
    fun packagedApplicationPermissionIsInheritedByComponents() {
        val appPermission = PbW.attr("permission", ns = ManifestHygieneChecker.ANDROID_NS, value = "android.permission.BIND_INPUT_METHOD", id = 0x01010006)
        val m = manifestApk { appWithAttrs(emptyList(), listOf(appPermission), serviceWith(notExported)) }
        assertEquals(
            listOf(bound("service:com.example.lib.Svc", "permission=android.permission.BIND_INPUT_METHOD (inherited from <application>)")),
            packaged(m, true),
        )
        val reference = PbW.attr("permission", ns = ManifestHygieneChecker.ANDROID_NS, ref = 0x7f0b0004, id = 0x01010006)
        assertEquals(
            listOf(Violation(Rule.BINDING_NOT_LITERAL, "application android:permission is not a literal (@0x7f0b0004)")),
            packaged(manifestApk { appWithAttrs(emptyList(), listOf(reference)) }, true),
        )
    }

    @Test
    fun packagedActionNameThatIsAReferenceFails() {
        val action = PbW.el("action", attrs = listOf(PbW.attr("name", ns = ManifestHygieneChecker.ANDROID_NS, ref = 0x7f0b0003, id = 0x01010003)))
        val svc = PbW.el("service", attrs = listOf(literalName("com.example.lib.Svc"), notExported), children = listOf(PbW.el("intent-filter", children = listOf(action))))
        assertEquals(
            listOf(Violation(Rule.BINDING_NOT_LITERAL, "service:com.example.lib.Svc action name is not a literal (@0x7f0b0003)")),
            packaged(manifestApk { appWith(svc) }, true),
        )
    }

    @Test
    fun packagedPermissionWithAnUnknownCompiledItemIsNotALiteral() {
        val odd = PbW.len(4, PbW.str(1, ManifestHygieneChecker.ANDROID_NS), PbW.str(2, "permission"), PbW.vi(5, 0x01010006), PbW.len(6, PbW.len(3, PbW.str(1, "x"))))
        assertEquals(
            listOf(Violation(Rule.BINDING_NOT_LITERAL, "service:com.example.lib.Svc android:permission is not a literal (<compiled>)")),
            packaged(manifestApk { appWith(serviceWith(notExported, odd)) }, true),
        )
    }

    @Test
    fun packagedSharedUserIdFailsAndAnOffNameAttributeCannotCarryItsId() {
        val shared = PbW.attr("sharedUserId", ns = ManifestHygieneChecker.ANDROID_NS, value = "com.example.shared", id = 0x0101000b)
        assertEquals(
            listOf(Violation(Rule.SHARED_USER_ID, "<manifest> android:sharedUserId")),
            packaged(manifestApk { appWithAttrs(listOf(shared), emptyList()) }, true),
        )
        val offName = PbW.attr("label", ns = ManifestHygieneChecker.ANDROID_NS, value = "x", id = 0x0101000b)
        assertEquals(
            listOf(Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "attribute android:label on <manifest> carries resource id 0x0101000b reserved for android:sharedUserId")),
            packaged(manifestApk { appWithAttrs(listOf(offName), emptyList()) }, true),
        )
    }

    @Test
    fun packagedPermissionNameWithoutItsIdFails() {
        val none = PbW.attr("name", ns = ManifestHygieneChecker.ANDROID_NS, value = "android.permission.ACCESS_COARSE_LOCATION")
        val m = manifestApk { application(extraChildren = listOf(permissionTag("uses-permission", none))) }
        assertEquals(
            listOf(Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "android:name has resource id null, expected 16842755")),
            packaged(m, true),
        )
    }

    @Test
    fun exportedActivityFails() =
        assertOnly(fixture("exported_activity"), Rule.EXPORTED_COMPONENT_NOT_ALLOWED, "activity:com.example.lib.Open")

    @Test
    fun intentFilterWithoutExportedAttributeCountsAsExported() =
        assertOnly(fixture("exported_by_intent_filter"), Rule.EXPORTED_COMPONENT_NOT_ALLOWED, "service:com.example.lib.Svc")

    @Test
    fun unreadableExportedValueFailsClosed() =
        assertOnly(fixture("exported_unreadable"), Rule.EXPORTED_COMPONENT_NOT_ALLOWED, "receiver:com.example.lib.Rcv")

    @Test
    fun exportedProviderFails() =
        assertOnly(fixture("exported_provider"), Rule.EXPORTED_COMPONENT_NOT_ALLOWED, "provider:com.example.lib.Prov")

    @Test
    fun accessibilityBindingFailsEvenWhenNotExported() =
        assertOnly(fixture("accessibility_service"), Rule.ACCESSIBILITY_OR_DEVICE_ADMIN, "service:com.example.lib.Acc")

    @Test
    fun deviceAdminReceiverFailsEvenWhenNotExported() =
        assertOnly(fixture("device_admin_receiver"), Rule.ACCESSIBILITY_OR_DEVICE_ADMIN, "receiver:com.example.lib.Admin")

    @Test
    fun networkConfigDebugCompanionResourceFails() = assertOnly(
        fixture("network_config_debug_resource"),
        Rule.NETWORK_CONFIG_DEBUG_RESOURCE,
        "@xml/network_security_config_debug exists next to @xml/network_security_config",
    )

    @Test
    fun certificateTransparencyDisabledOutsideDebugOverridesFails() = assertOnly(
        fixture("certificate_transparency_disabled"),
        Rule.CERTIFICATE_TRANSPARENCY_DISABLED,
        "certificateTransparency enabled is false",
    )

    @Test
    fun certificateTransparencyEnabledPassesAndDebugOverridesMayDisableIt() =
        assertEquals(emptyList<Violation>(), fixture("certificate_transparency_enabled"))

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

    private fun application(
        debuggable: Boolean? = null,
        cleartext: ByteArray = PbW.androidAttr("usesCleartextTraffic", bool = false),
        extraAttrs: List<ByteArray> = emptyList(),
        extraChildren: List<ByteArray> = emptyList(),
        allowBackup: List<ByteArray> = listOf(PbW.androidAttr("allowBackup", bool = false)),
    ) =
        PbW.el(
            "manifest",
            children = extraChildren + listOf(
                PbW.el(
                    "application",
                    attrs = allowBackup + listOfNotNull(
                        cleartext,
                        PbW.androidAttr("networkSecurityConfig", ref = 0x7f010002),
                        PbW.androidAttr("dataExtractionRules", ref = 0x7f010001),
                        PbW.androidAttr("fullBackupContent", ref = 0x7f010000),
                        debuggable?.let { PbW.androidAttr("debuggable", bool = it) },
                    ) + extraAttrs,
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

    private fun excludesWith(vararg rootAttrs: ByteArray) = listOf(
        PbW.el("exclude", attrs = rootAttrs.toList()),
    ) + ManifestHygieneChecker.DOMAINS.drop(1).map { d ->
        PbW.el("exclude", attrs = listOf(PbW.attr("domain", value = d), PbW.attr("path", value = ".")))
    }

    private fun permutations(items: List<ByteArray>): List<List<ByteArray>> =
        if (items.size <= 1) listOf(items)
        else items.indices.flatMap { i -> permutations(items.filterIndexed { j, _ -> j != i }).map { listOf(items[i]) + it } }

    @Test
    fun androidNamespacedPathCannotStandInForThePlainOne() {
        val domain = PbW.attr("domain", value = "root")
        val plain = PbW.attr("path", value = "x")
        val android = PbW.androidAttr("path", value = ".")
        val padding = listOf(PbW.attr("q", value = "1"), PbW.attr("r", value = "1"))
        for (order in permutations(listOf(domain, plain, android) + padding)) {
            val doc = PbW.el(
                "data-extraction-rules",
                children = listOf(
                    PbW.el("cloud-backup", children = excludesWith(*order.toTypedArray())),
                    PbW.el("device-transfer", children = excludes()),
                ),
            )
            val rules = rules(packaged(proto("clean-release").with(extractionPath, doc), true))
            assertEquals(setOf(Rule.EXTRACTION_EXCLUDE_MISSING, Rule.ANDROID_NS_ATTRIBUTE), rules)
        }
    }

    @Test
    fun stringOnlyBooleanIsNotFalse() {
        val stringFalse = PbW.attr("cleartextTrafficPermitted", value = "false")
        val apk = proto("clean-release").with(
            nscPath,
            nscDoc(PbW.el("base-config", attrs = listOf(stringFalse), children = listOf(anchors(cert("system")))), debugOverrides),
        )
        assertEquals(setOf(Rule.CLEARTEXT_CONFIG), rules(packaged(apk, true)))
        val manifest = proto("clean-release").with(
            "AndroidManifest.xml",
            application(cleartext = PbW.androidAttr("usesCleartextTraffic", value = "false")),
        )
        assertEquals(setOf(Rule.CLEARTEXT_MANIFEST), rules(packaged(manifest, true)))
        val debuggable = proto("clean-release").with("AndroidManifest.xml", application(debuggable = null))
        assertEquals(emptyList<Violation>(), packaged(debuggable, true))
    }

    @Test
    fun compiledItemOfAnotherKindIsNotFalse() {
        val odd = PbW.len(4, PbW.str(2, "cleartextTrafficPermitted"), PbW.str(3, "false"), PbW.len(6, PbW.len(7, PbW.vi(6, 0))))
        val apk = proto("clean-release").with(
            nscPath,
            nscDoc(PbW.el("base-config", attrs = listOf(odd), children = listOf(anchors(cert("system")))), debugOverrides),
        )
        assertEquals(setOf(Rule.CLEARTEXT_CONFIG), rules(packaged(apk, true)))
    }

    @Test
    fun rootElementMustBeExactlyTheExpectedOne() {
        val nsc = proto("clean-release").with(nscPath, PbW.el("network-security-configz", children = listOf(base(), debugOverrides)))
        assertEquals(setOf(Rule.XML_ROOT_UNEXPECTED), rules(packaged(nsc, true)))
        val extraction = proto("clean-release").with(
            extractionPath,
            PbW.el("data-extraction-rulez", children = listOf(PbW.el("cloud-backup", children = excludes()), PbW.el("device-transfer", children = excludes()))),
        )
        assertEquals(setOf(Rule.XML_ROOT_UNEXPECTED), rules(packaged(extraction, true)))
        val namespaced = proto("clean-release").with(
            extractionPath,
            PbW.el(
                "data-extraction-rules",
                ns = "urn:z",
                children = listOf(PbW.el("cloud-backup", children = excludes()), PbW.el("device-transfer", children = excludes())),
            ),
        )
        assertEquals(setOf(Rule.XML_ROOT_UNEXPECTED, Rule.XML_FOREIGN_NAMESPACE), rules(packaged(namespaced, true)))
    }

    @Test
    fun overlayableResourceIsRejected() {
        val apk = proto("clean-release").with(
            "resources.pb",
            PbW.table(
                listOf(
                    Triple(0, "backup_rules", listOf(PbW.fileValue("res/xml/backup_rules.xml"))),
                    Triple(1, "data_extraction_rules", listOf(PbW.fileValue(extractionPath))),
                    Triple(2, "network_security_config", listOf(PbW.fileValue(nscPath))),
                ),
                overlayable = setOf(2),
            ),
        )
        assertEquals(setOf(Rule.OVERLAYABLE_RESOURCE), rules(packaged(apk, true)))
    }

    @Test
    fun knownFieldWithWrongWireTypeAndRepeatedSingularFieldAreRejected() {
        val wrongWire = PbW.vi(3, 1) // element name sent as a varint
        val repeated = PbW.str(3, "a") + PbW.str(3, "b")
        for (bytes in listOf(PbW.len(1, wrongWire), PbW.len(1, repeated))) {
            try {
                XmlProto.decode(bytes)
                org.junit.Assert.fail("expected ProtoException")
            } catch (e: ProtoException) {
                assertTrue(e.message!!, e.message!!.contains("wire type") || e.message!!.contains("repeated"))
            }
        }
    }

    @Test
    fun excessiveDepthAndInvalidUtf8AreRejected() {
        var deep = PbW.el("e")
        repeat(70) { deep = PbW.el("e", children = listOf(deep)) }
        try {
            XmlProto.decode(deep)
            org.junit.Assert.fail("expected ProtoException")
        } catch (e: ProtoException) {
            assertTrue(e.message!!.contains("too deep"))
        }
        val badUtf8 = PbW.len(1, PbW.len(3, byteArrayOf(0xff.toByte(), 0xfe.toByte())))
        try {
            XmlProto.decode(badUtf8)
            org.junit.Assert.fail("expected a decoding failure")
        } catch (e: java.nio.charset.CharacterCodingException) {
            // fail closed: checkPackaged and ApkResources turn any exception into XML_REJECTED
        }
    }

    @Test
    fun androidNamespaceAttributeInRuleFileFails() = assertFails("android_ns_attribute", Rule.ANDROID_NS_ATTRIBUTE)

    @Test
    fun androidPathNextToPlainPathFails() {
        val rules = rules(fixture("android_path_instead_of_plain"))
        assertEquals(setOf(Rule.FULL_BACKUP_EXCLUDE_MISSING, Rule.ANDROID_NS_ATTRIBUTE), rules)
    }

    @Test
    fun wrongRootElementInRuleFileFails() {
        assertFails("root_unexpected_extraction", Rule.XML_ROOT_UNEXPECTED)
        assertFails("root_unexpected_backup", Rule.XML_ROOT_UNEXPECTED)
        val namespaced = rules(fixture("root_namespaced"))
        assertEquals(setOf(Rule.XML_ROOT_UNEXPECTED, Rule.XML_FOREIGN_NAMESPACE), namespaced)
    }

    private val prv = "http://schemas.android.com/apk/prv/res/android"
    private val prvPrefix = "n" + Integer.toHexString(prv.hashCode())

    private fun manifestApk(apk: String = "clean-release", build: () -> ByteArray) = proto(apk).with("AndroidManifest.xml", build())

    @Test
    fun prvDebuggableCannotHideAReleaseDebuggable() {
        val m = manifestApk { application(extraAttrs = listOf(PbW.attr("debuggable", ns = prv, bool = true, id = 0x0101000f))) }
        assertEquals(
            listOf(
                Violation(Rule.MANIFEST_FOREIGN_NAMESPACE_ATTRIBUTE, "manifest attribute $prvPrefix:debuggable in $prv on <application>"),
                Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "attribute $prvPrefix:debuggable on <application> carries resource id 0x0101000f reserved for android:debuggable"),
            ),
            packaged(m, true),
        )
    }

    @Test
    fun prvAttributeFirstCannotShadowTheAndroidOne() {
        val m = manifestApk {
            application(allowBackup = listOf(PbW.attr("allowBackup", ns = prv, bool = true, id = 0x01010280), PbW.androidAttr("allowBackup", bool = false)))
        }
        assertEquals(
            listOf(
                Violation(Rule.MANIFEST_FOREIGN_NAMESPACE_ATTRIBUTE, "manifest attribute $prvPrefix:allowBackup in $prv on <application>"),
                Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "attributes android:allowBackup, $prvPrefix:allowBackup on <application> share resource id 0x01010280"),
                Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "attribute $prvPrefix:allowBackup on <application> carries resource id 0x01010280 reserved for android:allowBackup"),
            ),
            packaged(m, true),
        )
    }

    @Test
    fun prvNetworkSecurityConfigIsRejected() {
        val m = manifestApk { application(extraAttrs = listOf(PbW.attr("networkSecurityConfig", ns = prv, ref = 0x7f010003, id = 0x01010527))) }
        assertEquals(
            listOf(
                Violation(Rule.MANIFEST_FOREIGN_NAMESPACE_ATTRIBUTE, "manifest attribute $prvPrefix:networkSecurityConfig in $prv on <application>"),
                Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "attributes android:networkSecurityConfig, $prvPrefix:networkSecurityConfig on <application> share resource id 0x01010527"),
                Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "attribute $prvPrefix:networkSecurityConfig on <application> carries resource id 0x01010527 reserved for android:networkSecurityConfig"),
            ),
            packaged(m, true),
        )
    }

    @Test
    fun prvNameOnAPermissionCannotHideRecordAudio() {
        val permission = PbW.el(
            "uses-permission",
            attrs = listOf(
                PbW.androidAttr("name", value = "android.permission.ACCESS_COARSE_LOCATION", id = 0x01010003),
                PbW.attr("name", ns = prv, value = "android.permission.RECORD_AUDIO", id = 0x01010003),
            ),
        )
        val m = manifestApk { application(extraChildren = listOf(permission)) }
        assertEquals(
            listOf(
                Violation(Rule.MANIFEST_FOREIGN_NAMESPACE_ATTRIBUTE, "manifest attribute $prvPrefix:name in $prv on <uses-permission>"),
                Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "attributes android:name, $prvPrefix:name on <uses-permission> share resource id 0x01010003"),
                Violation(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH, "attribute $prvPrefix:name on <uses-permission> carries resource id 0x01010003 reserved for android:name"),
            ),
            packaged(m, true),
        )
    }

    private fun permissionTag(tag: String, name: ByteArray) = PbW.el(tag, attrs = listOf(name))

    private fun literalName(value: String) = PbW.attr("name", ns = ManifestHygieneChecker.ANDROID_NS, value = value, id = 0x01010003)

    @Test
    fun packagedPermissionOutsideTheAllowlistFailsForEveryTag() {
        for (tag in ManifestHygieneChecker.PERMISSION_TAGS) {
            val m = manifestApk { application(extraChildren = listOf(permissionTag(tag, literalName("android.permission.READ_SMS")))) }
            assertEquals(listOf(Violation(Rule.PERMISSION_NOT_ALLOWED, "android.permission.READ_SMS")), packaged(m, true))
        }
        val allowed = manifestApk {
            application(extraChildren = listOf(permissionTag("uses-permission-sdk-m", literalName("android.permission.ACCESS_COARSE_LOCATION"))))
        }
        assertEquals(emptyList<Violation>(), packaged(allowed, true))
    }

    @Test
    fun packagedPermissionNameThatIsAReferenceFails() {
        val reference = PbW.attr("name", ns = ManifestHygieneChecker.ANDROID_NS, ref = 0x7f0b0001, id = 0x01010003)
        val m = manifestApk { application(extraChildren = listOf(permissionTag("uses-permission", reference))) }
        assertEquals(
            listOf(Violation(Rule.PERMISSION_NAME_NOT_LITERAL, "<uses-permission> android:name is not a literal string (@0x7f0b0001)")),
            packaged(m, true),
        )
    }

    @Test
    fun packagedExportedComponentFailsAndBooleanFalseIsNotExported() {
        fun service(exported: ByteArray?, vararg children: ByteArray) = PbW.el(
            "service",
            attrs = listOfNotNull(PbW.attr("name", ns = ManifestHygieneChecker.ANDROID_NS, value = "com.example.lib.Svc", id = 0x01010003), exported),
            children = children.toList(),
        )
        fun withService(el: ByteArray) = manifestApk {
            PbW.el(
                "manifest",
                children = listOf(
                    PbW.el(
                        "application",
                        attrs = listOf(
                            PbW.androidAttr("allowBackup", bool = false),
                            PbW.androidAttr("usesCleartextTraffic", bool = false),
                            PbW.androidAttr("networkSecurityConfig", ref = 0x7f010002),
                            PbW.androidAttr("dataExtractionRules", ref = 0x7f010001),
                            PbW.androidAttr("fullBackupContent", ref = 0x7f010000),
                        ),
                        children = listOf(el),
                    ),
                ),
            )
        }
        val exportedAttr = { v: Boolean -> PbW.attr("exported", ns = ManifestHygieneChecker.ANDROID_NS, bool = v, id = 0x01010010) }
        assertEquals(emptyList<Violation>(), packaged(withService(service(exportedAttr(false))), true))
        assertEquals(
            listOf(Violation(Rule.EXPORTED_COMPONENT_NOT_ALLOWED, "service:com.example.lib.Svc")),
            packaged(withService(service(exportedAttr(true))), true),
        )
        val stringOnly = PbW.attr("exported", ns = ManifestHygieneChecker.ANDROID_NS, value = "false", id = 0x01010010)
        assertEquals(
            listOf(Violation(Rule.EXPORTED_COMPONENT_NOT_ALLOWED, "service:com.example.lib.Svc")),
            packaged(withService(service(stringOnly)), true),
        )
        assertEquals(
            listOf(Violation(Rule.EXPORTED_COMPONENT_NOT_ALLOWED, "service:com.example.lib.Svc")),
            packaged(withService(service(null, PbW.el("intent-filter"))), true),
        )
    }

    @Test
    fun packagedNetworkConfigDebugCompanionFails() {
        val table = PbW.table(
            listOf(
                Triple(0, "backup_rules", listOf(PbW.fileValue("res/xml/backup_rules.xml"))),
                Triple(1, "data_extraction_rules", listOf(PbW.fileValue(extractionPath))),
                Triple(2, "network_security_config", listOf(PbW.fileValue(nscPath))),
                Triple(3, "network_security_config_debug", listOf(PbW.fileValue(nscPath))),
            ),
        )
        val apk = proto("clean-release").with("resources.pb", table)
        assertEquals(
            listOf(Violation(Rule.NETWORK_CONFIG_DEBUG_RESOURCE, "@xml/network_security_config_debug exists next to @xml/network_security_config")),
            packaged(apk, true),
        )
    }

    @Test
    fun packagedCertificateTransparencyMustBeCompiledTrueOutsideDebugOverrides() {
        fun ct(value: Boolean) = PbW.el("certificateTransparency", attrs = listOf(PbW.attr("enabled", bool = value)))
        val off = proto("clean-release").with(nscPath, nscDoc(PbW.el("base-config", attrs = listOf(PbW.attr("cleartextTrafficPermitted", bool = false)), children = listOf(anchors(cert("system")), ct(false))), debugOverrides))
        assertEquals(listOf(Violation(Rule.CERTIFICATE_TRANSPARENCY_DISABLED, "certificateTransparency enabled is false")), packaged(off, true))
        val on = proto("clean-release").with(nscPath, nscDoc(PbW.el("base-config", attrs = listOf(PbW.attr("cleartextTrafficPermitted", bool = false)), children = listOf(anchors(cert("system")), ct(true))), debugOverrides))
        assertEquals(emptyList<Violation>(), packaged(on, true))
        val sourceOnly = PbW.el("certificateTransparency", attrs = listOf(PbW.attr("enabled", value = "true")))
        val str = proto("clean-release").with(nscPath, nscDoc(PbW.el("base-config", attrs = listOf(PbW.attr("cleartextTrafficPermitted", bool = false)), children = listOf(anchors(cert("system")), sourceOnly)), debugOverrides))
        assertEquals(listOf(Violation(Rule.CERTIFICATE_TRANSPARENCY_DISABLED, "certificateTransparency enabled is <string:true>")), packaged(str, true))
    }

    @Test
    fun toolsAttributeAndForeignElementAreRejectedInThePackagedManifest() {
        val tools = manifestApk { application(extraAttrs = listOf(PbW.attr("node", ns = ManifestHygieneChecker.TOOLS_NS, value = "merge"))) }
        assertEquals(setOf(Rule.MANIFEST_FOREIGN_NAMESPACE_ATTRIBUTE), rules(packaged(tools, true)))
        val element = manifestApk { application(extraChildren = listOf(PbW.el("thing", ns = "urn:z"))) }
        assertEquals(setOf(Rule.MANIFEST_FOREIGN_NAMESPACE_ATTRIBUTE), rules(packaged(element, true)))
    }

    @Test
    fun androidAttributeWithTheWrongOrNoResourceIdIsRejected() {
        val wrong = manifestApk { application(allowBackup = listOf(PbW.androidAttr("allowBackup", bool = false, id = 0x01010001))) }
        assertEquals(setOf(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH), rules(packaged(wrong, true)))
        val none = manifestApk { application(allowBackup = listOf(PbW.attr("allowBackup", ns = ManifestHygieneChecker.ANDROID_NS, bool = false))) }
        assertEquals(setOf(Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH), rules(packaged(none, true)))
    }

    @Test
    fun prvDebuggableInTheMergedTextManifestFails() = assertFails("manifest_prv_debuggable", Rule.MANIFEST_FOREIGN_NAMESPACE_ATTRIBUTE, release = true)

    @Test
    fun prvAttributeFirstInTheMergedTextManifestFails() = assertFails("manifest_prv_allowbackup_first", Rule.MANIFEST_FOREIGN_NAMESPACE_ATTRIBUTE)

    @Test
    fun prvNetworkSecurityConfigInTheMergedTextManifestFails() = assertFails("manifest_prv_nsc", Rule.MANIFEST_FOREIGN_NAMESPACE_ATTRIBUTE)

    @Test
    fun prvNameOnAPermissionInTheMergedTextManifestFails() = assertFails("manifest_prv_permission_name", Rule.MANIFEST_FOREIGN_NAMESPACE_ATTRIBUTE)

    @Test
    fun toolsAttributeIsAllowedInTheMergedTextManifestOnly() = assertEquals(emptyList<Violation>(), fixture("manifest_tools_attr"))

    @Test
    fun variantSettingsAreReadStrictly() {
        val props = mapOf(
            "hygiene.variant.freeDebug.release" to "false",
            "hygiene.variant.freeDebug.manifest" to "/a;b|c/m.xml",
            "hygiene.variant.freeDebug.resources" to "/a;b|c/r.ap_",
        )
        val v = Variant.read("freeDebug", props::get)
        assertEquals(false, v.release)
        assertEquals("/a;b|c/m.xml", v.manifest)
        for (bad in listOf("yes", "True", "", "1")) {
            try {
                Variant.read("freeDebug", (props + ("hygiene.variant.freeDebug.release" to bad))::get)
                org.junit.Assert.fail("expected a failure for release=$bad")
            } catch (e: IllegalArgumentException) {
                assertTrue(e.message!!.contains("true or false"))
            }
        }
    }

    /** End to end on the real build: every variant AGP reports, with its packaged manifest and resources. */
    @Test
    fun everyBuiltVariantPasses() {
        val names = System.getProperties().stringPropertyNames()
            .filter { it.startsWith("hygiene.variant.") && it.endsWith(".release") }
            .map { it.removePrefix("hygiene.variant.").removeSuffix(".release") }.sorted()
        val variants = names.map { Variant.read(it, System::getProperty) }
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

/** One variant as passed by `androidComponents.onVariants`, one system property per setting. */
data class Variant(val name: String, val release: Boolean, val manifest: String, val resources: String) {
    companion object {
        fun read(name: String, get: (String) -> String?): Variant {
            fun value(key: String) = requireNotNull(get("hygiene.variant.$name.$key")) { "missing hygiene.variant.$name.$key" }
            val release = when (val token = value("release")) {
                "true" -> true
                "false" -> false
                else -> throw IllegalArgumentException("hygiene.variant.$name.release must be true or false, was '$token'")
            }
            return Variant(name, release, value("manifest"), value("resources"))
        }
    }
}
