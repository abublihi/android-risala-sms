package com.risala.app.core

/**
 * Makes Arabic and English text comparable: one form for every alef, ya, ta marbuta and hamza carrier, no
 * vowel marks, Latin digits, lower case. Used by the classifier, the search index and the highlighter.
 */
object Norm {
    /** The normal form of one character, or 0 when it is dropped (vowel marks, tatweel, direction marks). */
    fun ch(c: Char): Char = when (c) {
        'أ', 'إ', 'آ', 'ٱ' -> 'ا'
        'ى', 'ئ', 'ی' -> 'ي'
        'ؤ' -> 'و'
        'ة' -> 'ه'
        'ک' -> 'ك'
        in '٠'..'٩' -> '0' + (c - '٠')
        in '۰'..'۹' -> '0' + (c - '۰')
        '٪' -> '%'
        '،' -> ','
        '؟' -> '?'
        '؛' -> ';'
        'ـ', 'ء', '\u200e', '\u200f', '\u202a', '\u202b', '\u202c', '\u202d', '\u202e', '\u2066', '\u2067', '\u2068', '\u2069', '\u200b', '\u200c', '\u200d', '\ufeff' -> '\u0000'
        in '\u064b'..'\u065f', '\u0670' -> '\u0000'
        '\u00a0' -> ' '
        else -> c.lowercaseChar()
    }

    fun text(s: String): String {
        val b = StringBuilder(s.length)
        for (c in s) { val n = ch(c); if (n != '\u0000') b.append(n) }
        return b.toString()
    }

    private val PREFIXES = arrayOf("وال", "بال", "فال", "كال", "لل", "ال")

    /** What goes into the search index: the normal text, then each word again without «الـ» so «موعد» finds «الموعد». */
    fun index(s: String): String {
        val n = text(s)
        val b = StringBuilder(n).append(' ')
        for (w in words(n)) {
            val p = PREFIXES.firstOrNull { w.length > it.length + 2 && w.startsWith(it) } ?: continue
            b.append(w, p.length, w.length).append(' ')
        }
        return b.toString()
    }

    fun words(n: String): List<String> {
        val out = ArrayList<String>()
        var s = -1
        for (i in 0..n.length) {
            val on = i < n.length && n[i].isLetterOrDigit()
            if (on && s < 0) s = i
            if (!on && s >= 0) { out += n.substring(s, i); s = -1 }
        }
        return out
    }

    /** A full-text query for what the user typed: every word, as a prefix. Null when there is nothing to look for. */
    fun query(q: String): String? = words(text(q)).takeIf { it.isNotEmpty() }?.joinToString(" ") { "$it*" }

    /** Where the typed words sit in the original text, to mark them. */
    fun marks(original: String, q: String): List<IntRange> {
        val ws = words(text(q))
        if (ws.isEmpty()) return emptyList()
        val map = IntArray(original.length)
        val b = StringBuilder()
        original.forEachIndexed { i, c -> val n = ch(c); if (n != '\u0000') { map[b.length] = i; b.append(n) } }
        val out = ArrayList<IntRange>()
        for (w in ws) {
            var at = b.indexOf(w)
            while (at >= 0) { out += map[at]..map[at + w.length - 1]; at = b.indexOf(w, at + w.length) }
        }
        return out.sortedBy { it.first }
    }

    /** The part of a phone number that identifies it whatever the country code: its last nine digits. */
    fun phoneKey(address: String): String {
        if (address.any { it.isLetter() }) return address.trim().lowercase()
        val d = text(address).filter { it.isDigit() }
        return if (d.length > 9) d.takeLast(9) else d
    }
}
