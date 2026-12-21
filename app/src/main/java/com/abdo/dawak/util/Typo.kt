package com.abdo.dawak.util

/**
 * Typographic help for the Latin values shown inside the Arabic screen.
 *
 * A company name like "NERHADOU INTERNATIONAL CO." wraps with ".CO" alone on the second line,
 * which reads as a broken word. Joining a short tail to the word before it with a no-break space
 * makes the break land on a word boundary instead.
 */
object Typo {

    private const val NBSP = '\u00A0'

    /**
     * A product name that carries no Arabic letter is laid out left to right. Without this a name
     * made of numbers - "1 2 3" - is drawn "3 2 1" inside the right-to-left screen, because each
     * number is its own run and the spaces between them take the paragraph's direction. Names
     * with Arabic in them are left alone: there the paragraph direction is the correct one.
     */
    fun name(value: String): String =
        if (value.any { it in '\u0600'..'\u06FF' }) value else "\u2066$value\u2069"

    fun noOrphan(value: String): String {
        val v = value.trim()
        if (v.isEmpty()) return v
        val parts = v.split(' ')
        if (parts.size < 2) return v
        val last = parts.last()
        // a short tail (".CO", "CO.", "LTD", "SAE") is what gets orphaned
        if (last.length > 4) return v
        val head = parts.dropLast(2).joinToString(" ")
        val tail = parts[parts.size - 2] + NBSP + last
        return if (head.isEmpty()) tail else head + " " + tail
    }
}
