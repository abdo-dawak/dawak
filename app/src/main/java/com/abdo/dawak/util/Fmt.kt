package com.abdo.dawak.util

import com.abdo.dawak.R
import java.util.Locale

/** The one formatter for prices and dosage-form labels. */
object Fmt {
    /** 42.0 -> "42", 7.25 -> "7.25". */
    fun price(p: Double): String {
        if (p <= 0) return "0"
        if (p == Math.floor(p)) return p.toLong().toString()
        return (Math.round(p * 100.0) / 100.0).toString()
    }

    /**
     * The dosage form, read from the product's own name first and only then from the route code.
     * The route is a category, not a form: NIZAPEX 20MG/GM SHAMPOO is filed under TOPICAL, so the
     * route alone called a shampoo "دهان". The name says what the thing actually is; the route is
     * the fallback for a name that names no form.
     */
    fun formRes(en: String, ar: String, route: String?): Int? {
        val latin = en.uppercase(Locale.ROOT)
        fun hasEn(vararg words: String) = words.any {
            Regex("(^|[^A-Z])" + Regex.escape(it) + "($|[^A-Z])").containsMatchIn(latin)
        }
        fun hasAr(vararg words: String) = words.any {
            Regex("(^|[^\\u0621-\\u064A])" + Regex.escape(it) + "($|[^\\u0621-\\u064A])").containsMatchIn(ar)
        }
        fun has(vararg words: String) = hasEn(*words) || hasAr(*words)
        val vag = hasEn("VAG", "VAGINAL") || hasAr("مهبل")
        val eye = hasEn("EYE", "OPHTH", "OCULAR") || hasAr("عين")
        val ear = hasEn("EAR", "OTIC") || hasAr("أذن")
        val nasal = hasEn("NASAL", "NOSE") || hasAr("أنف")
        return when {
            has("SHAMPOO") || hasAr("شامبو") -> R.string.form_shampoo
            hasEn("SACHET", "SACHETS") || hasAr("ساشيه", "ساتشيه") -> R.string.form_sachet
            hasEn("SUPP", "SUPPOSITORY", "SUPPOSITORIES") || hasAr("لبوس", "تحاميل", "تحميلة") ->
                if (vag) R.string.form_vag_supp else R.string.form_rect_supp
            has("CREAM") || hasAr("كريم") -> R.string.form_cream
            hasEn("OINT", "OINTMENT") || hasAr("مرهم") -> R.string.form_ointment
            has("GEL") || hasAr("جل", "جيل") -> R.string.form_gel
            has("LOTION") || hasAr("لوشن") -> R.string.form_lotion
            hasEn("LINIMENT", "PAINT") || hasAr("دهان") -> R.string.form_liniment
            hasEn("DROPS", "DROP", "DPS") || hasAr("قطرة", "نقط") -> when {
                eye -> R.string.form_eye_drops
                ear -> R.string.form_ear_drops
                else -> R.string.form_drops
            }
            has("SPRAY") || hasAr("بخاخة", "سبراي") -> if (nasal) R.string.form_nasal_spray else R.string.form_spray
            hasEn("EFF", "EFFERVESCENT") || hasAr("فوار") -> R.string.form_eff
            // VAG.TABS. is a vaginal tablet, not a tablet: the suppository branch above does not
            // catch it (no SUPP in the name), so it used to fall through to the tablets branch and
            // eighteen vaginal products were called "Tablet"
            (vag || hasEn("VAG")) && (hasEn("TABS", "TAB", "TABLET", "TABLETS") || hasAr("أقراص", "قرص")) ->
                R.string.form_vag_tablet
            hasEn("TABS", "TAB", "TABLET", "TABLETS", "CHEW") || hasAr("أقراص", "قرص") -> R.string.form_tablets
            hasEn("CAPS", "CAP", "CAPSULE", "CAPSULES") || hasAr("كبسولات", "كبسولة") -> R.string.form_capsules
            hasEn("SYRUP", "SUSP", "SUSPENSION", "ELIXIR") || hasAr("شراب") -> R.string.form_syrup
            hasEn("AMP", "AMPS", "AMPOULE", "AMPULES") || hasAr("أمبولات", "أمبولة") -> R.string.form_ampoules
            hasEn("VIAL", "VIALS") || hasAr("فيل") -> R.string.form_vial
            hasEn("INJ", "INJECTION", "SYRINGE", "PREFILLED") || hasAr("حقن") -> R.string.form_injection
            // a solution is not a syrup, and it is not a shot either: the branch sits after the
            // ampoule, vial and injection branches so "AMP. SOL." still reads Ampoule, and it
            // catches what used to fall through to Syrup (TOP. SOL., 10MG/ML SOL.)
            hasEn("SOL", "SOLN", "SOLUTION") || hasAr("محلول") -> R.string.form_solution
            hasEn("WASH", "CLEANSER") || hasAr("غسول") -> R.string.form_wash
            has("SOAP") || hasAr("صابون") -> R.string.form_soap
            hasEn("PASTE") || hasAr("معجون") -> R.string.form_paste
            hasEn("POWDER", "GRANULES") || hasAr("أكياس", "بدرة") -> R.string.form_bags
            has("FOAM") || hasAr("رغوة") -> R.string.form_foam
            else -> routeRes(route)
        }
    }

    /** Short Arabic label for the dosage form, or null when the source does not say. */
    fun routeRes(route: String?): Int? {
        val r = route?.trim()?.uppercase(Locale.ROOT).orEmpty()
        return when (r) {
            "ORAL.SOLID" -> R.string.route_oral_solid
            "ORAL.LIQUID" -> R.string.route_oral_liquid
            "INJECTION" -> R.string.route_injection
            "TOPICAL" -> R.string.route_topical
            "EYE" -> R.string.route_eye
            "EAR", "OTIC" -> R.string.route_ear
            "SPRAY", "NASAL" -> R.string.route_spray
            "INHALATION" -> R.string.route_inhalation
            "VAGINAL" -> R.string.route_vaginal
            "RECTAL" -> R.string.route_rectal
            "MOUTH" -> R.string.route_mouth
            "SOAP" -> R.string.route_soap
            "EFF" -> R.string.route_eff
            "", "UNKNOWN" -> null
            else -> null
        }
    }
}
