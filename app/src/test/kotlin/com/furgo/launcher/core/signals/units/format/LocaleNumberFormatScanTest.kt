package com.furgo.launcher.core.signals.units.format

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-UX-224: LocaleNumberFormat is the only number-formatting call site in main sources. */
class LocaleNumberFormatScanTest {
    private val formatting = Regex(
        """\b(NumberFormat|DecimalFormat|DecimalFormatSymbols|CompactNumberFormat|MessageFormat|ChoiceFormat|Formatter|NumberFormatter)\b""" +
            """|\bString\s*\.\s*format\b|"\s*\.\s*format\s*\(""" +
            """|\.toPlainString\b|\.setScale\b|\.toEngineeringString\b|\bBigDecimal\b|\bformat\s*\(\s*"[^"]*%""",
    )
    private val own = "com/furgo/launcher/core/signals/units/format/LocaleNumberFormat.kt"

    private fun scan(root: File): List<String> = root.walkTopDown()
        .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
        .filterNot { it.invariantSeparatorsPath.endsWith(own) }
        .flatMap { f -> f.readLines().mapIndexedNotNull { i, l -> if (formatting.containsMatchIn(l)) "${f.name}:${i + 1}: $l" else null } }
        .toList()

    private fun mainRoot() = File(requireNotNull(System.getProperty("coreguard.moduleDir")), "src/main")

    @Test fun noNumberFormattingOutsideTheComponent() {
        val hits = scan(mainRoot())
        assertTrue(hits.joinToString("\n"), hits.isEmpty())
    }

    @Test fun scanSeesTheCallSiteInsideTheComponent() {
        val f = File(mainRoot(), "kotlin/$own")
        assertTrue("component missing: $f", f.isFile)
        assertTrue(formatting.containsMatchIn(f.readText()))
    }

    @Test fun scanFlagsEverySpellingElsewhere() {
        val bad = listOf(
            "val a = NumberFormat.getInstance(l).format(x)",
            "val a = java.text.NumberFormat.getNumberInstance()",
            "val a = DecimalFormat(\"0.0\")",
            "val a = DecimalFormatSymbols(l)",
            "val a = String.format(\"%.1f\", x)",
            "val a = String . format(l, \"%d\", x)",
            "val a = \"%.1f\".format(x)",
            "val a = \"%d km\" .format(x)",
            "val a = java.util.Formatter()",
            "val a = x.toBigDecimal().setScale(1, RoundingMode.HALF_UP)",
            "val a = BigDecimal(x)",
            "val a = bd.toPlainString()",
            "val a = format(\"%.1f\", x)",
        )
        val clean = listOf(
            "val y = DateTimeFormatter.ofPattern(p, locale).format(moment)",
            "val z = x.toString()",
            "val w = \"--\"",
            "val v = formatter.format(moment, zone)",
        )
        val tmp = Files.createTempDirectory("numscan").toFile()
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
