package com.lilott8apps.gamemanager.sevenwonders

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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

    if (!game.started) {
        SetupScreen(
            TITLE, game.players.map { it.name }, { i, name -> player(i) { it.copy(name = name) } },
            Expansion.entries, { it.title }, game.expansions, { saved = game.copy(expansions = it) },
            onDone = { saved = game.copy(started = true) },
            problem = game.problem,
            canRemove = game::canRemove,
            onRemove = { index -> saved = game.copy(players = game.players.filterIndexed { i, _ -> i != index }) },
            onAdd = if (game.canAdd) ({ saved = game.copy(players = game.players + Player()) }) else null,
        )
        return
    }

    val scores = game.scores()
    val names = scores.map { it.name }
    val ranked = ranked(scores)
    ScoreScreen(TITLE, headline(ranked, "coins"), ranked, { saved = game.copy(started = false) }, { saved = game.again() }) {
        game.lines.forEach { line ->
            LineEntry(line.title, line.hint, names, game.players.map { it.values[line] }, line.accent, line.negative) { i, value ->
                player(i) { it.copy(values = it.values.with(line, value)) }
            }
        }
        Section("Science (green)", accent = Accent.CYAN) {
            Text("Enter how many of each symbol. \"Any\" is for symbols you choose, and goes where it scores most.", style = MaterialTheme.typography.bodySmall)
            game.players.forEachIndexed { i, player ->
                ScienceEntry(names[i], player, game.science(player), Expansion.LEADERS in game.expansions) { new -> player(i) { new } }
            }
        }
    }
}

private val Line.accent
    get() = when (this) {
        Line.MILITARY, Line.NAVAL -> Accent.PINK
        Line.CIVILIAN -> Accent.BLUE
        Line.GUILDS -> Accent.VIOLET
        else -> null
    }

@Composable
private fun ScienceEntry(name: String, player: Player, points: Int, leaders: Boolean, onChange: (Player) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
        if (leaders) Chips(listOf("Aristotle"), { player.aristotle }, { it }, accent = Accent.CYAN) { onChange(player.copy(aristotle = !player.aristotle)) }
        Text(if (points == 1) "1 point" else "$points points", style = MaterialTheme.typography.titleSmall)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Symbol.entries.forEach { symbol ->
            NumberField(symbol.title, "${symbol.title}, $name", player.symbols[symbol], Modifier.weight(1f), digits = 2) {
                onChange(player.copy(symbols = player.symbols.with(symbol, it)))
            }
        }
    }
}
