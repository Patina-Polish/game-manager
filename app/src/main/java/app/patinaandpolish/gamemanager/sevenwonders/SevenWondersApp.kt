package app.patinaandpolish.gamemanager.sevenwonders

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.patinaandpolish.gamemanager.rememberSaved
import app.patinaandpolish.gamemanager.scoring.*
import app.patinaandpolish.gamemanager.ui.*

private const val TITLE = "7 Wonders"

/** The 7 Wonders score pad, with the game it last saved. */
@Composable
fun SevenWondersApp() {
    var saved by rememberSaved<Game>("sevenwonders")
    val game = saved ?: Game()
    fun player(index: Int, change: (Player) -> Player) {
        saved = game.copy(players = game.players.changed(index, change))
    }

    /** Whose cards are being picked, if anyone's. */
    var picking by rememberSaveable { mutableStateOf<Int?>(null) }
    /** Whether that is to change one player's cards, not to go through everyone's. */
    var changing by rememberSaveable { mutableStateOf(false) }

    if (!game.started) {
        SetupScreen(
            TITLE, game.players.map { it.name }, { i, name -> player(i) { it.copy(name = name) } },
            Expansion.entries, { it.title }, game.expansions, { saved = game.copy(expansions = it) },
            onPick = {
                saved = game.copy(started = true, byCards = true)
                picking = 0
                changing = false
            },
            onEnter = { saved = game.copy(started = true, byCards = false) },
            playersHint = "Enter them in seating order. Guilds count the neighbors' cards.",
            problem = game.problem,
            canRemove = game::canRemove,
            onRemove = { index -> saved = game.copy(players = game.players.filterIndexed { i, _ -> i != index }) },
            onAdd = if (game.canAdd) ({ saved = game.copy(players = game.players + Player()) }) else null,
        )
        return
    }

    val names = game.labels
    picking?.let { player ->
        val next = if (changing || player == names.lastIndex) null else player + 1
        BackHandler { picking = if (changing || player == 0) null else player - 1 }
        // Starts each player at the top.
        key(player) {
            PickCards(game, player, if (next == null) "Done with ${names[player]}" else "Next: ${names[next]}'s cards", { saved = it }) { picking = next }
        }
        return
    }
    val ranked = ranked(game.scores())
    ScoreScreen(TITLE, headline(ranked, "coins"), ranked, { saved = game.copy(started = false) }, { saved = game.again() }) {
        if (game.byCards) PickedSection("Everything picked", names, game::picked) { picking = it; changing = true }
        if (game.byCards) Section(Line.MILITARY.title, accent = Line.MILITARY.accent) {
            Text("Enter how many tokens of each kind.", style = MaterialTheme.typography.bodySmall)
            game.players.forEachIndexed { i, player ->
                CountsHeader(names[i], player.military)
                Counts(names[i], Token.entries, { it.title }, player.tokens) { tokens -> player(i) { it.copy(tokens = tokens) } }
            }
        }
        if (game.byCards && Expansion.EDIFICE in game.expansions) EdificeSection(game) { saved = it }
        game.typedLines.forEach { line ->
            LineEntry(line.title, line.hint, names, game.players.map { it.values[line] }, line.accent, line.negative) { i, value ->
                player(i) { it.copy(values = it.values.with(line, value)) }
            }
        }
        Section("Science (green)", accent = Accent.CYAN) {
            Text(
                (if (game.byCards) "Enter only symbols you couldn't pick, such as an unlisted wonder's." else "Enter how many of each symbol.") +
                    " \"Any\" is for symbols you choose, and goes where it scores most.",
                style = MaterialTheme.typography.bodySmall,
            )
            game.players.forEachIndexed { i, player ->
                ScienceEntry(
                    names[i], if (game.byCards) player.extraSymbols else player.symbols, player.aristotle, game.science(i),
                    !game.byCards && Expansion.LEADERS in game.expansions, { on -> player(i) { it.copy(aristotle = on) } },
                ) { symbols -> player(i) { if (game.byCards) it.copy(extraSymbols = symbols) else it.copy(symbols = symbols) } }
            }
        }
    }
}

/** The wonder and every card [player] has. */
@Composable
private fun PickCards(game: Game, player: Int, action: String, onChange: (Game) -> Unit, onDone: () -> Unit) {
    val names = game.labels
    val current = game.players[player]
    fun change(new: Player) = onChange(game.copy(players = game.players.changed(player) { new }))
    PickScreen(names, player, game.picked(player), action, onDone) {
        Text("Cards are from the second edition.", style = MaterialTheme.typography.bodyMedium)
        WonderSection(game, player, ::change)
        game.kinds.forEach { kind ->
            Section(kind.title, accent = kind.accent) {
                Chips(
                    game.cards(kind), { it in current.cards },
                    { card -> card.title + (if (card.promo) " (promo)" else "") + if (game.canTap(card, player)) "" else game.holders(card).joinToString(prefix = " (", postfix = ")") { "${names[it]}'s" } },
                    accent = kind.accent, enabled = { game.canTap(it, player) },
                ) { onChange(game.tapped(it, player)) }
                current.cards.filter { it in game.cards(kind) }.forEach { card ->
                    note(card)?.let { Text("${card.title}: ${points(game.points(player, card))}, $it", style = MaterialTheme.typography.bodySmall) }
                }
                if (kind.expansion != null) {
                    val others = "Other ${kind.plural}"
                    Text(
                        "$others score nothing themselves, but some cards count them." + if (kind == Kind.LEADER) " Leave out buried leaders." else "",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    NumberField(others, "$others, ${names[player]}", current.others[kind], digits = 2) {
                        change(current.copy(others = current.others.with(kind, it)))
                    }
                }
                current.cards.filter { it in game.cards(kind) && it.symbol == Symbol.ANY }.forEach {
                    Text("${it.title}: its symbol counts under science, where it scores most.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (Expansion.ARMADA in game.expansions) Section("Shipyard") {
            Text("Blue fleet's space", style = MaterialTheme.typography.labelLarge)
            Chips((0..LAST_SPACE).toList(), { it == current.blueFleet }, { "$it (${points(FLEET_POINTS[it])})" }, accent = Accent.BLUE) {
                change(current.copy(blueFleet = it))
            }
            Text("Yellow fleet's space", style = MaterialTheme.typography.labelLarge)
            Chips((0..LAST_SPACE).toList(), { it == current.yellowFleet }, { "$it (level ${COMMERCIAL_LEVELS[it]})" }) {
                change(current.copy(yellowFleet = it))
            }
        }
        if (Expansion.EDIFICE in game.expansions) Section("Participation pawns") {
            Text("What they earn depends on the edifices chosen on the score sheet.", style = MaterialTheme.typography.bodySmall)
            AGES.forEach { age ->
                Text(ageTitle(age), style = MaterialTheme.typography.labelLarge)
                Chips((0..MAX_PAWNS).toList(), { it == (current.pawns[age] ?: 0) }, { if (it == 1) "1 pawn" else "$it pawns" }) { pawns ->
                    change(current.copy(pawns = current.pawns.with(age, pawns.takeIf { it > 0 })))
                }
            }
        }
    }
}

/** The most pawns a player can have from one age: their own, and one from a stage of Ur. */
private const val MAX_PAWNS = 2

private fun ageTitle(age: Int) = "Age " + "I".repeat(age + 1)

/** The edifices of this game, which are the same for everyone, and what each player's pawns earn. */
@Composable
private fun EdificeSection(game: Game, onChange: (Game) -> Unit) {
    val names = game.labels
    Section("Edifices") {
        Text("Choose the edifice of each age, and whether it was finished. Only then do pawns earn anything.", style = MaterialTheme.typography.bodySmall)
        AGES.forEach { age ->
            val chosen = game.edifices[age]
            Text(ageTitle(age), style = MaterialTheme.typography.labelLarge)
            Chips(Edifice.entries.filter { it.age == age }, { it == chosen }, { it.title }) {
                onChange(game.copy(edifices = if (it == chosen) game.edifices - age else game.edifices + (age to it)))
            }
            // Not an early return: inside a loop, Compose would then mix up what it remembers for each age.
            if (chosen != null) {
                Chips(listOf("${chosen.title} was finished"), { age in game.finished }, { it }, accent = Accent.VIOLET) {
                    onChange(game.copy(finished = if (age in game.finished) game.finished - age else game.finished + age))
                }
                if (age in game.finished) {
                    Text(
                        if (chosen.note == null) "Its reward isn't points. Include any coins and tokens it gave."
                        else "Each pawn earns ${chosen.note}. " + names.indices.joinToString { "${names[it]}: ${points(game.edifice(it, age))}" },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

/** The wonder of [player] and what is built of it. */
@Composable
private fun WonderSection(game: Game, player: Int, onChange: (Player) -> Unit) {
    val names = game.labels
    val current = game.players[player]
    Section("Wonder") {
        Chips(
            game.wonders + null, { it == current.wonder },
            { if (it == null) "Another wonder" else it.title + if (game.canChoose(it, player)) "" else " (${names[game.owner(it)!!]}'s)" },
            enabled = { it == null || game.canChoose(it, player) },
        ) { onChange(current.choosing(it, current.night)) }
        val wonder = current.wonder
        if (wonder == null) {
            Text("Stages built", style = MaterialTheme.typography.labelLarge)
            Chips((0..MAX_STAGES).toList(), { it == current.stages }, { "$it" }) { onChange(current.copy(stages = it)) }
            Chips(listOf("Whole wonder built"), { current.finished }, { it }) { onChange(current.copy(finished = !current.finished)) }
            NumberField("Points on the stages built", "Wonder points, ${names[player]}", current.values[Line.WONDER]) {
                onChange(current.copy(values = current.values.with(Line.WONDER, it)))
            }
            return@Section
        }
        Text("Side", style = MaterialTheme.typography.labelLarge)
        Chips(listOf(false, true), { it == current.night }, { if (it) "Night" else "Day" }) { onChange(current.choosing(wonder, it)) }
        val stages = wonder.stages(current.night)
        Text("Stages built", style = MaterialTheme.typography.labelLarge)
        Chips(stages.indices.toList(), { it in current.built }, { "Stage ${it + 1}${stages[it].label}" }) { onChange(current.tapped(it)) }
        stages.forEachIndexed { i, stage ->
            if (stage.halves != null && i in current.built) {
                Text("Which half of stage ${i + 1}?", style = MaterialTheme.typography.labelLarge)
                Chips(listOf(true, false), { it == current.halves[i] }, { if (it) stage.halves.first else stage.halves.second }) {
                    onChange(current.copy(halves = current.halves + (i to it)))
                }
            }
        }
        stages.forEachIndexed { i, stage ->
            if (stage.buries && i in current.built) {
                val cost = "Cost of the leader buried at stage ${i + 1}"
                NumberField(cost, "$cost, ${names[player]}", current.buried[i], digits = 1) { onChange(current.copy(buried = current.buried.with(i, it))) }
            }
        }
    }
}

/** What building it scores, if that needs no choice. */
private val Stage.label
    get() = when {
        halves != null -> ""
        symbol -> " (science symbol)"
        buries -> " (buried leader)"
        points > 0 -> " (${points(points)})"
        else -> ""
    }

/** The most stages a wonder has. */
private const val MAX_STAGES = 4

/** What [card] scores for, or null if its points are always the same. */
private fun note(card: Card): String? {
    val whose = when (card.where) {
        Where.OWN -> "your"
        Where.NEIGHBORS -> "your neighbors'"
        Where.ALL -> "your and your neighbors'"
    }
    return when {
        card.rule != null -> card.rule.note
        card.countsStages -> "counting $whose wonder stages"
        card.counts.isNotEmpty() -> "counting $whose " + (card.counts.singleOrNull()?.plural ?: (card.counts.joinToString(" and ") { it.color } + " cards"))
        else -> null
    }
}

private val Kind.accent
    get() = when (this) {
        Kind.MILITARY -> Accent.PINK
        Kind.SCIENCE -> Accent.CYAN
        else -> line?.accent
    }

private val Line.accent
    get() = when (this) {
        Line.MILITARY, Line.NAVAL -> Accent.PINK
        Line.CIVILIAN -> Accent.BLUE
        Line.GUILDS -> Accent.VIOLET
        else -> null
    }

@Composable
private fun ScienceEntry(
    name: String, symbols: Map<Symbol, Int>, aristotle: Boolean, points: Int, leaders: Boolean, onAristotle: (Boolean) -> Unit,
    onSymbols: (Map<Symbol, Int>) -> Unit,
) {
    CountsHeader(name, points) {
        if (leaders) Chips(listOf("Aristotle"), { aristotle }, { it }, accent = Accent.CYAN) { onAristotle(!aristotle) }
    }
    Counts(name, Symbol.entries, { it.title }, symbols, onSymbols)
}

/** Above a player's [Counts]. */
@Composable
private fun CountsHeader(name: String, points: Int, extra: @Composable RowScope.() -> Unit = {}) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
        extra()
        Text(points(points), style = MaterialTheme.typography.titleSmall)
    }
}

/** How many of each of [options] a player has. */
@Composable
private fun <T> Counts(name: String, options: List<T>, title: (T) -> String, counts: Map<T, Int>, onChange: (Map<T, Int>) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            NumberField(title(option), "${title(option)}, $name", counts[option], Modifier.weight(1f), digits = 2) { onChange(counts.with(option, it)) }
        }
    }
}
