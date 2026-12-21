package com.abdo.dawak.util

/**
 * Cleans label text for display. It never shortens the text: a truncated contraindication can
 * hide a real one, so the full text is kept and only the noise around it is removed.
 */
object ClinicalText {

    private val REF = Regex(
        "\\(\\s*\\d+(?:[.,]\\d+)*\\s*\\)" +
            "|\\(\\s*(?:see|ref|refer|section|sec|table|appendix|chapter|note)\\b[^)]{0,60}\\)" +
            "|\\[\\s*(?:see|ref|refer|section|sec|table|appendix|chapter|note)\\b[^\\]]{0,80}\\]" +
            "|\\[\\s*\\d+(?:[.,]\\d+)*\\s*\\]",
        RegexOption.IGNORE_CASE,
    )
    private val BULLET = Regex("[\\u2022\\u00b7\\u25CF\\u25AA\\u25E6\\u25CB\\u2023\\u2043*]")
    private val INVISIBLE = Regex("[\\u200b\\u200e\\u200f\\u202a-\\u202e\\uFEFF]")
    private val LEAD = Regex("^(?:[oO]\\s+|[-\\u2013\\u2014]\\s+)+")
    private val HEADING = Regex(
        "^(?:\\d+[.)]\\s*)?(?:" +
            "INDICATIONS?(?:\\s+AND\\s+USAGE)?|USES?(?:\\s+AND\\s+IMPORTANCE)?|" +
            "CONTRAINDICATIONS?|DOSAGE\\s+AND\\s+ADMINISTRATION|" +
            "\\u0627\\u0644\\u0627\\u0633\\u062A\\u062E\\u062F\\u0627\\u0645\\u0627\\u062A|" +
            "\\u0648\\u0627\\u0644\\u0627\\u0633\\u062A\\u062E\\u062F\\u0627\\u0645\\u0627\\u062A|" +
            "\\u0645\\u0648\\u0627\\u0646\\u0639\\s+\\u0627\\u0644\\u0627\\u0633\\u062A\\u062E\\u062F\\u0627\\u0645|" +
            "\\u062F\\u0648\\u0627\\u0639\\u064A\\s+\\u0627\\u0644\\u0627\\u0633\\u062A\\u062E\\u062F\\u0627\\u0645" +
            ")\\s*[:\\u060C]\\s*",
        RegexOption.IGNORE_CASE,
    )
    private val HOMEO = Regex("(?:\\*?\\s*)?Claims based on traditional homeopathic practice[^.]*\\.?", RegexOption.IGNORE_CASE)
    private val HOMEO2 = Regex("(?:\\*?\\s*)?(?:Not|This product is not)\\s+(?:accepted medical evidence|FDA evaluated|evaluated by)[^.]*\\.", RegexOption.IGNORE_CASE)
    private val PLACEHOLDER = Regex(
        "^(none|no data|n/?a|not applicable|unknown|\\u0644\\u0627 \\u0634\\u064A\\u0621|" +
            "\\u0644\\u0627 \\u064A\\u0648\\u062C\\u062F|\\u0644\\u0627 \\u062A\\u0648\\u062C\\u062F|" +
            "\\u0644\\u0627 \\u0623\\u062D\\u062F)\\b",
        RegexOption.IGNORE_CASE,
    )

    fun clean(text: String?): String {
        if (text == null) return ""
        var t = text
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#60;", "<")
            .replace("&#62;", ">")
            .replace("&#39;", "'")
            .replace("&amp;", "&")
            .replace('\u00a0', ' ')
        t = INVISIBLE.replace(t, "")
        t = BULLET.replace(t, " ")
        t = HOMEO.replace(t, " ")
        t = HOMEO2.replace(t, " ")
        t = REF.replace(t, " ")
        t = t.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n").trim()
        while (true) {
            val before = t
            t = LEAD.replaceFirst(t, "")
            t = HEADING.replaceFirst(t, "")
            t = t.trim()
            if (t == before) break
        }
        return if (isPlaceholder(t)) "" else t
    }

    fun isPlaceholder(t: String?): Boolean {
        val s = t?.trim() ?: return true
        if (s.isEmpty()) return true
        return PLACEHOLDER.containsMatchIn(s) && s.length <= 40
    }

    fun hasArabic(t: String?): Boolean = t != null && t.any { it in '\u0600'..'\u06FF' }
}
