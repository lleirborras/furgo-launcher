package com.furgo.launcher.core.common

import java.text.Normalizer
import java.util.Locale

/**
 * Text folding shared by every search in the launcher (settings today, the app drawer next).
 * Uses only `java.text.Normalizer`.
 *
 * Not detected: cross-script lookalikes (a Cyrillic "В" is not a Latin "B"). The folding does not
 * transliterate across scripts.
 */
object SearchText {
    /** Longest input, in code points, that [fold] and [words] look at. The rest is dropped. */
    const val MAX_INPUT_LENGTH = 256

    /**
     * Folds [text] for comparison: format characters (soft hyphen, zero-width, bidi marks) are dropped,
     * NFKC (so fullwidth "Ａ" is "A"), lower case with [Locale.ROOT], NFD with all combining marks
     * dropped (so "é" is "e" and Cyrillic "ё" is "е"), dotless i is "i", sharp s is "ss", and the invisible fillers of [isInvisibleFiller] are dropped.
     */
    fun fold(text: String): String {
        val capped = cap(text)
        val noFormat = StringBuilder(capped.length)
        forEachCodePoint(capped) { if (Character.getType(it) != Character.FORMAT.toInt()) noFormat.appendCodePoint(it) }
        val lower = Normalizer.normalize(noFormat, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val decomposed = Normalizer.normalize(lower, Normalizer.Form.NFD)
        val out = StringBuilder(decomposed.length)
        forEachCodePoint(decomposed) { cp ->
            when (Character.getType(cp).toByte()) {
                Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK, Character.FORMAT -> Unit
                else -> if (isInvisibleFiller(cp)) Unit else when (cp) {
                    DOTLESS_I -> out.append('i')
                    SHARP_S -> out.append("ss")
                    else -> out.appendCodePoint(cp)
                }
            }
        }
        return out.toString()
    }

    /** The folded text split into runs of letters and digits. Punctuation and spaces separate words. */
    fun words(text: String): List<String> {
        val folded = fold(text)
        val result = ArrayList<String>()
        val current = StringBuilder()
        forEachCodePoint(folded) { cp ->
            if (Character.isLetterOrDigit(cp)) {
                current.appendCodePoint(cp)
            } else if (current.isNotEmpty()) {
                result.add(current.toString())
                current.setLength(0)
            }
        }
        if (current.isNotEmpty()) result.add(current.toString())
        return result
    }

    /**
     * True for the invisible letters and selectors that render as nothing but are not format characters:
     * Hangul fillers U+115F, U+1160, U+3164, U+FFA0; Mongolian selectors U+180B-U+180F; Khmer
     * U+17B4-U+17B5; U+034F; variation selectors U+FE00-U+FE0F and U+E0100-U+E01EF. A fixed list, not a
     * property lookup. U+2800 (braille blank) is not on it.
     */
    fun isInvisibleFiller(cp: Int): Boolean =
        cp == 0x115F || cp == 0x1160 || cp == 0x3164 || cp == 0xFFA0 || cp in 0x180B..0x180F ||
            cp in 0x17B4..0x17B5 || cp == 0x34F || cp in 0xFE00..0xFE0F || cp in 0xE0100..0xE01EF

    private const val DOTLESS_I = 0x131
    private const val SHARP_S = 0xDF

    private fun cap(text: String): String {
        val s = if (text.length > MAX_INPUT_LENGTH * 2) text.substring(0, MAX_INPUT_LENGTH * 2) else text
        var end = 0
        var n = 0
        while (end < s.length && n < MAX_INPUT_LENGTH) {
            end += Character.charCount(s.codePointAt(end))
            n++
        }
        return s.substring(0, end)
    }

    private inline fun forEachCodePoint(s: CharSequence, action: (Int) -> Unit) {
        var i = 0
        while (i < s.length) {
            val cp = Character.codePointAt(s, i)
            action(cp)
            i += Character.charCount(cp)
        }
    }
}
