package com.lilott8apps.gamemanager.sevenwonders

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lilott8apps.gamemanager.rememberSaved
import com.lilott8apps.gamemanager.scoring.*
import com.lilott8apps.gamemanager.ui.*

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
        if (game.byCards) PickedSection("Cards", names, game::picked) { picking = it; changing = true }
        game.typedLines.forEach { line ->
            LineEntry(line.title, line.hint, names, game.players.map { it.values[line] }, line.accent, line.negative) { i, value ->
                player(i) { it.copy(values = it.values.with(line, value)) }
            }
        }
        Section("Science (green)", accent = Accent.CYAN) {
            Text(
                (if (game.byCards) "Enter only symbols that aren't on picked cards, such as a wonder's." else "Enter how many of each symbol.") +
                    " \"Any\" is for symbols you choose, and goes where it scores most.",
                style = MaterialTheme.typography.bodySmall,
            )
            game.players.forEachIndexed { i, player ->
                ScienceEntry(
                    names[i], if (game.byCards) player.extraSymbols else player.symbols, player.aristotle, game.science(player),
                    Expansion.LEADERS in game.expansions, { on -> player(i) { it.copy(aristotle = on) } },
                ) { symbols -> player(i) { if (game.byCards) it.copy(extraSymbols = symbols) else it.copy(symbols = symbols) } }
            }
        }
    }
}

/** Every card and wonder stage [player] has. */
@Composable
private fun PickCards(game: Game, player: Int, action: String, onChange: (Game) -> Unit, onDone: () -> Unit) {
    val names = game.labels
    val current = game.players[player]
    fun change(new: Player) = onChange(game.copy(players = game.players.changed(player) { new }))
    PickScreen(names, player, game.picked(player), action, onDone) {
        Text(
            "Cards are from the second edition's base game." + if (game.expansions.isEmpty()) "" else " The score sheet has a line for expansion cards.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Kind.entries.forEach { kind ->
            Section(kind.title, accent = kind.accent) {
                Chips(
                    game.cards(kind), { it in current.cards },
                    { card -> card.title + if (game.canTap(card, player)) "" else game.holders(card).joinToString(prefix = " (", postfix = ")") { "${names[it]}'s" } },
                    accent = kind.accent, enabled = { game.canTap(it, player) },
                ) { onChange(game.tapped(it, player)) }
                current.cards.filter { it.kind == kind }.forEach { card ->
                    note(card)?.let { Text("${card.title}: ${points(game.points(player, card))}, $it", style = MaterialTheme.typography.bodySmall) }
                }
                if (Card.SCIENTISTS_GUILD in current.cards && kind == Kind.GUILD) {
                    Text("Scientists Guild: its symbol counts under science, where it scores most.", style = MaterialTheme.typography.bodySmall)
                }
                if (Card.DECORATORS_GUILD in current.cards && kind == Kind.GUILD) {
                    Chips(listOf("Whole wonder built"), { current.finished }, { it }, accent = kind.accent) { change(current.copy(finished = !current.finished)) }
                }
            }
        }
        Section("Wonder stages built") {
            Chips((0..MAX_STAGES).toList(), { it == current.stages }, { "$it" }) { change(current.copy(stages = it)) }
        }
    }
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
        card == Card.DECORATORS_GUILD -> "7 if the whole wonder is built"
        card.countsStages -> "counting $whose wonder stages"
        card.counts.isNotEmpty() -> "counting $whose ${card.counts.joinToString(" and ") { it.color }} cards"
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
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
        if (leaders) Chips(listOf("Aristotle"), { aristotle }, { it }, accent = Accent.CYAN) { onAristotle(!aristotle) }
        Text(points(points), style = MaterialTheme.typography.titleSmall)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Symbol.entries.forEach { symbol ->
            NumberField(symbol.title, "${symbol.title}, $name", symbols[symbol], Modifier.weight(1f), digits = 2) {
                onSymbols(symbols.with(symbol, it))
            }
        }
    }
}
