package com.abdo.dawak.util

import androidx.compose.ui.graphics.Color
import com.abdo.dawak.R
import java.util.Locale

/** Icons and colours for a record, derived from its form and its class. */
object Look {

    private val CLASS_COLORS = listOf(
        0xFFE05C5C, 0xFFE08A3C, 0xFFC9A227, 0xFF4CAF50, 0xFF2E9E8F,
        0xFF3B82C4, 0xFF7A5AC8, 0xFFC2549A, 0xFF6B7A8F,
    ).map { Color(it) }

    /** Dosage-form icon for a record, from its route plus the trade name. */
    fun formIcon(route: String?, name: String?): Int {
        val r = route?.trim()?.uppercase(Locale.ROOT).orEmpty()
        val n = name?.uppercase(Locale.ROOT).orEmpty()
        return when {
            r == "ORAL.SOLID" -> if (n.contains("CAPS") || n.contains("CAP.") || n.contains("CAPSULE")) R.drawable.ic_caps else R.drawable.ic_tab
            r == "ORAL.LIQUID" -> R.drawable.ic_syrup
            r == "INJECTION" -> R.drawable.ic_amp
            r == "TOPICAL" || r == "SOAP" -> R.drawable.ic_tube
            r == "EYE" || r == "EAR" || r == "OTIC" -> R.drawable.ic_drop
            r == "RECTAL" || r == "VAGINAL" -> R.drawable.ic_supp
            r == "EFF" -> R.drawable.ic_sachet
            r == "SPRAY" || r == "NASAL" || r == "INHALATION" -> R.drawable.ic_spray
            r == "MOUTH" -> R.drawable.ic_drop
            n.contains("SACHET") || n.contains("SACH") -> R.drawable.ic_sachet
            n.contains("SUPP") || n.contains("OVULE") -> R.drawable.ic_supp
            n.contains("DROP") -> R.drawable.ic_drop
            n.contains("SPRAY") -> R.drawable.ic_spray
            n.contains("AMP") || n.contains("VIAL") -> R.drawable.ic_amp
            n.contains("CREAM") || n.contains("OINT") || n.contains("GEL") || n.contains("LOTION") -> R.drawable.ic_tube
            n.contains("SYRUP") || n.contains("SUSP") || n.contains("SOLUTION") -> R.drawable.ic_syrup
            else -> R.drawable.ic_other
        }
    }

    /** Stable colour per drug class. Read without splitting on '.': 334 records carry "." alone. */
    fun classColor(cls: String?): Color {
        var top = cls?.trim().orEmpty()
        var i = 0
        while (i < top.length && top[i] == '.') i++
        val dot = top.indexOf('.', i)
        top = if (dot > i) top.substring(i, dot) else top.substring(i)
        top = top.trim().uppercase(Locale.ROOT)
        if (top.isEmpty()) return CLASS_COLORS.last()
        var h = 0
        for (ch in top) h = (h * 31 + ch.code) and 0x7fffffff
        return CLASS_COLORS[h % CLASS_COLORS.size]
    }

    /**
     * "ANTIBIOTIC.QUINOLONE" -> "Antibiotic Quinolone", "ANALGESIC / ANTIPYRETIC" ->
     * "Analgesic / Antipyretic". Each word is capitalised: the class names are two jobs of the same
     * substance, and "Analgesic / antipyretic" reads as a typo on the card.
     */
    fun classText(cls: String?): String {
        val c = cls?.replace('.', ' ')?.replace('_', ' ')?.trim()
            ?.replace(Regex("\\s+"), " ")?.lowercase(Locale.ROOT).orEmpty()
        if (c.isEmpty()) return ""
        val sb = StringBuilder(c.length)
        var up = true
        for (ch in c) {
            sb.append(if (up) ch.uppercaseChar() else ch)
            up = ch == ' ' || ch == '/'
        }
        return sb.toString()
    }
}
