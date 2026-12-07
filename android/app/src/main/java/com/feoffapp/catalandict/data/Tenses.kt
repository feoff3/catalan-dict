package com.feoffapp.catalandict.data

/**
 * Tense metadata shared by the conjugation tab and the drill.
 * A tense is identified by "<mood id>/<Softcatalà tense name>", e.g. "indicatiu/Passat perifràstic".
 */
object Tenses {
    val PERSONS = listOf("jo", "tu", "ell / ella / vostè", "nosaltres", "vosaltres", "ells / elles / vostès")

    /** Shown first, in this order; all other tenses follow in Softcatalà order. */
    val PRIORITY = listOf(
        "indicatiu/Present",
        "indicatiu/Passat perifràstic",
        "indicatiu/Futur",
        "indicatiu/Imperfet",
        "indicatiu/Perfet",
        "subjuntiu/Present",
    )

    /** Every tense, in display order (used by the drill setup). */
    val ALL = PRIORITY + listOf(
        "indicatiu/Plusquamperfet",
        "indicatiu/Passat simple",
        "indicatiu/Passat anterior",
        "indicatiu/Passat anterior perifràstic",
        "indicatiu/Futur perfet",
        "indicatiu/Condicional",
        "indicatiu/Condicional perfet",
        "subjuntiu/Perfet",
        "subjuntiu/Imperfet",
        "subjuntiu/Plusquamperfet",
        "imperatiu/Present",
    )

    private val MOOD_NAMES = mapOf("indicatiu" to "Indicatiu", "subjuntiu" to "Subjuntiu", "imperatiu" to "Imperatiu")

    private val ENGLISH = mapOf(
        "indicatiu/Present" to "present indicative · I go",
        "indicatiu/Passat perifràstic" to "past (periphrastic) · I went",
        "indicatiu/Futur" to "future · I will go",
        "indicatiu/Imperfet" to "imperfect · I used to go, I was going",
        "indicatiu/Perfet" to "present perfect · I have gone",
        "indicatiu/Plusquamperfet" to "pluperfect · I had gone",
        "indicatiu/Passat simple" to "simple past (mostly written) · I went",
        "indicatiu/Passat anterior" to "past anterior (written) · I had gone",
        "indicatiu/Passat anterior perifràstic" to "past anterior (periphrastic) · I had gone",
        "indicatiu/Futur perfet" to "future perfect · I will have gone",
        "indicatiu/Condicional" to "conditional · I would go",
        "indicatiu/Condicional perfet" to "conditional perfect · I would have gone",
        "subjuntiu/Present" to "present subjunctive · (that) I go",
        "subjuntiu/Perfet" to "perfect subjunctive · (that) I have gone",
        "subjuntiu/Imperfet" to "imperfect subjunctive · (if) I went",
        "subjuntiu/Plusquamperfet" to "pluperfect subjunctive · (if) I had gone",
        "imperatiu/Present" to "imperative · go!",
    )

    fun key(moodId: String, tenseName: String) = "$moodId/$tenseName"

    /** "indicatiu/Passat perifràstic" -> "Passat perifràstic · Indicatiu" */
    fun title(key: String): String {
        val (mood, name) = key.split('/', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        return "$name · ${MOOD_NAMES[mood] ?: mood}"
    }

    fun english(key: String): String? = ENGLISH[key]

    /** Just the English tense name, without the example: "past (periphrastic)". */
    fun englishName(key: String): String? = ENGLISH[key]?.substringBefore(" · ")

    /**
     * All accepted spellings of one table cell entry. Softcatalà packs alternatives:
     *   "aniré / iré"      -> [aniré, iré]
     *   "vam (vàrem) anar" -> [vam anar, vàrem anar]
     */
    fun alternatives(form: String): List<String> {
        val out = mutableListOf<String>()
        for (alt in form.split('/')) {
            val words = alt.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            val variants = mutableListOf(mutableListOf<String>())
            for (w in words) {
                if (w.startsWith("(") && w.endsWith(")") && variants[0].isNotEmpty()) {
                    variants.add((variants[0].dropLast(1) + w.trim('(', ')')).toMutableList())
                } else {
                    variants.forEach { it.add(w.trim('(', ')', ',')) }
                }
            }
            variants.filter { it.isNotEmpty() }.forEach { out.add(it.joinToString(" ")) }
        }
        return out.distinct()
    }
}
