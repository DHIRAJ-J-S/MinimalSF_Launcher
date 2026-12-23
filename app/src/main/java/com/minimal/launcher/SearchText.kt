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
}
