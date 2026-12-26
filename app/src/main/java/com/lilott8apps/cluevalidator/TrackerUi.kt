package com.lilott8apps.cluevalidator

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private const val MAX_PLAYERS = 6

@Composable
fun TrackerApp(game: Game?, onChange: (Game?) -> Unit) {
    Scaffold(Modifier.fillMaxSize()) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
            if (game == null) SetupScreen(onChange) else GameScreen(game, onChange)
        }
    }
}

@Composable
private fun SetupScreen(onStart: (Game) -> Unit) {
    var cardSet by rememberSaveable { mutableStateOf(CardSet.CLASSIC) }
    var others by rememberSaveable { mutableStateOf(listOf("", "")) }
    var hand by rememberSaveable { mutableStateOf(listOf<String>()) }

    val players = listOf("Me") + others.map { it.trim() }
    val namesOk = players.none { it.isEmpty() } && players.distinctBy { it.lowercase() }.size == players.size

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("New game", style = MaterialTheme.typography.headlineMedium)

        Heading("Card set")
        Chips(CardSet.entries, { it == cardSet }, { it.title }) {
            if (it != cardSet) hand = emptyList()
            cardSet = it
        }

        Heading("Other players, in turn order after you")
        others.forEachIndexed { i, name ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { new -> others = others.toMutableList().also { it[i] = new } },
                    label = { Text("Player ${i + 2}") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                if (others.size > 1) {
                    TextButton({ others = others.filterIndexed { j, _ -> j != i } }) { Text("Remove") }
                }
            }
        }
        if (players.size < MAX_PLAYERS) TextButton({ others = others + "" }) { Text("Add player") }

        Heading("Your cards (${hand.size})")
        cardSet.categories.forEach { (title, cards) ->
            Text(title)
            Chips(cards, { it in hand }, { it }) { hand = if (it in hand) hand - it else hand + it }
        }

        if (!namesOk) Text("Give every player a different name.")
        if (hand.isEmpty()) Text("Select the cards in your hand.")
        Button(
            onClick = { onStart(Game(cardSet, players, hand.toSet())) },
            enabled = namesOk && hand.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Start") }
    }
}

@Composable
private fun GameScreen(game: Game, onChange: (Game?) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var confirmNew by rememberSaveable { mutableStateOf(false) }
    val knowledge = remember(game) { Knowledge(game) }

    Column {
        Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(game.cardSet.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton({ confirmNew = true }) { Text("New game") }
        }
        if (knowledge.conflict) {
            Text(
                "These entries contradict each other. Check History and your hand for a mistake.",
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(16.dp),
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
        PrimaryTabRow(tab) {
            listOf("Grid", "Suggest", "History").forEachIndexed { i, title ->
                Tab(tab == i, { tab = i }, text = { Text(title) })
            }
        }
        when (tab) {
            0 -> GridScreen(game, knowledge)
            1 -> SuggestScreen(game) {
                onChange(game.copy(suggestions = game.suggestions + it))
                tab = 0
            }
            2 -> HistoryScreen(game, knowledge) { index ->
                onChange(game.copy(suggestions = game.suggestions.filterIndexed { i, _ -> i != index }))
            }
        }
    }
    if (confirmNew) {
        Confirm("Start a new game?", "This erases the current game.", "New game", { confirmNew = false }) { onChange(null) }
    }
}

@Composable
private fun GridScreen(game: Game, knowledge: Knowledge) {
    Column {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Spacer(Modifier.weight(2.2f))
            game.players.forEach {
                Text(
                    it, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        HorizontalDivider()
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
            game.cardSet.categories.forEach { (title, cards) ->
                item(key = title) { Heading(title) }
                items(cards, key = { it }) { card ->
                    val solved = card in knowledge.solution
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (solved) "★ $card" else card,
                            Modifier.weight(2.2f).semantics { if (solved) contentDescription = "$card, solution" },
                            fontWeight = if (solved) FontWeight.Bold else null,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        game.players.forEachIndexed { i, name ->
                            Cell(name, card, knowledge.holds(i, card), knowledge.confidence(i, card), Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        HorizontalDivider()
        Text(
            "✓ holds it   ✗ doesn't   ★ solution   dashed % = may have shown it",
            Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** Certain facts are solid; uncertain shares are dashed and a different color. */
@Composable
private fun Cell(player: String, card: String, holds: Boolean?, confidence: Double?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    // Fixed amber: a monochrome system theme would make every theme color look alike.
    val uncertain = if (isSystemInDarkTheme()) Color(0xFFFFB74D) else Color(0xFF8A5000)
    val (text, description) = when {
        holds == true -> "✓" to "certain, holds it"
        holds == false -> "✗" to "certain, does not hold it"
        confidence != null -> percent(confidence) to "uncertain, ${percent(confidence)}"
        else -> "·" to "unknown"
    }
    val look = when {
        holds == true -> Modifier.background(colors.primary, shape)
        holds == null && confidence != null -> Modifier.drawBehind {
            val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
            drawRoundRect(uncertain, cornerRadius = CornerRadius(6.dp.toPx()), style = Stroke(1.5.dp.toPx(), pathEffect = dash))
        }
        else -> Modifier
    }
    Box(
        modifier.height(32.dp).padding(2.dp).then(look)
            .clearAndSetSemantics { contentDescription = "$player, $card: $description" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = when {
                holds == true -> colors.onPrimary
                holds == null && confidence != null -> uncertain
                else -> colors.onSurfaceVariant
            },
            maxLines = 1,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun SuggestScreen(game: Game, onSave: (Suggestion) -> Unit) {
    var suggester by rememberSaveable { mutableStateOf<Int?>(null) }
    var picks by rememberSaveable { mutableStateOf(listOf<String?>(null, null, null)) }
    var answered by rememberSaveable { mutableStateOf(false) }
    var disprover by rememberSaveable { mutableStateOf<Int?>(null) } // null once answered means nobody
    var shown by rememberSaveable { mutableStateOf<String?>(null) }

    val from = suggester
    val cards = picks.filterNotNull()
    val needsShown = from == ME && disprover != null

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Heading("Who suggested?")
        Chips(game.players.indices.toList(), { it == from }, { game.players[it] }) {
            suggester = it
            if (disprover == it) { disprover = null; answered = false }
            shown = null
        }
        game.cardSet.categories.forEachIndexed { i, (title, options) ->
            Heading(title.dropLast(1))
            Chips(options, { it == picks[i] }, { it }) { card ->
                if (shown == picks[i]) shown = null
                picks = picks.toMutableList().also { it[i] = card }
            }
        }
        if (from != null) {
            Heading("Who disproved it?")
            Chips(
                game.players.indices.filter { it != from } + null,
                { answered && it == disprover },
                { if (it == null) "Nobody" else game.players[it] },
            ) {
                disprover = it
                answered = true
                shown = null
            }
        }
        if (from != null && answered) {
            val passed = Suggestion(from, cards, disprover).passers(game.players.size)
            if (passed.isNotEmpty()) Text("Passed: " + passed.joinToString { game.players[it] })
        }
        if (needsShown && cards.isNotEmpty()) {
            Heading("Which card did you see?")
            Chips(cards, { it == shown }, { it }) { shown = it }
        }
        Button(
            onClick = { onSave(Suggestion(from!!, cards, disprover, shown)) },
            enabled = from != null && cards.size == 3 && answered && (!needsShown || shown != null),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Save") }
    }
}

@Composable
private fun HistoryScreen(game: Game, knowledge: Knowledge, onDelete: (Int) -> Unit) {
    var deleting by rememberSaveable { mutableStateOf<Int?>(null) }

    if (game.suggestions.isEmpty()) Text("No suggestions yet.", Modifier.padding(16.dp))
    LazyColumn {
        itemsIndexed(game.suggestions.asReversed()) { reversed, s ->
            val index = game.suggestions.lastIndex - reversed
            ListItem(
                overlineContent = { Text("${index + 1}. ${if (s.suggester == ME) "You" else game.players[s.suggester]} suggested") },
                headlineContent = { Text(s.cards.joinToString()) },
                supportingContent = { Text(outcome(game, knowledge, s)) },
                trailingContent = { TextButton({ deleting = index }) { Text("Delete") } },
            )
            HorizontalDivider()
        }
    }
    deleting?.let { index ->
        Confirm("Delete suggestion ${index + 1}?", "Everything worked out from it is recalculated.", "Delete", { deleting = null }) {
            onDelete(index)
        }
    }
}

private fun outcome(game: Game, knowledge: Knowledge, s: Suggestion): String {
    if (s.disprover == null) return "Nobody disproved it"
    val name = game.players[s.disprover]
    if (s.shown != null) return "Certain: $name showed you ${s.shown}"
    if (s.disprover == ME) return "You disproved it"
    val possible = knowledge.possible(s)
    val held = s.cards.filter { knowledge.holds(s.disprover, it) == true }
    return when {
        possible.isNotEmpty() -> "Uncertain: $name showed " + possible.joinToString(" or ") { "$it (${percent(1.0 / possible.size)})" }
        held.isNotEmpty() -> "$name disproved it. Certain: $name holds ${held.joinToString(" and ")}"
        else -> "$name disproved it, but cannot hold any of these cards"
    }
}

private fun percent(share: Double) = "${(share * 100).roundToInt()}%"

@Composable
private fun Heading(text: String) =
    Text(text, Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)

@Composable
private fun <T> Chips(options: List<T>, selected: (T) -> Boolean, label: (T) -> String, onClick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { FilterChip(selected(it), { onClick(it) }, { Text(label(it)) }) }
    }
}

@Composable
private fun Confirm(title: String, text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(action) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
