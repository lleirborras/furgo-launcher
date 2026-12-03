package com.furgo.launcher.arch

import java.io.File
import java.nio.file.Files
import javax.tools.ToolProvider
import org.junit.After
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Guard for ADR-0003 point 7 and architecture.md section 3: no Android reference under `core`. */
class CorePackageRuleTest {
    companion object {
        // verifyCoreGuardResults compares this line in the result XML with the value it computes from the same inputs.
        @AfterClass @JvmStatic fun printRunStamp() { println(CorePackageRule.STAMP_PREFIX + CorePackageRule.runStamp()) }
    }

    private lateinit var tmp: File

    @Before fun setUp() { tmp = Files.createTempDirectory("coreguard").toFile() }
    @After fun tearDown() { tmp.deleteRecursively() }

    private fun put(rel: String, vararg lines: String): File =
        File(tmp, rel).also { it.parentFile!!.mkdirs(); it.writeText(lines.joinToString("\n") + "\n") }

    private fun coreKt(vararg body: String) =
        put("src/main/kotlin/com/furgo/launcher/core/x/Bad.kt", "package com.furgo.launcher.core.x", "", *body)

    private fun sourceHits() = CorePackageRule.scanSources(tmp).violations

    /** The stub jar [libJar] stands for kotlin-stdlib, which Gradle identifies by component id in the real build. */
    private fun scan(entries: List<File>, tests: Collection<File> = emptyList(), stdlib: Collection<File> = listOf(libJar)) =
        CorePackageRule.scanClasspath(entries, tests, stdlib)

    private fun realStdlib() = CorePackageRule.variantStdlibJars().values.flatten().distinct()

    private fun assertFlaggedAtLine(line: Int) {
        val hits = sourceHits()
        assertEquals(hits.joinToString("\n"), 1, hits.size)
        assertEquals(line, hits.single().line)
    }

    // The real tree.

    @Test fun realCoreSourcesHaveNoAndroidReference() {
        val module = CorePackageRule.moduleDir()
        assertTrue("module dir has no src/main: $module", File(module, "src/main").isDirectory)
        // Every Kotlin and Java source directory that any variant compiles, not only src/*: a custom srcDir must be scanned too.
        val declared = CorePackageRule.variantSourceDirs().values.flatten().filter { it.isDirectory }.distinct()
        assertTrue("no variant source directory handed over", declared.isNotEmpty())
        val report = CorePackageRule.scanSources(module, declared)
        assertTrue(report.violations.joinToString("\n"), report.violations.isEmpty())
        assertTrue(report.scanned.toString(), "src/main/kotlin/com/furgo/launcher/core/common/Clock.kt" in report.scanned)
        val read = report.files.map { File(it).let { f -> if (f.isAbsolute) f.canonicalPath else File(module, it).canonicalPath } }.toSet()
        val unscanned = declared.flatMap { d -> d.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "java") }.toList() }
            .filter { it.canonicalPath !in read }
        assertTrue("declared source files that the scan did not read: $unscanned", unscanned.isEmpty())
    }

    @Test fun realCompiledCoreClassesHaveNoAndroidReference() {
        val cp = CorePackageRule.classpath()
        // Core test classes (the fakes and the tests themselves, Kotlin and Java) may use JUnit and Hamcrest; nothing else is relaxed.
        val testDirs = CorePackageRule.testClassDirs()
        assertTrue("test classes missing from classpath", testDirs.any { File(it, "com/furgo/launcher/arch/CorePackageRule.class").isFile })
        assertTrue("test class dirs are not on the classpath", cp.containsAll(testDirs))
        // The test classpath carries the mockable android.jar; a variant's runtime jars (below) must not.
        val report = CorePackageRule.scanClasspath(cp, testDirs, realStdlib(), allowPlatformJars = true)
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
            val ownClasses = scan(variantDirs, stdlib = realStdlib())
            assertTrue("variant $variant: scan is vacuous: ${ownClasses.scanned}", ownClasses.scanned.any { it.endsWith("!com/furgo/launcher/core/common/Clock.class") })
            val report = scan(variantDirs + jars.getValue(variant), stdlib = realStdlib())
            assertTrue("variant $variant:\n" + report.violations.joinToString("\n"), report.violations.isEmpty())
        }
    }

    // Acceptance: no core sources, planted import, source locations.

    @Test fun noSourcesAtAllPasses() {
        assertTrue(sourceHits().isEmpty())
        val report = scan(listOf(tmp))
        assertTrue(report.violations.isEmpty() && report.scanned.isEmpty())
        assertTrue(CorePackageRule.scanSources(File(tmp, "nowhere")).scanned.isEmpty())
    }

    @Test fun missingClasspathEntryFails() {
        try {
            scan(listOf(File(tmp, "missing")))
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
    private var javacExtra: List<String> = emptyList()

    private fun compileWith(classpath: List<File>, vararg sources: Pair<String, String>): File {
        val src = File(tmp, "jsrc").also { it.mkdirs() }
        val out = File(tmp, "classes${compiles++}").also { it.mkdirs() }
        val files = sources.map { (path, text) -> File(src, path).also { it.parentFile!!.mkdirs(); it.writeText(text) } }
        val javac = requireNotNull(ToolProvider.getSystemJavaCompiler()) { "no system Java compiler" }
        val cp = classpath.joinToString(File.pathSeparator) { it.path }
        val rc = javac.run(null, null, null, "-proc:none", *javacExtra.toTypedArray(), "-cp", cp, "-d", out.path, *files.map { it.path }.toTypedArray())
        assertEquals("javac failed", 0, rc)
        return out
    }

    private fun compile(vararg sources: Pair<String, String>): File = compileWith(listOf(libJar), *sources)

    private fun zip(dir: File, jar: File, exclude: String? = null): File {
        java.util.zip.ZipOutputStream(jar.outputStream()).use { z ->
            dir.walkTopDown().filter { it.isFile }.forEach {
                val name = it.relativeTo(dir).invariantSeparatorsPath
                if (exclude != null && name.startsWith(exclude)) return@forEach
                z.putNextEntry(java.util.zip.ZipEntry(name)); z.write(it.readBytes()); z.closeEntry()
            }
        }
        return jar
    }

    /** A jar of [sources] compiled with the android stub, without the stub itself. */
    private fun jarOf(name: String, vararg sources: Pair<String, String>): File =
        zip(compileWith(listOf(libJar), bundleStub, *sources), File(tmp, name), exclude = "android/")

    // Stands for kotlin-stdlib (trusted by component id, as Gradle does it), the annotations jar and JUnit.
    private val libJar: File by lazy {
        val out = File(tmp, "libclasses").also { it.mkdirs() }
        val src = File(tmp, "libsrc").also { it.mkdirs() }
        val files = listOf(metadataStub, notNullStub, junitStub).map { (path, text) -> File(src, path).also { it.parentFile!!.mkdirs(); it.writeText(text) } }
        val rc = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "-d", out.path, *files.map { it.path }.toTypedArray())
        assertEquals("javac failed", 0, rc)
        zip(out, File(tmp, "kotlin-stdlib-stub.jar"))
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
        scan(listOf(compile(bundleStub, annotationStub, platformStub, *sources))).violations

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
                    "String h = \"Light/dark;\"; String i = \"Time;Lat/lon;Speed\"; String j = \"Name,Lat/lon;Speed,km/h\"; " +
                    "String k = \"https://example.com/a/b;\"; String l = \"/usr/local/bin;\"; String m = \"Level/info;Lib/x;\"; " +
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
        assertTrue(scan(listOf(out)).violations.isEmpty())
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
        assertEquals(listOf("com/furgo/launcher/core/x/J.class"), scan(listOf(jar)).violations.map { it.where }.distinct())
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
        put("src/main/java/com/furgo/launcher/core/x/K.java", "package com.furgo.launcher.core.x;", "import static java.lang.Math.max;", "class K { }")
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
    )
    private val notNullStub = "org/jetbrains/annotations/NotNull.java" to "package org.jetbrains.annotations; public @interface NotNull { }"
    private val junitStub = "org/junit/Test.java" to "package org.junit; public @interface Test { }"

    private fun hitsOf(vararg sources: Pair<String, String>) =
        scan(listOf(compile(*firstPartyStubs, bundleStub, *sources), libJar)).violations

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
        val tests = compile(coreJava("T", "public class T { @org.junit.Test public void t() { } }"))
        assertTrue(scan(listOf(tests, libJar)).violations.isNotEmpty())
        assertTrue(scan(listOf(tests, libJar), listOf(tests)).violations.isEmpty())
        val mixed = compile(*firstPartyStubs, bundleStub, coreJava("U", "public class U { @org.junit.Test zz.Bridge b; }"))
        assertTrue(scan(listOf(mixed, libJar), listOf(mixed)).violations.any { it.detail.contains("zz/Bridge") })
        assertTrue(scan(listOf(tests, mixed, libJar), listOf(mixed)).violations.any { it.where.endsWith("core/x/T.class") })
    }

    @Test fun everyVariantEntryHandedOverIsScannedAndMustNotBeEmpty() {
        val dirs = CorePackageRule.variantClassDirs()
        assertTrue(dirs.isNotEmpty())
        for ((variant, entries) in dirs) {
            assertTrue("$variant: nothing scanned", scan(entries, stdlib = realStdlib()).scanned.isNotEmpty())
        }
        val planted = compile(bundleStub, coreJava("Staging", "public class Staging { android.os.Bundle b; }"))
        assertTrue(scan(dirs.values.first() + planted, stdlib = realStdlib()).violations.isNotEmpty())
    }

    // Allowed roots are trusted by origin, not by package name.

    private fun bridgeCore(name: String, body: String) = coreJava(name, body)

    @Test fun moduleClassInAnAllowedRootPackageIsFirstParty() {
        for ((i, pkg) in listOf("kotlinx.zz", "javax.zz", "kotlin.zz", "org.jetbrains.annotations.zz", "java.zz").withIndex()) {
            val path = pkg.replace('.', '/')
            val dir = compile(
                bundleStub, "$path/Bridge.java" to "package $pkg; public class Bridge { public static Object model() { return new android.os.Bundle(); } }",
                bridgeCore("F$i", "public class F$i { Object o = ${pkg}.Bridge.model(); }"),
            )
            val hits = scan(listOf(dir, libJar)).violations
            assertTrue("$pkg: $hits", hits.any { it.where.endsWith("core/x/F$i.class") && it.detail.contains("first-party class outside core ${path}/Bridge") })
        }
    }

    @Test fun dependencyClassInAllowedRootIsScannedForPlatformReferences() {
        val lib = jarOf(
            "libdep.jar",
            "kotlinx/zz/Lib.java" to "package kotlinx.zz; public class Lib { public android.os.Bundle b; }",
            "kotlinx/zz/Clean.java" to "package kotlinx.zz; public class Clean { public static int n() { return 1; } }",
            "kotlinx/zz/A.java" to "package kotlinx.zz; public class A { public B b; }",
            "kotlinx/zz/B.java" to "package kotlinx.zz; public class B { public static Object m() { return android.os.Bundle.n(); } }",
            "kotlinx/zz/Gen.java" to "package kotlinx.zz; public class Gen { public java.util.List<android.os.Bundle> l; }",
        )
        fun hits(name: String, body: String) = scan(listOf(compileWith(listOf(libJar, lib), coreJava(name, body)), lib, libJar)).violations
        val direct = hits("D1", "public class D1 { kotlinx.zz.Lib l; }")
        assertTrue(direct.joinToString("\n"), direct.any { it.where.startsWith("kotlinx/zz/Lib") && it.detail.contains("android/os/Bundle") })
        val chained = hits("D2", "public class D2 { kotlinx.zz.A a; }")
        assertTrue(chained.joinToString("\n"), chained.any { it.where.startsWith("kotlinx/zz/B") && it.detail.contains("android/os/Bundle") })
        val generic = hits("D3", "public class D3 { kotlinx.zz.Gen g; }")
        assertTrue(generic.joinToString("\n"), generic.any { it.where.startsWith("kotlinx/zz/Gen") })
        val clean = hits("D4", "public class D4 { int n = kotlinx.zz.Clean.n(); }")
        assertTrue(clean.joinToString("\n"), clean.isEmpty())
    }

    @Test fun coroutinesAndroidIsDeniedByName() {
        val lib = jarOf("coroutines.jar", "kotlinx/coroutines/android/HandlerContext.java" to "package kotlinx.coroutines.android; public class HandlerContext { }")
        val dir = compileWith(listOf(libJar, lib), coreJava("H", "public class H { kotlinx.coroutines.android.HandlerContext h; }"))
        val hits = scan(listOf(dir, lib, libJar)).violations
        assertTrue(hits.joinToString("\n"), hits.any { it.detail.contains("platform type kotlinx/coroutines/android/HandlerContext") })
        coreKt("import kotlinx.coroutines.android.HandlerContext")
        assertFlaggedAtLine(3)
        coreKt("val d = kotlinx . coroutines . android . Dispatchers")
        assertFlaggedAtLine(3)
        coreKt("val a = \"kotlinx.coroutines.android.AndroidDispatcherFactory\"")
        assertFlaggedAtLine(3)
        coreKt("import kotlinx.coroutines.flow.Flow", "val ok = kotlinx.coroutines.Dispatchers.Default")
        assertTrue(sourceHits().joinToString("\n"), sourceHits().isEmpty())
    }

    @Test fun allowedRootClassFoundNowhereIsUnresolved() {
        val stub = "kotlinx/missing/X.java" to "package kotlinx.missing; public class X { }"
        val dir = compile(stub, coreJava("M", "public class M { kotlinx.missing.X x; }"))
        File(dir, "kotlinx/missing/X.class").delete()
        val hits = scan(listOf(dir, libJar)).violations
        assertTrue(hits.joinToString("\n"), hits.any { it.detail.contains("unresolved class kotlinx/missing/X") })
    }

    @Test fun classFromAPlatformJarIsNotTrustedAsJavax() {
        val platform = zip(
            compileWith(
                listOf(libJar),
                "android/os/Build.java" to "package android.os; public class Build { }",
                "javax/zz/Foo.java" to "package javax.zz; public class Foo { }",
            ),
            File(tmp, "mockable-android.jar"),
        )
        val dir = compileWith(listOf(libJar, platform), coreJava("J", "public class J { javax.zz.Foo f; }"))
        val hits = scan(listOf(dir, platform, libJar)).violations
        assertTrue(hits.joinToString("\n"), hits.any { it.detail.contains("platform class javax/zz/Foo") })
    }

    @Test fun javaxMicroeditionIsDeniedEvenWithoutAnyJar() {
        val stub = "javax/microedition/khronos/egl/EGL10.java" to "package javax.microedition.khronos.egl; public interface EGL10 { }"
        val dir = compile(stub, coreJava("E", "public class E { javax.microedition.khronos.egl.EGL10 e; String s = \"javax.microedition.khronos.egl.EGLContext\"; }"))
        File(dir, "javax/microedition/khronos/egl/EGL10.class").delete()
        val hits = scan(listOf(dir, libJar)).violations
        assertTrue(hits.joinToString("\n"), hits.any { it.detail.contains("platform type javax/microedition/khronos/egl/EGL10") })
        assertTrue(hits.joinToString("\n"), hits.any { it.detail.contains("class name string") })
        coreKt("import javax.microedition.khronos.egl.EGL10")
        assertFlaggedAtLine(3)
        coreKt("val a = \"javax.microedition.khronos.egl.EGLContext\"")
        assertFlaggedAtLine(3)
        coreKt("import javax.inject.Inject", "import javax.net.SocketFactory")
        assertTrue(sourceHits().joinToString("\n"), sourceHits().isEmpty())
    }

    @Test fun javaRuntimeClassesInJavaxPassWithoutAJar() {
        val hits = hitsOf(coreJava("Net", "public class Net { javax.net.SocketFactory f; java.util.Map<String, java.util.function.Function<String, String>> m; }"))
        assertTrue(hits.joinToString("\n"), hits.isEmpty())
    }

    // Source: the package line is tokenised, not matched.

    @Test fun backtickedPackageIdentifierInAFileAnnotationDoesNotHideTheBridge() {
        put("src/main/kotlin/zz/Q.kt", "package zz", "object Q { object `package` { const val x = \"UNUSED_DECOY\" } }")
        put(
            "src/main/kotlin/kotlinx/zz/Bridge.kt", "@file:Suppress(zz.Q.", "`package`", ".x", ")", "package kotlinx.zz",
            "object Bridge { fun model(): String = android.os.Build.MODEL }",
        )
        coreKt("import kotlinx.zz.Bridge", "fun b() = Bridge.model()")
        assertFlaggedAtLine(3)
        assertTrue(sourceHits().single().detail.startsWith("Reference outside core"))
    }

    @Test fun annotationsBeforeThePackageAreSkippedWhateverTheirShape() {
        for ((i, head) in listOf(
            "@file:JvmName(\"A\") @file:Suppress(\"X\", \"Y(\") package com.furgo.launcher.core.x",
            "@file:[JvmName(\"A\") Suppress(\"X\")]\npackage com.furgo.launcher.core.x",
            "@file:Suppress(\n  \"a\",\n  \"b)\",\n)\n\n  package\n  com.furgo.launcher\n  .core.x",
            "@file:Foo(1, (2 + 3), listOf(4))\n/* package nope */ package com.furgo.launcher.core.x",
        ).withIndex()) {
            put("src/main/kotlin/elsewhere/H$i.kt", head, "import android.os.Build")
        }
        assertEquals(4, sourceHits().map { it.where }.distinct().size)
    }

    @Test fun javaPackageWithAnnotationIsRead() {
        put("src/main/java/elsewhere/package-info.java", "/** doc */", "@Deprecated", "package com.furgo.launcher.core.j;")
        put("src/main/java/elsewhere/J.java", "@Deprecated(since = \"(\") package com.furgo.launcher.core.j;", "import android.os.Bundle;")
        assertEquals(listOf("src/main/java/elsewhere/J.java"), sourceHits().map { it.where })
    }

    @Test fun noPackageDeclarationIsNotCoreWhateverFollows() {
        put("src/main/kotlin/elsewhere/N.kt", "import android.os.Build", "// package com.furgo.launcher.core.x", "val s = \"package com.furgo.launcher.core.x\"")
        assertTrue(sourceHits().isEmpty())
    }

    @Test(timeout = 20_000) fun packageAndImportScansAreLinear() {
        val spaces = " ".repeat(20_000)
        for ((i, text) in listOf(
            "package$spaces#", "import$spaces#", "package a$spaces#", "import a.b$spaces#", "@file:Foo(${spaces}package x", "import $spaces.$spaces.$spaces#",
            "package " + "a . ".repeat(5000) + "#", "import " + "a . ".repeat(5000) + "#", "import ".repeat(5000), "@".repeat(20_000),
            "@file:A<".repeat(5000), "@file:A<B>".repeat(5000), "@file:\n".repeat(5000), "@file :\n".repeat(5000), "@file:A<(".repeat(5000),
            "`".repeat(20_000), "package " + "`a`.".repeat(5000) + "#", "package `" + "a".repeat(20_000), "#!" + "/*".repeat(10_000),
        ).withIndex()) {
            put("src/main/kotlin/com/furgo/launcher/core/x/Slow$i.kt", "package com.furgo.launcher.core.x", text)
            put("src/main/kotlin/elsewhere/Slow$i.kt", text)
            put("src/main/java/elsewhere/Slow$i.java", text)
        }
        sourceHits()
    }

    // Hidden overrides: every way to write the name.

    @Test fun hiddenOverrideInEveryLiteralFormIsReported() {
        for ((i, line) in listOf(
            "@file:Suppress(\"\"\"INVISIBLE_MEMBER\"\"\")",
            "@file:Suppress(\"UNUSED\", \"\"\"INVISIBLE_MEMBER\"\"\", \"INVISIBLE_REFERENCE\")",
            "@file:Suppress(\"INVISIBLE_MEMBER\")",
            "@file:Suppress(\"\\u0049NVISIBLE_MEMBER\")",
            "@file:Suppress(\"INVISIBLE_\" + \"MEMBER\")",
            "@file:Suppress(*arrayOf(\"INVISIBLE_REFERENCE\"))",
            "@file:\\u004AvmPackageName(\"x\")",
            "@file:`JvmPackageName`(\"x\")",
        ).withIndex()) {
            put("src/main/kotlin/zz/Hid$i.kt", line, "package zz")
        }
        put("src/main/java/zz/H.java", "@SuppressWarnings(\"\\u0049NVISIBLE_MEMBER\") class H { }")
        assertEquals(9, sourceHits().map { it.where }.distinct().size)
    }

    // Custom source directories.

    @Test fun sourceDirectoryOutsideSrcIsScannedWhenHandedOver() {
        put("extra/kotlinx/zz/Bridge.kt", "package kotlinx.zz", "val m = android.os.Build.MODEL")
        put("extra/com/furgo/launcher/core/common/Late.kt", "package com.furgo.launcher.core.common", "import kotlinx.zz.Bridge")
        assertTrue(sourceHits().isEmpty())
        val report = CorePackageRule.scanSources(tmp, listOf(File(tmp, "extra")))
        assertTrue(report.violations.joinToString("\n"), report.violations.any { it.where == "extra/com/furgo/launcher/core/common/Late.kt" && it.line == 2 })
        assertTrue(report.violations.any { it.detail.startsWith("core sources must live under src/main") })
        assertTrue(report.files.toString(), report.files.containsAll(listOf("extra/kotlinx/zz/Bridge.kt", "extra/com/furgo/launcher/core/common/Late.kt")))
        assertEquals(listOf(File(tmp, "extra")), report.roots.filter { it.name == "extra" })
    }

    @Test fun oversizedClassEntriesFailInsteadOfBeingRead() {
        val dir = File(tmp, "big/com/furgo/launcher/core/x").also { it.mkdirs() }
        File(dir, "Big.class").outputStream().use { o -> repeat(9) { o.write(ByteArray(1024 * 1024)) } }
        try {
            scan(listOf(File(tmp, "big")))
            throw AssertionError("expected a failure")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message, expected.message!!.contains("larger than"))
        }
        val jar = File(tmp, "big.jar")
        java.util.zip.ZipOutputStream(jar.outputStream()).use { z ->
            z.putNextEntry(java.util.zip.ZipEntry("com/furgo/launcher/core/x/Big.class")); repeat(9) { z.write(ByteArray(1024 * 1024)) }; z.closeEntry()
        }
        try {
            scan(listOf(jar))
            throw AssertionError("expected a failure")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message, expected.message!!.contains("larger than"))
        }
    }

    // Round 3: dependency classes are followed whatever their package, trusted only by origin, never by name.

    private fun hitsWith(jars: List<File>, core: Pair<String, String>, stdlib: Collection<File> = listOf(libJar)): List<CorePackageRule.Violation> {
        val dir = compileWith(listOf(libJar) + jars, core)
        return scan(listOf(dir) + jars + libJar, stdlib = stdlib).violations
    }

    private fun jarWithout(name: String, removed: List<String>, vararg sources: Pair<String, String>): File {
        val dir = compileWith(listOf(libJar), bundleStub, *sources)
        removed.forEach { File(dir, "$it.class").delete() }
        return zip(dir, File(tmp, name), exclude = "android/")
    }

    @Test fun everyReferencedClassIsFollowedWhateverItsPackage() {
        val bridge = "kotlinx/zz/Bridge.java" to "package kotlinx.zz; public class Bridge { public static Object m() { return new zz.Impl(); } }"
        val impl = "zz/Impl.java" to "package zz; public class Impl { public Object b = android.os.Bundle.n(); }"
        val core = coreJava("C1", "public class C1 { Object o = kotlinx.zz.Bridge.m(); }")
        val chained = hitsWith(listOf(jarOf("chain.jar", bridge, impl)), core)
        assertTrue(chained.joinToString("\n"), chained.any { it.where.startsWith("zz/Impl") && it.detail.contains("android/os/Bundle") })
        val missing = hitsWith(listOf(jarWithout("broken.jar", listOf("zz/Impl"), bridge, impl)), core)
        assertTrue(missing.joinToString("\n"), missing.any { it.where.startsWith("kotlinx/zz/Bridge") && it.detail.contains("unresolved class zz/Impl") })
        val clean = hitsWith(listOf(jarOf("fine.jar", bridge, "zz/Impl.java" to "package zz; public class Impl { }")), core)
        assertTrue(clean.joinToString("\n"), clean.isEmpty())
    }

    @Test fun stdlibIsTrustedByTheGivenComponentNotByItsFileName() {
        val evil = jarOf("kotlin-stdlib-evil.jar", "kotlin/Evil.java" to "package kotlin; public class Evil { public static Object m() { return android.os.Bundle.n(); } }")
        val core = coreJava("K1", "public class K1 { Object o = kotlin.Evil.m(); }")
        val hits = hitsWith(listOf(evil), core)
        assertTrue(hits.joinToString("\n"), hits.any { it.where.startsWith("kotlin/Evil") && it.detail.contains("android/os/Bundle") })
        // The trust is the list that Gradle writes from the component id: a jar on that list is not read.
        val trusted = hitsWith(listOf(evil), core, stdlib = listOf(libJar, evil))
        assertTrue(trusted.joinToString("\n"), trusted.isEmpty())
    }

    @Test fun jarClassUnderJavaOrInAJdkPackageShadowsTheJdk() {
        javacExtra = listOf("--release", "8")
        val java = jarOf("javaevil.jar", "java/zz/Evil.java" to "package java.zz; public class Evil { public static Object m() { return android.os.Bundle.n(); } }")
        val viaJava = hitsWith(listOf(java), coreJava("S1", "public class S1 { Object o = java.zz.Evil.m(); }"))
        assertTrue(viaJava.joinToString("\n"), viaJava.any { it.detail.contains("shadows a JDK name") && it.where.startsWith("java/zz/Evil") })
        val naming = jarOf("naming.jar", "javax/naming/InitialContext.java" to "package javax.naming; public class InitialContext { public static Object m() { return android.os.Bundle.n(); } }")
        val viaJavax = hitsWith(listOf(naming), coreJava("S2", "public class S2 { javax.naming.InitialContext c; }"))
        assertTrue(viaJavax.joinToString("\n"), viaJavax.any { it.detail.contains("shadows a JDK name") && it.where.startsWith("javax/naming/InitialContext") })
        // Its own references are followed too: the jar class is looked up before the JDK.
        assertTrue(viaJavax.joinToString("\n"), viaJavax.any { it.detail.contains("android/os/Bundle") })
    }

    @Test fun dependencyJarThatCarriesItsOwnPlatformClassCannotHideAJdkShadow() {
        // A jar with android/os/Build next to javax/naming/InitialContext: the platform-jar exemption must not make the shadow pass as the JDK.
        javacExtra = listOf("--release", "8")
        val dir = compileWith(
            listOf(libJar),
            "android/os/Build.java" to "package android.os; public class Build { }",
            "javax/naming/InitialContext.java" to "package javax.naming; public class InitialContext { }",
        )
        val jar = zip(dir, File(tmp, "disguised.jar"))
        val core = compileWith(listOf(libJar), coreJava("P1", "public class P1 { javax.naming.InitialContext c; }"))
        val hits = scan(listOf(core, jar, libJar)).violations
        assertTrue(hits.joinToString("\n"), hits.any { it.detail.contains("shadows a JDK name") && it.where.startsWith("javax/naming/InitialContext") })
        assertTrue(hits.joinToString("\n"), hits.any { it.detail.contains("platform jar on the classpath") })
        // Only the caller that owns a mockable android.jar (the unit-test classpath) may switch that off, and nothing else relaxes.
        val allowed = CorePackageRule.scanClasspath(listOf(core, jar, libJar), emptyList(), listOf(libJar), allowPlatformJars = true).violations
        assertTrue(allowed.joinToString("\n"), allowed.none { it.detail.contains("platform jar on the classpath") })
    }

    @Test fun moduleInfoInTwoJarsIsNotADuplicateClass() {
        fun jarWithModuleInfo(name: String): File = File(tmp, name).also { jar ->
            java.util.zip.ZipOutputStream(jar.outputStream()).use { z ->
                z.putNextEntry(java.util.zip.ZipEntry("module-info.class")); z.write(byteArrayOf(1)); z.closeEntry()
                z.putNextEntry(java.util.zip.ZipEntry("META-INF/versions/9/module-info.class")); z.write(byteArrayOf(1)); z.closeEntry()
            }
        }
        val report = scan(listOf(jarWithModuleInfo("m1.jar"), jarWithModuleInfo("m2.jar")))
        assertTrue(report.violations.joinToString("\n"), report.violations.isEmpty())
    }

    @Test fun classDefinedInMoreThanOneJarIsReported() {
        val dup = "kotlinx/zz/Dup.java" to "package kotlinx.zz; public class Dup { }"
        val hits = hitsWith(listOf(jarOf("dup1.jar", dup), jarOf("dup2.jar", dup)), coreJava("U1", "public class U1 { kotlinx.zz.Dup d; }"))
        assertTrue(hits.joinToString("\n"), hits.any { it.detail.contains("class kotlinx/zz/Dup is defined in more than one jar") })
        val single = hitsWith(listOf(jarOf("dup1.jar", dup)), coreJava("U2", "public class U2 { kotlinx.zz.Dup d; }"))
        assertTrue(single.joinToString("\n"), single.isEmpty())
    }

    @Test fun classpathEntryThatIsNotADirectoryOrJarFails() {
        for (name in listOf("lib.aar", "lib.txt", "lib")) {
            val f = File(tmp, name).also { it.writeText("x") }
            try {
                scan(listOf(f))
                throw AssertionError("expected a failure for $name")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message, expected.message!!.contains("neither a directory nor a .jar/.zip"))
            }
        }
    }

    @Test fun coreClassInAMultiReleaseVersionDirectoryIsScanned() {
        val out = compile(bundleStub, coreJava("MR", "public class MR { android.os.Bundle b; }"))
        val jar = File(tmp, "mr.jar")
        java.util.zip.ZipOutputStream(jar.outputStream()).use { z ->
            z.putNextEntry(java.util.zip.ZipEntry("META-INF/versions/9/com/furgo/launcher/core/x/MR.class"))
            z.write(File(out, "com/furgo/launcher/core/x/MR.class").readBytes()); z.closeEntry()
            z.putNextEntry(java.util.zip.ZipEntry("META-INF/versions/x9/com/furgo/launcher/core/x/Other.class")); z.closeEntry()
        }
        val report = scan(listOf(jar))
        assertTrue(report.violations.joinToString("\n"), report.violations.any { it.where.startsWith("META-INF/versions/9/") && it.detail.contains("android/os/Bundle") })
        assertEquals(1, report.scanned.size)
    }

    @Test fun platformCheckAppliesToFreeFormConstants() {
        for ((i, s) in listOf("x Landroid/os/Build; y", "see Lorg/json/JSONObject; here", "a Landroidx/core/Foo<b").withIndex()) {
            val hits = classHits(coreJava("Free$i", "public class Free$i { String s = \"$s\"; }"))
            assertTrue("$s: $hits", hits.any { it.detail.contains("android/os/Build") || it.detail.contains("org/json/JSONObject") || it.detail.contains("androidx/core/Foo") })
        }
    }

    @Test fun coreClassFromASourceTheScanDidNotTreatAsCoreIsReported() {
        val dir = compile(coreJava("Src", "public class Src { }"))
        val good = CorePackageRule.checkCoreClassSources(listOf(dir), listOf("src/main/kotlin/com/furgo/launcher/core/x/Src.java"))
        assertTrue(good.joinToString("\n"), good.isEmpty())
        val bad = CorePackageRule.checkCoreClassSources(listOf(dir), listOf("src/main/kotlin/com/furgo/launcher/core/x/Other.kt"))
        assertTrue(bad.joinToString("\n"), bad.single().detail.contains("comes from Src.java"))
        javacExtra = listOf("-g:none")
        val bare = CorePackageRule.checkCoreClassSources(listOf(compile(coreJava("Bare", "public class Bare { }"))), listOf("Bare.java"))
        assertTrue(bare.joinToString("\n"), bare.single().detail.contains("no SourceFile"))
    }

    @Test fun realCoreClassesComeFromSourcesTheScanTreatedAsCore() {
        val module = CorePackageRule.moduleDir()
        val declared = CorePackageRule.variantSourceDirs().values.flatten().filter { it.isDirectory }.distinct()
        val coreSources = CorePackageRule.scanSources(module, declared).scanned
        val dirs = CorePackageRule.variantClassDirs()
        assertTrue(dirs.isNotEmpty())
        for ((variant, entries) in dirs) {
            assertTrue("$variant: no core class directory", entries.any { File(it, "com/furgo/launcher/core/common/Clock.class").isFile })
            val hits = CorePackageRule.checkCoreClassSources(entries, coreSources)
            assertTrue("$variant:\n" + hits.joinToString("\n"), hits.isEmpty())
        }
    }

    @Test fun realKotlinStdlibIsIdentifiedByComponentIdInEveryVariant() {
        val stdlib = CorePackageRule.variantStdlibJars()
        val jars = CorePackageRule.variantJars()
        assertEquals(jars.keys, stdlib.keys)
        for ((variant, files) in stdlib) {
            assertEquals("$variant: exactly one kotlin-stdlib jar: $files", 1, files.size)
            assertTrue("$variant: $files not in the runtime jars", jars.getValue(variant).containsAll(files))
            assertTrue("$variant: $files", files.all { it.name.startsWith("kotlin-stdlib-") })
        }
        val onTestClasspath = CorePackageRule.classpath().map { it.canonicalFile }
        assertTrue("kotlin-stdlib of the variants is not on the test classpath", stdlib.values.flatten().all { it.canonicalFile in onTestClasspath })
    }

    // Round 3: the package line, the generated-sources location, org.jetbrains.annotations.

    private fun assertElsewhereFileIsCore(vararg lines: String, flaggedLine: Int) {
        put("src/main/kotlin/elsewhere/Hide.kt", *lines)
        assertEquals(sourceHits().joinToString("\n"), listOf(flaggedLine), sourceHits().map { it.line })
    }

    @Test fun fileAnnotationTargetOnItsOwnLineStillMakesTheFileCore() {
        assertElsewhereFileIsCore("@file:", "Suppress(\"X\")", "package com.furgo.launcher.core.x", "import android.os.Build", flaggedLine = 4)
        assertElsewhereFileIsCore("@file:", "JvmName", "package com.furgo.launcher.core.x", "import android.os.Build", flaggedLine = 4)
    }

    @Test fun fileAnnotationWithSpacesAroundTheColonStillMakesTheFileCore() {
        assertElsewhereFileIsCore("@file : Suppress(\"X\")", "package com.furgo.launcher.core.x", "import android.os.Build", flaggedLine = 3)
        assertElsewhereFileIsCore("@file\n  :\n  JvmName(\"H\") package com.furgo.launcher.core.x", "import android.os.Build", flaggedLine = 4)
    }

    @Test fun fileAnnotationWithTypeArgumentsStillMakesTheFileCore() {
        assertElsewhereFileIsCore("@file:A<B>(\"x\")", "package com.furgo.launcher.core.x", "import android.os.Build", flaggedLine = 3)
        assertElsewhereFileIsCore("@file:A<B<C>, D>", "package com.furgo.launcher.core.x", "import android.os.Build", flaggedLine = 3)
        assertElsewhereFileIsCore("@file:[A<B>(1) C]", "package com.furgo.launcher.core.x", "import android.os.Build", flaggedLine = 3)
    }

    @Test fun shebangLineDoesNotHideThePackage() {
        assertElsewhereFileIsCore("#!/usr/bin/env kotlin", "package com.furgo.launcher.core.x", "import android.os.Build", flaggedLine = 3)
        // An opening comment or quote on the shebang line must not swallow the package line.
        assertElsewhereFileIsCore("#!/usr/bin/env kotlin /* \"", "package com.furgo.launcher.core.x", "import android.os.Build", flaggedLine = 3)
        assertElsewhereFileIsCore("﻿#!/usr/bin/env kotlin /*", "package com.furgo.launcher.core.x", "import android.os.Build", flaggedLine = 3)
    }

    @Test fun shebangLineEndedByCarriageReturnOnlyDoesNotHideThePackage() {
        File(tmp, "src/main/kotlin/elsewhere").mkdirs()
        File(tmp, "src/main/kotlin/elsewhere/Cr.kt").writeText("#!/usr/bin/env kotlin /* \"\rpackage com.furgo.launcher.core.x\rimport android.os.Build\r")
        assertEquals(listOf("src/main/kotlin/elsewhere/Cr.kt"), sourceHits().map { it.where }.distinct())
    }

    @Test fun nestedClassIsSkippedByTheSourceCrossCheckOnlyWithAnInnerClassesAttribute() {
        // `Src$Fake` is a top-level class whose name contains `$`: no InnerClasses attribute, so it is checked and its file is not core.
        val dir = compile(
            coreJava("Outer", "public class Outer { public class In { } }"),
            "com/furgo/launcher/core/x/Other.java" to "package com.furgo.launcher.core.x; class Outer\$Fake { }",
        )
        val hits = CorePackageRule.checkCoreClassSources(listOf(dir), listOf("src/main/kotlin/com/furgo/launcher/core/x/Outer.java"))
        assertEquals(hits.joinToString("\n"), listOf("com/furgo/launcher/core/x/Outer\$Fake.class"), hits.map { it.where })
        assertTrue(hits.single().detail.contains("comes from Other.java"))
    }

    @Test fun backtickedPackageSegmentDoesNotHideThePackage() {
        assertElsewhereFileIsCore("package com.furgo.launcher.`core`.x", "import android.os.Build", flaggedLine = 2)
        assertElsewhereFileIsCore("package `com`.furgo.`launcher`.core", "import android.os.Build", flaggedLine = 2)
        put("src/main/kotlin/elsewhere/Hide.kt", "package com.furgo.launcher.`corelike`", "import android.os.Build")
        assertTrue(sourceHits().isEmpty())
        // A first-party package written with backticks is still recorded as non-core.
        put("src/main/kotlin/zz/Bridge.kt", "package `zz`", "class Bridge")
        coreKt("val b = zz.Bridge()")
        assertFlaggedAtLine(3)
    }

    @Test fun orgJetbrainsAnnotationsAreAllowedInClassFilesOnlyNotInSource() {
        coreKt("val x: org.jetbrains.annotations.NotNull? = null")
        assertFlaggedAtLine(3)
        coreKt("fun f(@org . jetbrains . annotations.Nullable s: String?) {}")
        assertFlaggedAtLine(3)
        coreKt("val ok = a.org.jetbrains.annotations.b + \"org.jetbrains.annotations.NotNull\"")
        assertTrue(sourceHits().joinToString("\n"), sourceHits().isEmpty())
        // The class files stay allowed: Kotlin writes them.
        val hits = hitsOf(coreJava("Notnull", "public class Notnull { @org.jetbrains.annotations.NotNull String s = \"x\"; }"))
        assertTrue(hits.joinToString("\n"), hits.isEmpty())
    }

    @Test fun generatedSourcesAreScannedButTheirLocationIsNotAViolation() {
        put("build/generated/ksp/debug/kotlin/com/furgo/launcher/core/x/Gen.kt", "package com.furgo.launcher.core.x", "val ok = 1")
        put("build/generated/ksp/debug/kotlin/com/furgo/launcher/core/x/Bad.kt", "package com.furgo.launcher.core.x", "import android.os.Build")
        val root = File(tmp, "build/generated/ksp/debug/kotlin")
        val report = CorePackageRule.scanSources(tmp, listOf(root))
        assertEquals(report.violations.joinToString("\n"), listOf("Bad.kt"), report.violations.map { it.where.substringAfterLast('/') })
        assertEquals(2, report.violations.single().line)
        assertEquals(2, report.scanned.size)
        // Look-alikes are outside: the location rule applies.
        for (dir in listOf("build/generatedx/kotlin", "other/build/generated/kotlin", "build/generate/kotlin")) {
            put("$dir/com/furgo/launcher/core/x/Gen.kt", "package com.furgo.launcher.core.x", "val ok = 1")
            val hits = CorePackageRule.scanSources(tmp, listOf(File(tmp, dir))).violations
            assertTrue("$dir: $hits", hits.any { it.detail.startsWith("core sources must live under src/main") })
        }
    }

    // Dependency string constants, generic signatures, run stamp (#350).

    @Test fun followedDependencyClassStringConstantsAreChecked() {
        val core = coreJava("D1", "public class D1 { Object o = kotlinx.zz.Reflect.m(); }")
        fun hits(body: String) = hitsWith(listOf(jarOf("dep.jar", "kotlinx/zz/Reflect.java" to "package kotlinx.zz; public class Reflect { public static Object m() { $body } }")), core)
        for (literal in listOf("android.os.Bundle", "androidx/core/Foo", "Landroid/os/Bundle;", "[Landroid.os.Bundle;", "com.android.internal.Foo")) {
            val found = hits("return \"$literal\";")
            assertTrue("$literal: ${found.joinToString("\n")}", found.any { it.where.startsWith("kotlinx/zz/Reflect") && it.detail.contains("dependency of core references") })
        }
        // Constants that only look Android-ish stay clean, as in core classes.
        val clean = hits("return \"android.permission.CAMERA\" + \"android.intent.action.MAIN\" + \"Light/dark;\" + \"https://example.com/android/os/Bundle\" + \"org.jetbrains.annotations.NotNull\";")
        assertTrue(clean.joinToString("\n"), clean.isEmpty())
    }

    @Test fun genericSignatureIsReadTokenByToken() {
        assertEquals(listOf("java/util/Map", "x/Y"), CorePackageRule.signatureTypes("Ljava/util/Map<[ILx/Y;>;"))
        assertEquals(listOf("java/util/Map", "a/B", "c/D"), CorePackageRule.signatureTypes("Ljava/util/Map<+La/B;-[[Lc/D;>;"))
        assertEquals(listOf("java/lang/Object", "java/lang/Comparable", "p/O", "p/O\$I"), CorePackageRule.signatureTypes("<T:Ljava/lang/Object;U::Ljava/lang/Comparable<TT;>;>(TT;[J)Lp/O<*>.I;"))
        assertEquals(listOf("java/lang/Exception"), CorePackageRule.signatureTypes("()V^Ljava/lang/Exception;"))
        assertEquals(listOf("java/util/List", "p/O", "p/O\$I"), CorePackageRule.signatureTypes("Ljava/util/List<Lp/O<TT;>.I;>;"))
        for (bad in listOf("Ljava/util/Map<", "Ljava/util/Map<>;", "<T>", "Lx", "Q", "TT")) assertEquals(bad, null, CorePackageRule.signatureTypes(bad))
    }

    @Test fun androidTypeAfterAPrimitiveArrayInATypeArgumentIsReported() {
        val single = hitsOf(coreJava("G2", "public class G2 { java.util.Map<int[], android.os.Bundle> m; }"))
        assertTrue(single.joinToString("\n"), single.any { it.detail.contains("android/os/Bundle") })
    }

    @Test fun hostileTypeParameterNameThatLooksLikeAnAndroidTypeIsReported() {
        // `<Landroid/os/Bundle;:Ljava/lang/Object;>Ljava/lang/Object;` is not a valid signature (the identifier holds `/` and `;`): the
        // tokeniser steps aside and the regex still finds the name. javac cannot write it, so a 19-character parameter name is patched.
        assertEquals(null, CorePackageRule.signatureTypes("<Landroid/os/Bundle;:Ljava/lang/Object;>Ljava/lang/Object;"))
        val dir = compile(bundleStub, coreJava("Gen", "public class Gen<TTTTTTTTTTTTTTTTTTT> { }"))
        val cls = File(dir, "com/furgo/launcher/core/x/Gen.class")
        val text = cls.readBytes().toString(Charsets.ISO_8859_1)
        assertTrue(text.contains("<TTTTTTTTTTTTTTTTTTT:Ljava/lang/Object;>"))
        cls.writeBytes(text.replace("<TTTTTTTTTTTTTTTTTTT:", "<Landroid/os/Bundle;:").toByteArray(Charsets.ISO_8859_1))
        val hits = scan(listOf(dir, libJar)).violations
        assertTrue(hits.joinToString("\n"), hits.any { it.where.endsWith("core/x/Gen.class") && it.detail.contains("android/os/Bundle") })
    }

    @Test fun hostileSignaturesAreCappedAndStayFast() {
        val chain = "Lp0/" + (1..30_000).joinToString("/") { "s$it" } + ";"
        val started = System.nanoTime()
        assertEquals(listOf(chain.substring(1, chain.length - 1)), CorePackageRule.signatureTypes(chain))
        val deep = "La/B<".repeat(30_000) + "Lx/Y;" + ">;".repeat(30_000)
        assertEquals(null, CorePackageRule.signatureTypes(deep))
        val inner = "La/B" + "<TT;>.I".repeat(30_000) + ";"
        assertEquals(null, CorePackageRule.signatureTypes(inner))
        val many = "La/B<" + "Lx/Y;".repeat(30_000) + ">;"
        assertEquals(null, CorePackageRule.signatureTypes(many))
        assertTrue("took ${(System.nanoTime() - started) / 1_000_000} ms", (System.nanoTime() - started) < 5_000_000_000L)
    }

    /** A core class file that holds nothing but a `Signature` attribute with [signature], written by hand (javac never writes the hostile ones). */
    private fun classWithSignature(signature: String, name: String = "com/furgo/launcher/core/x/Hand", superName: String = "java/lang/Object"): File {
        val dir = File(tmp, "hand${compiles++}")
        val file = File(dir, "$name.class").also { it.parentFile!!.mkdirs() }
        java.io.DataOutputStream(file.outputStream()).use { o ->
            o.writeInt(0xCAFEBABE.toInt()); o.writeShort(0); o.writeShort(52); o.writeShort(7)
            o.writeByte(1); o.writeUTF(name)
            o.writeByte(7); o.writeShort(1)
            o.writeByte(1); o.writeUTF(superName)
            o.writeByte(7); o.writeShort(3)
            o.writeByte(1); o.writeUTF("Signature")
            o.writeByte(1); o.writeUTF(signature)
            o.writeShort(0x21); o.writeShort(2); o.writeShort(4); o.writeShort(0); o.writeShort(0); o.writeShort(0)
            o.writeShort(1); o.writeShort(5); o.writeInt(2); o.writeShort(6)
        }
        return dir
    }

    private fun handHits(signature: String): List<CorePackageRule.Violation> {
        val started = System.nanoTime()
        val hits = scan(listOf(classWithSignature(signature), libJar)).violations
        assertTrue("took ${(System.nanoTime() - started) / 1_000_000} ms", (System.nanoTime() - started) < 10_000_000_000L)
        return hits
    }

    /** Scans a core class that reaches the class `kotlinx/zz/Hand`, whose bytes are written by hand with [signature] (a jar, so it is a followed dependency). */
    private fun depHits(signature: String): List<CorePackageRule.Violation> {
        val stub = jarOf("stub${compiles}.jar", "kotlinx/zz/Hand.java" to "package kotlinx.zz; public class Hand { public static Object m() { return null; } }")
        val core = compileWith(listOf(libJar, stub), coreJava("D2", "public class D2 { Object o = kotlinx.zz.Hand.m(); }"))
        val hand = zip(classWithSignature(signature, "kotlinx/zz/Hand"), File(tmp, "hand${compiles++}.jar"))
        return scan(listOf(core, hand, libJar)).violations
    }

    private val unreadable = "signature too large or malformed to read"

    @Test fun descriptorNamesThatBreakTheClassNameRuleAreUnreadable() {
        for (sig in listOf("Lcom/furgo/launcher/core/x[ILandroid/os/Bundle;", "Lcom/furgo/launcher/core//x;", "L/a/B;", "La/B/;")) {
            val core = handHits(sig)
            assertTrue("core $sig: ${core.joinToString("\n") { it.toString().take(200) }}", core.any { it.detail.contains(unreadable) })
            val dep = depHits(sig)
            assertTrue("dependency $sig: ${dep.joinToString("\n") { it.toString().take(200) }}", dep.any { it.detail.contains("dependency of core references $unreadable") })
        }
        // Real descriptors keep reading: `$` and `/` are ordinary.
        assertTrue(handHits("Lcom/furgo/launcher/core/x/Hand\$In;").none { it.detail.contains(unreadable) })
    }

    @Test fun signatureCapsHoldAtTheExactBoundary() {
        // Inner classes: 64 ok, 65 not; the names cap (10,000) is far away, so the inner cap is what fires.
        assertEquals(65, CorePackageRule.signatureTypes("La/B" + ".I".repeat(64) + ";")!!.size)
        assertEquals(null, CorePackageRule.signatureTypes("La/B" + ".I".repeat(65) + ";"))
        assertEquals(null, CorePackageRule.signatureTypes("La/B" + ".I".repeat(100) + ";"))
        // Nesting: 64 reference types deep (63 wrappers and the leaf) ok, 65 not.
        assertEquals(63 + 1, CorePackageRule.signatureTypes("La/B<".repeat(63) + "Lx/Y;" + ">;".repeat(63))!!.size)
        assertEquals(null, CorePackageRule.signatureTypes("La/B<".repeat(64) + "Lx/Y;" + ">;".repeat(64)))
    }

    @Test fun descriptorNameWithDotAngleBracketOrColonIsUnreadableEvenUnderCore() {
        for (sig in listOf("Lcom/furgo/launcher/core/x.;", "Lcom/furgo/launcher/core/x<Y;", "Lcom/furgo/launcher/core/x>Y;", "Lcom/furgo/launcher/core/x:Y;")) {
            val hits = handHits(sig)
            assertTrue("$sig: ${hits.joinToString("\n") { it.toString().take(200) }}", hits.any { it.detail.contains(unreadable) })
        }
    }

    @Test fun plainClassNameThatBreaksTheClassNameRuleIsUnreadable() {
        for (bad in listOf("com/furgo/launcher/core/x.Y", "com/furgo/launcher/core/x<Y", "com/furgo/launcher/core/x>Y", "com/furgo/launcher/core/x:Y", "com/furgo/launcher/core/x;Y", "com/furgo/launcher/core/x[Y", "com/furgo/launcher/core//Y", "/zz/Y", "zz/Y/")) {
            val hits = scan(listOf(classWithSignature("Lx/Y;", superName = bad), libJar)).violations
            assertTrue("$bad: ${hits.joinToString("\n") { it.toString().take(200) }}", hits.any { it.detail.contains(unreadable) })
        }
        val ok = scan(listOf(classWithSignature("Lx/Y;", superName = "java/lang/Object"), libJar)).violations
        assertTrue(ok.none { it.detail.contains(unreadable) })
    }

    @Test fun plainClassNameWithASpaceOrParenthesisIsLegalAndNotUnreadable() {
        // Kotlin names the classes of a backticked function after it: `UnitCheckPerfTest$api 30 fills every field$o$1`.
        for (ok in listOf("com/furgo/launcher/core/x/A b\$1", "com/furgo/launcher/core/x/A(b)\$o\$1", "com/furgo/launcher/core/x/T\$api 30 fills every field\$o\$1")) {
            val hits = scan(listOf(classWithSignature("Lx/Y;", superName = ok), libJar)).violations
            assertTrue("$ok: ${hits.joinToString("\n") { it.toString().take(200) }}", hits.none { it.detail.contains(unreadable) })
        }
    }

    @Test fun anonymousInnerClassNameIsNotUnreadable() {
        val hits = hitsOf(coreJava("Bt", "public class Bt { Runnable r = new Runnable() { public void run() { } }; }"))
        assertTrue(hits.joinToString("\n"), hits.none { it.detail.contains(unreadable) })
    }

    @Test fun platformNameAfterAnyLIsFoundWhateverFollowsTheRun() {
        val expected = mapOf(
            "xLandroid/os/Build.VERSION;" to "android/os/Build", "xLandroid/os/Build;" to "android/os/Build", "xLandroid/os/Build<" to "android/os/Build",
            "[ILandroid/os/Bundle;" to "android/os/Bundle", "!Landroid/os/Build\$Inner.X;" to "android/os/Build\$Inner",
        )
        for ((s, name) in expected) assertEquals(s, listOf(name), CorePackageRule.platformAnywhere(s))
        assertEquals(emptyList<String>(), CorePackageRule.platformAnywhere("xLandroid/os/Build"))
        assertEquals(emptyList<String>(), CorePackageRule.platformAnywhere("Landroid/;"))
        val hits = hitsOf(coreJava("Dot", "public class Dot { String s = \"xLandroid/os/Build.VERSION;\"; }"))
        assertTrue(hits.joinToString("\n"), hits.any { it.where.endsWith("core/x/Dot.class") && it.detail.contains("android/os/Build") })
    }

    @Test fun hostileFreeTextWithManyPlatformPrefixesStaysLinear() {
        val started = System.nanoTime()
        // One long run with a platform prefix at every L and no terminator: a pattern that restarts at each L reads the rest of the run every time.
        assertEquals(emptyList<String>(), CorePackageRule.platformAnywhere("Landroid/".repeat(60_000) + "!"))
        assertEquals(1, CorePackageRule.platformAnywhere("Landroid/".repeat(60_000) + ";").size)
        assertTrue("took ${(System.nanoTime() - started) / 1_000_000} ms", (System.nanoTime() - started) < 10_000_000_000L)
        // Runs with nothing to match: the scanner must not search each one again and again.
        val noMatch = System.nanoTime()
        assertEquals(emptyList<String>(), CorePackageRule.platformAnywhere("L".repeat(2_000_000) + ";"))
        assertEquals(emptyList<String>(), CorePackageRule.platformAnywhere("Landroi".repeat(300_000) + ";"))
        assertTrue("took ${(System.nanoTime() - noMatch) / 1_000_000} ms", (System.nanoTime() - noMatch) < 5_000_000_000L)
        // Smoke check only (the old pattern needs about 2 s here): the regression test is the direct 540k-character call above.
        // The same on the scan path, as a 63k-character string constant (the class-file limit is 65,535 bytes).
        val scanStarted = System.nanoTime()
        val hits = hitsOf(coreJava("Quad", "public class Quad { String s = \"" + "Landroid/".repeat(7_000) + "!\"; }"))
        assertTrue(hits.joinToString("\n") { it.toString().take(200) }, hits.none { it.detail.contains("Landroid") })
        assertTrue("took ${(System.nanoTime() - scanStarted) / 1_000_000} ms", (System.nanoTime() - scanStarted) < 10_000_000_000L)
    }

    @Test fun followedDependencyWithASignaturePastTheCapIsReported() {
        val hits = depHits("La/B<".repeat(70) + "Lx/Y;" + ">;".repeat(70))
        assertTrue(hits.joinToString("\n") { it.toString().take(200) }, hits.any { it.where.startsWith("kotlinx/zz/Hand") && it.detail.contains("dependency of core references $unreadable") })
    }

    private fun deepLocal(levels: Int) =
        "public class %s { void f() { " + "java.util.List<".repeat(levels) + "java.util.Map<int[], android.os.Bundle>" + ">".repeat(levels) + " m = null; } }"

    @Test fun androidTypeInAPastTheCapLocalVariableTypeTableIsReported() {
        javacExtra = listOf("-g")
        val core = hitsOf(coreJava("Deep", deepLocal(65).format("Deep")))
        assertTrue(core.joinToString("\n") { it.toString().take(200) }, core.any { it.where.endsWith("core/x/Deep.class") && it.detail.contains("android/os/Bundle") })
        val dep = hitsWith(
            listOf(jarOf("deep.jar", "kotlinx/zz/Deep.java" to "package kotlinx.zz;\n" + deepLocal(65).format("Deep").replace("{ void f", "{ public static Object m() { return null; } void f"))),
            coreJava("D3", "public class D3 { Object o = kotlinx.zz.Deep.m(); }"),
        )
        assertTrue(dep.joinToString("\n") { it.toString().take(200) }, dep.any { it.where.startsWith("kotlinx/zz/Deep") && it.detail.contains("android/os/Bundle") })
        // The same string as a constant (free Utf8, no table).
        val str = "Ljava/util/List<".repeat(65) + "Ljava/util/Map<[ILandroid/os/Bundle;>;" + ">;".repeat(65)
        val viaString = hitsOf(coreJava("Deep2", "public class Deep2 { String s = \"$str\"; }"))
        assertTrue(viaString.joinToString("\n") { it.toString().take(200) }, viaString.any { it.detail.contains("android/os/Bundle") })
    }

    @Test fun signatureBeyondTheCapsFailsInsteadOfBeingReadByPattern() {
        // The regex fallback misses a name right after a primitive (`[ILandroid/os/Bundle;`), so a cap must not fall back to it silently.
        for (levels in listOf(64, 65, 200)) {
            val hits = handHits("La/B<".repeat(levels) + "[ILandroid/os/Bundle;" + ">;".repeat(levels))
            assertTrue("$levels: ${hits.joinToString("\n") { it.toString().take(200) }}", hits.any { it.detail.contains("too large or malformed to read") })
        }
        val repro = handHits("Ljava/util/Map<[ILandroid/os/Bundle;" + "Ljava/util/List<".repeat(65))
        assertTrue(repro.joinToString("\n") { it.toString().take(200) }, repro.any { it.detail.contains("too large or malformed to read") })
        val ok = handHits("La/B<".repeat(10) + "[ILx/Y;" + ">;".repeat(10))
        assertTrue(ok.joinToString("\n") { it.toString().take(200) }, ok.none { it.detail.contains("too large") } && ok.any { it.detail.contains("x/Y") })
    }

    @Test fun hostileSignaturesThroughTheScanNeverErrorOut() {
        val chain = handHits("L" + "a/".repeat(32_000) + "a;")
        assertTrue(chain.isNotEmpty())
        val deep = handHits("La/B<".repeat(8_000) + "Lx/Y;" + ">;".repeat(8_000))
        assertTrue(deep.any { it.detail.contains("too large or malformed to read") })
        val many = handHits("La/B<" + "Lx/Y;".repeat(12_000) + ">;")
        assertTrue(many.any { it.detail.contains("too large or malformed to read") })
        val inner = handHits("La/B" + "<TT;>.I".repeat(8_000) + ";")
        assertTrue(inner.any { it.detail.contains("too large or malformed to read") })
        assertTrue(handHits("L" + "/".repeat(60_000) + "x;").isNotEmpty())
        // The two pattern fallbacks run over a 64k-character chain without a stack overflow.
        assertTrue(handHits("L" + "a/".repeat(32_000) + "a<").any { it.detail.contains("too large or malformed to read") })
        val text = "L" + "a/".repeat(32_000) + "a;"
        val viaString = hitsOf(coreJava("Chain", "public class Chain { String s = \"$text\"; }"))
        assertTrue(viaString.joinToString("\n") { it.toString().take(200) }, viaString.none { it.detail.contains("android") })
    }

    @Test fun freeTextSignatureKeepsTheNamesReadBeforeItBreaks() {
        // Best effort for free text: the name after the primitive was read before the stray `!`, and the pattern alone would miss it.
        val hits = hitsOf(coreJava("Txt", "public class Txt { String s = \"Ljava/util/Map<[ILandroid/os/Bundle;>;!\"; }"))
        assertTrue(hits.joinToString("\n"), hits.any { it.where.endsWith("core/x/Txt.class") && it.detail.contains("android/os/Bundle") })
    }

    @Test fun classNameWithAStrayOrDoubledSlashIsNotAValidSignature() {
        for (bad in listOf("L/a/B;", "La/B/;", "La//B;")) assertEquals(bad, null, CorePackageRule.signatureTypes(bad))
        assertEquals(listOf("a/B"), CorePackageRule.signatureTypes("La/B;"))
    }

    @Test fun signatureInALocalVariableTypeTableIsReported() {
        javacExtra = listOf("-g")
        val hits = hitsOf(coreJava("Lv", "public class Lv { void f() { java.util.Map<int[], android.os.Bundle> m = null; } }"))
        assertTrue(hits.joinToString("\n"), hits.any { it.where.endsWith("core/x/Lv.class") && it.detail.contains("android/os/Bundle") })
    }

    private fun stampProps(root: File, classpath: String = "a.jar", jars: String = "x.jar\n", stdlib: String = "s.jar\n", sources: String = "src\n"): Map<String, String> {
        val arch = File(root, "src/test/kotlin/com/furgo/launcher/arch").also { it.mkdirs() }
        File(arch, "CorePackageRule.kt").writeText("rule")
        File(arch, "CorePackageRuleTest.kt").writeText("test")
        File(root, "build").mkdirs()
        fun list(name: String, text: String) = File(root, "build/debug-$name.txt").also { it.writeText(text.replace("x.jar", File(root, "x.jar").path)) }.path
        return mapOf(
            "coreguard.moduleDir" to root.path, "coreguard.classpath" to "${root.path}/$classpath",
            "coreguard.variant.debug.jars" to list("jars", jars), "coreguard.variant.debug.stdlib" to list("stdlib", stdlib),
            "coreguard.variant.debug.sources" to list("sources", sources), "other" to "1",
        )
    }

    @Test fun runStampFollowsEveryInputOfTheRun() {
        val a = File(tmp, "a").also { it.mkdirs() }
        val base = CorePackageRule.runStamp(stampProps(a))
        assertEquals(base, CorePackageRule.runStamp(stampProps(a)))
        assertEquals("a non-coreguard property is not an input", base, CorePackageRule.runStamp(stampProps(a) + ("other" to "2")))
        assertTrue("classpath", base != CorePackageRule.runStamp(stampProps(a, classpath = "b.jar")))
        assertTrue("content of the jars list", base != CorePackageRule.runStamp(stampProps(a, jars = "x.jar\ny.jar\n")))
        assertTrue("content of the stdlib list", base != CorePackageRule.runStamp(stampProps(a, stdlib = "t.jar\n")))
        assertTrue("content of the sources list", base != CorePackageRule.runStamp(stampProps(a, sources = "src\nextra\n")))
        assertTrue("an extra coreguard property", base != CorePackageRule.runStamp(stampProps(a) + ("coreguard.testClasses" to "t")))
        val arch = File(a, "src/test/kotlin/com/furgo/launcher/arch")
        for (f in listOf("CorePackageRule.kt", "CorePackageRuleTest.kt")) {
            val props = stampProps(a)
            File(arch, f).writeText("changed")
            assertTrue("source hash of $f", base != CorePackageRule.runStamp(props))
        }
        assertEquals(base, CorePackageRule.runStamp(stampProps(a)))
    }
}
