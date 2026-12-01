package com.furgo.launcher.core.signals.units

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-UX-221: unit conversion constants live only under core/signals/units. */
class UnitConstantScanTest {
    private val constants = Regex(
        """(?<![\w.])(1\.609344|1\.6093|0\.6213\d*|0\.62137\d*|3\.6|273\.15|6\.89475\d*|0\.14503\d*|235\.21\d*|282\.48\d*|4\.54609|3\.78541\d*)(?![\w.])""",
    )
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

    @Test fun scanFlagsAConstantElsewhere() {
        val tmp = Files.createTempDirectory("unitscan").toFile()
        try {
            File(tmp, "com/furgo/launcher/ui").mkdirs()
            File(tmp, "com/furgo/launcher/ui/Bad.kt").writeText("val x = kmh / 3.6\n")
            File(tmp, "com/furgo/launcher/ui/Ok.kt").writeText("val y = 36\n")
            assertEquals(1, scan(tmp).size)
        } finally {
            tmp.deleteRecursively()
        }
    }
}
