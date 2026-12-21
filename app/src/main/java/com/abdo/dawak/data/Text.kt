package com.abdo.dawak.data

/** Search normalisation shared by the index builder and the query side. */
object Text {
    /** Lowercase letters and digits, Arabic letters folded, diacritics dropped. */
    fun norm(s: String?): String {
        if (s == null) return ""
        val sb = StringBuilder(s.length + 4)
        for (ch0 in s) {
            var ch = ch0
            if (ch in '\u0610'..'\u061A') continue
            if (ch in '\u064B'..'\u065F') continue
            if (ch in '\u06D6'..'\u06ED') continue
            // a bare hamza is not a letter a phone keyboard agrees on: «سودوإيفيدرين» is typed
            // «سودوايفيدرين» just as often, and both must find the same products
            if (ch == '\u0670' || ch == '\u0640' || ch == '\u0621') continue
            ch = when (ch) {
                '\u0623', '\u0625', '\u0622', '\u0671' -> '\u0627'
                '\u0649' -> '\u064A'
                '\u0629' -> '\u0647'
                '\u0624' -> '\u0648'
                '\u0626' -> '\u064A'
                else -> ch
            }
            if (ch.isLetterOrDigit()) sb.append(ch.lowercaseChar()) else sb.append(' ')
        }
        return sb.toString().trim().replace(Regex("\\s+"), " ")
    }
}
