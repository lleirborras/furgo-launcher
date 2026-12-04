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
    // Numeric format arguments in resource strings (%d, %1$.1f, %,d, %e); %s is not numeric.
    private val resourceNumeric = Regex("""%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?[dfeEgGxXoO]""")
    // The drawer page counter is two plain page indexes (no grouping, decimals or units); the platform applies the locale digits.
    private fun isPageCounter(line: String) = line.contains("name=\"drawer_page_of\"")
    private val own = "com/furgo/launcher/core/signals/units/format/LocaleNumberFormat.kt"

    private fun scan(root: File): List<String> = root.walkTopDown()
        .filter { it.isFile && it.extension in setOf("kt", "java", "xml") }
        .filterNot { it.invariantSeparatorsPath.endsWith(own) }
        .flatMap { f ->
            val re = if (f.extension == "xml") resourceNumeric else formatting
            // Only res/**/*.xml carries user-visible format strings; xml elsewhere (manifest) is skipped.
            if (f.extension == "xml" && !f.invariantSeparatorsPath.contains("/res/")) emptyList()
            else f.readLines().mapIndexedNotNull { i, l -> if (re.containsMatchIn(l) && !isPageCounter(l)) "${f.name}:${i + 1}: $l" else null }
        }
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
            val badXml = listOf("<string name=\"a\">%d km</string>", "<string name=\"b\">%1\$.1f km</string>", "<string name=\"c\">%,d</string>", "<string name=\"d\">%05.2f</string>")
            File(tmp, "res/values").mkdirs()
            badXml.forEachIndexed { i, line -> File(tmp, "res/values/bad$i.xml").writeText("$line\n") }
            File(tmp, "res/values/ok.xml").writeText("<string name=\"ok\">%s of %2\$s, 50%</string>\n")
            File(tmp, "AndroidManifest.xml").writeText("<a b=\"%d\"/>\n")
            val hits = scan(tmp)
            for (i in bad.indices) assertTrue("not flagged: ${bad[i]}", hits.any { it.startsWith("Bad$i.kt:") })
            for (i in badXml.indices) assertTrue("not flagged: ${badXml[i]}", hits.any { it.startsWith("bad$i.xml:") })
            assertEquals(hits.joinToString("\n"), bad.size + badXml.size, hits.size)
        } finally {
            tmp.deleteRecursively()
        }
    }
}
