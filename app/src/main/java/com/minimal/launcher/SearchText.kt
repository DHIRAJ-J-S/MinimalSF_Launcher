package com.minimal.launcher

import java.text.Normalizer

/** Text as search compares it: lower case and without accents, so "cafe" finds "Café" and the other way round. */
object SearchText {
    // Letters drawn with a stroke or joined, where Unicode has no separate accent to take off
    private const val FROM = "øłđħŧı"
    private const val TO = "oldhti"

    /** One character in, one out, so a match is at the same place in the original text (for highlighting). */
    fun fold(s: String): String {
        if (s.all { it.code < 0x80 }) return s.lowercase()
        // Puts accents stored as their own character back on their letter first
        val text = if (Normalizer.isNormalized(s, Normalizer.Form.NFC)) s else Normalizer.normalize(s, Normalizer.Form.NFC)
        return String(CharArray(text.length) { fold(text[it]) })
    }

    private fun fold(c: Char): Char {
        if (c.code < 0x80) return c.lowercaseChar()
        val parts = if (c.isSurrogate()) "" else Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
        // Only accents (Latin, Greek, Cyrillic): Korean and Japanese letters also come apart, into different letters
        val base = if (parts.length > 1 && parts.drop(1).all { it in '̀'..'ͯ' }) parts[0] else c
        val low = base.lowercaseChar()
        return FROM.indexOf(low).let { if (it < 0) low else TO[it] }
    }

    // Vowel signs (Hindi, Tamil...) are marks, not letters, but part of the word
    private fun isWord(c: Char) = c.isLetterOrDigit() || c.isSurrogate() || Character.getType(c).let {
        it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt()
    }

    /** Folded text without spaces and punctuation: "f-droid" is "fdroid". */
    fun compact(folded: String): String = if (folded.all(::isWord)) folded else folded.filter(::isWord)

    /** The places in [label] of the letters of [q], in order but not always side by side, and how good that match is. */
    class Fuzzy(val at: IntArray, val score: Int)

    /**
     * Matches "owa" to "open in whatsapp" (both folded). Of all the ways to place the letters it takes the
     * best: starts of words and letters side by side count for, gaps against. Null when one is missing.
     */
    fun fuzzy(label: String, q: String): Fuzzy? {
        if (q.isEmpty()) return null
        var i = 0
        for (c in label) if (i < q.length && c == q[i]) i++
        if (i < q.length) return null

        val n = label.length
        val from = Array(q.length) { IntArray(n) { -1 } } // where the letter before this one is
        var prev = IntArray(n) { NONE }
        for (k in q.indices) {
            val now = IntArray(n) { NONE }
            var best = NONE; var bestAt = -1 // the best place for the letter before, one point less per letter skipped
            for (j in label.indices) {
                if (label[j] == q[k]) {
                    val here = if (j == 0 || !isWord(label[j - 1])) WORD_START else 0
                    if (k == 0) now[j] = here
                    else {
                        if (best > NONE) { now[j] = best + here; from[k][j] = bestAt }
                        if (j > 0 && prev[j - 1] > NONE && prev[j - 1] + SIDE_BY_SIDE + here > now[j]) {
                            now[j] = prev[j - 1] + SIDE_BY_SIDE + here; from[k][j] = j - 1
                        }
                    }
                }
                if (best > NONE) best--
                if (prev[j] > best) { best = prev[j]; bestAt = j }
            }
            prev = now
        }
        var j = prev.indices.maxByOrNull { prev[it] } ?: return null
        val score = prev[j]
        val at = IntArray(q.length)
        for (k in q.indices.reversed()) { at[k] = j; j = from[k][j] }
        return Fuzzy(at, score)
    }

    private const val NONE = -100_000
    private const val WORD_START = 10
    private const val SIDE_BY_SIDE = 8

    /** Which letters of [label] to highlight for [q] (both folded): as typed, else without punctuation, else [fuzzy]. */
    fun highlight(label: String, q: String, withFuzzy: Boolean): IntArray? {
        val i = label.indexOf(q)
        if (i >= 0) return IntArray(q.length) { i + it }
        val letters = compact(q)
        if (letters.isEmpty()) return null
        val c = compact(label).indexOf(letters)
        if (c >= 0) return label.indices.filter { isWord(label[it]) }.subList(c, c + letters.length).toIntArray()
        return if (withFuzzy) fuzzy(label, letters)?.at else null
    }
}
