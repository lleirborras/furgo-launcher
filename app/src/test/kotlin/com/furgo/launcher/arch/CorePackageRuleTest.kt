package com.furgo.launcher.arch

import java.io.File
import java.nio.file.Files
import javax.tools.ToolProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Guard for ADR-0003 point 7 and architecture.md section 3: no Android reference under `core`. */
class CorePackageRuleTest {
    private lateinit var tmp: File

    @Before fun setUp() { tmp = Files.createTempDirectory("coreguard").toFile() }
    @After fun tearDown() { tmp.deleteRecursively() }

    private fun put(rel: String, vararg lines: String): File =
        File(tmp, rel).also { it.parentFile!!.mkdirs(); it.writeText(lines.joinToString("\n") + "\n") }

    private fun coreKt(vararg body: String) =
        put("src/main/kotlin/com/furgo/launcher/core/x/Bad.kt", "package com.furgo.launcher.core.x", "", *body)

    private fun sourceHits() = CorePackageRule.scanSources(tmp).violations

    private fun assertFlaggedAtLine(line: Int) {
        val hits = sourceHits()
        assertEquals(hits.joinToString("\n"), 1, hits.size)
        assertEquals(line, hits.single().line)
    }

    // The real tree.

    @Test fun realCoreSourcesHaveNoAndroidReference() {
        val module = CorePackageRule.moduleDir()
        assertTrue("module dir has no src/main: $module", File(module, "src/main").isDirectory)
        val report = CorePackageRule.scanSources(module)
        assertTrue(report.violations.joinToString("\n"), report.violations.isEmpty())
        assertTrue(report.scanned.toString(), "src/main/kotlin/com/furgo/launcher/core/common/Clock.kt" in report.scanned)
    }

    @Test fun realCompiledCoreClassesHaveNoAndroidReference() {
        val cp = CorePackageRule.classpath()
        assertTrue("test classes missing from classpath", cp.any { File(it, "com/furgo/launcher/arch/CorePackageRule.class").isFile })
        // Core test classes (the fakes and the tests themselves) may use JUnit; nothing else is relaxed.
        val testDirs = cp.filter { File(it, "com/furgo/launcher/arch/CorePackageRule.class").isFile }
        val report = CorePackageRule.scanClasspath(cp, testDirs)
        assertTrue(report.violations.joinToString("\n"), report.violations.isEmpty())
        assertTrue(report.scanned.toString(), report.scanned.any { it.endsWith("!com/furgo/launcher/core/common/Clock.class") })
    }

    @Test fun realClassesOfEveryVariantAreScanned() {
        val dirs = CorePackageRule.variantClassDirs()
        val jars = CorePackageRule.variantJars()
        // The hygiene test is handed the same variant list by Gradle, from its own source: a variant missing here is a wiring bug.
        val variants = System.getProperties().stringPropertyNames()
            .filter { it.startsWith("hygiene.variant.") && it.endsWith(".manifest") }.map { it.removePrefix("hygiene.variant.").removeSuffix(".manifest") }.toSet()
        assertTrue("no variant handed over", variants.isNotEmpty())
        assertEquals("variants with class directories", variants, dirs.keys)
        assertEquals("variants with jars", variants, jars.keys)
        for ((variant, variantDirs) in dirs) {
            assertTrue("variant $variant has no class directory", variantDirs.isNotEmpty())
            assertTrue("variant $variant has no runtime jar (kotlin-stdlib at least)", jars.getValue(variant).isNotEmpty())
            val ownClasses = CorePackageRule.scanClasspath(variantDirs)
            assertTrue("variant $variant: scan is vacuous: ${ownClasses.scanned}", ownClasses.scanned.any { it.endsWith("!com/furgo/launcher/core/common/Clock.class") })
            val report = CorePackageRule.scanClasspath(variantDirs + jars.getValue(variant))
            assertTrue("variant $variant:\n" + report.violations.joinToString("\n"), report.violations.isEmpty())
        }
    }

    // Acceptance: no core sources, planted import, source locations.

    @Test fun noSourcesAtAllPasses() {
        assertTrue(sourceHits().isEmpty())
        val report = CorePackageRule.scanClasspath(listOf(tmp))
        assertTrue(report.violations.isEmpty() && report.scanned.isEmpty())
        assertTrue(CorePackageRule.scanSources(File(tmp, "nowhere")).scanned.isEmpty())
    }

    @Test fun missingClasspathEntryFails() {
        try {
            CorePackageRule.scanClasspath(listOf(File(tmp, "missing")))
            throw AssertionError("expected a failure")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message, expected.message!!.contains("missing"))
        }
    }

    @Test fun androidImportOutsideCorePasses() {
        put("src/main/kotlin/com/furgo/launcher/platform/p/Ok.kt", "package com.furgo.launcher.platform.p", "import android.os.Build")
        put("src/main/kotlin/com/furgo/launcher/ui/Ok.kt", "package com.furgo.launcher.ui", "import androidx.annotation.Keep")
        assertTrue(sourceHits().isEmpty())
    }

    @Test fun plantedImportIsReportedWithFileAndLine() {
        coreKt("import android.os.Build")
        val hit = sourceHits().single()
        assertEquals("src/main/kotlin/com/furgo/launcher/core/x/Bad.kt", hit.where)
        assertEquals(3, hit.line)
        assertTrue(hit.toString(), hit.toString().startsWith("src/main/kotlin/com/furgo/launcher/core/x/Bad.kt:3:"))
    }

    @Test fun androidxImportIsReported() {
        coreKt("import androidx.annotation.Keep")
        assertFlaggedAtLine(3)
    }

    @Test fun wildcardImportIsReported() {
        coreKt("import android.os.*")
        assertFlaggedAtLine(3)
    }

    @Test fun everyCorePackageAndEverySourceFolderIsScanned() {
        val roots = listOf("src/main/kotlin", "src/main/java", "src/debug/kotlin", "src/debug/java", "src/release/kotlin", "src/release")
        val domains = listOf("common", "state", "signals", "driving", "perf", "plugins", "widgets", "media", "nav", "phone", "voice", "vehicle", "hu", "system")
        val planted = mutableListOf<String>()
        for (r in roots) for (d in domains) {
            val p = "$r/com/furgo/launcher/core/$d/B.kt"
            put(p, "package com.furgo.launcher.core.$d", "import android.os.Build")
            planted += p
        }
        put("src/main/kotlin/com/furgo/launcher/core/Top.kt", "package com.furgo.launcher.core", "import android.os.Build")
        planted += "src/main/kotlin/com/furgo/launcher/core/Top.kt"
        assertEquals(planted.sorted(), sourceHits().map { it.where }.distinct().sorted())
    }

    @Test fun javaSourcesAreScanned() {
        put(
            "src/main/java/com/furgo/launcher/core/x/J.java", "package com.furgo.launcher.core.x;", "",
            "import android.os.Bundle;", "class J { }",
        )
        put(
            "src/debug/java/com/furgo/launcher/core/x/K.java", "package com.furgo.launcher.core.x;", "",
            "class K { android.os.Bundle b; }",
        )
        assertEquals(listOf(1, 3, 3), sourceHits().map { it.line }.sorted())
    }

    @Test fun javaUnicodeEscapeIsDecoded() {
        put("src/main/java/com/furgo/launcher/core/x/J.java", "package com.furgo.launcher.core.x;", "import \\u0061ndroid.os.Bundle;")
        assertEquals(1, sourceHits().size)
    }

    @Test fun packageDeclarationDecidesWhenPathIsElsewhere() {
        put("src/main/kotlin/elsewhere/Bad.kt", "package com.furgo.launcher.core.media", "import android.os.Build")
        put("src/main/kotlin/elsewhere/Fine.kt", "package com.furgo.launcher.corelike", "import android.os.Build")
        assertEquals(listOf("src/main/kotlin/elsewhere/Bad.kt"), sourceHits().map { it.where })
    }

    // Source bypasses.

    @Test fun backtickQuotedImportIsReported() {
        coreKt("import `android`.os.Build")
        assertFlaggedAtLine(3)
    }

    @Test fun backtickInsideImportIsReported() {
        coreKt("import android.`os`.Build")
        assertFlaggedAtLine(3)
    }

    @Test fun spacedImportIsReported() {
        coreKt("import android . os . Build")
        assertFlaggedAtLine(3)
    }

    @Test fun fullyQualifiedUseWithoutImportIsReported() {
        coreKt("fun f() = android.os.Build.VERSION.SDK_INT")
        assertFlaggedAtLine(3)
    }

    @Test fun typealiasIsReported() {
        coreKt("typealias Bag = android.os.Bundle")
        assertFlaggedAtLine(3)
    }

    @Test fun fullyQualifiedUseInStringTemplateIsReported() {
        coreKt("fun f() = \"v=\${android.os.Build.VERSION.SDK_INT}\"")
        assertFlaggedAtLine(3)
    }

    @Test fun fullyQualifiedUseInRawStringTemplateIsReported() {
        coreKt("fun f() = \"\"\"v=\${androidx.core.os.BuildCompat.isAtLeastN()}\"\"\"")
        assertFlaggedAtLine(3)
    }

    @Test fun classForNameWithAndroidNameIsReported() {
        coreKt("fun f() = Class.forName(\"android.os.Build\")")
        assertFlaggedAtLine(3)
        coreKt("fun f() = Class.forName(\n    \"androidx.core.Foo\",\n)")
        assertFlaggedAtLine(4)
        coreKt("fun f(l: ClassLoader) = l.loadClass(\"android.os.Build\")")
        assertFlaggedAtLine(3)
        coreKt("fun f() = Class.forName(name = \"androidx.core.Foo\")")
        assertFlaggedAtLine(3)
    }

    @Test fun javaClassForNameAndLoadClassAreReported() {
        put(
            "src/main/java/com/furgo/launcher/core/x/J.java", "package com.furgo.launcher.core.x;",
            "class J { Object f(ClassLoader l) throws Exception { Class.forName(\"android.os.Build\"); return l.loadClass(\"androidx.Foo\"); } }",
        )
        assertEquals(listOf(2, 2), sourceHits().map { it.line })
    }

    // Source false positives.

    @Test fun commentsAndStringLiteralsAreIgnored() {
        coreKt(
            "// import android.os.Build",
            "/* import android.os.Build /* nested android.os.Bundle */ android.os.Build */",
            "/** See android.os.Build and androidx.core.Foo. */",
            "const val URL = \"https://example.com/android.os/Build\"",
            "const val RAW = \"\"\"",
            "  android.os.Build \"quoted\" ",
            "\"\"\"",
            "val c = '\"'",
            "val tick = '\\''",
            "val s = \"android. is a prefix; \\\" android.os.Build\"",
            "val t = \"\${1 + 1} android.os.Build\"",
            "val log = Class.forName(\"java.lang.String\")",
        )
        assertTrue(sourceHits().joinToString("\n"), sourceHits().isEmpty())
    }

    @Test fun nonAndroidNamesWithAndroidSegmentAreIgnored() {
        coreKt(
            "fun f(x: Foo) = x.android.y + x?.android.y + x\n    .android.z + x . android . w",
            "val androidVersion = 1",
            "val notandroid = notandroid.size",
        )
        assertTrue(sourceHits().joinToString("\n"), sourceHits().isEmpty())
    }

    // Compiled classes.

    private var compiles = 0

    private fun compile(vararg sources: Pair<String, String>): File {
        val src = File(tmp, "jsrc").also { it.mkdirs() }
        val out = File(tmp, "classes${compiles++}").also { it.mkdirs() }
        val files = sources.map { (path, text) -> File(src, path).also { it.parentFile!!.mkdirs(); it.writeText(text) } }
        val javac = requireNotNull(ToolProvider.getSystemJavaCompiler()) { "no system Java compiler" }
        val rc = javac.run(null, null, null, "-proc:none", "-d", out.path, *files.map { it.path }.toTypedArray())
        assertEquals("javac failed", 0, rc)
        return out
    }

    private val bundleStub = "android/os/Bundle.java" to "package android.os; public class Bundle { public static int n() { return 1; } }"
    private val platformStub = "com/furgo/launcher/platform/Helper.java" to
        "package com.furgo.launcher.platform; public class Helper { public static void take(int i, android.os.Bundle b) { } " +
        "public static void put(long[] l, android.os.Bundle[] b) { } public static void wide(double d, long j, android.os.Bundle b) { } " +
        "public static void plain(String s) { } }"
    private val annotationStub = "android/Marker.java" to "package android; public @interface Marker { }"

    private fun coreJava(name: String, body: String) =
        "com/furgo/launcher/core/x/$name.java" to "package com.furgo.launcher.core.x;\n$body"

    private fun classHits(vararg sources: Pair<String, String>) =
        CorePackageRule.scanClasspath(listOf(compile(bundleStub, annotationStub, platformStub, *sources))).violations

    @Test fun compiledCleanClassPasses() {
        val hits = classHits(coreJava("Clean", "public class Clean { java.util.List<String> l; int f(String s) { return s.length(); } }"))
        assertTrue(hits.joinToString("\n"), hits.isEmpty())
    }

    @Test fun compiledStringLiteralsAreNotFalsePositives() {
        val hits = classHits(
            coreJava(
                "Strings",
                "public class Strings { String a = \"https://example.com/android/os/Bundle\"; String b = \"androidx/core\"; " +
                    "String c = \"android.permission.CAMERA\"; String d = \"android.intent.action.MAIN\"; " +
                    "String e = \"URL/path;\"; String f = \"Hello L/etc;\"; String g = \"LOG/level<\"; " +
                    "Object f() throws Exception { return Class.forName(\"java.lang.String\"); } }",
            ),
        )
        assertTrue(hits.joinToString("\n"), hits.isEmpty())
    }

    @Test fun compiledFieldTypeIsReported() {
        val hits = classHits(coreJava("F", "public class F { android.os.Bundle b; }"))
        assertTrue(hits.joinToString("\n"), hits.any { it.where.endsWith("core/x/F.class") && it.detail.contains("android/os/Bundle") })
    }

    @Test fun compiledMethodParameterGenericAndStaticCallAreReported() {
        assertTrue(classHits(coreJava("P", "public class P { void f(android.os.Bundle b) { } }")).isNotEmpty())
        assertTrue(classHits(coreJava("G", "public class G { java.util.List<android.os.Bundle> l; }")).isNotEmpty())
        assertTrue(classHits(coreJava("S", "public class S { int f() { return android.os.Bundle.n(); } }")).isNotEmpty())
        assertTrue(classHits(coreJava("A", "public class A { Object[] f() { return new android.os.Bundle[0]; } }")).isNotEmpty())
    }

    @Test fun compiledSuperclassAndAnnotationAreReported() {
        assertTrue(classHits(coreJava("E", "public class E extends android.os.Bundle { }")).isNotEmpty())
        assertTrue(classHits(coreJava("M", "@android.Marker public class M { }")).isNotEmpty())
    }

    @Test fun compiledReflectiveLoadIsReported() {
        val folded = classHits(
            coreJava("R", "public class R { Object f() throws Exception { return Class.forName(\"android.\" + \"os.Bundle\"); } }"),
        )
        assertTrue(folded.joinToString("\n"), folded.any { it.detail.contains("class name string") })
        val loader = classHits(
            coreJava("L", "public class L { Object f(ClassLoader l) throws Exception { return l.loadClass(\"androidx.Foo\"); } }"),
        )
        assertTrue(loader.any { it.detail.contains("class name string") })
    }

    @Test fun compiledAndroidClassOutsideCoreIsIgnored() {
        val out = compile(bundleStub, "com/furgo/launcher/platform/Ok.java" to "package com.furgo.launcher.platform; public class Ok { android.os.Bundle b; }")
        assertTrue(CorePackageRule.scanClasspath(listOf(out)).violations.isEmpty())
    }

    @Test fun jarOutputsAreScanned() {
        val out = compile(bundleStub, coreJava("J", "public class J { android.os.Bundle b; }"))
        val jar = File(tmp, "x.jar")
        java.util.zip.ZipOutputStream(jar.outputStream()).use { z ->
            out.walkTopDown().filter { it.isFile }.forEach {
                z.putNextEntry(java.util.zip.ZipEntry(it.relativeTo(out).invariantSeparatorsPath))
                z.write(it.readBytes()); z.closeEntry()
            }
        }
        assertEquals(listOf("com/furgo/launcher/core/x/J.class"), CorePackageRule.scanClasspath(listOf(jar)).violations.map { it.where }.distinct())
    }

    // Descriptor tokenising: an object type after a primitive must not hide.

    private fun assertClassFlagged(name: String, body: String) {
        val hits = classHits(coreJava(name, body))
        assertTrue("$name: no hit", hits.isNotEmpty())
    }

    @Test fun compiledPrimitiveBeforeBundleIsReported() {
        assertClassFlagged("D1", "public class D1 { void f(int i, android.os.Bundle b) { } }")
        assertClassFlagged("D2", "public class D2 { void g(long[] l, android.os.Bundle b) { } }")
        assertClassFlagged("D3", "public class D3 { void h(double d, long j, android.os.Bundle b) { } }")
        assertClassFlagged("D4", "public class D4 { void i(android.os.Bundle[] a) { } }")
        assertClassFlagged("D5", "public class D5 { void j(android.os.Bundle[][] a) { } }")
        assertClassFlagged("D6", "public class D6 { boolean z; android.os.Bundle f(boolean b, char c, byte d, short e, float f) { return null; } }")
        assertClassFlagged("D7", "public class D7<T extends android.os.Bundle> { }")
        assertClassFlagged("D8", "public class D8 { java.util.Map<String, java.util.List<android.os.Bundle>> m; }")
        assertClassFlagged("D9", "public class D9 { <T extends android.os.Bundle> void f(T t) { } }")
    }

    @Test fun compiledCallToPlatformMethodWithAndroidSignatureIsReported() {
        assertClassFlagged("C1", "public class C1 { void f() { com.furgo.launcher.platform.Helper.take(1, null); } }")
        assertClassFlagged("C2", "public class C2 { void f() { com.furgo.launcher.platform.Helper.put(null, null); } }")
        assertClassFlagged("C3", "public class C3 { void f() { com.furgo.launcher.platform.Helper.wide(1.0, 2L, null); } }")
    }

    @Test fun compiledReferenceOutsideCoreIsReported() {
        val hits = classHits(coreJava("O", "public class O { void f() { com.furgo.launcher.platform.Helper.plain(\"x\"); } }"))
        assertTrue(hits.joinToString("\n"), hits.any { it.detail.contains("outside core") })
        assertTrue(classHits(coreJava("In", "public class In { Object o = new com.furgo.launcher.core.x.In(); }")).isEmpty())
    }

    @Test fun compiledAndroidClassNameStringsAreReportedWhateverTheMethod() {
        val dotted = classHits(coreJava("S1", "public class S1 { String s = \"android.os.Bundle\"; }"))
        assertTrue(dotted.joinToString("\n"), dotted.any { it.detail.contains("class name string") })
        assertTrue(classHits(coreJava("S2", "public class S2 { String s = \"android/os/Bundle\"; }")).isNotEmpty())
        assertTrue(classHits(coreJava("S3", "public class S3 { String s = \"androidx.core.app.NotificationCompat\$Builder\"; }")).isNotEmpty())
        assertTrue(classHits(coreJava("S4", "public class S4 { String s = \"android.R\"; }")).isNotEmpty())
    }

    // Source: dependency direction, hidden overrides, variants, ranges, BOM, string literals.

    @Test fun sourceReferenceOutsideCoreIsReported() {
        coreKt("import com.furgo.launcher.platform.probe.Alias")
        assertFlaggedAtLine(3)
        coreKt("val x = com.furgo.launcher.ui.Screen()")
        assertFlaggedAtLine(3)
        coreKt("import com.furgo.launcher.*")
        assertFlaggedAtLine(3)
        coreKt("import com.furgo.launcher.core.state.Store", "// com.furgo.launcher.platform.Alias", "val s = \"com.furgo.launcher.platform.A\"")
        assertTrue(sourceHits().isEmpty())
    }

    @Test fun javaReferenceOutsideCoreIsReported() {
        put(
            "src/main/java/com/furgo/launcher/core/x/J.java", "package com.furgo.launcher.core.x;",
            "class J { com.furgo.launcher.platform.Helper h; }",
        )
        assertEquals(listOf(2), sourceHits().map { it.line })
    }

    @Test fun jvmPackageNameIsReported() {
        put("src/main/kotlin/com/furgo/launcher/core/x/P.kt", "@file:JvmPackageName(\"com.furgo.launcher.platform.x\")", "package com.furgo.launcher.core.x")
        assertEquals(listOf(1), sourceHits().map { it.line }.distinct())
    }

    @Test fun invisibleReferenceSuppressionIsReported() {
        put("src/main/kotlin/com/furgo/launcher/core/x/P.kt", "@file:Suppress(\"INVISIBLE_REFERENCE\", \"INVISIBLE_MEMBER\")", "package com.furgo.launcher.core.x")
        assertEquals(listOf(1), sourceHits().map { it.line }.distinct())
        put("src/main/kotlin/com/furgo/launcher/core/x/P.kt", "@file:Suppress(\"UNUSED\")", "package com.furgo.launcher.core.x")
        assertTrue(sourceHits().isEmpty())
    }

    @Test fun coreSourcesOutsideMainAreReported() {
        for (set in listOf("debug", "release", "paid", "debugFree")) {
            put("src/$set/kotlin/com/furgo/launcher/core/x/Clean.kt", "package com.furgo.launcher.core.x", "val ok = 1")
        }
        put("src/debug/kotlin/elsewhere/Pkg.kt", "package com.furgo.launcher.core.y", "val ok = 2")
        val hits = sourceHits()
        assertEquals(hits.joinToString("\n"), 5, hits.size)
        assertTrue(hits.all { it.line == 1 && it.detail.contains("src/main") })
        // Test source sets may hold core fakes.
        put("src/test/kotlin/com/furgo/launcher/core/x/Fake.kt", "package com.furgo.launcher.core.x")
        put("src/testDebug/kotlin/com/furgo/launcher/core/x/Fake.kt", "package com.furgo.launcher.core.x")
        put("src/androidTest/kotlin/com/furgo/launcher/core/x/Fake.kt", "package com.furgo.launcher.core.x")
        assertEquals(5, sourceHits().size)
    }

    @Test fun rangeBeforeAndroidNameIsReported() {
        coreKt("val r = 0..android.content.Context.MODE_PRIVATE")
        assertFlaggedAtLine(3)
        coreKt("val r = 0 .. android.content.Context.MODE_PRIVATE")
        assertFlaggedAtLine(3)
        coreKt("val r = 0..<android.content.Context.MODE_PRIVATE")
        assertFlaggedAtLine(3)
        coreKt("val r = x?.android.y")
        assertTrue(sourceHits().isEmpty())
    }

    @Test fun releaseVariantRangeBypassIsReported() {
        put(
            "src/release/kotlin/com/furgo/launcher/core/x/R.kt", "package com.furgo.launcher.core.x",
            "val r = 0..android.content.Context.MODE_PRIVATE",
        )
        assertTrue(sourceHits().any { it.line == 2 && it.detail.startsWith("Android reference") })
    }

    @Test fun byteOrderMarkDoesNotHidePackageOrImport() {
        put(
            "src/main/kotlin/elsewhere/Bom.kt", "\uFEFFpackage com.furgo.launcher.core.x", "import android.os.Build",
        )
        assertEquals(listOf(2), sourceHits().map { it.line })
    }

    @Test fun androidClassNameStringsAreReportedWhateverTheCall() {
        coreKt("val a = \"android.os.Bundle\"")
        assertFlaggedAtLine(3)
        coreKt("val a = \"androidx.core.app.NotificationCompat\$Builder\"")
        assertFlaggedAtLine(3)
        coreKt("val a = \"android/os/Bundle\"")
        assertFlaggedAtLine(3)
        coreKt("val a = \"\\u0061ndroid.os.Bundle\"")
        assertFlaggedAtLine(3)
        coreKt("val a = Loader.find(\"android.os.Bundle\")")
        assertFlaggedAtLine(3)
        coreKt("val p = \"android.permission.CAMERA\"", "val i = \"android.intent.action.MAIN\"", "val u = \"android.\"")
        assertTrue(sourceHits().joinToString("\n"), sourceHits().isEmpty())
    }

    @Test fun reflectiveCallInsideRawStringIsIgnored() {
        coreKt("val doc = \"\"\"", "  Class.forName(\"android.\")", "\"\"\"")
        assertTrue(sourceHits().joinToString("\n"), sourceHits().isEmpty())
    }

    @Test fun reflectiveLoadOfAndroidPrefixIsReported() {
        coreKt("fun f() = Class.forName(\"android.\" + \"os.Build\")")
        assertTrue(sourceHits().any { it.detail.startsWith("Reflective load") })
    }

    // Dependency direction in source: only java, javax, kotlin, kotlinx and core.

    @Test fun importOutsideTheAllowedRootsIsReported() {
        coreKt("import com.example.android.Thing")
        assertFlaggedAtLine(3)
        coreKt("import okhttp3.Call")
        assertFlaggedAtLine(3)
        coreKt("import org.jetbrains.annotations.NotNull")
        assertFlaggedAtLine(3)
        coreKt("import com.furgo.launcher.corelike.X")
        assertFlaggedAtLine(3)
        coreKt("import zz.Base as B")
        assertFlaggedAtLine(3)
        coreKt("import zz.*")
        assertFlaggedAtLine(3)
        coreKt(
            "import java.util.*", "import javax.inject.Inject", "import kotlin.math.max", "import kotlinx.coroutines.flow.Flow",
            "import com.furgo.launcher.core.state.Store", "import com.furgo.launcher.core.*",
        )
        assertTrue(sourceHits().joinToString("\n"), sourceHits().isEmpty())
    }

    @Test fun javaImportOutsideTheAllowedRootsIsReported() {
        put("src/main/java/com/furgo/launcher/core/x/J.java", "package com.furgo.launcher.core.x;", "import static zz.Util.helper;", "class J { }")
        assertEquals(listOf(2), sourceHits().map { it.line })
    }

    @Test fun firstPartyPackageOfAnyNameIsNonCore() {
        put("src/main/kotlin/zz/Bridge.kt", "package zz", "class Bridge")
        put("src/main/kotlin/zz/Base.kt", "package zz", "open class Base : android.app.Service()")
        coreKt("val b = zz.Bridge()")
        assertFlaggedAtLine(3)
        coreKt("val b = zz . Bridge()")
        assertFlaggedAtLine(3)
        coreKt("import zz.Base", "class C : Base()")
        assertFlaggedAtLine(3)
        coreKt("val ok = x.zz.Bridge + y?.zz.z")
        assertTrue(sourceHits().joinToString("\n"), sourceHits().isEmpty())
    }

    @Test fun platformPackagesBeyondAndroidAreReportedInSource() {
        for (use in listOf(
            "dalvik.system.DexClassLoader", "org.json.JSONObject", "org.xmlpull.v1.XmlPullParser", "org.apache.http.HttpHost",
            "com.android.internal.Foo", "com . android . internal.Foo", "org . json . JSONObject",
        )) {
            coreKt("val x: $use? = null")
            assertFlaggedAtLine(3)
        }
        coreKt("import dalvik.system.DexClassLoader")
        assertFlaggedAtLine(3)
        coreKt("val x = a.org.json.y + b.com.android.z + comandroid.q + org.jsonish.w")
        assertTrue(sourceHits().joinToString("\n"), sourceHits().isEmpty())
    }

    @Test fun platformClassNameStringsBeyondAndroidAreReported() {
        for (name in listOf("dalvik.system.DexClassLoader", "org.json.JSONObject", "org/xmlpull/v1/XmlPullParser", "org.apache.http.HttpHost", "com.android.internal.R")) {
            coreKt("val a = \"$name\"")
            assertFlaggedAtLine(3)
        }
        coreKt("fun f() = Class.forName(\"org.json.\" + \"JSONObject\")", "val ok = \"com.android.vending\"")
        assertFlaggedAtLine(3)
    }

    @Test fun arrayFormClassNameStringsAreReported() {
        for (name in listOf("[Landroid.os.Build;", "[[Landroid.os.Build;", "[Landroidx.core.app.NotificationCompat\$Builder;", "[Lorg.json.JSONObject;", "Landroid/os/Bundle;")) {
            coreKt("val a = \"$name\"")
            assertFlaggedAtLine(3)
        }
        coreKt("fun f() = Class.forName(\"[Landroid.os.Build;\")")
        assertFlaggedAtLine(3)
        coreKt("fun f() = Class.forName(\"[Landroid.\" + \"os.Build;\")")
        assertTrue(sourceHits().any { it.detail.startsWith("Reflective load") })
        coreKt("val ok = \"[Ljava.lang.String;\"", "val alsoOk = \"[I\"")
        assertTrue(sourceHits().joinToString("\n"), sourceHits().isEmpty())
    }

    // Source: hidden overrides in every file, package detection.

    @Test fun hiddenOverrideIsReportedInNonCoreSourcesToo() {
        put("src/main/kotlin/com/furgo/launcher/platform/P.kt", "@file:JvmPackageName(\"com.furgo.launcher.core.x\")", "package com.furgo.launcher.platform")
        put("src/main/kotlin/zz/Q.kt", "@file:Suppress(\"INVISIBLE_MEMBER\")", "package zz")
        put("src/debug/kotlin/zz/R.kt", "package zz", "@Suppress(\"INVISIBLE_REFERENCE\") val x = 1")
        assertEquals(
            listOf("src/debug/kotlin/zz/R.kt:2", "src/main/kotlin/com/furgo/launcher/platform/P.kt:1", "src/main/kotlin/zz/Q.kt:1"),
            sourceHits().map { "${it.where}:${it.line}" }.sorted(),
        )
        assertTrue(sourceHits().all { it.detail.startsWith("Package or visibility override") })
    }

    @Test fun packageLineAfterFileAnnotationsOnOneLineStillMakesTheFileCore() {
        put(
            "src/main/kotlin/elsewhere/Hide.kt",
            "@file:Suppress(\"UNUSED\") @file:JvmName(\"H\") package com.furgo.launcher.core.x", "import android.os.Build",
        )
        assertEquals(listOf(2), sourceHits().map { it.line })
    }

    @Test fun commentedDecoyPackageLinesDoNotChangeWhatIsCore() {
        put(
            "src/main/kotlin/elsewhere/Hide.kt",
            "// package com.furgo.launcher.ui", "/* package zz.decoy /* nested */ package yy */", "package com.furgo.launcher.core.x", "import android.os.Build",
        )
        put(
            "src/main/kotlin/elsewhere/Fine.kt",
            "// package com.furgo.launcher.core.y", "/* package com.furgo.launcher.core.z */", "package com.furgo.launcher.ui", "import android.os.Build",
        )
        put("src/main/java/elsewhere/J.java", "/* package com.furgo.launcher.core.j; */", "package com.furgo.launcher.ui;", "import android.os.Bundle;")
        assertEquals(listOf("src/main/kotlin/elsewhere/Hide.kt"), sourceHits().map { it.where })
    }

    // Compiled classes: dependency direction, platform packages, relocation, variants.

    private val metadataStub = "kotlin/Metadata.java" to
        "package kotlin; @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME) public @interface Metadata { String pn() default \"\"; int k() default 1; }"
    private val firstPartyStubs = arrayOf(
        "zz/Bridge.java" to "package zz; public class Bridge { public static int n() { return 1; } }",
        "zz/Base.java" to "package zz; public class Base extends android.os.Bundle { }",
        "okhttp3/Call.java" to "package okhttp3; public interface Call { }",
        "dalvik/system/DexClassLoader.java" to "package dalvik.system; public class DexClassLoader { }",
        "org/json/JSONObject.java" to "package org.json; public class JSONObject { }",
        "org/xmlpull/v1/XmlPullParser.java" to "package org.xmlpull.v1; public interface XmlPullParser { }",
        "org/apache/http/HttpHost.java" to "package org.apache.http; public class HttpHost { }",
        "com/android/internal/Thing.java" to "package com.android.internal; public class Thing { }",
        "org/jetbrains/annotations/NotNull.java" to "package org.jetbrains.annotations; public @interface NotNull { }",
    )

    private fun hitsOf(vararg sources: Pair<String, String>) =
        CorePackageRule.scanClasspath(listOf(compile(*firstPartyStubs, bundleStub, metadataStub, *sources))).violations

    @Test fun compiledReferenceToFirstPartyOrDependencyOutsideCoreIsReported() {
        for ((name, body) in listOf(
            "T1" to "public class T1 { Object o = new zz.Bridge(); }",
            "T2" to "public class T2 extends zz.Base { }",
            "T3" to "public class T3 { okhttp3.Call c; }",
            "T4" to "public class T4 { void f(int i, zz.Bridge[] b) { } }",
            "T5" to "public class T5 { java.util.List<zz.Bridge> l; }",
            "T6" to "public class T6 { int f() { return zz.Bridge.n(); } }",
        )) {
            val hits = hitsOf(coreJava(name, body))
            assertTrue("$name: $hits", hits.any { it.detail.contains("outside core") })
        }
    }

    @Test fun compiledReferenceToAllowedRootsPasses() {
        val hits = hitsOf(
            coreJava(
                "Ok",
                "public class Ok { java.util.function.Function<String, String> f; javax.net.SocketFactory g; " +
                    "@org.jetbrains.annotations.NotNull String s = \"x\"; }",
            ),
        )
        assertTrue(hits.joinToString("\n"), hits.isEmpty())
    }

    @Test fun compiledReferenceToOtherPlatformPackagesIsReported() {
        for ((name, type) in listOf(
            "dalvik.system.DexClassLoader", "org.json.JSONObject", "org.xmlpull.v1.XmlPullParser", "org.apache.http.HttpHost", "com.android.internal.Thing",
        ).mapIndexed { i, t -> "Q$i" to t }) {
            val hits = hitsOf(coreJava(name, "public class $name { $type f; }"))
            assertTrue("$name: $hits", hits.any { it.detail.contains("platform type") })
        }
    }

    @Test fun compiledPlatformClassNameStringsBeyondAndroidAreReported() {
        for ((i, s) in listOf("dalvik.system.DexClassLoader", "org/json/JSONObject", "[Lorg.json.JSONObject;", "[Landroid.os.Build;", "[[Landroid.os.Build;").withIndex()) {
            val hits = hitsOf(coreJava("N$i", "public class N$i { String s = \"$s\"; }"))
            assertTrue("$s: $hits", hits.any { it.detail.contains("class name string") })
        }
        val ok = hitsOf(coreJava("Fine", "public class Fine { String a = \"[Ljava.lang.String;\"; String b = \"LOADING;\"; String c = \"Lx;\"; }"))
        assertTrue(ok.joinToString("\n"), ok.isEmpty())
    }

    private val corePn = "com.furgo.launcher.core.x"

    @Test fun classWhoseMetadataPackageIsCoreIsCoreWhereverItSits() {
        val hits = hitsOf("zz/Moved.java" to "package zz; @kotlin.Metadata(pn = \"$corePn\") public class Moved { android.os.Bundle b; }")
        assertTrue(hits.joinToString("\n"), hits.any { it.where == "zz/Moved.class" && it.detail.contains("Android type android/os/Bundle") })
        assertTrue(hits.joinToString("\n"), hits.any { it.where == "zz/Moved.class" && it.detail.contains("JvmPackageName") })
        val clean = hitsOf("zz/Clean.java" to "package zz; @kotlin.Metadata(pn = \"$corePn\") public class Clean { }")
        assertTrue(clean.joinToString("\n"), clean.any { it.detail.contains("sits outside core") })
        val deeper = hitsOf("zz/Deep.java" to "package zz; @kotlin.Metadata(k = 3, pn = \"com.furgo.launcher.core\") public class Deep { }")
        assertTrue(deeper.joinToString("\n"), deeper.any { it.detail.contains("sits outside core") })
    }

    @Test fun classWithOtherOrNoMetadataPackageOutsideCoreIsIgnored() {
        val hits = hitsOf(
            "zz/Other.java" to "package zz; @kotlin.Metadata(pn = \"com.furgo.launcher.corelike\") public class Other { android.os.Bundle b; }",
            "zz/Plain.java" to "package zz; @kotlin.Metadata public class Plain { android.os.Bundle b; }",
            "zz/NoMeta.java" to "package zz; public class NoMeta { android.os.Bundle b; }",
        )
        assertTrue(hits.joinToString("\n"), hits.isEmpty())
    }

    @Test fun coreClassWithRelocationPackageStillScannedByPath() {
        val hits = hitsOf(coreJava("Here", "@kotlin.Metadata(pn = \"zz\") public class Here { android.os.Bundle b; }"))
        assertTrue(hits.joinToString("\n"), hits.any { it.detail.contains("android/os/Bundle") })
    }

    @Test fun testFrameworkIsAllowedOnlyInTheTestEntriesGiven() {
        val junit = "org/junit/Test.java" to "package org.junit; public @interface Test { }"
        val tests = compile(junit, coreJava("T", "public class T { @org.junit.Test public void t() { } }"))
        assertTrue(CorePackageRule.scanClasspath(listOf(tests)).violations.isNotEmpty())
        assertTrue(CorePackageRule.scanClasspath(listOf(tests), listOf(tests)).violations.isEmpty())
        val mixed = compile(*firstPartyStubs, bundleStub, coreJava("U", "public class U { @org.junit.Test zz.Bridge b; }"), junit)
        assertTrue(CorePackageRule.scanClasspath(listOf(mixed), listOf(mixed)).violations.any { it.detail.contains("zz/Bridge") })
        assertTrue(CorePackageRule.scanClasspath(listOf(tests, mixed), listOf(mixed)).violations.any { it.where.endsWith("core/x/T.class") })
    }

    @Test fun everyVariantEntryHandedOverIsScannedAndMustNotBeEmpty() {
        val dirs = CorePackageRule.variantClassDirs()
        assertTrue(dirs.isNotEmpty())
        for ((variant, entries) in dirs) {
            assertTrue("$variant: nothing scanned", CorePackageRule.scanClasspath(entries).scanned.isNotEmpty())
        }
        val planted = compile(bundleStub, coreJava("Staging", "public class Staging { android.os.Bundle b; }"))
        assertTrue(CorePackageRule.scanClasspath(dirs.values.first() + planted).violations.isNotEmpty())
    }
}
