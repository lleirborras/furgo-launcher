package com.furgo.launcher.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

/** Tags: REQ-CORE-051. */
class SearchTextTest {
    @Test
    fun foldsCaseAndDiacritics() {
        assertEquals("e", SearchText.fold("É"))
        assertEquals("cafe", SearchText.fold("Café"))
    }

    @Test
    fun cyrillicYoFoldsToYe() {
        assertEquals(SearchText.fold("е"), SearchText.fold("ё"))
    }

    @Test
    fun turkishCapitalDottedIFoldsToPlainI() {
        assertEquals("i", SearchText.fold("İ"))
    }

    @Test
    fun wordsSplitOnPunctuationAndSpaces() {
        assertEquals(listOf("day", "night", "mode"), SearchText.words("  Day/night -- mode! "))
        assertEquals(emptyList<String>(), SearchText.words(" .,; "))
    }

    @Test
    fun inputIsCapped() {
        val long = "a".repeat(SearchText.MAX_INPUT_LENGTH * 4)
        assertEquals(SearchText.MAX_INPUT_LENGTH, SearchText.fold(long).length)
    }
}
