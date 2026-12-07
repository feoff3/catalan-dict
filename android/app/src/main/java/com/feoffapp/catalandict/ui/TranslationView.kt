package com.feoffapp.catalandict.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.feoffapp.catalandict.data.DictContent
import com.feoffapp.catalandict.data.Example
import com.feoffapp.catalandict.data.Sense

@Composable
fun TranslationView(content: DictContent) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        content.blocks.forEach { block ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (block.pos != null) {
                    Text(
                        block.pos.uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    HorizontalDivider()
                }
                block.senses.forEach { SenseView(it) }
                if (block.expressions.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Expressions",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    block.expressions.forEach { ExpressionView(it) }
                }
            }
        }
        content.notes.forEach { NoteView(it) }
    }
}

@Composable
private fun SenseView(s: Sense) {
    Row {
        Text(
            s.num?.let { "$it." } ?: "•",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.widthIn(min = 24.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(senseLine(s), style = MaterialTheme.typography.bodyLarge)
            s.examples.forEach { ExampleView(it) }
            s.notes.forEach { NoteView(it) }
        }
    }
}

@Composable
private fun ExpressionView(x: Sense) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            buildAnnotatedString {
                if (x.phrase != null) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(x.phrase) }
                    labelsAndContext(x)
                    if (x.text.isNotBlank()) append(" — ")
                } else {
                    labelsAndContext(x)
                }
                append(x.text)
            },
            style = MaterialTheme.typography.bodyLarge,
        )
        x.subSenses.forEach { Box(Modifier.padding(start = 8.dp)) { SenseView(it) } }
        x.examples.forEach { ExampleView(it) }
        x.notes.forEach { NoteView(it) }
    }
}

private fun senseLine(s: Sense) = buildAnnotatedString {
    labelsAndContext(s, trailingSpace = true)
    append(s.text)
}

private fun androidx.compose.ui.text.AnnotatedString.Builder.labelsAndContext(s: Sense, trailingSpace: Boolean = false) {
    val grey = SpanStyle(fontStyle = FontStyle.Italic, color = androidx.compose.ui.graphics.Color.Gray)
    val parts = buildList {
        addAll(s.labels)
        s.context?.let { add("[$it]") }
    }
    if (parts.isEmpty()) return
    withStyle(grey) {
        if (!trailingSpace) append(" ")
        append(parts.joinToString(" "))
        if (trailingSpace) append(" ")
    }
}

@Composable
private fun ExampleView(e: Example) {
    Row(Modifier.height(IntrinsicSize.Min)) {
        Box(
            Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primaryContainer)
        )
        Column(Modifier.padding(start = 8.dp)) {
            if (e.ca.isNotBlank()) Text(e.ca, fontWeight = FontWeight.SemiBold)
            if (e.en.isNotBlank()) {
                Text(e.en, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun NoteView(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(10.dp)) {
            Text("Note", style = MaterialTheme.typography.labelMedium)
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
