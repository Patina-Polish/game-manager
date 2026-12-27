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
import java.io.Serializable
import kotlin.math.roundToInt

private const val MAX_PLAYERS = 6

/** The most [Deals] can count for one player. */
private const val MAX_CARDS = 15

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

/** Sets the parts of the setup apart. None looks like the green, yellow, amber or red that mean something elsewhere. */
private enum class Accent(private val light: Color, private val dark: Color) {
    VIOLET(Color(0xFF6A3FA0), Color(0xFFCDB4F2)),
    BLUE(Color(0xFF1F5FA8), Color(0xFF9CC4F5)),
    CYAN(Color(0xFF006876), Color(0xFF86D5E3)),
    PINK(Color(0xFFA03468), Color(0xFFF3AFCB));

    val color @Composable get() = if (isSystemInDarkTheme()) dark else light
    val onColor @Composable get() = if (isSystemInDarkTheme()) Color.Black else Color.White
}

/** Same order as [CardSet.categories]. */
private val CATEGORY_ACCENTS = listOf(Accent.PINK, Accent.VIOLET, Accent.CYAN)

/** A player being set up. [key] stays the same when they move. [old]: their index in the game being corrected, if any. */
private data class Seat(val key: Int, val name: String, val old: Int?, val cards: Int) : Serializable

/** Starts a game, or corrects the setup of [old]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupScreen(old: Game? = null, onCancel: () -> Unit = {}, onSave: (Game) -> Unit) {
    var cardSet by rememberSaveable { mutableStateOf(old?.cardSet ?: CardSet.CLASSIC) }
    // The first is always me.
    var seats by rememberSaveable {
        val names = old?.players ?: listOf("Me", "", "")
        mutableStateOf(names.mapIndexed { i, name ->
            val cards = old?.sizes?.get(i) ?: old?.hand?.size?.takeIf { i == ME } ?: (DEALT / names.size)
            Seat(i, name, i.takeIf { old != null }, cards)
        })
    }
    var hand by rememberSaveable { mutableStateOf(old?.hand.orEmpty().toList()) }
    var knowsFirst by rememberSaveable { mutableStateOf(old?.firstDealt != null) }
    var firstKey by rememberSaveable { mutableStateOf(old?.firstDealt) }

    val players = seats.map { it.name.trim() }
    val labels = players.mapIndexed { i, name -> name.ifEmpty { "Player ${i + 1}" } }
    val namesOk = players.none { it.isEmpty() } && players.distinctBy { it.lowercase() }.size == players.size
    val uneven = DEALT % players.size != 0
    val byFirst = uneven && knowsFirst
    val first = seats.indexOfFirst { it.key == firstKey }.takeIf { byFirst && it >= 0 }
    val sizes = seats.map { it.cards }.takeIf { !byFirst }
    // How many cards each player may have.
    val possible = (sizes?.let(::listOf) ?: handSizes(players.size, first))
        .let { all -> players.indices.map { p -> all.map { it[p] }.distinct().sorted() } }
    val undealt = if (sizes == null) 0 else DEALT - sizes.sum()

    /** Adding or removing a player changes how the cards are shared out. */
    fun resize(new: List<Seat>) {
        seats = new.map { it.copy(cards = DEALT / new.size) }
    }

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
            enabled = namesOk && undealt == 0 && (!byFirst || first != null) && hand.size in possible[ME],
            onAction = {
                onSave(
                    old?.reseat(players, seats.map { it.old }, hand.toSet(), first, sizes)
                        ?: Game(cardSet, players, hand.toSet(), firstDealt = first, sizes = sizes),
                )
            },
            modifier = Modifier.padding(padding).consumeWindowInsets(padding).imePadding(),
            hint = when {
                !namesOk -> "Give every player a different name."
                byFirst && first == null -> "Choose who was dealt the first card."
                undealt > 0 -> "Give out $undealt more ${if (undealt == 1) "card" else "cards"} under Cards per player."
                undealt < 0 -> "Cards per player adds up to ${-undealt} too many."
                hand.isEmpty() -> "Select the cards in your hand."
                hand.size !in possible[ME] -> "You should have ${either(possible[ME].map { "$it" })} cards."
                else -> null
            },
        ) {
            if (old == null) Section("Card set", accent = Accent.VIOLET) {
                Chips(CardSet.entries, { it == cardSet }, { it.title }, { it.icon }, Accent.VIOLET) {
                    if (it != cardSet) hand = emptyList()
                    cardSet = it
                }
            }
            Section("Other players, in turn order after you", accent = Accent.BLUE) {
                Text("Drag the handles to change the order.", style = MaterialTheme.typography.bodySmall)
                SeatRows(
                    seats,
                    canRemove = { seats.size > 2 && (it.old == null || old?.mentions(it.old) != true) },
                    onRemove = { gone -> resize(seats.filter { it.key != gone.key }) },
                    onChange = { seats = it },
                    current = { seats },
                )
                if (old != null && seats.drop(1).any { it.old != null && old.mentions(it.old) }) {
                    Text("Players who are in a guess can't be removed.", style = MaterialTheme.typography.bodySmall)
                }
                if (seats.size < MAX_PLAYERS) {
                    TextButton({ resize(seats + Seat(seats.maxOf { it.key } + 1, "", null, 0)) }) { Text("Add player") }
                }
            }
            Section("Cards per player", accent = Accent.CYAN) {
                if (uneven) {
                    Row(
                        Modifier.fillMaxWidth().toggleable(knowsFirst, role = Role.Checkbox) { knowsFirst = it }.padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(knowsFirst, null)
                        Text("Use who was dealt first")
                    }
                    if (knowsFirst) {
                        Chips(players.indices.toList(), { it == first }, { labels[it] }, accent = Accent.CYAN) { firstKey = seats[it].key }
                    }
                }
                seats.forEachIndexed { i, seat ->
                    CardCount(labels[i], possible[i], enabled = !byFirst) { new ->
                        seats = seats.map { if (it.key == seat.key) it.copy(cards = new) else it }
                    }
                }
            }
            Section("Your cards (${hand.size})", accent = Accent.PINK) {
                cardSet.categories.forEachIndexed { i, (title, cards) ->
                    Heading(title, CATEGORY_ICONS[i], MaterialTheme.typography.labelLarge, CATEGORY_ACCENTS[i])
                    Chips(cards, { it in hand }, { it }, accent = CATEGORY_ACCENTS[i]) { hand = if (it in hand) hand - it else hand + it }
                }
            }
        }
    }
}

/** Name fields for everyone but me, dragged by their handles. [current]: the latest seats, which a drag outlives. */
@Composable
private fun SeatRows(
    seats: List<Seat>, canRemove: (Seat) -> Boolean, onRemove: (Seat) -> Unit, onChange: (List<Seat>) -> Unit, current: () -> List<Seat>,
) {
    var dragged by remember { mutableStateOf<Int?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    var step by remember { mutableIntStateOf(0) } // from one row to the next
    val gap = 8.dp
    val density = LocalDensity.current

    /** Swaps with the row above (-1) or below (1), unless there is none. */
    fun move(key: Int, by: Int): Boolean {
        val now = current()
        val from = now.indexOfFirst { it.key == key }
        val to = from + by
        if (from < 1 || to !in 1..now.lastIndex) return false
        onChange(now.toMutableList().also { it.add(to, it.removeAt(from)) })
        return true
    }

    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        seats.drop(1).forEachIndexed { i, seat ->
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
                        onValueChange = { new -> onChange(current().map { if (it.key == seat.key) it.copy(name = new) else it }) },
                        label = { Text("Player ${i + 2}") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).onSizeChanged { step = it.height + with(density) { gap.roundToPx() } },
                    )
                    if (canRemove(seat)) TextButton({ onRemove(seat) }) { Text("Remove") }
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
    asked?.let { (place, card) -> Why(game, knowledge, place, card) { asked = null } }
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
                        SolutionChance(card, knowledge.solutionChance(card), Modifier.weight(1f)) { asked = SOLUTION to card }
                        game.players.forEachIndexed { i, name ->
                            Cell(name, card, knowledge.holds(i, card), knowledge.chance(i, card), knowledge.isDoubtful(i, card), onSolution, Modifier.weight(1f)) { asked = i to card }
                        }
                    }
                }
            }
        }
        HorizontalDivider()
        val anyDoubt = game.cardSet.categories.any { (_, cards) -> cards.any { card -> game.players.indices.any { knowledge.isDoubtful(it, card) } } }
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
private fun Cell(player: String, card: String, holds: Boolean?, chance: Double?, doubtful: Boolean, onSolution: Color?, modifier: Modifier, onClick: () -> Unit) {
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
private fun Why(game: Game, knowledge: Knowledge, place: Int, card: String, onDismiss: () -> Unit) {
    val explanation = if (place == SOLUTION) knowledge.explainSolution(card) else knowledge.explain(place, card)
    val doubtful = if (place == SOLUTION) knowledge.status(card).doubtful else knowledge.isDoubtful(place, card)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(explanation.verdict) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                if (doubtful) Text("In doubt: it rests on a guess to check.", color = MaterialTheme.colorScheme.error)
                Text(explanation.reason)
                if (explanation.entries.isNotEmpty() || explanation.hand) {
                    HorizontalDivider()
                    Text("Based on", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                    if (explanation.hand) Text("Your own cards")
                    explanation.entries.forEach { number ->
                        val entry = knowledge.entries[number - 1]
                        val s = entry.suggestion
                        val passed = s.passers(game.players.size).joinToString { game.players[it] }
                        Text(
                            "#$number ${if (s.suggester == ME) "You" else game.players[s.suggester]} suggested ${s.cards.joinToString()}. " +
                                "${describe(game, entry)}." + if (passed.isEmpty()) "" else " Passed: $passed.",
                        )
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
        value = withContext(Dispatchers.Default) { bestAccusation(game, knowledge) }
    }
    // Filled in one player at a time, since each takes a while.
    val others by produceState(mapOf<Int, Double>(), game) {
        value = emptyMap()
        for (player in game.players.indices - ME) {
            withContext(Dispatchers.Default) { opponentChance(game, knowledge, player) }?.let { value = value + (player to it) }
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Section("Best accusation") {
            val found = best
            if (found == null) Text("Working it out…")
            else {
                found.cards.forEachIndexed { i, card ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(CATEGORY_ICONS[i]), null)
                        Text(card, style = MaterialTheme.typography.titleMedium)
                    }
                }
                Text(if (found.chance == 1.0) "Certain. Make your accusation!" else "${odds(found.chance)} likely to be right")
            }
        }
        Section("How close is everyone?") {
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
                    LinearProgressIndicator({ chance?.toFloat() ?: 0f }, Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            }
        }
    }
}

private fun odds(chance: Double) = if (chance < 0.01) "Under 1%" else share(chance)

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
            Chips(game.players.indices.toList(), { it == draft.suggester }, { game.players[it] }) { entered = draft.suggestedBy(it) }
        }
        game.cardSet.categories.forEachIndexed { i, (title, options) ->
            Section(title.dropLast(1), CATEGORY_ICONS[i]) {
                CardChips(game, knowledge, options, draft.picks[i]) { entered = draft.pick(i, it) }
            }
        }
        if (number == null && draft.suggester == ME) {
            Recommendations(game, knowledge, draft) { cards -> entered = cards.foldIndexed(draft) { i, new, card -> new.pick(i, card) } }
        }
        draft.suggester?.let { from ->
            Section("Who disproved it?") {
                Chips(
                    game.players.indices.filter { it != from } + null,
                    { draft.answered && it == draft.disprover },
                    { if (it == null) "Nobody" else game.players[it] },
                ) { entered = draft.disprovedBy(it) }
                if (draft.answered) {
                    val passed = Suggestion(from, draft.cards, draft.disprover).passers(game.players.size)
                    if (passed.isNotEmpty()) Text("Passed: " + passed.joinToString { game.players[it] })
                }
            }
        }
        if (showable.isNotEmpty()) {
            Section("Which card did you see?") {
                Chips(showable, { it == draft.shown }, { it }) { entered = draft.saw(it) }
            }
        }
    }
}

private const val RECOMMENDED = 3

/** The guesses that should tell me most, in the picked room if there is one. */
@Composable
private fun Recommendations(game: Game, knowledge: Knowledge, draft: Draft, onPick: (List<String>) -> Unit) {
    val all by produceState<List<Recommendation>?>(null, game) {
        value = withContext(Dispatchers.Default) { recommend(game, knowledge) }
    }
    val room = draft.picks.last()
    val best = all?.filter { (room == null || it.cards.last() == room) && it.gain >= 0.005 }?.take(RECOMMENDED)
    Section(if (room == null) "Recommended in any room" else "Recommended in $room") {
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
    val tint = accent?.color?.copy(alpha = 0.1f)?.compositeOver(colors.surfaceContainerHighest)
    Card(
        Modifier.fillMaxWidth(),
        colors = if (tint == null) CardDefaults.cardColors() else CardDefaults.cardColors(tint, colors.onSurface),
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
