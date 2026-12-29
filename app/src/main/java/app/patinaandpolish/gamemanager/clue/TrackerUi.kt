package app.patinaandpolish.gamemanager.clue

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.patinaandpolish.gamemanager.R
import app.patinaandpolish.gamemanager.ui.*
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
                navigationIcon = { MenuButton() },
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
                if (setup.anyInAGuess) Text("Players who are in a guess or a deduction can't be removed.", style = MaterialTheme.typography.bodySmall)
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
                navigationIcon = { MenuButton() },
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
            knowledge.advice()?.let {
                Text(
                    it,
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(16.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            tabStates.SaveableStateProvider(tab) {
                when (tab) {
                    Tab.GRID -> GridScreen(game, knowledge, ::update)
                    Tab.SUGGEST -> SuggestScreen(knowledge) {
                        update(it)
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
private fun GridScreen(game: Game, knowledge: Knowledge, onChange: (Game) -> Unit) {
    val colors = MaterialTheme.colorScheme
    // A player, or SOLUTION, and the card to explain.
    var asked by rememberSaveable { mutableStateOf<Pair<Int, String>?>(null) }
    asked?.let { (place, card) -> Why(knowledge, place, card, onChange) { asked = null } }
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
                                status.spoken(card)?.let { contentDescription = it }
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
                "○ has it   ✗ doesn't   · unknown   dashed % = chance they have it\n★ column = chance it's the solution\n★ green row = solution   crossed-out name = not the solution\nTap a card to say who has it, or any mark to see why.",
            Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** Empty once the card is settled, since its name then says so. */
@Composable
private fun SolutionChance(card: String, chance: Double?, modifier: Modifier, onClick: () -> Unit) {
    if (chance == null) return Spacer(modifier)
    Text(
        solutionSymbol(chance),
        modifier.clickable(onClick = onClick).clearAndSetSemantics {
            contentDescription = "$card: ${solutionSpoken(chance)}"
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
    val (holds, _, chance) = mark
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    val uncertain = if (isSystemInDarkTheme()) Color(0xFFFFB74D) else Color(0xFF8A5000)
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
                contentDescription = "$player, $card: ${mark.spoken}"
                onClick("Explain") { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            mark.symbol,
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

/** Explains a mark, and lets me settle it myself while it is open. [place]: a player, or [SOLUTION] for the card itself, which I can then give to a player. */
@Composable
private fun Why(knowledge: Knowledge, place: Int, card: String, onChange: (Game) -> Unit, onDismiss: () -> Unit) {
    val game = knowledge.game
    // For the card itself, that is also whoever I said has it, ahead of only having said it isn't the solution.
    val mine = game.deductions.filter { it.card == card && (it.place == place || place == SOLUTION && it.holds) }.maxByOrNull { it.holds }
    val answers = buildList {
        if (place == SOLUTION) game.players.forEachIndexed { i, name -> if (knowledge.canDeduce(i, card)) add(name to Deduction(i, card, true)) }
        if (knowledge.canDeduce(place, card)) {
            add((if (place == SOLUTION) "Is the solution" else "Has it") to Deduction(place, card, true))
            add((if (place == SOLUTION) "Isn't the solution" else "Doesn't have it") to Deduction(place, card, false))
        }
    }
    val explanation = if (place == SOLUTION) knowledge.explainSolution(card) else knowledge.explain(place, card)
    val others = explanation.deductions.filter { it != mine }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(explanation.verdict) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                if (explanation.doubtful) Text("In doubt: it rests on a guess to check.", color = MaterialTheme.colorScheme.error)
                Text(explanation.reason)
                if (explanation.entries.isNotEmpty() || explanation.hand || others.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Based on", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                    if (explanation.hand) Text("Your own cards")
                    others.forEach { Text("Your deduction: ${game.describe(it)}") }
                    explanation.entries.forEach { Text(knowledge.evidence(it)) }
                }
                if (mine != null) OutlinedButton({ onDismiss(); onChange(game.forget(mine)) }) { Text("Remove your deduction") }
                if (answers.isNotEmpty()) {
                    HorizontalDivider()
                    Text(if (place == SOLUTION) "Who has it?" else "Do you know for certain?", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        answers.forEach { (answer, deduction) ->
                            OutlinedButton({ onDismiss(); onChange(game.deduce(deduction)) }) { Text(answer) }
                        }
                    }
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
                Text(found.verdict)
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
                val text = chance?.let { closeness(i, it) }
                Column(Modifier.clearAndSetSemantics { contentDescription = "$name: ${text ?: "working it out"}" }) {
                    Row {
                        Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(text ?: "…")
                    }
                    LinearProgressIndicator({ chance?.toFloat() ?: 0f }, Modifier.fillMaxWidth().padding(top = 4.dp), color = Accent.BLUE.color)
                }
            }
        }
    }
}

/** Enters a new suggestion, or changes the one with this [number]. */
@Composable
private fun SuggestScreen(knowledge: Knowledge, number: Int? = null, onSave: (Game) -> Unit) {
    val game = knowledge.game
    val drafting = remember(knowledge, number) { Drafting(knowledge, number) }
    var entered by rememberSaveable { mutableStateOf(drafting.start) }
    val checked = remember(drafting, entered) { drafting.check(entered) }
    val draft = checked.draft

    Form(
        action = "Save",
        enabled = checked.saved != null,
        onAction = { onSave(checked.saved!!) },
        hint = checked.hint,
        warning = checked.warning,
    ) {
        Section("Who suggested?", accent = Accent.BLUE) {
            Chips(game.players.indices.toList(), { it == draft.suggester }, { game.players[it] }, accent = Accent.BLUE) { entered = draft.suggestedBy(it) }
        }
        game.cardSet.categories.forEachIndexed { i, (title, options) ->
            Section(title.dropLast(1), CATEGORY_ICONS[i], CATEGORY_ACCENTS[i]) {
                CardChips(drafting.known, options, draft.picks[i], CATEGORY_ACCENTS[i]) { entered = draft.pick(i, it) }
            }
        }
        if (number == null && draft.suggester == ME) {
            Recommendations(drafting.known, draft) { cards -> entered = cards.foldIndexed(draft) { i, new, card -> new.pick(i, card) } }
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
        if (checked.showable.isNotEmpty()) {
            Section("Which card did you see?", accent = Accent.PINK) {
                Chips(checked.showable, { it == draft.shown }, { it }, accent = Accent.PINK) { entered = draft.saw(it) }
            }
        }
    }
}

/** The guesses that should tell me most, in the picked room if there is one. */
@Composable
private fun Recommendations(knowledge: Knowledge, draft: Draft, onPick: (List<String>) -> Unit) {
    val advice by produceState<Advice?>(null, knowledge) {
        value = withContext(Dispatchers.Default) { recommend(knowledge) }
    }
    val room = draft.picks.last()
    val best = (advice as? Advice.Guesses)?.best(room).orEmpty()
    Section(if (room == null) "Recommended in any room" else "Recommended in $room", accent = Accent.VIOLET) {
        val note = when (advice) {
            null -> "Working it out…"
            Advice.Contradiction -> "Fix the contradiction first."
            Advice.Solved -> "You know the solution, so make your accusation!"
            is Advice.Guesses -> if (best.isEmpty()) "No guess here should tell you anything new."
            else "% = how much of what's still unknown it should clear up. Tap one to fill it in."
        }
        Text(note, style = MaterialTheme.typography.bodySmall)
        best.forEach { (cards, gain) ->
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
        Column {
            Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Edit #$number", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                TextButton({ editing = null }) { Text("Cancel") }
            }
            SuggestScreen(knowledge, number) {
                onChange(it)
                editing = null
            }
        }
        return
    }

    LazyColumn(state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (game.deductions.isNotEmpty()) item {
            Section("Your deductions", accent = Accent.PINK) {
                game.deductions.forEach { d ->
                    val text = game.describe(d)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text, Modifier.weight(1f))
                        IconButton({ onChange(game.forget(d)) }) { Icon(painterResource(R.drawable.ic_delete), "Remove deduction: $text") }
                    }
                }
            }
        }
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
