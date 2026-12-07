package com.feoffapp.catalandict.data

import kotlin.random.Random

/**
 * Sentence frames that hint at the tense: "{p}" is replaced by the pronoun, the answer
 * blank goes right after the prefix, and the suffix follows it.
 *   "Ahir {p}"  ->  "Ahir nosaltres ________"
 */
data class Cue(val prefix: String, val suffix: String = "")

object DrillCues {
    private val CUES: Map<String, List<Cue>> = mapOf(
        "indicatiu/Present" to listOf(Cue("Cada dia {p}"), Cue("Normalment {p}"), Cue("Sempre {p}"), Cue("Ara {p}")),
        "indicatiu/Passat perifràstic" to listOf(Cue("Ahir {p}"), Cue("La setmana passada {p}"), Cue("L'any passat {p}"), Cue("Dilluns passat {p}")),
        "indicatiu/Futur" to listOf(Cue("Demà {p}"), Cue("La setmana que ve {p}"), Cue("L'any que ve {p}"), Cue("Aviat {p}")),
        "indicatiu/Imperfet" to listOf(Cue("Abans {p}"), Cue("Antigament {p}"), Cue("Abans, cada estiu, {p}"), Cue("Fa anys {p}")),
        "indicatiu/Perfet" to listOf(Cue("Avui {p}"), Cue("Aquest matí {p}"), Cue("Aquesta setmana {p}"), Cue("Aquest any {p}")),
        "indicatiu/Plusquamperfet" to listOf(Cue("Quan vas arribar, {p} ja"), Cue("Abans d'aquell dia, {p} ja")),
        "indicatiu/Passat simple" to listOf(Cue("Aquell any {p}"), Cue("L'any 1714 {p}")),
        "indicatiu/Passat anterior" to listOf(Cue("Tan bon punt {p}"), Cue("Així que {p}")),
        "indicatiu/Passat anterior perifràstic" to listOf(Cue("Tan bon punt {p}"), Cue("Així que {p}")),
        "indicatiu/Futur perfet" to listOf(Cue("Demà a aquesta hora {p} ja"), Cue("Abans de l'estiu {p} ja")),
        "indicatiu/Condicional" to listOf(Cue("Amb més temps, {p}"), Cue("Amb més diners, {p}"), Cue("En el teu lloc, {p}")),
        "indicatiu/Condicional perfet" to listOf(Cue("Amb més temps, {p}"), Cue("En aquell cas, {p}")),
        "subjuntiu/Present" to listOf(Cue("És possible que {p}"), Cue("Cal que {p}"), Cue("És important que {p}")),
        "subjuntiu/Perfet" to listOf(Cue("És possible que {p}"), Cue("No crec que {p}")),
        "subjuntiu/Imperfet" to listOf(Cue("Si {p}"), Cue("Si demà {p}")),
        "subjuntiu/Plusquamperfet" to listOf(Cue("Si {p}"), Cue("Si aquell dia {p}")),
        "imperatiu/Present" to listOf(Cue("({p})", "!")),
    )

    /** For the 3rd persons one pronoun is picked: ell / ella (vostè / vostès only in the imperative). */
    private val PRONOUNS = listOf(
        listOf("jo"), listOf("tu"), listOf("ell", "ella"),
        listOf("nosaltres"), listOf("vosaltres"), listOf("ells", "elles"),
    )

    fun pick(tenseKey: String, person: Int, random: Random): Pair<String, String> {
        val cue = CUES[tenseKey]?.random(random) ?: Cue("{p}")
        val pronoun = when {
            // imperative 3rd persons are only the polite forms: (vostè) vagi!, (vostès) vagin!
            tenseKey.startsWith("imperatiu") && person == 2 -> "vostè"
            tenseKey.startsWith("imperatiu") && person == 5 -> "vostès"
            else -> PRONOUNS[person].random(random)
        }
        val prefix = cue.prefix.replace("{p}", pronoun).replaceFirstChar { it.uppercase() }
        return prefix to cue.suffix
    }
}

/** One drill question: conjugate [verb] in [tenseKey] for person index [person] (0 = jo … 5 = ells). */
data class DrillQuestion(
    val verb: DrillVerb,
    val tenseKey: String,
    val person: Int,
    val forms: List<Form>,
    /** Sentence before the blank, e.g. "Ahir nosaltres". */
    val prefix: String = Tenses.PERSONS[person],
    /** Text after the blank, e.g. "!" for the imperative. */
    val suffix: String = "",
) {
    /** Every accepted spelling, e.g. [vam anar, vàrem anar] or [aniré, iré]. */
    val accepted: List<String> = forms.flatMap { Tenses.alternatives(it.form) }

    /** As printed in the conjugation table, e.g. "vam (vàrem) anar" or "anem, anam (bal.)". */
    val answerText: String = forms.joinToString(", ") { f -> f.form + (f.variant?.let { " ($it)" } ?: "") }

    val isCompound: Boolean = accepted.firstOrNull()?.contains(' ') == true
}

enum class Verdict { CORRECT, CORRECT_BUT_ACCENTS, WRONG }

data class CheckResult(val verdict: Verdict, val matched: String?)

object DrillChecker {
    private val spaces = Regex("\\s+")

    private fun canonical(s: String) =
        s.trim().lowercase().replace('’', '\'').replace(spaces, " ")

    /** Exact match (accents included) wins; an accent-insensitive match is accepted with a warning. */
    fun check(answer: String, q: DrillQuestion): CheckResult {
        val a = canonical(answer)
        if (a.isEmpty()) return CheckResult(Verdict.WRONG, null)
        q.accepted.firstOrNull { canonical(it) == a }?.let { return CheckResult(Verdict.CORRECT, it) }
        val loose = Normalizer.normalize(a)
        q.accepted.firstOrNull { Normalizer.normalize(it) == loose }
            ?.let { return CheckResult(Verdict.CORRECT_BUT_ACCENTS, it) }
        return CheckResult(Verdict.WRONG, null)
    }
}

/** Produces random questions from the selected verbs and tenses. Call from a background thread. */
class DrillGenerator(
    private val db: DictionaryDb,
    private val verbs: List<DrillVerb>,
    private val tenseKeys: Set<String>,
    private val random: Random = Random.Default,
) {
    private val cache = object : LinkedHashMap<Long, Conjugation?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Conjugation?>) = size > 64
    }

    private fun conjugation(id: Long): Conjugation? = cache.getOrPut(id) { db.conjugation(id) }

    fun next(previous: DrillQuestion? = null): DrillQuestion? {
        if (verbs.isEmpty() || tenseKeys.isEmpty()) return null
        repeat(50) {
            val verb = verbs.random(random)
            val conj = conjugation(verb.entryId) ?: return@repeat
            val tenses = conj.moods.flatMap { m ->
                m.tenses.map { Tenses.key(m.id, it.name) to it }
            }.filter { it.first in tenseKeys }
            if (tenses.isEmpty()) return@repeat
            val (key, tense) = tenses.random(random)
            val persons = tense.forms.indices.filter { tense.forms[it].isNotEmpty() && it < Tenses.PERSONS.size }
            if (persons.isEmpty()) return@repeat
            val person = persons.random(random)
            val (prefix, suffix) = DrillCues.pick(key, person, random)
            val q = DrillQuestion(verb, key, person, tense.forms[person], prefix, suffix)
            if (previous != null && q.verb == previous.verb && q.tenseKey == previous.tenseKey && q.person == previous.person) {
                return@repeat
            }
            return q
        }
        return null
    }
}
