package com.lilott8apps.gamemanager.sevenwondersduel

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.lilott8apps.gamemanager.rememberSaved
import com.lilott8apps.gamemanager.scoring.*
import com.lilott8apps.gamemanager.ui.*

private const val TITLE = "7 Wonders Duel"

/** The 7 Wonders Duel score pad, with the game it last saved. */
@Composable
fun DuelApp() {
    var saved by rememberSaved<Game>("sevenwondersduel")
    val game = saved ?: Game()
    fun player(index: Int, change: (Player) -> Player) {
        saved = game.copy(players = game.players.changed(index, change))
    }

    if (!game.started) {
        SetupScreen(
            TITLE, game.players.map { it.name }, { i, name -> player(i) { it.copy(name = name) } },
            Expansion.entries, { it.title }, game.expansions, { saved = game.copy(expansions = it) },
            onDone = { saved = game.copy(started = true) },
        )
        return
    }

    val names = game.labels
    val won = game.won
    ScoreScreen(
        TITLE, game.headline(), if (won == null) ranked(game.scores()) else emptyList(),
        { saved = game.copy(started = false) }, { saved = game.again() },
    ) {
        Section("How it ended", accent = Accent.VIOLET) {
            Chips(listOf(null) + game.supremacies, { it == won }, { it?.title ?: "Points" }, accent = Accent.VIOLET) { saved = game.copy(supremacy = it) }
            if (won != null) {
                Text("Won by", style = MaterialTheme.typography.labelLarge)
                Chips(listOf(0, 1), { it == game.supreme }, { names[it] }, accent = Accent.VIOLET) { saved = game.copy(supreme = it) }
            }
        }
        if (won != null) return@ScoreScreen

        Section("Military", accent = Accent.PINK) {
            Text("Points for the player the conflict pawn favors.", style = MaterialTheme.typography.bodySmall)
            Chips(listOf(0), { it == game.military }, { "Even" }, accent = Accent.PINK) { saved = game.copy(military = it) }
            listOf(1, -1).forEachIndexed { i, side ->
                Chips(listOf(2, 5, 10), { it * side == game.military }, { "${names[i]} +$it" }, accent = Accent.PINK) { saved = game.copy(military = it * side) }
            }
        }
        game.lines.forEach { line ->
            LineEntry(line.title, line.hint, names, game.players.map { it.values[line] }, line.accent) { i, value ->
                player(i) { it.copy(values = it.values.with(line, value)) }
            }
        }
        if (Expansion.PANTHEON in game.expansions) Section("Grand Temples") {
            game.players.forEachIndexed { i, player ->
                Text(names[i], style = MaterialTheme.typography.labelLarge)
                Chips(TEMPLE_POINTS.indices.toList(), { it == player.temples }, { "$it" }) { temples -> player(i) { it.copy(temples = temples) } }
            }
        }
    }
}

private val Line.accent
    get() = when (this) {
        Line.CIVILIAN -> Accent.BLUE
        Line.SCIENCE -> Accent.CYAN
        Line.GUILDS -> Accent.VIOLET
        else -> null
    }
