package com.furgo.launcher.core.common

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreSeamsNoAndroidImportTest {
    private val importPattern = Regex("""^\s*import\s+(android|androidx)\.""", RegexOption.MULTILINE)

    @Test
    fun coreCommonMainSourcesHaveNoAndroidImport() {
        val dir = File("src/main/kotlin/com/furgo/launcher/core/common")
        val files = dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("no sources found under ${dir.absolutePath}", files.isNotEmpty())
        val offenders = files.filter { importPattern.containsMatchIn(it.readText()) }.map { it.name }
        assertEquals(emptyList<String>(), offenders)
    }

    // The source scan above is skipped by Gradle's test-task cache when only an unused import changes;
    // this one reads the compiled main classes, so any real Android reference fails it after a recompile.
    @Test
    fun coreCommonMainClassesReferenceNoAndroidType() {
        val url = Clock::class.java.protectionDomain?.codeSource?.location
        assertNotNull("Clock has no code source", url)
        val location = File(url!!.toURI())
        val entries: Map<String, ByteArray> = if (location.isDirectory) {
            location.walkTopDown().filter { it.isFile && it.extension == "class" }
                .associate { it.relativeTo(location).invariantSeparatorsPath to it.readBytes() }
        } else {
            java.util.zip.ZipFile(location).use { zip ->
                zip.entries().asSequence().filter { it.name.endsWith(".class") }
                    .associate { it.name to zip.getInputStream(it).readBytes() }
            }
        }
        val common = entries.filterKeys { it.startsWith("com/furgo/launcher/core/common/") }
        assertTrue("no core.common classes found in $location", common.isNotEmpty())
        val offenders = common.filterValues { bytes ->
            val text = String(bytes, Charsets.ISO_8859_1)
            text.contains("android/") || text.contains("androidx/")
        }.keys
        assertEquals(emptySet<String>(), offenders)
    }

    @Test
    fun scannerDetectsAndroidImports() {
        assertTrue(importPattern.containsMatchIn("package x\n\nimport android.os.Build\n"))
        assertTrue(importPattern.containsMatchIn("import androidx.annotation.Keep"))
        assertFalse(importPattern.containsMatchIn("import java.io.File\nimport kotlin.text.Regex"))
    }
}
