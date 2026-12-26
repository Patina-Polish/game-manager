package com.lilott8apps.cluevalidator

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private const val MAX_PLAYERS = 6

private enum class Tab(val title: String, val icon: Int) {
    GRID("Grid", R.drawable.ic_grid),
    SUGGEST("Suggest", R.drawable.ic_suggest),
    HISTORY("History", R.drawable.ic_history),
}

/** Same order as [CardSet.categories]. */
private val CATEGORY_ICONS = listOf(R.drawable.ic_suspects, R.drawable.ic_weapons, R.drawable.ic_rooms)

private val CardSet.icon
    get() = when (this) {
        CardSet.CLASSIC -> R.drawable.ic_classic
        CardSet.WINERY -> R.drawable.ic_winery
    }

@Composable
fun TrackerApp(game: Game?, onChange: (Game?) -> Unit) {
    if (game == null) SetupScreen(onChange) else GameScreen(game, onChange)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupScreen(onStart: (Game) -> Unit) {
    var cardSet by rememberSaveable { mutableStateOf(CardSet.CLASSIC) }
    var others by rememberSaveable { mutableStateOf(listOf("", "")) }
    var hand by rememberSaveable { mutableStateOf(listOf<String>()) }

    val players = listOf("Me") + others.map { it.trim() }
    val namesOk = players.none { it.isEmpty() } && players.distinctBy { it.lowercase() }.size == players.size

    Scaffold(topBar = { TopAppBar({ Text("New game") }) }) { padding ->
        Form(
            action = "Start",
            enabled = namesOk && hand.isNotEmpty(),
            onAction = { onStart(Game(cardSet, players, hand.toSet())) },
            modifier = Modifier.padding(padding).consumeWindowInsets(padding).imePadding(),
            hint = when {
                !namesOk -> "Give every player a different name."
                hand.isEmpty() -> "Select the cards in your hand."
                else -> null
            },
        ) {
            Section("Card set") {
                Chips(CardSet.entries, { it == cardSet }, { it.title }, { it.icon }) {
                    if (it != cardSet) hand = emptyList()
                    cardSet = it
                }
            }
            Section("Other players, in turn order after you") {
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
            }
            Section("Your cards (${hand.size})") {
                cardSet.categories.forEachIndexed { i, (title, cards) ->
                    Heading(title, CATEGORY_ICONS[i], MaterialTheme.typography.labelLarge)
                    Chips(cards, { it in hand }, { it }) { hand = if (it in hand) hand - it else hand + it }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GameScreen(game: Game, onChange: (Game?) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.GRID) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmNew by rememberSaveable { mutableStateOf(false) }
    val knowledge = remember(game) { Knowledge(game) }
    // Keeps a half-entered suggestion while another tab is showing.
    val tabStates = rememberSaveableStateHolder()

    BackHandler(tab != Tab.GRID) { tab = Tab.GRID }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(game.cardSet.title) },
                actions = {
                    Box {
                        IconButton({ menuOpen = true }) { Icon(painterResource(R.drawable.ic_more_vert), "More options") }
                        DropdownMenu(menuOpen, { menuOpen = false }) {
                            DropdownMenuItem({ Text("New game") }, { menuOpen = false; confirmNew = true })
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = tab == it,
                        onClick = { tab = it },
                        icon = { Icon(painterResource(it.icon), null) },
                        label = { Text(it.title) },
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (knowledge.conflict) {
                Text(
                    "These entries contradict each other. Check History and your hand for a mistake.",
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(16.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            tabStates.SaveableStateProvider(tab) {
                when (tab) {
                    Tab.GRID -> GridScreen(game, knowledge)
                    Tab.SUGGEST -> SuggestScreen(game, knowledge) {
                        onChange(game.copy(suggestions = game.suggestions + it))
                        tabStates.removeState(Tab.SUGGEST)
                        tab = Tab.GRID
                    }
                    Tab.HISTORY -> HistoryScreen(game, knowledge) { index ->
                        onChange(game.copy(suggestions = game.suggestions.filterIndexed { i, _ -> i != index }))
                    }
                }
            }
        }
    }
    if (confirmNew) {
        Confirm("Start a new game?", "This erases the current game.", "New game", { confirmNew = false }) { onChange(null) }
    }
}

@Composable
private fun GridScreen(game: Game, knowledge: Knowledge) {
    val colors = MaterialTheme.colorScheme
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
            game.cardSet.categories.forEachIndexed { i, (title, cards) ->
                item(key = title) { Heading(title, CATEGORY_ICONS[i]) }
                items(cards, key = { it }) { card ->
                    val solved = card in knowledge.solution
                    val ruledOut = !solved && knowledge.holder(card) != null
                    val highlight = if (solved) Modifier.background(colors.primaryContainer, RoundedCornerShape(6.dp)) else Modifier
                    Row(highlight, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (solved) "★ $card" else card,
                            Modifier.weight(2.2f).padding(horizontal = 4.dp).semantics {
                                if (solved) contentDescription = "$card, solution"
                                if (ruledOut) contentDescription = "$card, not the solution"
                            },
                            color = when {
                                solved -> colors.onPrimaryContainer
                                ruledOut -> colors.outline
                                else -> colors.onSurface
                            },
                            textDecoration = if (ruledOut) TextDecoration.LineThrough else null,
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
            "✓ holds it   ✗ doesn't   · unknown   dashed % = may have shown it\n★ solution   crossed-out name = not the solution",
            Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** Certain facts are filled; uncertain shares are dashed and a different color. */
@Composable
private fun Cell(player: String, card: String, holds: Boolean?, confidence: Double?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    // Fixed colors: a monochrome system theme would make every theme color look alike.
    val dark = isSystemInDarkTheme()
    val uncertain = if (dark) Color(0xFFFFB74D) else Color(0xFF8A5000)
    val held = if (dark) Color(0xFF81C784) else Color(0xFF2E7D32)
    val (text, description) = when {
        holds == true -> "✓" to "certain, holds it"
        holds == false -> "✗" to "certain, does not hold it"
        confidence != null -> percent(confidence) to "uncertain, ${percent(confidence)}"
        else -> "·" to "unknown"
    }
    val look = when {
        holds == true -> Modifier.background(held, shape)
        holds == false -> Modifier.background(colors.surfaceContainerHighest, shape)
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
                holds == true -> if (dark) Color.Black else Color.White
                holds == false -> colors.onSurfaceVariant
                confidence != null -> uncertain
                else -> colors.outline
            },
            maxLines = 1,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun SuggestScreen(game: Game, knowledge: Knowledge, onSave: (Suggestion) -> Unit) {
    var suggester by rememberSaveable { mutableStateOf<Int?>(null) }
    var picks by rememberSaveable { mutableStateOf(listOf<String?>(null, null, null)) }
    var answered by rememberSaveable { mutableStateOf(false) }
    var disprover by rememberSaveable { mutableStateOf<Int?>(null) } // null once answered means nobody
    var shown by rememberSaveable { mutableStateOf<String?>(null) }

    val from = suggester
    val cards = picks.filterNotNull()
    val needsShown = from == ME && disprover != null

    Form(
        action = "Save",
        enabled = from != null && cards.size == 3 && answered && (!needsShown || shown != null),
        onAction = { onSave(Suggestion(from!!, cards, disprover, shown)) },
        hint = cards.mapNotNull { known(game, knowledge, it) }.takeIf { it.isNotEmpty() }?.joinToString(prefix = "Already known: "),
    ) {
        Section("Who suggested?") {
            Chips(game.players.indices.toList(), { it == from }, { game.players[it] }) {
                suggester = it
                if (disprover == it) { disprover = null; answered = false }
                shown = null
            }
        }
        game.cardSet.categories.forEachIndexed { i, (title, options) ->
            Section(title.dropLast(1), CATEGORY_ICONS[i]) {
                Chips(options, { it == picks[i] }, { labelled(game, knowledge, it) }) { card ->
                    if (shown == picks[i]) shown = null
                    picks = picks.toMutableList().also { it[i] = card }
                }
            }
        }
        if (from != null) {
            Section("Who disproved it?") {
                Chips(
                    game.players.indices.filter { it != from } + null,
                    { answered && it == disprover },
                    { if (it == null) "Nobody" else game.players[it] },
                ) {
                    disprover = it
                    answered = true
                    shown = null
                }
                if (answered) {
                    val passed = Suggestion(from, cards, disprover).passers(game.players.size)
                    if (passed.isNotEmpty()) Text("Passed: " + passed.joinToString { game.players[it] })
                }
            }
        }
        if (needsShown && cards.isNotEmpty()) {
            Section("Which card did you see?") {
                Chips(cards, { it == shown }, { it }) { shown = it }
            }
        }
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
                headlineContent = {
                    Column { s.cards.map { labelled(game, knowledge, it) }.forEach { Text(it, Modifier.speakStar(it)) } }
                },
                supportingContent = { Text(outcome(game, knowledge, s)) },
                trailingContent = {
                    IconButton({ deleting = index }) {
                        Icon(painterResource(R.drawable.ic_delete), "Delete suggestion ${index + 1}")
                    }
                },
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

/** What is certain about a card, as a sentence, or null if it is still open. */
private fun known(game: Game, knowledge: Knowledge, card: String): String? {
    val holder = knowledge.holder(card)
    return when {
        card in knowledge.solution -> "$card is the solution"
        holder == ME -> "$card is yours"
        holder != null -> "${game.players[holder]} has $card"
        else -> null
    }
}

/** The card's name, tagged with what is certain about it. */
private fun labelled(game: Game, knowledge: Knowledge, card: String): String {
    val holder = knowledge.holder(card)
    return when {
        card in knowledge.solution -> "$card ★"
        holder == ME -> "$card · yours"
        holder != null -> "$card · ${game.players[holder]}"
        else -> card
    }
}

/** Screen readers say "solution" instead of naming the star. */
private fun Modifier.speakStar(label: String) =
    if (label.endsWith("★")) semantics { contentDescription = label.replace("★", "solution") } else this

private fun percent(share: Double) = "${(share * 100).roundToInt()}%"

/** Scrolling content with its main button pinned below. */
@Composable
private fun Form(
    action: String,
    enabled: Boolean,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        HorizontalDivider()
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium)
            Button(onAction, Modifier.fillMaxWidth(), enabled) { Text(action) }
        }
    }
}

@Composable
private fun Section(title: String, icon: Int? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
            Heading(title, icon)
            content()
        }
    }
}

@Composable
private fun Heading(text: String, icon: Int? = null, style: TextStyle = MaterialTheme.typography.titleMedium) {
    Row(
        Modifier.padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null)
        Text(text, Modifier.semantics { heading() }, style = style)
    }
}

@Composable
private fun <T> Chips(
    options: List<T>,
    selected: (T) -> Boolean,
    label: (T) -> String,
    icon: ((T) -> Int)? = null,
    onClick: (T) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach {
            FilterChip(
                selected(it), { onClick(it) }, { Text(label(it), Modifier.speakStar(label(it))) },
                leadingIcon = icon?.let { icon -> { Icon(painterResource(icon(it)), null, Modifier.size(FilterChipDefaults.IconSize)) } },
            )
        }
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
