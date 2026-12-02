package com.furgo.launcher.core.system.unitcheck

import java.text.Normalizer

/**
 * A copy of a text for identifier matching: NFKD per code point, combining marks and format characters
 * removed, non-ASCII digits turned into ASCII digits, Cyrillic, Greek and Armenian look-alikes turned into
 * Latin. Plain ASCII and fullwidth I, O and Q stay letters here; only the VIN match folds them to 1 and 0
 * (see UnitCheckExport.redactIdentifiers). Every folded character remembers the span of the original it came from, so a match on the copy
 * can be redacted in the original. Marks stay with the character before them.
 */
internal class IdentifierFold private constructor(
    val text: String,
    private val starts: IntArray,
    private val ends: IntArray,
) {
    /** Original span covered by the folded range [from, to). */
    fun originalSpan(from: Int, to: Int): IntRange = starts[from] until ends[to - 1]

    companion object {
        /** Look-alikes for identifier matching only; not for labels (a lowercase mu is not an m there). */
        private val FOLD_ONLY = mapOf('μ' to 'm', 'ᴍ' to 'm', 'һ' to 'h')

        private val invisible =setOf(0x115F, 0x1160, 0x3164, 0xFFA0, 0x2800)

        /** Throws [IllegalArgumentException] when the folded copy would exceed [maxChars]. */
        fun of(original: String, maxChars: Int): IdentifierFold {
            val out = StringBuilder()
            val from = ArrayList<Int>()
            var i = 0
            while (i < original.length) {
                val cp = original.codePointAt(i)
                emit(cp, i, out, from)
                require(out.length <= maxChars) { "folded copy too long" }
                i += Character.charCount(cp)
            }
            val starts = IntArray(from.size) { from[it] }
            val ends = IntArray(from.size)
            for (j in starts.indices.reversed()) {
                ends[j] = when {
                    j == starts.lastIndex -> original.length
                    starts[j + 1] == starts[j] -> ends[j + 1]
                    else -> starts[j + 1]
                }
            }
            return IdentifierFold(out.toString(), starts, ends)
        }

        private fun isDropped(type: Int): Boolean =
            type == Character.NON_SPACING_MARK.toInt() || type == Character.COMBINING_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt() || type == Character.FORMAT.toInt()

        private fun emit(cp: Int, at: Int, out: StringBuilder, from: MutableList<Int>) {
            fun put(c: Char) {
                out.append(c)
                from.add(at)
            }
            if (cp < 0x80 && !Character.isISOControl(cp)) return put(cp.toChar())
            val type = Character.getType(cp)
            if (type == Character.CONTROL.toInt() || type == Character.LINE_SEPARATOR.toInt() || type == Character.PARAGRAPH_SEPARATOR.toInt()) return put(' ')
            if (isDropped(type) || cp in invisible) return
            if (type == Character.DECIMAL_DIGIT_NUMBER.toInt()) return put('0' + Character.digit(cp, 10))
            for (c in Normalizer.normalize(String(Character.toChars(cp)), Normalizer.Form.NFKD)) {
                val t = Character.getType(c)
                if (isDropped(t) || c.code in invisible) continue
                when {
                    t == Character.DECIMAL_DIGIT_NUMBER.toInt() -> put('0' + Character.digit(c, 10))
                    c.code < 0x80 -> put(c)
                    else -> {
                        val lower = Character.toLowerCase(c)
                        put(UnitCheckExport.CONFUSABLES[lower] ?: FOLD_ONLY[lower] ?: c)
                    }
                }
            }
        }
    }
}
