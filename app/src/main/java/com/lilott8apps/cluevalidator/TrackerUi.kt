package com.lilott8apps.cluevalidator

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class Tab(val title: String, val icon: Int) {
    GRID("Grid", R.drawable.ic_grid),
    SUGGEST("Suggest", R.drawable.ic_suggest),
    ACCUSE("Accuse", R.drawable.ic_accuse),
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

/** Sets the parts of a screen apart. None looks like the green, yellow, amber or red that mean something elsewhere. */
private enum class Accent(private val light: Color, private val dark: Color) {
    VIOLET(Color(0xFF6A3FA0), Color(0xFFCDB4F2)),
    BLUE(Color(0xFF1F5FA8), Color(0xFF9CC4F5)),
    CYAN(Color(0xFF006876), Color(0xFF86D5E3)),
    PINK(Color(0xFFA03468), Color(0xFFF3AFCB));

    val color @Composable get() = if (isSystemInDarkTheme()) dark else light
    val onColor @Composable get() = if (isSystemInDarkTheme()) Color.Black else Color.White

    /** A soft background for a card. */
    val tint @Composable get() = color.copy(alpha = 0.1f).compositeOver(MaterialTheme.colorScheme.surfaceContainerHighest)
}

/** Same order as [CardSet.categories]. */
private val CATEGORY_ACCENTS = listOf(Accent.PINK, Accent.VIOLET, Accent.CYAN)

/** Starts a game, or corrects the setup of [old]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupScreen(old: Game? = null, onCancel: () -> Unit = {}, onSave: (Game) -> Unit) {
    var setup by rememberSaveable { mutableStateOf(if (old == null) Setup() else Setup(old)) }
    val game = setup.game()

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
            enabled = game != null,
            onAction = { onSave(game!!) },
            modifier = Modifier.padding(padding).consumeWindowInsets(padding).imePadding(),
            hint = setup.problem,
        ) {
            if (old == null) Section("Card set", accent = Accent.VIOLET) {
                Chips(CardSet.entries, { it == setup.cardSet }, { it.title }, { it.icon }, Accent.VIOLET) { setup = setup.using(it) }
            }
            Section("Other players, in turn order after you", accent = Accent.BLUE) {
                Text("Drag the handles to change the order.", style = MaterialTheme.typography.bodySmall)
                SeatRows(setup, current = { setup }) { setup = it }
                if (setup.anyInAGuess) Text("Players who are in a guess can't be removed.", style = MaterialTheme.typography.bodySmall)
                if (setup.canAdd) TextButton({ setup = setup.added() }) { Text("Add player") }
            }
            Section("Cards per player", accent = Accent.CYAN) {
                if (setup.uneven) {
                    Row(
                        Modifier.fillMaxWidth().toggleable(setup.knowsFirst, role = Role.Checkbox) { setup = setup.knowingFirst(it) }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(setup.knowsFirst, null)
                        Text("Use who was dealt first")
                    }
                    if (setup.knowsFirst) {
                        Chips(setup.seats.indices.toList(), { it == setup.first }, { setup.labels[it] }, accent = Accent.CYAN) {
                            setup = setup.dealtFirst(it)
                        }
                    }
                }
                setup.seats.forEachIndexed { i, seat ->
                    CardCount(setup.labels[i], setup.possible[i], enabled = !setup.byFirst) { setup = setup.counted(seat.key, it) }
                }
            }
            Section("Your cards (${setup.hand.size})", accent = Accent.PINK) {
                setup.cardSet.categories.forEachIndexed { i, (title, cards) ->
                    Heading(title, CATEGORY_ICONS[i], MaterialTheme.typography.labelLarge, CATEGORY_ACCENTS[i])
                    Chips(cards, { it in setup.hand }, { it }, accent = CATEGORY_ACCENTS[i]) { setup = setup.toggled(it) }
                }
            }
        }
    }
}

/** Name fields for everyone but me, dragged by their handles. [current]: the latest setup, which a drag outlives. */
@Composable
private fun SeatRows(setup: Setup, current: () -> Setup, onChange: (Setup) -> Unit) {
    var dragged by remember { mutableStateOf<Int?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    var step by remember { mutableIntStateOf(0) } // from one row to the next
    val gap = 8.dp
    val density = LocalDensity.current

    /** Whether there was anywhere to move. */
    fun move(key: Int, by: Int): Boolean {
        val new = current().moved(key, by)
        return (new != current()).also { if (it) onChange(new) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        setup.seats.drop(1).forEachIndexed { i, seat ->
            key(seat.key) {
                val isDragged = dragged == seat.key
                Row(
                    Modifier.zIndex(if (isDragged) 1f else 0f).graphicsLayer { translationY = if (isDragged) offset else 0f }
                        .background(if (isDragged) MaterialTheme.colorScheme.surfaceContainerLow else Color.Transparent, RoundedCornerShape(8.dp)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(48.dp)
                            .pointerInput(seat.key) {
                                detectVerticalDragGestures(
                                    onDragStart = { dragged = seat.key; offset = 0f },
                                    onDragEnd = { dragged = null },
                                    onDragCancel = { dragged = null },
                                ) { change, dy ->
                                    change.consume()
                                    offset += dy
                                    while (step > 0 && offset > step / 2 && move(seat.key, 1)) offset -= step
                                    while (step > 0 && offset < -step / 2 && move(seat.key, -1)) offset += step
                                }
                            }
                            .semantics {
                                contentDescription = "Reorder player ${i + 2}"
                                customActions = listOf(
                                    CustomAccessibilityAction("Move up") { move(seat.key, -1) },
                                    CustomAccessibilityAction("Move down") { move(seat.key, 1) },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) { Icon(painterResource(R.drawable.ic_drag_handle), null) }
                    OutlinedTextField(
                        value = seat.name,
                        onValueChange = { onChange(current().named(seat.key, it)) },
                        label = { Text("Player ${i + 2}") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).onSizeChanged { step = it.height + with(density) { gap.roundToPx() } },
                    )
                    if (setup.canRemove(seat)) TextButton({ onChange(setup.removed(seat)) }) { Text("Remove") }
                }
            }
        }
    }
}

/** [possible] has one count, unless it isn't known. */
@Composable
private fun CardCount(name: String, possible: List<Int>, enabled: Boolean, onChange: (Int) -> Unit) {
    val count = possible.first()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconButton({ onChange(count - 1) }, enabled = enabled && count > 1) {
            Text("−", Modifier.semantics { contentDescription = "Fewer cards for $name" }, style = MaterialTheme.typography.titleLarge)
        }
        Text(
            either(possible.map { "$it" }),
            Modifier.widthIn(min = 32.dp).semantics { contentDescription = "$name has ${either(possible.map { "$it" })} cards" },
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
            textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium,
        )
        IconButton({ onChange(count + 1) }, enabled = enabled && count < MAX_CARDS) {
            Text("+", Modifier.semantics { contentDescription = "More cards for $name" }, style = MaterialTheme.typography.titleLarge)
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
                    Tab.ACCUSE -> AccuseScreen(game, knowledge)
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
    // A player, or SOLUTION, and the card to explain.
    var asked by rememberSaveable { mutableStateOf<Pair<Int, String>?>(null) }
    asked?.let { (place, card) -> Why(knowledge, place, card) { asked = null } }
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
                item(key = title) {
                    Box(Modifier.padding(top = if (i == 0) 0.dp else 16.dp)) { Heading(title, CATEGORY_ICONS[i], accent = CATEGORY_ACCENTS[i]) }
                }
                items(cards, key = { it }) { card ->
                    val status = knowledge.status(card)
                    val solved = status is CardStatus.Solution && !status.doubtful
                    val ruledOut = status is CardStatus.Held && !status.doubtful
                    val look = if (solved) Modifier.padding(vertical = 1.dp).background(solutionColor(), RoundedCornerShape(6.dp)) else Modifier
                    val onSolution = if (solved) onSolutionColor() else null
                    Row(look, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (status is CardStatus.Solution) "★${status.question} $card" else card,
                            Modifier.weight(2.2f).clickable(onClickLabel = "Explain") { asked = SOLUTION to card }.padding(horizontal = 4.dp).semantics {
                                if (solved) contentDescription = "$card, solution"
                                if (status is CardStatus.Solution && status.doubtful) contentDescription = "$card, in doubt, may be the solution"
                                if (ruledOut) contentDescription = "$card, not the solution"
                            },
                            color = onSolution ?: if (ruledOut) colors.outline else colors.onSurface,
                            textDecoration = if (ruledOut) TextDecoration.LineThrough else null,
                            fontWeight = if (solved) FontWeight.Bold else null,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        SolutionChance(card, (status as? CardStatus.Open)?.chance, Modifier.weight(1f)) { asked = SOLUTION to card }
                        game.players.forEachIndexed { i, name ->
                            Cell(name, card, knowledge.mark(i, card), onSolution, Modifier.weight(1f)) { asked = i to card }
                        }
                    }
                }
            }
        }
        HorizontalDivider()
        val anyDoubt = game.cardSet.categories.any { (_, cards) -> cards.any { card -> game.players.indices.any { knowledge.mark(it, card).doubtful } } }
        Text(
            (if (anyDoubt) "? in doubt, rests on a guess to check\n" else "") +
                "○ has it   ✗ doesn't   · unknown   dashed % = chance they have it\n★ column = chance it's the solution\n★ green row = solution   crossed-out name = not the solution\nTap any mark or card to see why.",
            Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** Empty once the card is settled, since its name then says so. */
@Composable
private fun SolutionChance(card: String, chance: Double?, modifier: Modifier, onClick: () -> Unit) {
    if (chance == null) return Spacer(modifier)
    val (text, description) =
        if (chance == 0.0) "✗" to "can't be the solution" else share(chance).let { it to "$it chance of being the solution" }
    Text(
        text,
        modifier.clickable(onClick = onClick).clearAndSetSemantics {
            contentDescription = "$card: $description"
            onClick("Explain") { onClick(); true }
        },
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
private fun Cell(player: String, card: String, mark: Mark, onSolution: Color?, modifier: Modifier, onClick: () -> Unit) {
    val (holds, doubtful, chance) = mark
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    val uncertain = if (isSystemInDarkTheme()) Color(0xFFFFB74D) else Color(0xFF8A5000)
    val question = if (doubtful) "?" else ""
    val certainty = if (doubtful) "in doubt" else "certain"
    val (text, description) = when {
        holds == true -> question to "$certainty, holds it" // inside the circle
        holds == false -> "✗$question" to "$certainty, does not hold it"
        chance != null -> share(chance) to "uncertain, ${share(chance)}"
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
        modifier.height(32.dp).clickable(onClick = onClick).padding(2.dp).then(look)
            .clearAndSetSemantics {
                contentDescription = "$player, $card: $description"
                onClick("Explain") { onClick(); true }
            },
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

/** Explains a mark. [place]: a player, or [SOLUTION] for the card itself. */
@Composable
private fun Why(knowledge: Knowledge, place: Int, card: String, onDismiss: () -> Unit) {
    val explanation = if (place == SOLUTION) knowledge.explainSolution(card) else knowledge.explain(place, card)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(explanation.verdict) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                if (explanation.doubtful) Text("In doubt: it rests on a guess to check.", color = MaterialTheme.colorScheme.error)
                Text(explanation.reason)
                if (explanation.entries.isNotEmpty() || explanation.hand) {
                    HorizontalDivider()
                    Text("Based on", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                    if (explanation.hand) Text("Your own cards")
                    explanation.entries.forEach { Text(knowledge.evidence(it)) }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close") } },
    )
}

/** What I could accuse now, and how close the others may be. */
@Composable
private fun AccuseScreen(game: Game, knowledge: Knowledge) {
    if (knowledge.conflict) {
        Text("Fix the contradiction first.", Modifier.padding(16.dp))
        return
    }
    val best by produceState<Accusation?>(null, game) {
        value = withContext(Dispatchers.Default) { bestAccusation(knowledge) }
    }
    // Filled in one player at a time, since each takes a while.
    val others by produceState(mapOf<Int, Double>(), game) {
        value = emptyMap()
        for (player in game.players.indices - ME) {
            withContext(Dispatchers.Default) { opponentChance(knowledge, player) }?.let { value = value + (player to it) }
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Section("Best accusation", accent = Accent.VIOLET) {
            val found = best
            if (found == null) Text("Working it out…")
            else {
                found.cards.forEachIndexed { i, card ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(CATEGORY_ICONS[i]), null, tint = CATEGORY_ACCENTS[i].color)
                        Text(card, style = MaterialTheme.typography.titleMedium)
                    }
                }
                Text(if (found.chance == 1.0) "Certain. Make your accusation!" else "${odds(found.chance)} likely to be right")
            }
        }
        Section("How close is everyone?", accent = Accent.BLUE) {
            Text(
                "The chance each player would be right if they accused now. For the others it's a rough estimate that assumes " +
                    "they noticed everything, so they probably know less.",
                style = MaterialTheme.typography.bodySmall,
            )
            game.players.forEachIndexed { i, name ->
                val chance = if (i == ME) best?.chance else others[i]
                val text = when {
                    chance == null -> "…"
                    i == ME && chance == 1.0 -> "Certain"
                    i == ME -> odds(chance)
                    else -> "About ${odds(chance).lowercase()}"
                }
                Column(Modifier.clearAndSetSemantics { contentDescription = "$name: ${if (chance == null) "working it out" else text}" }) {
                    Row {
                        Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(text)
                    }
                    LinearProgressIndicator({ chance?.toFloat() ?: 0f }, Modifier.fillMaxWidth().padding(top = 4.dp), color = Accent.BLUE.color)
                }
            }
        }
    }
}

/** Enters a new suggestion, or changes the one with this [number]; [knowledge] then leaves out the old version. */
@Composable
private fun SuggestScreen(game: Game, knowledge: Knowledge, number: Int? = null, onSave: (Suggestion) -> Unit) {
    var entered by rememberSaveable { mutableStateOf(if (number == null) Draft() else Draft(game.suggestions[number - 1])) }
    // Until something is entered, whose turn it is follows any change to the history.
    val draft = if (entered.suggester == null) entered.suggestedBy(game.nextSuggester) else entered
    val suggestion = draft.suggestion(game.hand)
    val showable = draft.showable(game.hand)

    // Only a warning: the mistake may be in an earlier entry. The banner covers entries that already clash.
    val clash = remember(game, knowledge, suggestion) {
        if (suggestion == null || knowledge.conflict) null
        else if (number == null) Knowledge(game + suggestion, unsaved = game.suggestions.size + 1).contradiction
        else Knowledge(game.with(number, suggestion), unsaved = number).contradiction
    }

    Form(
        action = "Save",
        enabled = suggestion != null,
        onAction = { onSave(suggestion!!) },
        hint = draft.cards.filter { !knowledge.status(it).doubtful }.mapNotNull(knowledge::fact)
            .takeIf { it.isNotEmpty() }?.joinToString(prefix = "Already known: "),
        warning = when {
            clash != null -> "This doesn't fit: $clash"
            draft.sawOne && draft.cards.size == 3 && showable.isEmpty() -> "You hold all three cards, so nobody could disprove it."
            else -> null
        },
    ) {
        Section("Who suggested?", accent = Accent.BLUE) {
            Chips(game.players.indices.toList(), { it == draft.suggester }, { game.players[it] }, accent = Accent.BLUE) { entered = draft.suggestedBy(it) }
        }
        game.cardSet.categories.forEachIndexed { i, (title, options) ->
            Section(title.dropLast(1), CATEGORY_ICONS[i], CATEGORY_ACCENTS[i]) {
                CardChips(knowledge, options, draft.picks[i], CATEGORY_ACCENTS[i]) { entered = draft.pick(i, it) }
            }
        }
        if (number == null && draft.suggester == ME) {
            Recommendations(knowledge, draft) { cards -> entered = cards.foldIndexed(draft) { i, new, card -> new.pick(i, card) } }
        }
        draft.suggester?.let { from ->
            Section("Who disproved it?", accent = Accent.BLUE) {
                Chips(
                    game.players.indices.filter { it != from } + null,
                    { draft.answered && it == draft.disprover },
                    { if (it == null) "Nobody" else game.players[it] },
                    accent = Accent.BLUE,
                ) { entered = draft.disprovedBy(it) }
                if (draft.answered) {
                    game.passed(Suggestion(from, draft.cards, draft.disprover))?.let { Text(it) }
                }
            }
        }
        if (showable.isNotEmpty()) {
            Section("Which card did you see?", accent = Accent.PINK) {
                Chips(showable, { it == draft.shown }, { it }, accent = Accent.PINK) { entered = draft.saw(it) }
            }
        }
    }
}

private const val RECOMMENDED = 3

/** The guesses that should tell me most, in the picked room if there is one. */
@Composable
private fun Recommendations(knowledge: Knowledge, draft: Draft, onPick: (List<String>) -> Unit) {
    val all by produceState<List<Recommendation>?>(null, knowledge) {
        value = withContext(Dispatchers.Default) { recommend(knowledge) }
    }
    val room = draft.picks.last()
    val best = all?.filter { (room == null || it.cards.last() == room) && it.gain >= 0.005 }?.take(RECOMMENDED)
    Section(if (room == null) "Recommended in any room" else "Recommended in $room", accent = Accent.VIOLET) {
        val note = when {
            knowledge.conflict -> "Fix the contradiction first."
            best == null -> "Working it out…"
            all!!.isEmpty() -> "You know the solution, so make your accusation!"
            best.isEmpty() -> "No guess here should tell you anything new."
            else -> "% = how much of what's still unknown it should clear up. Tap one to fill it in."
        }
        Text(note, style = MaterialTheme.typography.bodySmall)
        if (!knowledge.conflict) best?.forEach { (cards, gain) ->
            val selected = draft.picks == cards
            val colors = MaterialTheme.colorScheme
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .border(if (selected) 3.dp else 1.dp, if (selected) colors.onSurface else colors.outlineVariant, RoundedCornerShape(8.dp))
                    .selectable(selected, role = Role.RadioButton) { onPick(cards) }.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text((if (room == null) cards else cards.dropLast(1)).joinToString(" · "), Modifier.weight(1f))
                Text("${(gain * 100).roundToInt()}%", style = MaterialTheme.typography.titleMedium)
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

    LazyColumn(state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(
                if (game.suggestions.isEmpty()) "No suggestions yet." else "Tap a suggestion to change it.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        items(knowledge.entries.asReversed()) { entry ->
            val (number, s, _, suspect) = entry
            val accent = if (s.suggester == ME) Accent.VIOLET else Accent.BLUE // my own guesses stand out
            val colors = MaterialTheme.colorScheme
            val text = if (suspect) colors.onErrorContainer else colors.onSurface
            Card(colors = CardDefaults.cardColors(if (suspect) colors.errorContainer else accent.tint, text)) {
                ListItem(
                    modifier = Modifier.clickable(onClickLabel = "Edit") { editing = number },
                    colors = ListItemDefaults.colors(
                        containerColor = Color.Transparent, headlineColor = text, supportingColor = text, trailingIconColor = text,
                        overlineColor = if (suspect) text else accent.color,
                    ),
                    overlineContent = { Text("${if (suspect) "Check this: " else ""}${game.title(entry)}") },
                    headlineContent = {
                        Column { s.cards.forEach { Text(knowledge.labelled(it), Modifier.speakFact(knowledge, it)) } }
                    },
                    supportingContent = { Text(game.describe(entry)) },
                    trailingContent = {
                        IconButton({ deleting = number }) {
                            Icon(painterResource(R.drawable.ic_delete), "Delete suggestion $number")
                        }
                    },
                )
            }
        }
    }
    deleting?.let { number ->
        Confirm("Delete suggestion #$number?", "Everything worked out from it is recalculated.", "Delete", { deleting = null }) {
            onChange(game.without(number))
        }
    }
}

/** Screen readers get the whole sentence instead of the marks. */
private fun Modifier.speakFact(knowledge: Knowledge, card: String): Modifier {
    val fact = knowledge.spokenFact(card) ?: return this
    return semantics { contentDescription = fact }
}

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
private fun Section(title: String, icon: Int? = null, accent: Accent? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        Modifier.fillMaxWidth(),
        colors = if (accent == null) CardDefaults.cardColors() else CardDefaults.cardColors(accent.tint, colors.onSurface),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
            Heading(title, icon, accent = accent)
            content()
        }
    }
}

@Composable
private fun Heading(text: String, icon: Int? = null, style: TextStyle = MaterialTheme.typography.titleMedium, accent: Accent? = null) {
    val color = accent?.color ?: LocalContentColor.current
    Row(
        Modifier.padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, tint = color)
        Text(text, Modifier.semantics { heading() }, color = color, style = style)
    }
}

/** Known cards are yellow with a badge for the holder; the solution is green. Cards in doubt get a "?" and no color. */
@Composable
private fun CardChips(knowledge: Knowledge, cards: List<String>, picked: String?, accent: Accent, onClick: (String) -> Unit) {
    val players = knowledge.game.players
    val badges = remember(players) { badges(players) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        cards.forEach { card ->
            val status = knowledge.status(card)
            val solved = status is CardStatus.Solution
            val certain = status !is CardStatus.Open && !status.doubtful
            val fill = if (solved) solutionColor() else Color(0xFFFFDF6B)
            val text = if (solved) onSolutionColor() else Color.Black
            FilterChip(
                selected = card == picked,
                onClick = { onClick(card) },
                label = {
                    Text(
                        if (solved) "$card ★${status.question}" else card,
                        Modifier.speakFact(knowledge, card),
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
                colors = if (!certain) chipColors(accent) else FilterChipDefaults.filterChipColors(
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
private fun chipColors(accent: Accent? = null): SelectableChipColors {
    val text = accent?.onColor ?: MaterialTheme.colorScheme.inverseOnSurface
    return FilterChipDefaults.filterChipColors(
        selectedContainerColor = accent?.color ?: MaterialTheme.colorScheme.inverseSurface, selectedLabelColor = text, selectedLeadingIconColor = text,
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
    accent: Accent? = null,
    onClick: (T) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach {
            FilterChip(
                selected(it), { onClick(it) }, { Text(label(it)) },
                leadingIcon = icon?.let { icon -> { Icon(painterResource(icon(it)), null, Modifier.size(FilterChipDefaults.IconSize)) } },
                colors = chipColors(accent),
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
