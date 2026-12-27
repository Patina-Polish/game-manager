package com.lilott8apps.cluevalidator

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import kotlinx.coroutines.launch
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
    if (game == null) SetupScreen(onSave = onChange) else GameScreen(game, onChange)
}

/** Starts a game, or corrects the setup of [old]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupScreen(old: Game? = null, onCancel: () -> Unit = {}, onSave: (Game) -> Unit) {
    var cardSet by rememberSaveable { mutableStateOf(old?.cardSet ?: CardSet.CLASSIC) }
    // Each name with the player's index in the old game, if they were in it.
    var others by rememberSaveable {
        mutableStateOf(old?.players?.mapIndexed { i, name -> name to i as Int? }?.drop(1) ?: listOf("" to null, "" to null))
    }
    var hand by rememberSaveable { mutableStateOf(old?.hand.orEmpty().toList()) }
    var firstDealt by rememberSaveable { mutableStateOf(old?.firstDealt) }

    val players = listOf("Me") + others.map { it.first.trim() }
    val namesOk = players.none { it.isEmpty() } && players.distinctBy { it.lowercase() }.size == players.size
    val uneven = handSizes(players.size, null).size > 1
    val first = firstDealt.takeIf { uneven }
    val expected = handSizes(players.size, first).map { it[ME] }.distinct().sorted()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (old == null) "New game" else "Edit setup") },
                actions = { if (old != null) TextButton(onCancel) { Text("Cancel") } },
            )
        },
    ) { padding ->
        Form(
            action = if (old == null) "Start" else "Save",
            enabled = namesOk && hand.size in expected,
            onAction = {
                onSave(
                    old?.reseat(players, listOf(ME) + others.map { it.second }, hand.toSet(), first)
                        ?: Game(cardSet, players, hand.toSet(), firstDealt = first),
                )
            },
            modifier = Modifier.padding(padding).consumeWindowInsets(padding).imePadding(),
            hint = when {
                !namesOk -> "Give every player a different name."
                hand.isEmpty() -> "Select the cards in your hand."
                hand.size !in expected -> "You should have ${either(expected.map { "$it" })} cards."
                else -> null
            },
        ) {
            if (old == null) Section("Card set") {
                Chips(CardSet.entries, { it == cardSet }, { it.title }, { it.icon }) {
                    if (it != cardSet) hand = emptyList()
                    cardSet = it
                }
            }
            Section("Other players, in turn order after you") {
                others.forEachIndexed { i, (name, seat) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { new -> others = others.toMutableList().also { it[i] = new to seat } },
                            label = { Text("Player ${i + 2}") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        if (i > 0) {
                            IconButton({
                                others = others.toMutableList().also { it.add(i - 1, it.removeAt(i)) }
                                // others[i] is player i + 1
                                firstDealt = when (firstDealt) { i -> i + 1; i + 1 -> i; else -> firstDealt }
                            }) { Text("↑", Modifier.semantics { contentDescription = "Move player ${i + 2} up" }) }
                        }
                        if (others.size > 1 && (seat == null || old?.mentions(seat) != true)) {
                            TextButton({ others = others.filterIndexed { j, _ -> j != i }; firstDealt = null }) { Text("Remove") }
                        }
                    }
                }
                if (old != null && others.any { (_, seat) -> seat != null && old.mentions(seat) }) {
                    Text("Players who are in a guess can't be removed.", style = MaterialTheme.typography.bodySmall)
                }
                if (players.size < MAX_PLAYERS) TextButton({ others = others + ("" to null) }) { Text("Add player") }
            }
            if (uneven) {
                Section("Who was dealt the first card?") {
                    Chips(players.indices + null, { it == firstDealt }, { if (it == null) "Not sure" else players[it].ifEmpty { "Player ${it + 1}" } }) {
                        firstDealt = it
                    }
                }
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
    var editingSetup by rememberSaveable { mutableStateOf(false) }
    val knowledge = remember(game) { Knowledge(game) }
    // Keeps a half-entered suggestion while another tab is showing.
    val tabStates = rememberSaveableStateHolder()

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun open(new: Tab) {
        tab = new
        snackbar.currentSnackbarData?.dismiss() // it would cover Save
    }

    /** Saves the change and announces what it let us work out. */
    fun update(new: Game) {
        val found = Knowledge(new).deducedSince(knowledge)
        onChange(new)
        snackbar.currentSnackbarData?.dismiss()
        if (found.isNotEmpty()) scope.launch {
            snackbar.showSnackbar("Worked out:\n" + found.joinToString("\n"), withDismissAction = true, duration = SnackbarDuration.Indefinite)
        }
    }

    if (editingSetup) {
        BackHandler { editingSetup = false }
        SetupScreen(game, onCancel = { editingSetup = false }) {
            // Half-entered guesses refer to players by seat, which may have changed.
            Tab.entries.forEach(tabStates::removeState)
            onChange(it)
            editingSetup = false
        }
        return
    }

    BackHandler(tab != Tab.GRID) { open(Tab.GRID) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(game.cardSet.title) },
                actions = {
                    Box {
                        IconButton({ menuOpen = true }) { Icon(painterResource(R.drawable.ic_more_vert), "More options") }
                        DropdownMenu(menuOpen, { menuOpen = false }) {
                            DropdownMenuItem({ Text("Edit setup") }, {
                                menuOpen = false
                                snackbar.currentSnackbarData?.dismiss()
                                editingSetup = true
                            })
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
                        onClick = { open(it) },
                        icon = { Icon(painterResource(it.icon), null) },
                        label = { Text(it.title) },
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            knowledge.contradiction?.let { contradiction ->
                val advice = if (knowledge.suspects.isEmpty()) "No single suggestion explains this. Check several, and your hand (Edit setup in the menu)."
                else "Check ${either(knowledge.suspects.map { "#$it" })} in History."
                Text(
                    "$contradiction\n$advice",
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(16.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            tabStates.SaveableStateProvider(tab) {
                when (tab) {
                    Tab.GRID -> GridScreen(game, knowledge)
                    Tab.SUGGEST -> SuggestScreen(game, knowledge) {
                        update(game + it)
                        tabStates.removeState(Tab.SUGGEST)
                        tab = Tab.GRID
                    }
                    Tab.HISTORY -> HistoryScreen(game, knowledge, ::update)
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
            Text(
                "★", Modifier.weight(1f).semantics { contentDescription = "Chance of being the solution" },
                textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
            )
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
                    val status = knowledge.status(card)
                    val solved = status is CardStatus.Solution && !status.doubtful
                    val ruledOut = status is CardStatus.Held && !status.doubtful
                    val look = if (solved) Modifier.padding(vertical = 1.dp).background(solutionColor(), RoundedCornerShape(6.dp)) else Modifier
                    val onSolution = if (solved) onSolutionColor() else null
                    Row(look, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (status is CardStatus.Solution) "★${status.question} $card" else card,
                            Modifier.weight(2.2f).padding(horizontal = 4.dp).semantics {
                                if (solved) contentDescription = "$card, solution"
                                if (status is CardStatus.Solution && status.doubtful) contentDescription = "$card, in doubt, may be the solution"
                                if (ruledOut) contentDescription = "$card, not the solution"
                            },
                            color = onSolution ?: if (ruledOut) colors.outline else colors.onSurface,
                            textDecoration = if (ruledOut) TextDecoration.LineThrough else null,
                            fontWeight = if (solved) FontWeight.Bold else null,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        SolutionChance(card, knowledge.solutionChance(card), Modifier.weight(1f))
                        game.players.forEachIndexed { i, name ->
                            Cell(name, card, knowledge.holds(i, card), knowledge.chance(i, card), knowledge.isDoubtful(i, card), onSolution, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        HorizontalDivider()
        val anyDoubt = game.cardSet.categories.any { (_, cards) -> cards.any { card -> game.players.indices.any { knowledge.isDoubtful(it, card) } } }
        Text(
            (if (anyDoubt) "? in doubt, rests on a guess to check\n" else "") +
                "○ has it   ✗ doesn't   · unknown   dashed % = chance they have it\n★ column = chance it's the solution\n★ green row = solution   crossed-out name = not the solution",
            Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** Empty once the card is settled, since its name then says so. */
@Composable
private fun SolutionChance(card: String, chance: Double?, modifier: Modifier) {
    if (chance == null) return Spacer(modifier)
    val (text, description) =
        if (chance == 0.0) "✗" to "can't be the solution" else percent(chance).let { it to "$it chance of being the solution" }
    Text(
        text, modifier.clearAndSetSemantics { contentDescription = "$card: $description" },
        textAlign = TextAlign.Center, maxLines = 1, style = MaterialTheme.typography.labelLarge,
    )
}

// Fixed colors: a monochrome system theme would make every theme color look alike.
/** Only ever means "this is the solution". */
@Composable
private fun solutionColor() = if (isSystemInDarkTheme()) Color(0xFF81C784) else Color(0xFF1B5E20)

@Composable
private fun onSolutionColor() = if (isSystemInDarkTheme()) Color.Black else Color.White

/** The holder is circled; chances are dashed and a different color. [onSolution] is the ✗ color in the solution's row, which is already filled. */
@Composable
private fun Cell(player: String, card: String, holds: Boolean?, chance: Double?, doubtful: Boolean, onSolution: Color?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    val uncertain = if (isSystemInDarkTheme()) Color(0xFFFFB74D) else Color(0xFF8A5000)
    val question = if (doubtful) "?" else ""
    val certainty = if (doubtful) "in doubt" else "certain"
    val (text, description) = when {
        holds == true -> question to "$certainty, holds it" // inside the circle
        holds == false -> "✗$question" to "$certainty, does not hold it"
        chance != null -> percent(chance) to "uncertain, ${percent(chance)}"
        else -> "·" to "unknown"
    }
    val look = when {
        holds == true -> Modifier.drawBehind {
            drawCircle(colors.onBackground, 9.dp.toPx(), style = Stroke(3.dp.toPx()))
        }
        holds == false && onSolution == null -> Modifier.background(colors.surfaceContainerHighest, shape)
        holds == null && chance != null -> Modifier.drawBehind {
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
                holds == true -> colors.onBackground
                holds == false -> onSolution ?: colors.onSurfaceVariant
                chance != null -> uncertain
                else -> colors.outline
            },
            maxLines = 1,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** Enters a new suggestion, or changes the one with this [number]; [knowledge] then leaves out the old version. */
@Composable
private fun SuggestScreen(game: Game, knowledge: Knowledge, number: Int? = null, onSave: (Suggestion) -> Unit) {
    var draft by rememberSaveable { mutableStateOf(if (number == null) Draft() else Draft(game.suggestions[number - 1])) }
    val suggestion = draft.suggestion(game.hand)
    val showable = draft.showable(game.hand)

    // Only a warning: the mistake may be in an earlier entry. The banner covers entries that already clash.
    val clash = remember(game, knowledge, suggestion) {
        if (suggestion == null || knowledge.conflict) null
        else Knowledge(if (number == null) game + suggestion else game.with(number, suggestion)).contradiction
            ?.replace(Regex("#${number ?: (game.suggestions.size + 1)}\\b"), "this guess")
    }

    Form(
        action = "Save",
        enabled = suggestion != null,
        onAction = { onSave(suggestion!!) },
        hint = draft.cards.filter { !knowledge.status(it).doubtful }.mapNotNull { fact(game, knowledge, it) }
            .takeIf { it.isNotEmpty() }?.joinToString(prefix = "Already known: "),
        warning = when {
            clash != null -> "This doesn't fit: $clash"
            draft.sawOne && draft.cards.size == 3 && showable.isEmpty() -> "You hold all three cards, so nobody could disprove it."
            else -> null
        },
    ) {
        Section("Who suggested?") {
            Chips(game.players.indices.toList(), { it == draft.suggester }, { game.players[it] }) { draft = draft.suggestedBy(it) }
        }
        game.cardSet.categories.forEachIndexed { i, (title, options) ->
            Section(title.dropLast(1), CATEGORY_ICONS[i]) {
                CardChips(game, knowledge, options, draft.picks[i]) { draft = draft.pick(i, it) }
            }
        }
        draft.suggester?.let { from ->
            Section("Who disproved it?") {
                Chips(
                    game.players.indices.filter { it != from } + null,
                    { draft.answered && it == draft.disprover },
                    { if (it == null) "Nobody" else game.players[it] },
                ) { draft = draft.disprovedBy(it) }
                if (draft.answered) {
                    val passed = Suggestion(from, draft.cards, draft.disprover).passers(game.players.size)
                    if (passed.isNotEmpty()) Text("Passed: " + passed.joinToString { game.players[it] })
                }
            }
        }
        if (showable.isNotEmpty()) {
            Section("Which card did you see?") {
                Chips(showable, { it == draft.shown }, { it }) { draft = draft.saw(it) }
            }
        }
    }
}

@Composable
private fun HistoryScreen(game: Game, knowledge: Knowledge, onChange: (Game) -> Unit) {
    var deleting by rememberSaveable { mutableStateOf<Int?>(null) }
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    val listState = rememberLazyListState()

    editing?.let { number ->
        BackHandler { editing = null }
        // Leaves out the old version, so its own claims don't show up as already known.
        val others = remember(game, number) { Knowledge(game.without(number)) }
        Column {
            Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Edit #$number", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                TextButton({ editing = null }) { Text("Cancel") }
            }
            SuggestScreen(game, others, number) { new ->
                onChange(game.with(number, new))
                editing = null
            }
        }
        return
    }

    LazyColumn(state = listState) {
        item {
            Text(
                if (game.suggestions.isEmpty()) "No suggestions yet." else "Tap a suggestion to change it.",
                Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
            )
        }
        items(knowledge.entries.asReversed()) { entry ->
            val (number, s, _, suspect) = entry
            ListItem(
                modifier = Modifier.clickable(onClickLabel = "Edit") { editing = number },
                colors = if (suspect) {
                    val text = MaterialTheme.colorScheme.onErrorContainer
                    ListItemDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        headlineColor = text, overlineColor = text, supportingColor = text, trailingIconColor = text,
                    )
                } else ListItemDefaults.colors(),
                overlineContent = { Text("${if (suspect) "Check this: " else ""}#$number ${if (s.suggester == ME) "You" else game.players[s.suggester]} suggested") },
                headlineContent = {
                    Column { s.cards.forEach { Text(labelled(game, knowledge, it), Modifier.speakFact(game, knowledge, it)) } }
                },
                supportingContent = { Text(describe(game, entry)) },
                trailingContent = {
                    IconButton({ deleting = number }) {
                        Icon(painterResource(R.drawable.ic_delete), "Delete suggestion $number")
                    }
                },
            )
            HorizontalDivider()
        }
    }
    deleting?.let { number ->
        Confirm("Delete suggestion #$number?", "Everything worked out from it is recalculated.", "Delete", { deleting = null }) {
            onChange(game.without(number))
        }
    }
}

private fun describe(game: Game, entry: Entry): String {
    val name = entry.suggestion.disprover?.let { game.players[it] }
    fun certainty(doubtful: Boolean) = if (doubtful) "In doubt" else "Certain"
    return when (val outcome = entry.outcome) {
        Outcome.Undisproved -> "Nobody disproved it"
        Outcome.Mine -> "You disproved it"
        is Outcome.Shown -> "${certainty(outcome.doubtful)}: $name showed you ${outcome.card}"
        is Outcome.Maybe -> "Uncertain: $name showed ${either(outcome.cards)}"
        is Outcome.Holds -> listOf(false to outcome.certain, true to outcome.doubtful).filter { it.second.isNotEmpty() }
            .joinToString(". ", "$name disproved it. ") { (doubtful, cards) -> "${certainty(doubtful)}: $name holds ${cards.joinToString(" and ")}" }
        Outcome.Impossible -> "$name disproved it, but cannot hold any of these cards"
    }
}

private val CardStatus.question get() = if (doubtful) "?" else ""

/** What follows about a card, as a sentence, or null if it is still open. */
private fun fact(game: Game, knowledge: Knowledge, card: String): String? = when (val status = knowledge.status(card)) {
    is CardStatus.Solution -> "$card is the solution"
    is CardStatus.Held -> if (status.by == ME) "$card is yours" else "${game.players[status.by]} has $card"
    CardStatus.Open -> null
}

/** The card's name, tagged with what follows about it. */
private fun labelled(game: Game, knowledge: Knowledge, card: String): String = when (val status = knowledge.status(card)) {
    is CardStatus.Solution -> "$card ★${status.question}"
    is CardStatus.Held -> "$card · ${if (status.by == ME) "yours" else game.players[status.by]}${status.question}"
    CardStatus.Open -> card
}

/** Screen readers get the whole sentence instead of the marks. */
private fun Modifier.speakFact(game: Game, knowledge: Knowledge, card: String): Modifier {
    val fact = fact(game, knowledge, card) ?: return this
    return semantics { contentDescription = if (knowledge.status(card).doubtful) "In doubt: $fact" else fact }
}

/** Never 0% or 100%, which would look certain. */
private fun percent(chance: Double) = "${(chance * 100).roundToInt().coerceIn(1, 99)}%"

/** Scrolling content with its main button pinned below. */
@Composable
private fun Form(
    action: String,
    enabled: Boolean,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    warning: String? = null,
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
            if (warning != null) Text(warning, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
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

/** Known cards are yellow with a badge for the holder; the solution is green. Cards in doubt get a "?" and no color. */
@Composable
private fun CardChips(game: Game, knowledge: Knowledge, cards: List<String>, picked: String?, onClick: (String) -> Unit) {
    val badges = remember(game.players) { badges(game.players) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        cards.forEach { card ->
            val status = knowledge.status(card)
            val solved = status is CardStatus.Solution
            val certain = status != CardStatus.Open && !status.doubtful
            val fill = if (solved) solutionColor() else Color(0xFFFFDF6B)
            val text = if (solved) onSolutionColor() else Color.Black
            FilterChip(
                selected = card == picked,
                onClick = { onClick(card) },
                label = {
                    Text(
                        if (solved) "$card ★${status.question}" else card,
                        Modifier.speakFact(game, knowledge, card),
                        fontWeight = if (certain) FontWeight.Bold else null,
                    )
                },
                trailingIcon = (status as? CardStatus.Held)?.let {
                    {
                        Text(
                            badges[it.by] + it.question,
                            Modifier.background(LocalContentColor.current.copy(alpha = 0.12f), CircleShape)
                                .defaultMinSize(minWidth = 20.dp).padding(horizontal = 5.dp, vertical = 2.dp).clearAndSetSemantics {},
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                },
                colors = if (!certain) chipColors() else FilterChipDefaults.filterChipColors(
                    containerColor = fill, labelColor = text, iconColor = text,
                    selectedContainerColor = if (solved) fill else Color(0xFFFFC107), selectedLabelColor = text, selectedTrailingIconColor = text,
                ),
                border = chipBorder(card == picked),
            )
        }
    }
}

/** Selected chips are solid: the default tint vanishes in a monochrome system theme. */
@Composable
private fun chipColors() = MaterialTheme.colorScheme.run {
    FilterChipDefaults.filterChipColors(
        selectedContainerColor = inverseSurface, selectedLabelColor = inverseOnSurface, selectedLeadingIconColor = inverseOnSurface,
    )
}

/** Known cards keep their color when picked, so the outline is what marks them. */
@Composable
private fun chipBorder(selected: Boolean) = FilterChipDefaults.filterChipBorder(
    enabled = true, selected = selected,
    selectedBorderColor = MaterialTheme.colorScheme.onSurface, selectedBorderWidth = 3.dp,
)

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
                selected(it), { onClick(it) }, { Text(label(it)) },
                leadingIcon = icon?.let { icon -> { Icon(painterResource(icon(it)), null, Modifier.size(FilterChipDefaults.IconSize)) } },
                colors = chipColors(),
                border = chipBorder(selected(it)),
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
