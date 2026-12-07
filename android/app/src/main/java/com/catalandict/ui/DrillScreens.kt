package com.catalandict.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catalandict.data.CheckResult
import com.catalandict.data.DictionaryDb
import com.catalandict.data.DrillChecker
import com.catalandict.data.DrillGenerator
import com.catalandict.data.DrillQuestion
import com.catalandict.data.Tenses
import com.catalandict.data.Verdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ============================================================== setup

private const val PREFS = "drill"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrillSetupScreen(onBack: () -> Unit, onStart: (tenses: List<String>, commonOnly: Boolean) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val db = remember { DictionaryDb.get(context) }
    val counts by produceState(0 to 0) { value = withContext(Dispatchers.IO) { db.drillVerbCounts() } }

    var selected by remember {
        mutableStateOf(prefs.getStringSet("tenses", null)?.toSet() ?: setOf(Tenses.PRIORITY.first()))
    }
    var commonOnly by remember { mutableStateOf(prefs.getBoolean("common", true)) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Conjugation drill") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = primaryBarColors(),
            )
        },
        bottomBar = {
            Button(
                enabled = selected.isNotEmpty(),
                onClick = {
                    prefs.edit().putStringSet("tenses", selected).putBoolean("common", commonOnly).apply()
                    onStart(Tenses.ALL.filter { it in selected }, commonOnly)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .padding(bottom = 8.dp),
            ) {
                Text(if (selected.isEmpty()) "Select at least one tense" else "Start (${selected.size} tenses)")
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Tenses", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { selected = Tenses.ALL.toSet() }) { Text("All") }
                TextButton(onClick = { selected = emptySet() }) { Text("None") }
            }
            Tenses.ALL.forEach { key ->
                val checked = key in selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = checked, role = Role.Checkbox,
                            onValueChange = { selected = if (it) selected + key else selected - key },
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(8.dp))
                    Column {
                        Text(Tenses.title(key), style = MaterialTheme.typography.bodyLarge)
                        Tenses.english(key)?.let {
                            Text(
                                it, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(
                "Verbs", style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            listOf(
                true to "Common verbs (${counts.first})",
                false to "All verbs (${counts.second})",
            ).forEach { (value, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(selected = commonOnly == value, role = Role.RadioButton) { commonOnly = value }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = commonOnly == value, onClick = null, modifier = Modifier.padding(8.dp))
                    Text(label)
                }
            }
            Text(
                "Pronominal verbs (queixar-se, …) are not included.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

// ============================================================== drill

private enum class Status { ASKING, WRONG, CORRECT, REVEALED }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrillScreen(tenseKeys: List<String>, commonOnly: Boolean, onEnd: () -> Unit) {
    val context = LocalContext.current
    val db = remember { DictionaryDb.get(context) }
    val scope = rememberCoroutineScope()
    val generator by produceState<DrillGenerator?>(null, tenseKeys, commonOnly) {
        value = withContext(Dispatchers.IO) {
            DrillGenerator(db, db.drillVerbs(commonOnly), tenseKeys.toSet())
        }
    }

    var question by remember { mutableStateOf<DrillQuestion?>(null) }
    var noQuestions by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(Status.ASKING) }
    var result by remember { mutableStateOf<CheckResult?>(null) }
    var correctCount by rememberSaveable { mutableIntStateOf(0) }
    var doneCount by rememberSaveable { mutableIntStateOf(0) }
    var firstTry by remember { mutableStateOf(true) }
    val focus = remember { FocusRequester() }

    fun nextQuestion() {
        val gen = generator ?: return
        scope.launch {
            val q = withContext(Dispatchers.IO) { gen.next(question) }
            question = q
            noQuestions = q == null
            answer = ""
            status = Status.ASKING
            result = null
            firstTry = true
        }
    }

    fun check() {
        val q = question ?: return
        val r = DrillChecker.check(answer, q)
        result = r
        if (r.verdict == Verdict.WRONG) {
            status = Status.WRONG
            firstTry = false
        } else {
            status = Status.CORRECT
            doneCount++
            if (firstTry) correctCount++
        }
    }

    fun reveal() {
        status = Status.REVEALED
        doneCount++
    }

    LaunchedEffect(generator) { if (generator != null && question == null) nextQuestion() }
    LaunchedEffect(question) {
        if (question != null) runCatching { focus.requestFocus() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Drill · $correctCount / $doneCount") },
                actions = {
                    TextButton(onClick = onEnd) {
                        Text("End drill", color = MaterialTheme.colorScheme.onPrimary)
                    }
                },
                colors = primaryBarColors(),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val q = question
            when {
                noQuestions -> Text("No verbs found for the selected tenses.")
                q == null -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                else -> {
                    QuestionCard(q)

                    val done = status == Status.CORRECT || status == Status.REVEALED
                    // "L'any passat vosaltres ________" - wraps like normal text, the blank follows the last word
                    SentenceWithBlank(
                        q = q,
                        answer = answer,
                        onAnswerChange = {
                            answer = it
                            if (status == Status.WRONG) status = Status.ASKING
                        },
                        status = status,
                        onDone = { if (done) nextQuestion() else check() },
                        focus = focus,
                    )

                    Feedback(status, result, q)

                    if (done) {
                        Button(onClick = { nextQuestion() }, modifier = Modifier.fillMaxWidth()) { Text("Next word") }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = { check() }, enabled = answer.isNotBlank(), modifier = Modifier.weight(1f)) {
                                Text("Check")
                            }
                            OutlinedButton(onClick = { reveal() }, modifier = Modifier.weight(1f)) {
                                Text("Show answer")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SentenceWithBlank(
    q: DrillQuestion,
    answer: String,
    onAnswerChange: (String) -> Unit,
    status: Status,
    onDone: () -> Unit,
    focus: FocusRequester,
) {
    val style = MaterialTheme.typography.headlineSmall.copy(color = MaterialTheme.colorScheme.onSurface)
    val done = status == Status.CORRECT || status == Status.REVEALED
    val lineColor = when (status) {
        Status.WRONG -> MaterialTheme.colorScheme.error
        Status.CORRECT -> successColor()
        else -> MaterialTheme.colorScheme.primary
    }
    // the blank grows with the typed text, never narrower than ~7 characters
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val typedWidth = with(density) { measurer.measure(answer.ifEmpty { "aaaaaaa" }, style).size.width.toDp() }
    val blankWidth = maxOf(typedWidth + 16.dp, 120.dp)

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        q.prefix.split(' ').filter { it.isNotBlank() }.forEach { word ->
            Text(word, style = style, modifier = Modifier.alignByBaseline())
        }
        BasicTextField(
            value = answer,
            onValueChange = onAnswerChange,
            singleLine = true,
            readOnly = done,
            textStyle = style.copy(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            decorationBox = { inner ->
                Column {
                    inner()
                    Box(
                        Modifier
                            .padding(top = 2.dp)
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(lineColor)
                    )
                }
            },
            modifier = Modifier
                .alignByBaseline()
                .width(blankWidth)
                .focusRequester(focus),
        )
        if (q.suffix.isNotEmpty()) {
            Text(q.suffix, style = style, modifier = Modifier.alignByBaseline())
        }
        if (status == Status.CORRECT) {
            Icon(
                Icons.Default.CheckCircle, contentDescription = "Correct", tint = successColor(),
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .size(28.dp),
            )
        }
    }
    if (q.isCompound && !done) {
        Text(
            "Include the auxiliary, e.g. “vam anar”, “he anat”.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun QuestionCard(q: DrillQuestion) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // 1. the verb
            Row(verticalAlignment = Alignment.Bottom) {
                Text(q.verb.infinitive, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                if (q.verb.translation.isNotBlank()) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        q.verb.translation, style = MaterialTheme.typography.bodyLarge,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
            // 2. the tense
            Text(
                Tenses.title(q.tenseKey),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Tenses.englishName(q.tenseKey)?.let {
                Text(
                    it, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Feedback(status: Status, result: CheckResult?, q: DrillQuestion) {
    when (status) {
        Status.ASKING -> Unit
        Status.WRONG -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(8.dp))
            Text("Not quite — try again", color = MaterialTheme.colorScheme.error)
        }
        Status.CORRECT -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = successColor())
                Spacer(Modifier.width(8.dp))
                Text("Correct!", color = successColor(), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
            if (result?.verdict == Verdict.CORRECT_BUT_ACCENTS) {
                Text("Watch the accents: ${result?.matched}", color = MaterialTheme.colorScheme.secondary)
            }
            if (q.accepted.size > 1) {
                Text(
                    "All forms: ${q.answerText}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Status.REVEALED -> Text(
            "Answer: ${q.answerText}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun successColor(): Color = if (isSystemInDarkTheme()) Color(0xFF81C784) else Color(0xFF2E7D32)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun primaryBarColors() = TopAppBarDefaults.topAppBarColors(
    containerColor = MaterialTheme.colorScheme.primary,
    titleContentColor = MaterialTheme.colorScheme.onPrimary,
    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
    actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
)
