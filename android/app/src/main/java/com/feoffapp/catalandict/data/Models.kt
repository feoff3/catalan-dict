package com.feoffapp.catalandict.data

import org.json.JSONArray
import org.json.JSONObject

// ---------------------------------------------------------------- search / entries

data class SearchResult(
    val entryId: Long,
    val headword: String,
    val homograph: Int?,
    val pos: String?,
    val summary: String?,
    /** headword | form | phrase | english */
    val matchKind: String,
    val matchDisplay: String?,
    val matchInfo: String?,
)

data class EntryTab(
    val key: String,
    val title: String,
    /** dict-json | conjugation-json | html | text | anything else (shown as text) */
    val format: String,
    val content: String,
)

data class EntryDetails(
    val id: Long,
    val headword: String,
    val homograph: Int?,
    val pos: String?,
    val tabs: List<EntryTab>,
)

data class DrillVerb(val entryId: Long, val infinitive: String, val translation: String)

// ---------------------------------------------------------------- translation tab (dict-json)

data class Example(val ca: String, val en: String)

/** A numbered/un-numbered sense, or an expression (when [phrase] or isExpression). */
data class Sense(
    val num: String?,
    val labels: List<String>,
    val context: String?,
    val phrase: String?,
    val text: String,
    val examples: List<Example>,
    val notes: List<String>,
    val subSenses: List<Sense>,
)

data class PosBlock(val pos: String?, val senses: List<Sense>, val expressions: List<Sense>)

data class DictContent(val blocks: List<PosBlock>, val notes: List<String>) {
    companion object {
        fun parse(json: String): DictContent {
            val o = JSONObject(json)
            return DictContent(
                blocks = o.optJSONArray("blocks").objects().map { b ->
                    PosBlock(
                        pos = b.optStringOrNull("pos"),
                        senses = b.optJSONArray("senses").objects().map(::parseSense),
                        expressions = b.optJSONArray("expressions").objects().map(::parseSense),
                    )
                },
                notes = o.optJSONArray("notes").strings(),
            )
        }

        private fun parseSense(s: JSONObject): Sense = Sense(
            num = s.optStringOrNull("num"),
            labels = s.optJSONArray("labels").strings(),
            context = s.optStringOrNull("context"),
            phrase = s.optStringOrNull("phrase"),
            text = s.optString("text", ""),
            examples = s.optJSONArray("examples").objects().map {
                Example(it.optString("ca", ""), it.optString("en", ""))
            },
            notes = s.optJSONArray("notes").strings(),
            subSenses = s.optJSONArray("senses").objects().map(::parseSense),
        )
    }
}

// ---------------------------------------------------------------- conjugation tab (conjugation-json)

data class Form(val form: String, val variant: String?)

data class Tense(val name: String, val forms: List<List<Form>>) {
    /** Compound/periphrastic tenses: every form is several words ("he anat", "vaig anar"). */
    val isCompound: Boolean
        get() = forms.flatten().let { all -> all.isNotEmpty() && all.all { it.form.contains(' ') } }
}

data class Mood(val id: String, val title: String, val tenses: List<Tense>)

data class NonPersonal(val name: String, val forms: List<Form>)

data class Conjugation(
    val verb: String,
    val url: String?,
    /** Set when the table was derived from a model verb because Softcatalà lacks this verb. */
    val generatedFrom: String?,
    val moods: List<Mood>,
    val nonPersonal: List<NonPersonal>,
) {
    companion object {
        fun parse(json: String): Conjugation {
            val o = JSONObject(json)
            return Conjugation(
                verb = o.optString("verb"),
                url = o.optStringOrNull("url"),
                generatedFrom = o.optStringOrNull("generated_from"),
                moods = o.optJSONArray("moods").objects().map { m ->
                    Mood(
                        id = m.optString("id"),
                        title = m.optString("title"),
                        tenses = m.optJSONArray("tenses").objects().map { t ->
                            val rows = t.optJSONArray("forms") ?: JSONArray()
                            Tense(
                                name = t.optString("name"),
                                forms = (0 until rows.length()).map { i ->
                                    rows.optJSONArray(i).objects().map(::parseForm)
                                },
                            )
                        },
                    )
                },
                nonPersonal = o.optJSONArray("nonpersonal").objects().map {
                    NonPersonal(it.optString("name"), it.optJSONArray("forms").objects().map(::parseForm))
                },
            )
        }

        private fun parseForm(f: JSONObject) = Form(f.optString("form"), f.optStringOrNull("variant"))
    }
}

// ---------------------------------------------------------------- org.json helpers

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

private fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { optString(it) }

private fun JSONObject.optStringOrNull(key: String): String? =
    if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotEmpty() } else null
