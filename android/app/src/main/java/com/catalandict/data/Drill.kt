package com.catalandict.data

import kotlin.random.Random

/** One drill question: conjugate [verb] in [tenseKey] for person index [person] (0 = jo … 5 = ells). */
data class DrillQuestion(
    val verb: DrillVerb,
    val tenseKey: String,
    val person: Int,
    val forms: List<Form>,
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
            val q = DrillQuestion(verb, key, person, tense.forms[person])
            if (previous != null && q.verb == previous.verb && q.tenseKey == previous.tenseKey && q.person == previous.person) {
                return@repeat
            }
            return q
        }
        return null
    }
}
