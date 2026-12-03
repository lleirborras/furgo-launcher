package com.furgo.launcher.core.signals.units

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-UX-221: unit conversion constants live only under core/signals/units. */
class UnitFormatConstantScanTest {
    // Prefix forms take any trailing digits or underscores (1.61 and 1.609 may only carry trailing zeros, so 1.618, 1.6103 and 1.6091 stay clean); the others must end the literal. A Kotlin f, F, d or D suffix is allowed.
    private val prefixForms = listOf("""1\.6093[\d_]*""", """1\.609_344""", """1\.610*(?![\d_])""", """1\.609(?![\d_])""", """1\.6094[\d_]*""", """0\.278[\d_]*""", """0\.6213[\d_]*""","""0\.62137[\d_]*""", """0\.2777[\d_]*""", """2\.2369[\d_]*""")
    private val exactForms = listOf(
        """0\.44704""", """3\.6""", """273\.15""", """1\.8""", """9\s*/\s*5""", """5\s*/\s*9""",
        """6\.8947[\d_]*""", """14\.50[\d_]*""", """0\.14503[\d_]*""", """0\.0689[\d_]*""",
        """235\.21[\d_]*""", """282\.48[\d_]*""", """4\.54609[\d_]*""", """3\.78541[\d_]*""",
    )
    private val constants = Regex("""(?<![\w.])(""" + (prefixForms + exactForms).joinToString("|") + """)(?:[fFdD]|\.to\w+\()?(?![\w.])""")
    private val ownDir = "com/furgo/launcher/core/signals/units/"

    private fun scan(root: File): List<String> = root.walkTopDown()
        .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
        .filterNot { it.invariantSeparatorsPath.contains(ownDir) }
        .flatMap { f -> f.readLines().mapIndexedNotNull { i, l -> if (constants.containsMatchIn(l)) "${f.name}:${i + 1}: $l" else null } }
        .toList()

    private fun mainRoot() = File(requireNotNull(System.getProperty("coreguard.moduleDir")), "src/main")

    @Test fun noConversionConstantOutsideTheUnitsModule() {
        val hits = scan(mainRoot())
        assertTrue(hits.joinToString("\n"), hits.isEmpty())
    }

    @Test fun scanSeesTheConstantsInsideTheModule() {
        val dir = File(mainRoot(), "kotlin/$ownDir")
        assertTrue("units dir missing: $dir", dir.isDirectory)
        val own = dir.walkTopDown().filter { it.isFile }.joinToString("\n") { it.readText() }
        assertTrue(constants.containsMatchIn(own))
    }

    @Test fun scanFlagsEverySpellingElsewhere() {
        val bad = listOf(
            "val a = kmh / 3.6", "val a = kmh / 3.6f", "val a = kmh / 3.6F", "val a = kmh / 3.6d",
            "val a = c * 1.8", "val a = c * 1.8f", "val a = c * 9 / 5", "val a = c * 9/5", "val a = (f - 32) * 5 / 9",
            "val a = c + 273.15", "val a = c + 273.15f",
            "val a = km * 1.609344", "val a = km * 1.60934", "val a = km * 1.6093", "val a = km * 1.609_344",
            "val a = km * 1.609344f", "val a = km * 1.60934f",
            "val a = k * 0.621371", "val a = k * 0.6213", "val a = v * 0.44704", "val a = v * 2.23694", "val a = v * 0.27778",
            "val a = p * 6.894757", "val a = p * 14.5038", "val a = p * 0.145038", "val a = p * 14.50f", "val a = p * 0.0689476",
            "val a = kmh * 3.6.toFloat()", "val a = c * 1.8.toDouble()", "val a = km * 1.609344.toFloat()",
            "val a = v * 0.278", "val a = km * 1.61", "val a = km * 1.61f", "val a = km * 1.61.toFloat()", "val a = km * 1.610", "val a = km * 1.6100", "val a = km * 1.609", "val a = km * 1.6094", "val a = km * 1.60944", "val a = v * 0.278.toFloat()",
            "val a = 235.215 / x", "val a = 282.481 / x", "val a = l / 4.54609", "val a = l / 3.785411",
        )
        val clean = listOf("val y = 36", "val z = 1.5", "val w = 3.65", "val v = 13.6", "val u = 21.8", "val t = 2.2", "val s = 19 / 55", "val r = 1.6.toFloat()", "val q = 0.27.toFloat()", "val p = 11.61", "val o = 1.62", "val n = 1.618", "val m = 1.6103", "val l = 1.6091", "val k = 1.6092")
        val tmp = Files.createTempDirectory("unitscan").toFile()
        try {
            File(tmp, "com/furgo/launcher/ui").mkdirs()
            bad.forEachIndexed { i, line -> File(tmp, "com/furgo/launcher/ui/Bad$i.kt").writeText("$line\n") }
            File(tmp, "com/furgo/launcher/ui/Ok.kt").writeText(clean.joinToString("\n") + "\n")
            val hits = scan(tmp)
            for (i in bad.indices) assertTrue("not flagged: ${bad[i]}", hits.any { it.startsWith("Bad$i.kt:") })
            assertEquals(hits.joinToString("\n"), bad.size, hits.size)
        } finally {
            tmp.deleteRecursively()
        }
    }
}
