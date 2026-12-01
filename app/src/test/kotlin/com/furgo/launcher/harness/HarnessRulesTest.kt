package com.furgo.launcher.harness

import com.furgo.launcher.harness.ArtifactBuilders.El
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** Name rules, rule file format, source names, classpath names and parser hardening. Covers REQ-ENG-014. */
class HarnessRulesTest {
    private lateinit var dir: File
    private val rules = RuleSet.fromProperty()

    @Before fun setUp() { dir = Files.createTempDirectory("harness-rules").toFile() }
    @After fun tearDown() { dir.deleteRecursively() }

    private fun cls(name: String) = rules.classProblem(name)

    private fun rejected(fragment: String, block: () -> Unit) {
        try { block(); fail("expected ScanRejected containing '$fragment'") } catch (e: ScanRejected) { assertTrue(e.message, fragment in e.message.orEmpty()) }
    }

    // Name rules: consecutive words, not substrings.

    @Test fun legitimateNamesWithHarnessLettersAreNotFlagged() {
        for (n in listOf(
            "com.furgo.launcher.plugin.DefaultPluginRegistry", "com.furgo.launcher.HotkeyRecorder", "com.furgo.launcher.MonkeyRecorder",
            "com.furgo.launcher.Latest", "com.furgo.launcher.Attestation", "com.furgo.launcher.Contest", "com.furgo.launcher.latest.Screen",
            "com.furgo.launcher.attestation.Verifier", "com.furgo.launcher.contest.Entry", "com.furgo.launcher.vehicle.SimulatedVehicleSource",
        )) assertNull(n, cls(n))
        for (path in listOf("res/drawable/default_plugin_icon.xml", "assets/latest/data.json", "res/xml/attestation_rules.xml", "assets/contest.json")) assertNull(path, rules.harnessWord(path))
    }

    @Test fun harnessNamesAreFlagged() {
        for (n in listOf(
            "com.furgo.launcher.testutil.ObdServer", "com.furgo.launcher.obd.Fake2Elm", "com.furgo.launcher.MockedClock", "com.furgo.launcher.FaultInjector",
            "com.furgo.launcher.obd.Elm327Stub", "com.furgo.launcher.DummyAdapter", "com.furgo.launcher.Mock1Adapter", "com.furgo.launcher.Test2Activity",
            "com.furgo.launcher.FaultPlugin", "com.furgo.launcher.fault_plugin.Entry", "com.furgo.launcher.KeyRecorder", "com.furgo.launcher.emulatorbridge.Bridge",
            "com.furgo.launcher.fakes.Elm", "com.furgo.launcher.stubs.Elm", "com.furgo.launcher.fixturesupport.Data", "com.other.vehicle.EventTimelineCommand",
        )) assertNotNull(n, cls(n))
    }

    @Test fun domainWordsAreFlaggedAndTheAllowlistIsTheEscapeHatch() {
        for (n in listOf("com.furgo.launcher.WiringHarnessInfo", "com.furgo.launcher.SelfTestScreen", "com.furgo.launcher.TestConnectionAction")) assertNotNull(n, cls(n))
        val text = File(System.getProperty("harness.rules")).readText() + "allow com.furgo.launcher.SelfTestScreen\nallow com.furgo.launcher.diag.*\n"
        val allowed = RuleSet.parse(text, "inline")
        assertNull(allowed.classProblem("com.furgo.launcher.SelfTestScreen"))
        assertNull(allowed.classProblem("com.furgo.launcher.diag.TestConnectionAction"))
        assertNotNull(allowed.classProblem("com.furgo.launcher.WiringHarnessInfo"))
        assertNotNull(allowed.classProblem("com.furgo.launcher.SelfTestScreen2"))
    }

    @Test fun tokensSplitCamelCaseAndDigits() {
        assertEquals(listOf("fake", "2", "elm"), Names.tokens("Fake2Elm"))
        assertEquals(listOf("elm", "327", "stub"), Names.tokens("Elm327Stub"))
        assertEquals(listOf("mock", "1", "adapter"), Names.tokens("Mock1Adapter"))
        assertEquals(listOf("test", "2", "activity"), Names.tokens("Test2Activity"))
        assertEquals(listOf("hotkey", "recorder"), Names.tokens("HotkeyRecorder"))
    }

    @Test fun sourceSetNamesAreMatchedAsWords() {
        for (n in listOf("latest", "attestation", "contest")) assertEquals(n, false, Names.isDebugOrTestSet(n))
        for (n in listOf("debug", "test", "androidTest", "testDebug", "freeDebug", "testFixtures", "unitTest")) assertEquals(n, true, Names.isDebugOrTestSet(n))
    }

    @Test fun runtimePackagesAreExemptFromTheWordRuleButNotTheLibraryRule() {
        assertNull(cls("androidx.annotation.VisibleForTesting"))
        assertNull(cls("kotlin.jvm.internal.TestHelperInternal"))
        assertNotNull(cls("androidx.test.core.ApplicationProvider"))
        assertNotNull(cls("kotlin.test.Asserter"))
    }

    // Rule file.

    private val minimal = """
        word fake
        phrase fault+plugin
        prefix test
        project-word benchmark
        library-group junit
        library-package junit
        library-path junit
        runtime-package kotlin
    """.trimIndent() + "\n"

    @Test fun minimalRuleFileParses() { RuleSet.parse(minimal, "m") }

    @Test fun ruleFileFailsClosed() {
        rejected("not found") { RuleSet.load(File(dir, "missing.txt")) }
        rejected("no entries") { RuleSet.parse("# only a comment\n", "m") }
        rejected("no entries") { RuleSet.parse(minimal.replace("word fake\n", ""), "m") }
        rejected("expected 'kind value'") { RuleSet.parse(minimal + "word fake2 extra\n", "m") }
        rejected("expected 'kind value'") { RuleSet.parse(minimal + "word\n", "m") }
        rejected("unknown kind") { RuleSet.parse(minimal + "wrod foo\n", "m") }
        rejected("malformed word") { RuleSet.parse(minimal + "word Foo\n", "m") }
        rejected("malformed phrase") { RuleSet.parse(minimal + "phrase lonely\n", "m") }
        rejected("duplicate") { RuleSet.parse(minimal + "word fake\n", "m") }
        rejected("non-ASCII") { RuleSet.parse(minimal + "word f\u00e4ke\n", "m") }
        rejected("non-ASCII") { RuleSet.parse("\uFEFF" + minimal, "m") }
        rejected("malformed allow") { RuleSet.parse(minimal + "allow a*b\n", "m") }
        rejected("malformed library-package") { RuleSet.parse(minimal + "library-package a..b\n", "m") }
        rejected("malformed word") { RuleSet.parse(minimal + "word a#b\n", "m") }
    }

    @Test fun propertyIsRequired() {
        val old = System.getProperty("harness.rules")
        System.clearProperty("harness.rules")
        try { rejected("harness.rules is not set") { RuleSet.fromProperty() } } finally { System.setProperty("harness.rules", old) }
    }

    // First-party resource and asset names.

    private fun write(path: String) { File(dir, path).also { it.parentFile.mkdirs() }.writeText("x") }

    @Test fun sourceResourceNamesAreChecked() {
        write("src/main/res/xml/network_security_config.xml")
        write("src/main/res/raw/fake_obd.txt")
        write("src/main/assets/fixtures/session.txt")
        write("src/latest/res/xml/attestation.xml")
        write("src/contest/assets/contest.json")
        write("src/debug/res/raw/fake_debug_only.txt")
        write("src/androidTest/assets/fixtures/x.txt")
        val r = SourceResources.scan(File(dir, "src"), rules)
        assertEquals(5, r.filesScanned)
        assertEquals(setOf("src/main/res/raw/fake_obd.txt", "src/main/assets/fixtures/session.txt"), r.findings.map { it.where }.toSet())
    }

    @Test fun emptySourceTreeScansNothing() {
        File(dir, "src/main").mkdirs()
        assertEquals(0, SourceResources.scan(File(dir, "src"), rules).filesScanned)
    }

    // Classpath names.

    private fun cp(vararg facts: String) = ClasspathFacts.check("v", ClasspathFacts.decode(facts.joinToString("\n")), rules).map { it.what }

    @Test fun projectPathSegmentsAreChecked() {
        for (p in listOf(":test-support", ":harness", ":fake-elm327", ":testing", ":test-plugins:fault", ":benchmark", ":tools:fault-plugin", ":a:stub-obd")) {
            assertTrue(p, cp("component:project $p").isNotEmpty())
            assertTrue(p, cp("declared:project $p|").isNotEmpty())
        }
        for (p in listOf(":app", ":core:common", ":vehicle-obd", ":default-plugin", ":latest", ":plugin-sdk")) assertEquals(p, emptyList<String>(), cp("component:project $p"))
    }

    @Test fun moreTestLibrariesAndArtifactNamesFail() {
        for (c in listOf(
            "org.jetbrains.kotlinx:kotlinx-coroutines-test-jvm:1.9.0", "org.jetbrains.kotlin:kotlin-test:2.4.21", "androidx.benchmark:benchmark-macro:1.3.0",
            "com.google.truth:truth:1.4.0", "org.assertj:assertj-core:3.26.0", "com.squareup.okhttp3:mockwebserver:4.12.0", "com.squareup.okhttp3:mockwebserver3:5.0.0",
            "app.cash.turbine:turbine:1.1.0", "androidx.arch.core:core-testing:2.2.0", "androidx.fragment:fragment-testing:1.8.0", "androidx.room:room-testing:2.6.0",
            "androidx.work:work-testing:2.9.0", "com.example:some-test-utils:1.0", "com.example:testing-tools:1.0", "com.example:obd-test:1.0",
        )) assertTrue(c, cp("component:$c").isNotEmpty())
        assertTrue(cp("artifact:com.example:x:1|obd-test-1.0.jar").isNotEmpty())
        assertTrue(cp("artifact:com.example:x:1|core-testing-2.2.0.aar").isNotEmpty())
    }

    @Test fun plannedRuntimeDependenciesAreNotFlagged() {
        for (c in listOf(
            "org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0", "org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0", "org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.0",
            "androidx.core:core:1.15.0", "androidx.annotation:annotation:1.9.0", "androidx.profileinstaller:profileinstaller:1.4.0", "org.jetbrains.kotlin:kotlin-stdlib:2.4.21",
            "androidx.core:core-ktx:1.15.0", "androidx.lifecycle:lifecycle-runtime:2.8.0",
        )) assertEquals(c, emptyList<String>(), cp("component:$c", "declared:${c.substringBeforeLast(':')}|", "artifact:$c|${c.substringAfter(':').replace(':', '-')}.jar"))
    }

    // Wiring facts and R8 mapping.

    @Test fun mappingFileOriginalNamesAreRecovered() {
        val text = "# compiler: R8\ncom.furgo.launcher.obd.FakeElm327 -> a.a:\n    int field -> a\ncom.furgo.launcher.Main -> a.b:\n"
        assertEquals(listOf("com.furgo.launcher.obd.FakeElm327", "com.furgo.launcher.Main"), MappingFile.originalClasses(text))
        assertTrue(MappingFile.originalClasses(text).any { cls(it) != null })
    }

    // Parser hardening.

    private fun pkgEntries(vararg elements: El, utf8: Boolean = false, padding: List<String> = emptyList()) =
        ArtifactBuilders.cleanEntries().also { it["AndroidManifest.xml"] = ArtifactBuilders.axml("com.furgo.launcher", elements.toList(), utf8, padding) }

    private fun scan(entries: Map<String, ByteArray>) = ReleaseApkScanner.scan(ArtifactBuilders.apk(File(dir, "a.apk"), entries), emptySet(), rules)

    @Test fun utf8StringPoolsAreRead() {
        val s = scan(pkgEntries(El("activity", ".MainActivity"), El("service", "com.furgo.launcher.FaultPluginService"), utf8 = true))
        assertEquals(listOf("com.furgo.launcher.MainActivity", "com.furgo.launcher.FaultPluginService"), s.manifest.components.map { it.name })
        assertTrue(s.findings.any { "FaultPluginService" in it.what })
    }

    @Test fun twoByteLengthPrefixesAreRead() {
        val long = "com.furgo.launcher." + "a".repeat(150) + ".FakeThing"
        for (utf8 in listOf(true, false)) {
            val s = scan(pkgEntries(El("activity", long), utf8 = utf8))
            assertEquals(long, s.manifest.components.single().name)
            assertTrue(s.findings.any { "FakeThing" in it.what })
        }
    }

    @Test fun rawStringIndexThatDiffersFromTypedDataIsRejected() {
        rejected("raw string index") { scan(pkgEntries(El("activity", ".MainActivity", rawDelta = 1))) }
    }

    @Test fun attributeWithNameResourceIdUnderAnotherNameIsRejected() {
        // Resource id 0x01010003 is android:name; the same id on any other attribute name or namespace is rejected.
        rejected("namespace") { scan(pkgEntries(El("activity", ".X", nameNs = "http://example.com/other"))) }
    }

    @Test fun truncatedAndOversizedLengthsAreRejectedNotThrown() {
        val m = ArtifactBuilders.axml("com.furgo.launcher", listOf(El("activity", ".X")))
        for (cut in listOf(10, 20, 40, 60, m.size / 2, m.size - 1)) {
            val bad = m.copyOf(cut)
            java.nio.ByteBuffer.wrap(bad).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(4, cut)
            try { AxmlReader.read(bad); fail("cut $cut") } catch (e: ScanRejected) { /* expected */ }
        }
        // A string-pool entry whose length prefix points past the pool must be a ScanRejected, not an index exception.
        val pool = ArtifactBuilders.stringPool(listOf("name"), utf8 = false)
        val hostile = pool.copyOf().also { java.nio.ByteBuffer.wrap(it).order(java.nio.ByteOrder.LITTLE_ENDIAN).putShort(32, 0x7fff.toShort()) }
        val b = Bin(hostile, "t")
        rejected("outside") { StringPools.read(b, 0, hostile.size.toLong(), "t").also { it.forEach { s -> s.length } } }
    }

    @Test fun zipEntryLargerThanTheCapIsRejectedWhateverTheHeaderSays() {
        // The cap applies to the bytes read from the stream, not to ZipEntry.size.
        val f = ArtifactBuilders.apk(File(dir, "b.apk"), ArtifactBuilders.cleanEntries())
        assertEquals(3, ReleaseApkScanner.scan(f, emptySet(), rules).entries)
        rejected("is larger than 100 bytes") { ReleaseApkScanner.scan(f, emptySet(), rules, maxEntry = 100) }
    }

    @Test fun malformedUtf8InADexStringIsRejected() {
        val dex = ArtifactBuilders.dex("com.furgo.launcher.Foo")
        val i = String(dex, Charsets.ISO_8859_1).indexOf("Foo;")
        dex[i] = 0xC0.toByte(); dex[i + 1] = 0xFF.toByte()
        // Fix the checksums so only the string content is wrong.
        val sha = java.security.MessageDigest.getInstance("SHA-1").digest(dex.copyOfRange(32, dex.size))
        System.arraycopy(sha, 0, dex, 12, 20)
        val adler = java.util.zip.Adler32().apply { update(dex, 12, dex.size - 12) }
        java.nio.ByteBuffer.wrap(dex).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(8, adler.value.toInt())
        rejected("malformed UTF-8") { DexReader.classNames(dex, "d") }
    }

    @Test fun dexTypeTableBeyondTheFileIsRejected() {
        val dex = ArtifactBuilders.dex("a.B")
        java.nio.ByteBuffer.wrap(dex).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(0x40, Int.MAX_VALUE)
        val sha = java.security.MessageDigest.getInstance("SHA-1").digest(dex.copyOfRange(32, dex.size))
        System.arraycopy(sha, 0, dex, 12, 20)
        val adler = java.util.zip.Adler32().apply { update(dex, 12, dex.size - 12) }
        java.nio.ByteBuffer.wrap(dex).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(8, adler.value.toInt())
        rejected("dex") { DexReader.classNames(dex, "d") }
    }

    // Round 3.

    @Test fun aidlStubsAreNotTheWordStubOnlyForAidlOuters() {
        val aidl = rules.withAidlOuters(setOf("com.furgo.launcher.plugin.ISample"))
        for (n in listOf("com.furgo.launcher.plugin.ISample\$Stub", "com.furgo.launcher.plugin.ISample\$Stub\$Proxy", "com.furgo.launcher.plugin.ISample\$Default")) assertNull(n, aidl.classProblem(n))
        for (n in listOf("com.furgo.launcher.plugin.FakeStub", "com.furgo.launcher.plugin.ISample\$FakeStub", "com.furgo.launcher.plugin.Stub", "com.furgo.launcher.plugin.ISample\$StubX\$Proxy", "com.furgo.launcher.plugin.Other\$Stub", "com.furgo.launcher.plugin.Other\$Stub\$Proxy")) assertNotNull(n, aidl.classProblem(n))
        // Without an .aidl file for the outer class the nested Stub is the word.
        assertNotNull(rules.classProblem("com.furgo.launcher.plugin.ISample\$Stub"))
    }

    @Test fun aidlOutersComeFromAidlSources() {
        File(dir, "src/main/aidl/com/furgo/launcher/plugin").mkdirs()
        File(dir, "src/main/aidl/com/furgo/launcher/plugin/ISample.aidl").writeText("interface ISample {}")
        File(dir, "src/debug/aidl/x").mkdirs()
        File(dir, "src/debug/aidl/x/IDebug.aidl").writeText("interface IDebug {}")
        assertEquals(setOf("com.furgo.launcher.plugin.ISample"), AidlSources.outers(File(dir, "src")))
    }

    @Test fun everyNestedNameIsPrefixChecked() {
        for (n in listOf("com.furgo.launcher.obd.Elm\$Fakereply", "com.furgo.launcher.obd.Obd\$Mocker", "com.furgo.launcher.obd.Obd\$Inner\$Stubby")) assertNotNull(n, cls(n))
        assertNull(cls("com.furgo.launcher.obd.Obd\$Reply"))
    }

    @Test fun firstWordOfAClassNameIsAPrefix() {
        for (n in listOf("com.furgo.launcher.Fakeelm", "com.furgo.launcher.Faker", "com.furgo.launcher.Mocker", "com.furgo.launcher.Stubby", "com.furgo.launcher.Dummyx")) assertNotNull(n, cls(n))
        for (n in listOf("com.furgo.launcher.Latest", "com.furgo.launcher.Contest", "com.furgo.launcher.Attestation", "com.furgo.launcher.Fabric")) assertNull(n, cls(n))
    }

    @Test fun firstPartyNonAsciiNamesAreFlagged() {
        assertNotNull(cls("com.furgo.launcher.Caf\u00e9"))
    }

    @Test fun androidTestPackageIsALibrary() {
        assertNotNull(cls("android.test.InstrumentationTestCase"))
        assertNotNull(cls("android.test.mock.MockContext"))
    }

    @Test fun allowAndRuntimeEntriesCannotCoverFirstPartyCode() {
        rejected("runtime-package must not cover first-party") { RuleSet.parse(minimal + "runtime-package com\n", "m") }
        rejected("runtime-package must not cover first-party") { RuleSet.parse(minimal + "runtime-package com.furgo\n", "m") }
        rejected("runtime-package must not cover first-party") { RuleSet.parse(minimal + "runtime-package com.furgo.launcher\n", "m") }
        rejected("at least 4 package segments") { RuleSet.parse(minimal + "allow com.furgo.launcher.*\n", "m") }
        rejected("at least 4 package segments") { RuleSet.parse(minimal + "allow com.*\n", "m") }
        rejected("must not cover all first-party") { RuleSet.parse(minimal + "allow com.furgo\n", "m") }
        RuleSet.parse(minimal + "allow com.furgo.launcher.diag.*\nallow com.furgo.launcher.SelfTestScreen\n", "m")
    }

    @Test fun androidxFurgoPackageInSourcesFails() {
        File(dir, "src/main/kotlin/androidx/furgo").mkdirs()
        File(dir, "src/main/kotlin/androidx/furgo/FakeElm327Obd.kt").writeText("package androidx.furgo\n\nclass FakeElm327Obd\n")
        File(dir, "src/main/kotlin/com/furgo/launcher").mkdirs()
        File(dir, "src/main/kotlin/com/furgo/launcher/Ok.kt").writeText("// package comment\npackage com.furgo.launcher\n\nclass Ok\n")
        File(dir, "src/main/java/NoPackage.java").also { it.parentFile.mkdirs() }.writeText("class NoPackage {}\n")
        File(dir, "src/test/kotlin/x").mkdirs()
        File(dir, "src/test/kotlin/x/T.kt").writeText("package x\n")
        val r = SourcePackages.scan(File(dir, "src"))
        assertEquals(3, r.filesScanned)
        assertEquals(
            setOf("src/main/kotlin/androidx/furgo/FakeElm327Obd.kt", "src/main/java/NoPackage.java"),
            r.findings.map { it.where }.toSet(),
        )
        // androidx.* is exempt from the word rule, which is why a first-party source outside com.furgo. must fail on its own.
        assertNull(cls("androidx.furgo.FakeElm327Obd"))
    }

    @Test fun mappingFileRejectsUnparseableLines() {
        rejected("is not a class mapping") { MappingFile.originalClasses("# compiler: R8\ncom.furgo.A -> a.a:\ngarbage line here\n") }
        rejected("is not a class mapping") { MappingFile.originalClasses("com.furgo.Caf\u00e9 -> a.a:\n") }
        assertEquals(listOf("com.furgo.A"), MappingFile.originalClasses("# c\n\ncom.furgo.A -> a.a:\n    int x -> a\n"))
    }

    @Test fun minimumWordListIsPinned() {
        for (w in listOf("fake", "mock", "test", "tests", "testing", "fixture", "fixtures", "harness", "stub", "dummy", "mocked")) assertTrue(w, w in rules.words)
        for (p in listOf(listOf("fault", "plugin"), listOf("key", "recorder"), listOf("fault", "injector"))) assertTrue(p.toString(), p in rules.phrases)
        for (p in listOf("test", "fake", "mock", "stub", "dummy", "emulator")) assertTrue(p, p in rules.prefixes)
        for (g in listOf("junit", "org.mockito", "io.mockk", "androidx.test", "com.squareup.leakcanary", "org.robolectric")) assertTrue(g, g in rules.libraryGroups)
        for (p in listOf("android.test", "androidx.test", "org.junit", "leakcanary", "kotlin.test", "kotlinx.coroutines.test")) assertTrue(p, p in rules.libraryPackages)
        assertTrue(rules.runtimePackages.none { "com.furgo.".startsWith("$it.") })
    }

    // Round 4: source comments, package-moving annotations, compiled classes, caps.

    private fun src(path: String, text: String) { File(dir, path).also { it.parentFile.mkdirs() }.writeText(text) }

    @Test fun commentedDecoyPackageCannotHideTheRealOne() {
        src("src/main/kotlin/a/P1.kt", "/* package com.furgo.launcher */\npackage androidx.furgo\nclass P1\n")
        src("src/main/kotlin/a/P1n.kt", "/* outer /* nested */ package com.furgo.launcher */\npackage androidx.furgo\nclass P1n\n")
        src("src/main/kotlin/a/P1l.kt", "// package com.furgo.launcher\npackage androidx.furgo\nclass P1l\n")
        src("src/main/java/a/P1j.java", "/* package com.furgo.launcher; */ package androidx.furgo; class P1j {}\n")
        // Java comments do not nest: the second '/*' is inside the comment and the first '*/' ends it.
        src("src/main/java/a/P1jn.java", "/* /* */ package androidx.furgo; /* */ class P1jn {}\n")
        src("src/main/kotlin/a/Good.kt", "/* package androidx.x */\npackage com.furgo.launcher.good\nclass Good\n")
        val r = SourcePackages.scan(File(dir, "src"))
        assertEquals(6, r.filesScanned)
        assertEquals(setOf("P1.kt", "P1n.kt", "P1l.kt", "P1j.java", "P1jn.java"), r.findings.map { it.where.substringAfterLast('/') }.toSet())
    }

    @Test fun packageMovingAnnotationsAndInvisibleSuppressionsFail() {
        src("src/main/kotlin/a/P2.kt", "@file:JvmPackageName(\"androidx.furgo\")\npackage com.furgo.launcher\nclass P2\n")
        src("src/main/kotlin/a/P4b.kt", "@file:Suppress(\"INVISIBLE_REFERENCE\", \"INVISIBLE_MEMBER\")\npackage com.furgo.launcher\nclass P4b\n")
        src("src/main/kotlin/a/Ok.kt", "package com.furgo.launcher\nclass Ok\n")
        val r = SourcePackages.scan(File(dir, "src"))
        assertEquals(setOf("P2.kt", "P4b.kt"), r.findings.map { it.where.substringAfterLast('/') }.toSet())
    }

    @Test fun compiledClassesOutsideComFurgoFail() {
        File(dir, "out/com/furgo/launcher").mkdirs(); File(dir, "out/com/furgo/launcher/A.class").writeBytes(byteArrayOf(1))
        File(dir, "out/androidx/furgo").mkdirs(); File(dir, "out/androidx/furgo/FakeElm327Obd.class").writeBytes(byteArrayOf(1))
        File(dir, "out/META-INF").mkdirs(); File(dir, "out/META-INF/main.kotlin_module").writeBytes(byteArrayOf(1))
        val r = CompiledClasses.scan(listOf(File(dir, "out")))
        assertEquals(2, r.classes)
        assertEquals(listOf("out/androidx/furgo/FakeElm327Obd.class"), r.findings.map { it.where })
        rejected("is missing") { CompiledClasses.scan(listOf(File(dir, "nope"))) }
    }

    @Test fun totalSizeCapAndOutOfMemoryAreRejectedScans() {
        val f = ArtifactBuilders.apk(File(dir, "c.apk"), ArtifactBuilders.cleanEntries())
        assertEquals(3, ReleaseApkScanner.scan(f, emptySet(), rules).entries)
        rejected("unpacked size is larger than") { ReleaseApkScanner.scan(f, emptySet(), rules, maxTotal = 200) }
        val saved = ReleaseApkScanner.entryReader
        ReleaseApkScanner.entryReader = { _, _ -> throw OutOfMemoryError("planted") }
        try { rejected("does not fit in memory") { ReleaseApkScanner.scan(f, emptySet(), rules) } } finally { ReleaseApkScanner.entryReader = saved }
    }

    @Test fun heuristicFlagsAreDocumentedAndAllowable() {
        val flagged = listOf("Testimonial", "Mockingbird", "SpeedTestWidget", "TestDriveMode", "MockupPreview", "StubbornRetry", "EmulatorDetector")
        for (n in flagged) assertNotNull(n, cls("com.furgo.launcher.ui.$n"))
        val allowed = RuleSet.parse(File(System.getProperty("harness.rules")).readText() + flagged.joinToString("") { "allow com.furgo.launcher.ui.$it\n" }, "inline")
        for (n in flagged) assertNull(n, allowed.classProblem("com.furgo.launcher.ui.$n"))
    }
}
