package com.furgo.launcher.core.common

import java.text.Normalizer
import java.util.Locale

/**
 * Text folding shared by every search in the launcher (settings today, the app drawer next).
 * Uses only `java.text.Normalizer`.
 */
object SearchText {
    /** Longest input that [fold] and [words] look at. The rest is dropped, so work stays bounded. */
    const val MAX_INPUT_LENGTH = 256

    /**
     * Lower-cases with [Locale.ROOT] and removes diacritics through Unicode decomposition, so "E" matches
     * "é" and Cyrillic "ё" matches "е". It does not transliterate across scripts.
     */
    fun fold(text: String): String {
        val decomposed = Normalizer.normalize(text.take(MAX_INPUT_LENGTH), Normalizer.Form.NFD)
        val lower = decomposed.lowercase(Locale.ROOT)
        val out = StringBuilder(lower.length)
        for (ch in lower) {
            when (Character.getType(ch).toByte()) {
                Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK -> Unit
                else -> out.append(ch)
            }
        }
        return out.toString()
    }

    /** The folded text split into runs of letters and digits. Punctuation and spaces separate words. */
    fun words(text: String): List<String> {
        val folded = fold(text)
        val result = ArrayList<String>()
        var start = -1
        for (i in folded.indices) {
            if (Character.isLetterOrDigit(folded[i])) {
                if (start < 0) start = i
            } else if (start >= 0) {
                result.add(folded.substring(start, i))
                start = -1
            }
        }
        if (start >= 0) result.add(folded.substring(start))
        return result
    }
}
