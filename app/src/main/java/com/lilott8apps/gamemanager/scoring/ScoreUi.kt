package com.lilott8apps.gamemanager.scoring

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lilott8apps.gamemanager.R
import com.lilott8apps.gamemanager.ui.*

/** Names and expansions. [onAdd] is null if nobody can join, and [canRemove] says who can leave. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <E> SetupScreen(
    title: String,
    names: List<String>,
    onName: (Int, String) -> Unit,
    expansions: List<E>,
    expansionTitle: (E) -> String,
    picked: Set<E>,
    onPicked: (Set<E>) -> Unit,
    onDone: () -> Unit,
    problem: String? = null,
    canRemove: (Int) -> Boolean = { false },
    onRemove: (Int) -> Unit = {},
    onAdd: (() -> Unit)? = null,
) {
    Scaffold(topBar = { TopAppBar({ Text(title) }) }) { padding ->
        Form(
            "Score", enabled = problem == null, onAction = onDone, hint = problem,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding).imePadding(),
        ) {
            Section("Players", accent = Accent.BLUE) {
                names.forEachIndexed { i, name ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            name, { onName(i, it) }, Modifier.weight(1f), label = { Text("Player ${i + 1}") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = if (i < names.lastIndex) ImeAction.Next else ImeAction.Done,
                            ),
                        )
                        if (canRemove(i)) {
                            TextButton({ onRemove(i) }, Modifier.semantics { contentDescription = "Remove ${label(name, i)}" }) { Text("Remove") }
                        }
                    }
                }
                if (onAdd != null) TextButton(onAdd) { Text("Add player") }
            }
            Section("Expansions", accent = Accent.VIOLET) {
                Chips(expansions, { it in picked }, expansionTitle, accent = Accent.VIOLET) { onPicked(if (it in picked) picked - it else picked + it) }
            }
        }
    }
}

/** The score sheet, and the results it leads to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScoreScreen(
    title: String,
    headline: String,
    /** Empty if the points don't matter. */
    ranked: List<Ranked>,
    onEditSetup: () -> Unit,
    onNew: () -> Unit,
    sheet: @Composable ColumnScope.() -> Unit,
) {
    var showResults by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmNew by rememberSaveable { mutableStateOf(false) }
    BackHandler(showResults) { showResults = false }

    Scaffold(
        topBar = {
            TopAppBar({ Text(if (showResults) "Results" else title) }, actions = {
                Box {
                    IconButton({ menuOpen = true }) { Icon(painterResource(R.drawable.ic_more_vert), "More options") }
                    DropdownMenu(menuOpen, { menuOpen = false }) {
                        DropdownMenuItem({ Text("Edit setup") }, { menuOpen = false; onEditSetup() })
                        DropdownMenuItem({ Text("New game") }, { menuOpen = false; confirmNew = true })
                    }
                }
            })
        },
    ) { padding ->
        val modifier = Modifier.padding(padding).consumeWindowInsets(padding).imePadding()
        if (showResults) {
            Results(headline, ranked, modifier) { showResults = false }
        } else {
            Form("Results", enabled = true, onAction = { showResults = true }, modifier = modifier, content = sheet)
        }
    }
    if (confirmNew) {
        Confirm("Start a new game?", "This erases the current scores.", "New game", { confirmNew = false }, onNew)
    }
}

@Composable
private fun Results(headline: String, ranked: List<Ranked>, modifier: Modifier, onBack: () -> Unit) {
    Column(modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f)) {
            item { Text(headline, Modifier.padding(16.dp).semantics { heading() }, style = MaterialTheme.typography.headlineMedium) }
            items(ranked) { (place, score) ->
                ListItem(
                    headlineContent = { Text(score.name) },
                    supportingContent = { Text(score.parts.filter { it.second != 0 }.joinToString(" · ") { (line, points) -> "$line $points" }) },
                    leadingContent = { Text("$place", style = MaterialTheme.typography.titleLarge) },
                    trailingContent = { Text("${score.total}", style = MaterialTheme.typography.headlineSmall) },
                )
            }
        }
        OutlinedButton(onBack, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { Text("Back to scores") }
    }
}

/** One number per player for the line called [title]. */
@Composable
internal fun LineEntry(
    title: String,
    hint: String?,
    names: List<String>,
    values: List<Int?>,
    accent: Accent? = null,
    negative: Boolean = false,
    /** Points each player has on this line besides [values]. */
    picked: List<Int> = emptyList(),
    onChange: (Int, Int?) -> Unit,
) {
    Section(title, accent = accent) {
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall)
        // Fields that can be negative need room for their button.
        val columns = if (negative) 2 else 3
        names.indices.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { i ->
                    NumberField(names[i], "$title, ${names[i]}", values[i], Modifier.weight(1f), negative = negative) { onChange(i, it) }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (picked.any { it != 0 }) {
            Text("Plus picked: " + names.zip(picked) { name, points -> "$name $points" }.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** A whole number, or null while empty. [description] is what a screen reader says, since [label] alone repeats down the sheet. */
@Composable
internal fun NumberField(
    label: String,
    description: String,
    value: Int?,
    modifier: Modifier = Modifier,
    digits: Int = 3,
    negative: Boolean = false,
    onChange: (Int?) -> Unit,
) {
    Column(modifier) {
        Text(label, Modifier.clearAndSetSemantics {}, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
        OutlinedTextField(
            value = value?.toString() ?: "",
            onValueChange = { text ->
                val number = text.filter { it in '0'..'9' }
                if (number.length <= digits) onChange(number.toIntOrNull()?.let { if (negative && '-' in text) -it else it })
            },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
            // Number keyboards often have no minus key.
            trailingIcon = if (!negative) null else {
                {
                    IconButton({ onChange(value?.unaryMinus()) }, enabled = value != null && value != 0) {
                        Text("±", Modifier.semantics { contentDescription = "Change sign of $description" }, style = MaterialTheme.typography.titleLarge)
                    }
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            singleLine = true,
        )
    }
}

/** This map with [key] set to [value], or without it if null. */
internal fun <K> Map<K, Int>.with(key: K, value: Int?) = if (value == null) this - key else this + (key to value)

/** This list with [change] made to the item at [index]. */
internal fun <T> List<T>.changed(index: Int, change: (T) -> T) = mapIndexed { i, it -> if (i == index) change(it) else it }
