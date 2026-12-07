package com.catalandict.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catalandict.data.Conjugation
import com.catalandict.data.Form
import com.catalandict.data.Normalizer
import com.catalandict.data.Tense

private val PERSONS = listOf("jo", "tu", "ell, ella, vostè", "nosaltres", "vosaltres", "ells, elles, vostès")

/** Tenses shown first, in this order (mood id to Softcatalà tense name); all others follow. */
private val PRIORITY = listOf(
    "indicatiu" to "Present",
    "indicatiu" to "Passat perifràstic",
    "indicatiu" to "Futur",
    "indicatiu" to "Imperfet",
    "indicatiu" to "Perfet",
    "subjuntiu" to "Present",
)

private val MOOD_NAMES = mapOf("indicatiu" to "Indicatiu", "subjuntiu" to "Subjuntiu", "imperatiu" to "Imperatiu")

/** Short English explanation of each tense, keyed by mood id + tense name. */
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

private data class TenseCard(val moodId: String, val tense: Tense)

/** Conjugation tables stacked vertically, one card per tense, no horizontal scrolling. */
@Composable
fun ConjugationView(conj: Conjugation, highlightForm: String?) {
    val hl = highlightForm?.let(Normalizer::normalize)
    val all = conj.moods.flatMap { m -> m.tenses.map { TenseCard(m.id, it) } }
    val first = PRIORITY.mapNotNull { (mood, name) -> all.firstOrNull { it.moodId == mood && it.tense.name == name } }
    val ordered = first + all.filterNot { it in first }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (conj.generatedFrom != null) {
            Text(
                "Not in Softcatalà — generated automatically following the model of " +
                    "“${conj.generatedFrom}”. May contain errors.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (conj.nonPersonal.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    conj.nonPersonal.forEach { np ->
                        Row {
                            Text(np.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(130.dp))
                            Text(formsText(np.forms, hl), modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        ordered.forEach { TenseTable(it, hl) }
        if (conj.url != null) {
            Text(
                "Source: Softcatalà conjugador — ${conj.url}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TenseTable(card: TenseCard, hl: String?) {
    val t = card.tense
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.primary)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                "${t.name} · ${MOOD_NAMES[card.moodId] ?: card.moodId}",
                color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.SemiBold,
            )
            ENGLISH["${card.moodId}/${t.name}"]?.let {
                Text(
                    it, fontSize = 12.sp, fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                )
            }
        }
        PERSONS.forEachIndexed { i, person ->
            val forms = t.forms.getOrNull(i).orEmpty()
            val isHit = hl != null && forms.any { f -> hl in words(f.form) }
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (isHit) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    person, fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(110.dp),
                )
                if (forms.isEmpty()) {
                    Text("—", color = MaterialTheme.colorScheme.outline)
                } else {
                    Text(formsText(forms, hl), fontSize = 16.sp, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** Normalized words of a table cell: "vam (vàrem) anar" -> [vam, varem, anar]. */
private fun words(form: String): List<String> =
    form.split(' ', '/', '(', ')', ',').filter { it.isNotBlank() }.map(Normalizer::normalize)

@Composable
private fun formsText(forms: List<Form>, hl: String?): AnnotatedString {
    val variantColor = MaterialTheme.colorScheme.onSurfaceVariant
    return buildAnnotatedString {
        forms.forEachIndexed { i, f ->
            if (i > 0) append(", ")
            val bold = hl != null && hl in words(f.form)
            withStyle(SpanStyle(fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)) { append(f.form) }
            if (f.variant != null) {
                withStyle(SpanStyle(color = variantColor, fontSize = 11.sp)) { append(" (${f.variant})") }
            }
        }
    }
}
