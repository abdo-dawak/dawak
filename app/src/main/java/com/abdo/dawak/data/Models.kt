package com.abdo.dawak.data

/** One row of the medicine index. Empty string means the source had nothing; never null. */
data class Drug(
    val id: Long,
    val ar: String,
    val en: String,
    val sci: String,
    val mfr: String,
    val cls: String,
    val route: String,
    val price: Double,
    val srch: String,
    /** Stable identity derived from the product itself, not from its row number. */
    val key: String = "",
    /** withdrawn | restricted | cancelled | illegal, or empty when the product carries no warning. */
    val warnKind: String = "",
) {
    val name: String get() = ar.ifEmpty { en }
}

/**
 * A warning line on a product card. kind says what the warning is about, so the card can stay
 * calm for a product that is only restricted abroad and firm for one that is withdrawn or not
 * allowed to be sold here: withdrawn | restricted | cancelled | illegal.
 */
data class Warning(val text: String, val kind: String) {
    /** True for a warning about the product's own status, not about its substance. */
    val isProductStatus: Boolean get() = kind == "cancelled" || kind == "illegal"
}

/** One active ingredient, with the US label text the source carries for it. */
data class Ingredient(
    val disp: String,
    val indEn: String,
    val indAr: String,
    val conEn: String,
    val conAr: String,
) {
    /** "ACETAMINOPHEN" -> "Acetaminophen". */
    fun prettyName(): String {
        val sb = StringBuilder(disp.length)
        var up = true
        for (c0 in disp) {
            val c = c0.lowercaseChar()
            sb.append(if (up) c.uppercaseChar() else c)
            up = c == ' ' || c == '/'
        }
        return sb.toString()
    }
}

/**
 * Uses of one active ingredient, shown only when the Egyptian Drug Authority publishes no
 * indication for the product itself. Keyed by the ingredient, never by the product: the text
 * describes the substance, not this brand.
 */
data class IngredientUse(
    val name: String,
    val en: String,
    val ar: String,
) {
    /** "CHLORPHENIRAMINE" -> "Chlorpheniramine". */
    fun prettyName(): String {
        val sb = StringBuilder(name.length)
        var up = true
        for (c0 in name) {
            val c = c0.lowercaseChar()
            sb.append(if (up) c.uppercaseChar() else c)
            up = c == ' ' || c == '/'
        }
        return sb.toString()
    }
}

/** What the Egyptian Drug Authority says about this exact product. */
data class Clinical(
    val uses: String = "",
    val usesShort: String = "",
    val contra: String = "",
    val contraNone: Boolean = false,
) {
    val hasUses: Boolean get() = uses.isNotEmpty()
    val hasLatinText: Boolean get() = uses.any { it in 'A'..'Z' || it in 'a'..'z' }
}
