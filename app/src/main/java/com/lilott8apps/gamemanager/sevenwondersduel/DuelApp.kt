package com.lilott8apps.gamemanager.sevenwondersduel

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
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
    var picking by rememberSaveable { mutableStateOf(false) }
    if (picking) {
        BackHandler { picking = false }
        PickScreen(game, { saved = it }) { picking = false }
        return
    }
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

        OutlinedButton({ picking = true }, Modifier.fillMaxWidth()) { Text("Pick cards, wonders and tokens") }
        Section("Military", accent = Accent.PINK) {
            Text("Points for the player the conflict pawn favors.", style = MaterialTheme.typography.bodySmall)
            Chips(listOf(0), { it == game.military }, { "Even" }, accent = Accent.PINK) { saved = game.copy(military = it) }
            listOf(1, -1).forEachIndexed { i, side ->
                Chips(listOf(2, 5, 10), { it * side == game.military }, { "${names[i]} +$it" }, accent = Accent.PINK) { saved = game.copy(military = it * side) }
            }
        }
        game.lines.forEach { line ->
            LineEntry(line.title, line.hint, names, game.players.map { it.values[line] }, line.accent, picked = names.indices.map { game.picked(it, line) }) { i, value ->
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickScreen(game: Game, onChange: (Game) -> Unit, onDone: () -> Unit) {
    var player by rememberSaveable { mutableIntStateOf(0) }
    val names = game.labels
    Scaffold(topBar = { TopAppBar({ Text("Pick cards") }) }) { padding ->
        Column(Modifier.padding(padding)) {
            PrimaryTabRow(player) {
                names.forEachIndexed { i, name -> Tab(player == i, { player = i }, text = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) }) }
            }
            Form("Done", enabled = true, onAction = onDone) {
                if (game.expansions.isNotEmpty()) {
                    Text(
                        "Only base game pieces are listed. Type the points of expansion pieces on the score sheet, with anything they add to Mathematics or the guilds.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                game.kinds.forEach { kind ->
                    Section(kind.title, accent = kind.line?.accent) {
                        // The other player's pieces say so; tapping one takes it.
                        Chips(
                            Piece.entries.filter { it.kind == kind }, { game.owners[it] == player },
                            { piece -> piece.title + (game.owners[piece]?.takeIf { it != player }?.let { " · ${names[it]}" } ?: "") },
                            accent = kind.line?.accent,
                        ) { onChange(game.tapped(it, player)) }
                        if (kind == Kind.GUILD) game.owners.keys.filter { it.kind == kind }.forEach {
                            Text(guildNote(it, game.counted(it)), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

/** What [guild] scores for, or what is missing if nothing. */
private fun guildNote(guild: Piece, counted: Int): String {
    val noun = guild.counts?.noun
    return guild.title + ": " + when {
        counted > 0 -> "${guild.points * counted} points, for $counted " + if (noun == null) "× 3 coins" else noun + if (counted == 1) "" else "s"
        noun == null -> "enter both players' coins on the score sheet."
        else -> "pick both players' ${noun}s."
    }
}

private val Line.accent
    get() = when (this) {
        Line.CIVILIAN -> Accent.BLUE
        Line.SCIENCE -> Accent.CYAN
        Line.GUILDS -> Accent.VIOLET
        else -> null
    }
