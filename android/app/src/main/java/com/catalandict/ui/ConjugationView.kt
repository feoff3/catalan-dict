package com.catalandict.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catalandict.data.Conjugation
import com.catalandict.data.Form
import com.catalandict.data.Normalizer
import com.catalandict.data.Tense

private val PERSONS = listOf("jo", "tu", "ell, ella", "nosaltres", "vosaltres", "ells, elles")
private val CELL_HEIGHT = 46.dp
private val CELL_WIDTH = 132.dp
private val PERSON_WIDTH = 84.dp

/** SpanishDict-style conjugation tables: one table per mood, tenses as columns. */
@Composable
fun ConjugationView(conj: Conjugation, highlightForm: String?) {
    val hl = highlightForm?.let(Normalizer::normalize)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                            Text(
                                np.name, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(140.dp),
                            )
                            Text(formsText(np.forms, hl))
                        }
                    }
                }
            }
        }
        conj.moods.forEach { mood ->
            val (simple, compound) = mood.tenses.partition { !it.isCompound }
            Text(mood.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            if (simple.isNotEmpty()) TenseTable(simple, hl, if (compound.isNotEmpty()) "Simple" else null)
            if (compound.isNotEmpty()) TenseTable(compound, hl, "Compound / periphrastic")
        }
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
private fun TenseTable(tenses: List<Tense>, hl: String?, caption: String?) {
    Column {
        if (caption != null) {
            Text(caption, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
        }
        Row {
            // fixed person column
            Column {
                HeaderCell("", PERSON_WIDTH)
                PERSONS.forEach { p ->
                    Box(Modifier.height(CELL_HEIGHT).width(PERSON_WIDTH), contentAlignment = Alignment.CenterStart) {
                        Text(p, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            // scrollable tense columns
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                tenses.forEach { t ->
                    Column {
                        HeaderCell(t.name, CELL_WIDTH)
                        for (i in PERSONS.indices) {
                            val forms = t.forms.getOrNull(i).orEmpty()
                            val isHit = hl != null && forms.any { Normalizer.normalize(it.form) == hl }
                            Box(
                                Modifier
                                    .height(CELL_HEIGHT)
                                    .width(CELL_WIDTH)
                                    .background(if (isHit) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (forms.isEmpty()) Text("—", color = MaterialTheme.colorScheme.outline)
                                else Text(formsText(forms, hl), fontSize = 15.sp, maxLines = 2, lineHeight = 17.sp)
                            }
                            HorizontalDivider(Modifier.width(CELL_WIDTH), color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderCell(text: String, width: Dp) {
    Box(
        Modifier
            .height(36.dp)
            .width(width)
            .background(if (text.isEmpty()) Color.Transparent else MaterialTheme.colorScheme.primary)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun formsText(forms: List<Form>, hl: String?): androidx.compose.ui.text.AnnotatedString {
    val variantColor = MaterialTheme.colorScheme.onSurfaceVariant
    return buildAnnotatedString {
        forms.forEachIndexed { i, f ->
            if (i > 0) append(", ")
            val bold = hl != null && Normalizer.normalize(f.form) == hl
            withStyle(SpanStyle(fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)) { append(f.form) }
            if (f.variant != null) {
                withStyle(SpanStyle(color = variantColor, fontSize = 11.sp)) { append(" (${f.variant})") }
            }
        }
    }
}
