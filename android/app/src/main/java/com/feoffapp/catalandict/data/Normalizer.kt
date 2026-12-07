package com.feoffapp.catalandict.data

import java.text.Normalizer as JNormalizer

/**
 * Accent-insensitive folding for search. MUST match `normalize()` in
 * parser/scripts/common.py, which built the search_index terms.
 *
 *   "Cançó"  -> "canco"     "col·legi" / "col.legi" -> "collegi"
 *   "ANÉM"   -> "anem"      "l’home"  -> "l'home"
 */
object Normalizer {
    private val marks = Regex("\\p{Mn}+")
    private val spaces = Regex("\\s+")

    fun normalize(input: String): String {
        var s = input.lowercase().trim()
        s = s.replace('’', '\'').replace('`', '\'').replace('´', '\'')
        s = s.replace("l·l", "ll").replace("l.l", "ll").replace("ŀl", "ll").replace("·", "")
        s = JNormalizer.normalize(s, JNormalizer.Form.NFD)
        s = marks.replace(s, "")
        s = spaces.replace(s, " ")
        return s
    }
}
