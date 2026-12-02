package com.furgo.launcher.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

/** Tags: REQ-CORE-051. */
class SearchTextTest {
    @Test
    fun foldsCaseAndDiacritics() {
        assertEquals("e", SearchText.fold("${u(0xC9)}"))
        assertEquals("cafe", SearchText.fold("Caf${u(0xE9)}"))
    }

    @Test
    fun cyrillicYoFoldsToYe() {
        assertEquals(SearchText.fold("${u(0x435)}"), SearchText.fold("${u(0x451)}"))
    }

    @Test
    fun turkishDottedAndDotlessIFoldToPlainI() {
        assertEquals("i", SearchText.fold("${u(0x130)}"))
        assertEquals("i", SearchText.fold("${u(0x131)}"))
    }

    @Test
    fun sharpSFoldsToSs() {
        assertEquals("strasse", SearchText.fold("Stra${u(0xDF)}e"))
        assertEquals("strasse", SearchText.fold("STRA${u(0x1E9E)}E"))
    }

    @Test
    fun fullwidthLettersFoldToAscii() {
        assertEquals("abc1", SearchText.fold("${u(0xFF21)}${u(0xFF22)}${u(0xFF43)}${u(0xFF11)}"))
    }

    @Test
    fun softHyphenAndZeroWidthInsideAWordAreDropped() {
        assertEquals(listOf("brightness"), SearchText.words("bright${u(0xAD)}ness"))
        assertEquals(listOf("brightness"), SearchText.words("bright${u(0x200B)}ness"))
        assertEquals(listOf("brightness"), SearchText.words("bright${u(0x200D)}${u(0x202E)}ness${u(0x2060)}"))
    }

    @Test
    fun supplementaryCodePointsAreKeptWhole() {
        val gothic = "${u(0x10330)}"
        assertEquals(listOf(gothic), SearchText.words(gothic))
        assertEquals(listOf("a", gothic), SearchText.words("a $gothic"))
    }

    @Test
    fun wordsSplitOnPunctuationAndSpaces() {
        assertEquals(listOf("day", "night", "mode"), SearchText.words("  Day/night -- mode! "))
        assertEquals(emptyList<String>(), SearchText.words(" .,; "))
    }

    @Test
    fun inputIsCappedByCodePoints() {
        val long = "a".repeat(SearchText.MAX_INPUT_LENGTH * 4)
        assertEquals(SearchText.MAX_INPUT_LENGTH, SearchText.fold(long).length)
        val pairs = "${u(0x10330)}".repeat(SearchText.MAX_INPUT_LENGTH * 4)
        assertEquals(SearchText.MAX_INPUT_LENGTH * 2, SearchText.fold(pairs).length)
    }

    @Test
    fun invisibleFillersAreStripped() {
        val set = listOf(0x115F, 0x1160, 0x3164, 0xFFA0, 0x180B, 0x180C, 0x180D, 0x180E, 0x180F, 0x17B4, 0x17B5, 0x34F,
            0xFE00, 0xFE0F, 0xE0100, 0xE01EF)
        for (cp in set) {
            assertEquals(cp.toString(16), "bluetooth", SearchText.fold("Blue" + u(cp) + "tooth"))
            assertEquals(cp.toString(16), listOf("bluetooth"), SearchText.words("Blue" + u(cp) + "tooth"))
        }
    }

    @Test
    fun brailleBlankIsNotStripped() {
        assertEquals(u(0x2800), SearchText.fold(u(0x2800)))
    }

    @Test
    fun koreanJamoAndSyllablesStillFoldAndMatch() {
        val syllables = u(0xD55C, 0xAD6D, 0xC5B4)
        assertEquals(listOf(syllables.let { SearchText.fold(it) }), SearchText.words(syllables))
        assertEquals(SearchText.fold(syllables), SearchText.fold(u(0x1112, 0x1161, 0x11AB, 0x1100, 0x116E, 0x11A8, 0x110B, 0x1165)))
        assertEquals(true, SearchText.fold(syllables).isNotEmpty())
    }
}
