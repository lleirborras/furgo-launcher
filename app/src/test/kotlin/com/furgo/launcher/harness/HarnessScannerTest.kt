package com.furgo.launcher.harness

import com.furgo.launcher.harness.ArtifactBuilders.El
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** Planted violations for the release harness check. Covers REQ-ENG-014. */
class HarnessScannerTest {
    private lateinit var dir: File

    @Before fun setUp() { dir = Files.createTempDirectory("harness").toFile() }
    @After fun tearDown() { dir.deleteRecursively() }

    private val rules = RuleSet.fromProperty()

    private fun cp(facts: List<String>) = ClasspathFacts.check("v", facts, rules)

    private fun scan(entries: Map<String, ByteArray>, debugOnly: Set<String> = emptySet()) =
        ReleaseApkScanner.scan(ArtifactBuilders.apk(File(dir, "app-release.apk"), entries), debugOnly, rules)

    private fun findings(entries: Map<String, ByteArray>, debugOnly: Set<String> = emptySet()) = scan(entries, debugOnly).findings.map { it.what }

    private fun assertFound(fragment: String, found: List<String>) =
        assertTrue("expected a finding with '$fragment', got $found", found.any { fragment in it })

    private fun assertRejected(entries: Map<String, ByteArray>, fragment: String) {
        try { scan(entries); fail("expected ScanRejected containing '$fragment'") } catch (e: ScanRejected) { assertTrue(e.message, fragment in e.message.orEmpty()) }
    }

    private fun clean() = ArtifactBuilders.cleanEntries()

    @Test fun cleanApkHasNoFindingsAndNonZeroCounts() {
        val s = scan(clean())
        assertEquals(emptyList<Finding>(), s.findings)
        assertEquals(1, s.dexFiles)
        assertEquals(2, s.classes)
        assertEquals(1, s.firstPartyClasses)
        assertEquals(1, s.resourceNames)
        assertEquals(listOf(ComponentRef("activity", "com.furgo.launcher.MainActivity")), s.manifest.components)
    }

    @Test fun simulatedDemoAndReplaySourcesAreNotHarness() {
        val e = ArtifactBuilders.cleanEntries(classes = listOf("com.furgo.launcher.vehicle.SimulatedVehicleSource", "com.furgo.launcher.demo.DemoWidgetProvider", "com.furgo.launcher.vehicle.ReplaySource", "com.furgo.launcher.Latest"))
        assertEquals(emptyList<String>(), findings(e))
    }

    @Test fun harnessClassesInFirstPartyTreeFail() {
        for (c in listOf(
            "com.furgo.launcher.obd.FakeElm327", "com.furgo.launcher.obd.fake.Listener", "com.furgo.launcher.adapter.FakeHeadUnitAdapter",
            "com.furgo.launcher.input.KeyRecorder", "com.furgo.launcher.fault.FaultPlugin", "com.furgo.launcher.test.Anything",
            "com.furgo.launcher.vehicle.EventTimelineCommand", "com.furgo.launcher.MockClock", "com.furgo.launcher.testfixtures.Thing", "com.furgo.launcher.harness.Rig",
            "com.furgo.launcher.testutil.ObdServer", "com.furgo.launcher.obd.Fake2Elm", "com.furgo.launcher.MockedClock", "com.furgo.launcher.FaultInjector",
            "com.furgo.launcher.obd.Elm327Stub", "com.furgo.launcher.DummyAdapter", "com.furgo.launcher.Mock1Adapter", "com.furgo.launcher.Test2Activity", "org.other.obd.FakeServer",
        )) assertFound(c, findings(ArtifactBuilders.cleanEntries(classes = listOf("com.furgo.launcher.core.common.Clock", c))))
    }

    @Test fun testAndDebugLibrariesFailAnywhere() {
        for (c in listOf("org.junit.Test", "junit.framework.TestCase", "org.mockito.Mockito", "io.mockk.MockK", "androidx.test.core.app.ApplicationProvider", "leakcanary.LeakCanary", "org.hamcrest.Matcher", "androidx.compose.ui.tooling.PreviewActivity", "kotlinx.coroutines.test.TestScope", "kotlin.test.Asserter", "androidx.benchmark.Foo", "com.google.common.truth.Truth", "app.cash.turbine.Turbine", "okhttp3.mockwebserver.MockWebServer", "androidx.arch.core.executor.testing.InstantTaskExecutorRule", "androidx.fragment.app.testing.FragmentScenario")) {
            assertFound(c, findings(ArtifactBuilders.cleanEntries(classes = listOf("com.furgo.launcher.core.common.Clock", c))))
        }
    }

    @Test fun libraryWithSimilarPrefixIsNotMatched() {
        assertEquals(emptyList<String>(), findings(ArtifactBuilders.cleanEntries(classes = listOf("com.furgo.launcher.core.common.Clock", "androidx.testing.Other", "junitx.Something", "kotlin.test.Foo"))).filter { "androidx.testing" in it || "junitx" in it })
    }

    @Test fun secondDexIsScanned() {
        val e = clean().also { it["classes2.dex"] = ArtifactBuilders.dex("org.junit.Assert") }
        assertFound("org.junit.Assert", findings(e))
    }

    @Test fun dexHiddenUnderAnotherNameIsScanned() {
        val e = clean().also { it["assets/payload.bin"] = ArtifactBuilders.dex("com.furgo.launcher.obd.FakeElm327") }
        assertFound("FakeElm327", findings(e))
    }

    @Test fun tamperedDexIsRejected() {
        val bad = ArtifactBuilders.dex("com.furgo.launcher.Foo").also { it[0x80] = (it[0x80] + 1).toByte() }
        assertRejected(clean().also { it["classes.dex"] = bad }, "checksum mismatch")
        assertRejected(clean().also { it["classes.dex"] = ByteArray(10) { 'd'.code.toByte() } }, "dex")
        assertRejected(clean().also { it["classes.dex"] = ArtifactBuilders.dex("a.B").copyOf(0x60) }, "shorter than the header")
    }

    @Test fun missingManifestIsRejected() {
        assertRejected(clean().also { it.remove("AndroidManifest.xml") }, "no AndroidManifest.xml")
    }

    @Test fun debugOnlyComponentInReleaseManifestFails() {
        val e = ArtifactBuilders.cleanEntries(elements = listOf(El("activity", ".MainActivity"), El("activity", ".DebugMenuActivity")))
        assertFound("com.furgo.launcher.DebugMenuActivity is declared only in a debug or test source set", findings(e, setOf("com.furgo.launcher.DebugMenuActivity")))
        assertEquals(emptyList<String>(), findings(e))
    }

    @Test fun everyComponentTagIsChecked() {
        for (tag in listOf("activity", "activity-alias", "service", "receiver", "provider")) {
            val e = ArtifactBuilders.cleanEntries(elements = listOf(El(tag, "com.furgo.launcher.Hidden")))
            assertFound("Hidden is declared only in", findings(e, setOf("com.furgo.launcher.Hidden")))
        }
    }

    @Test fun instrumentationInReleaseManifestFails() {
        val e = ArtifactBuilders.cleanEntries(elements = listOf(El("instrumentation", "androidx.test.runner.AndroidJUnitRunner")))
        assertFound("<instrumentation>", findings(e))
    }

    @Test fun harnessNamedComponentFailsEvenWhenNoSourceSetDeclaresIt() {
        val e = ArtifactBuilders.cleanEntries(elements = listOf(El("service", "com.furgo.launcher.fault.FaultPluginService"), El("receiver", "leakcanary.internal.NotificationReceiver")))
        val f = findings(e)
        assertFound("FaultPluginService", f)
        assertFound("NotificationReceiver", f)
    }

    @Test fun nameInAnotherNamespaceIsRejected() {
        val e = clean().also { it["AndroidManifest.xml"] = ArtifactBuilders.axml("com.furgo.launcher", listOf(El("activity", ".X", nameNs = "http://example.com/other"))) }
        assertRejected(e, "in namespace http://example.com/other")
    }

    @Test fun androidNameWithWrongResourceIdIsRejected() {
        val e = clean().also { it["AndroidManifest.xml"] = ArtifactBuilders.axml("com.furgo.launcher", listOf(El("activity", ".X", nameResId = 0x01010001))) }
        assertRejected(e, "without resource id 0x01010003")
    }

    @Test fun componentWithoutNameIsRejected() {
        assertRejected(clean().also { it["AndroidManifest.xml"] = ArtifactBuilders.axml("com.furgo.launcher", listOf(El("activity", null))) }, "without android:name")
    }

    @Test fun truncatedBinaryManifestIsRejected() {
        val m = ArtifactBuilders.axml("com.furgo.launcher", listOf(El("activity", ".X")))
        assertRejected(clean().also { it["AndroidManifest.xml"] = m.copyOf(m.size - 3) }, "AndroidManifest.xml (binary)")
    }

    @Test fun classFilesAndNestedArchivesFail() {
        assertFound(".class file", findings(clean().also { it["a/B.class"] = byteArrayOf(1) }))
        assertFound(".class file", findings(clean().also { it["assets/x.dat"] = byteArrayOf(0xCA.toByte(), 0xFE.toByte(), 0xBA.toByte(), 0xBE.toByte()) }))
        assertFound("nested archive", findings(clean().also { it["assets/lib.jar"] = byteArrayOf(1) }))
        assertFound("nested archive", findings(clean().also { it["assets/lib.dat"] = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4) }))
    }

    @Test fun harnessAssetsAndEntryNamesFail() {
        assertFound("harness word 'fixtures'", findings(clean().also { it["assets/fixtures/obd-session.txt"] = byteArrayOf(1) }))
        assertFound("harness word 'fake'", findings(clean().also { it["assets/fake_elm327.bin"] = byteArrayOf(1) }))
        assertFound("harness word 'test'", findings(clean().also { it["assets/test_data.json"] = byteArrayOf(1) }))
        assertFound("test or debug library 'leakcanary'", findings(clean().also { it["assets/leakcanary.properties"] = byteArrayOf(1) }))
    }

    @Test fun pathRuleAlsoCoversMetaInfAndDexSuffixedNames() {
        assertFound("harness word 'mock'", findings(clean().also { it["META-INF/mock_server.kotlin_module"] = byteArrayOf(1) }))
        assertFound("harness word 'fake'", findings(clean().also { it["lib/fake.dex"] = ArtifactBuilders.dex("com.furgo.launcher.Foo") }))
    }

    @Test fun resEntryNamesCarryNoOriginAndAreNotWordChecked() {
        assertEquals(emptyList<String>(), findings(clean().also { it["res/raw/mock_label.txt"] = byteArrayOf(1) }))
    }

    @Test fun resourceTableKeysOnlyUseLibraryMarkers() {
        assertEquals(emptyList<String>(), findings(ArtifactBuilders.cleanEntries(keys = listOf("app_name", "abc_vector_test", "mock_label", "fake_obd_profile"))))
        assertFound("resource name 'leakcanary_icon'", findings(ArtifactBuilders.cleanEntries(keys = listOf("leakcanary_icon"))))
    }


    @Test fun malformedResourceTableIsRejected() {
        assertRejected(clean().also { it["resources.arsc"] = ArtifactBuilders.arsc("a").copyOf(40) }, "resources.arsc")
    }

    @Test fun unsafeEntryNameIsRejected() {
        assertRejected(clean().also { it["../evil.txt"] = byteArrayOf(1) }, "unsafe entry name")
    }

    @Test fun notAnArchiveIsRejected() {
        val f = File(dir, "bad.apk").also { it.writeText("not a zip") }
        try { ReleaseApkScanner.scan(f, emptySet(), rules); fail() } catch (e: ScanRejected) { assertTrue(e.message, "unreadable archive" in e.message.orEmpty()) }
    }

    // Source-set manifests.

    private fun srcManifest(set: String, vararg comps: String, ns: String = "android") {
        val body = comps.joinToString("\n") { "<activity $ns:name=\"$it\"/>" }
        File(dir, "src/$set/AndroidManifest.xml").also { it.parentFile?.mkdirs() }.writeText(
            "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" xmlns:x=\"http://example.com/x\"><application>$body</application></manifest>",
        )
    }

    @Test fun debugAndTestOnlyComponentsAreCollected() {
        srcManifest("main", ".MainActivity")
        srcManifest("debug", ".DebugMenuActivity", ".MainActivity")
        srcManifest("androidTest", ".TestHostActivity")
        srcManifest("test", ".UnitHostActivity")
        srcManifest("freeDebug", ".FlavorDebugActivity")
        srcManifest("release", ".ReleaseActivity")
        val r = SourceSetManifests.debugOnlyComponents(File(dir, "src"), "com.furgo.launcher")
        assertEquals(
            setOf("com.furgo.launcher.DebugMenuActivity", "com.furgo.launcher.TestHostActivity", "com.furgo.launcher.UnitHostActivity", "com.furgo.launcher.FlavorDebugActivity"),
            r.debugOnly,
        )
        assertTrue("main" in r.setsRead && "debug" in r.setsRead)
    }

    @Test fun sourceSetManifestWithWrongNamespaceIsRejected() {
        srcManifest("debug", ".X", ns = "x")
        try { SourceSetManifests.debugOnlyComponents(File(dir, "src"), "com.furgo.launcher"); fail() } catch (e: ScanRejected) { assertTrue(e.message, "not in the android namespace" in e.message.orEmpty()) }
    }

    @Test fun doctypeInManifestIsRejected() {
        val xml = "<!DOCTYPE manifest [<!ENTITY a 'b'>]><manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"/>"
        try { ManifestXml.read(xml.toByteArray(), "m"); fail() } catch (e: ScanRejected) { assertTrue(e.message, "not well-formed" in e.message.orEmpty()) }
    }

    @Test fun mergedManifestComponentsAreChecked() {
        val xml = """<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.furgo.launcher">
            <application><activity android:name=".DebugMenuActivity"/><provider android:name="leakcanary.internal.LeakCanaryFileProvider"/></application>
            <instrumentation android:name="androidx.test.runner.AndroidJUnitRunner"/></manifest>"""
        val f = ManifestRules.check("merged", ManifestXml.read(xml.toByteArray(), "m"), setOf("com.furgo.launcher.DebugMenuActivity"), rules).map { it.what }
        assertFound("DebugMenuActivity is declared only", f)
        assertFound("LeakCanaryFileProvider", f)
        assertFound("<instrumentation>", f)
    }

    // Classpath facts.

    private fun enc(vararg facts: String) = ClasspathFacts.decode(facts.joinToString("\n"))

    private val cleanFacts = arrayOf(
        "root:project :app", "component:org.jetbrains.kotlin:kotlin-stdlib:2.4.21", "variant:org.jetbrains.kotlin:kotlin-stdlib:2.4.21|releaseRuntimeElements-published",
        "capability:org.jetbrains.kotlin:kotlin-stdlib:2.4.21|org.jetbrains.kotlin:kotlin-stdlib:2.4.21", "artifact:org.jetbrains.kotlin:kotlin-stdlib:2.4.21|kotlin-stdlib-2.4.21.jar",
        "declared:androidx.core:core-ktx|",
    )

    @Test fun cleanClasspathHasNoFindings() {
        assertEquals(emptyList<Finding>(), cp(enc(*cleanFacts)))
        assertEquals(emptyList<String>(), ClasspathFacts.nonVacuity(enc(*cleanFacts)))
    }

    @Test fun faultPluginModuleOnClasspathFails() {
        assertFound("harness word 'fault+plugin'", cp(enc(*cleanFacts, "component:project :fault-plugin")).map { it.what })
        assertFound("harness word 'fault+plugin'", cp(enc(*cleanFacts, "declared:project :tools:fault-plugin|")).map { it.what })
    }

    @Test fun testFixturesArtifactOnClasspathFails() {
        val f = cp(enc(*cleanFacts, "capability:project :vehicle-obd|com.furgo:vehicle-obd-test-fixtures:unspecified", "variant:project :vehicle-obd|testFixturesRuntimeElements", "artifact:project :vehicle-obd|vehicle-obd-test-fixtures.jar")).map { it.what }
        assertFound("test-fixtures capability", f)
        assertFound("harness variant", f)
        assertFound("artifact vehicle-obd-test-fixtures.jar", f)
        assertFound("test-fixtures artifact", cp(enc(*cleanFacts, "declared:project :vehicle-obd|com.furgo:vehicle-obd-test-fixtures")).map { it.what })
    }

    @Test fun testAndLeakLibrariesOnClasspathFail() {
        for (c in listOf("junit:junit:4.13.2", "org.mockito:mockito-core:5.0.0", "com.squareup.leakcanary:leakcanary-android:2.14", "androidx.test.espresso:espresso-core:3.5.1", "androidx.compose.ui:ui-test-manifest:1.7.0", "androidx.compose.ui:ui-tooling:1.7.0")) {
            assertFound("test or debug library", cp(enc(*cleanFacts, "component:$c")).map { it.what })
        }
        assertEquals(emptyList<Finding>(), cp(enc(*cleanFacts, "component:androidx.compose.ui:ui:1.7.0", "component:androidx.testing:other:1")))
    }

    @Test fun factsAreOnePerLine() {
        assertEquals(listOf("component:a,b;c|d", "root:x"), enc("component:a,b;c|d", "root:x"))
    }

    @Test fun harnessApplicationClassAndTestLibraryFail() {
        val e = ArtifactBuilders.cleanEntries(elements = listOf(El("application", "com.furgo.launcher.FakeApplication"), El("uses-library", "android.test.runner")))
        val f = findings(e)
        assertFound("FakeApplication", f)
        assertFound("android.test.runner is a test library", f)
        val ok = ArtifactBuilders.cleanEntries(elements = listOf(El("application", ".LauncherApplication"), El("uses-library", "org.apache.http.legacy")))
        assertEquals(emptyList<String>(), findings(ok))
    }

    @Test fun applicationClassDeclaredOnlyInDebugSourceSetFails() {
        val e = ArtifactBuilders.cleanEntries(elements = listOf(El("application", ".DebugApplication")))
        assertFound("DebugApplication is declared only", findings(e, setOf("com.furgo.launcher.DebugApplication")))
    }

    @Test fun emptyClasspathIsVacuous() {
        assertEquals(2, ClasspathFacts.nonVacuity(emptyList()).size)
        assertFalse(ClasspathFacts.nonVacuity(enc("root:project :app", "component:project :app")).isNotEmpty())
    }

    @Test fun unknownFactKindIsRejected() {
        try { cp(listOf("bogus:x")); fail() } catch (e: ScanRejected) { assertTrue(e.message, "unknown classpath fact" in e.message.orEmpty()) }
    }
}
