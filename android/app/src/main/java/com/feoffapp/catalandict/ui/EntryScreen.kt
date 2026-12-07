package com.feoffapp.catalandict.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.feoffapp.catalandict.data.Conjugation
import com.feoffapp.catalandict.data.DictContent
import com.feoffapp.catalandict.data.DictionaryDb
import com.feoffapp.catalandict.data.EntryDetails
import com.feoffapp.catalandict.data.EntryTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryScreen(
    entryId: Long,
    highlightForm: String?,
    onBack: () -> Unit,
    onOpen: (Long, String?) -> Unit,
) {
    val context = LocalContext.current
    val db = remember { DictionaryDb.get(context) }
    val entry by produceState<EntryDetails?>(initialValue = null, entryId) {
        value = withContext(Dispatchers.IO) { db.entry(entryId) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(entry?.headword ?: "") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
    ) { padding ->
        val e = entry
        if (e == null) {
            Column(Modifier.padding(padding).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(Modifier.padding(32.dp))
            }
            return@Scaffold
        }
        EntryBody(e, highlightForm, Modifier.padding(padding), onOpen)
    }
}

@Composable
private fun EntryBody(e: EntryDetails, highlightForm: String?, modifier: Modifier, onOpen: (Long, String?) -> Unit) {
    var selected by rememberSaveable(e.id) { mutableIntStateOf(0) }
    val tabs = e.tabs
    Column(modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(headwordText(e.headword, e.homograph), style = MaterialTheme.typography.headlineMedium)
            if (!e.pos.isNullOrBlank()) {
                Text(
                    e.pos, fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val conjIndex = tabs.indexOfFirst { it.format == "conjugation-json" }
            if (highlightForm != null) {
                Row(Modifier.padding(top = 6.dp)) {
                    AssistChip(
                        onClick = { if (conjIndex >= 0) selected = conjIndex },
                        label = {
                            Text(
                                if (conjIndex >= 0) "“$highlightForm” is a form of ${e.headword} — see conjugation"
                                else "“$highlightForm” is a form of ${e.headword}"
                            )
                        },
                    )
                }
            }
        }
        if (tabs.size > 1) {
            val sel = selected.coerceIn(0, tabs.lastIndex)
            if (tabs.size <= 3) {
                TabRow(selectedTabIndex = sel) {
                    tabs.forEachIndexed { i, t ->
                        Tab(selected = i == sel, onClick = { selected = i }, text = { Text(t.title, maxLines = 1) })
                    }
                }
            } else {
                ScrollableTabRow(selectedTabIndex = sel, edgePadding = 8.dp) {
                    tabs.forEachIndexed { i, t ->
                        Tab(selected = i == sel, onClick = { selected = i }, text = { Text(t.title, maxLines = 1) })
                    }
                }
            }
        }
        val tab = tabs.getOrNull(selected.coerceIn(0, (tabs.size - 1).coerceAtLeast(0)))
        if (tab == null) {
            Text("No content.", Modifier.padding(16.dp))
        } else {
            key(tab.key) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    TabContent(tab, highlightForm, onOpen)
                }
            }
        }
    }
}

/**
 * Renders any tab by its format. New tabs added in the database with format
 * `html` or `text` appear automatically - no app changes needed.
 */
@Composable
private fun TabContent(tab: EntryTab, highlightForm: String?, onOpen: (Long, String?) -> Unit) {
    when (tab.format) {
        "dict-json" -> {
            val content = remember(tab.content) { runCatching { DictContent.parse(tab.content) }.getOrNull() }
            if (content != null) TranslationView(content) else Text(tab.content)
        }
        "conjugation-json" -> {
            val conj = remember(tab.content) { runCatching { Conjugation.parse(tab.content) }.getOrNull() }
            if (conj != null) ConjugationView(conj, highlightForm) else Text(tab.content)
        }
        "html" -> HtmlView(tab.content)
        else -> Text(tab.content, style = MaterialTheme.typography.bodyLarge)
    }
}
