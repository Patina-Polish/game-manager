package com.lilott8apps.gamemanager.sevenwondersduel

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

    /** Whose cards are being picked, if anyone's. */
    var picking by rememberSaveable { mutableStateOf<Int?>(null) }
    /** Whether that is to change one player's cards, not to go through both. */
    var changing by rememberSaveable { mutableStateOf(false) }

    if (!game.started) {
        SetupScreen(
            TITLE, game.players.map { it.name }, { i, name -> player(i) { it.copy(name = name) } },
            Expansion.entries, { it.title }, game.expansions, { saved = game.copy(expansions = it) },
            action = "Pick cards",
            onDone = {
                saved = game.copy(started = true, byCards = true)
                picking = 0
                changing = false
            },
            other = "Enter totals" to { saved = game.copy(started = true, byCards = false) },
        )
        return
    }

    val names = game.labels
    val won = game.won
    picking?.let { player ->
        val next = if (changing || player == names.lastIndex) null else player + 1
        BackHandler { picking = if (changing || player == 0) null else player - 1 }
        // Starts each player at the top.
        key(player) {
            PickScreen(game, player, if (next == null) "Done with ${names[player]}" else "Next: ${names[next]}'s cards", { saved = it }) { picking = next }
        }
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

        if (game.byCards) Section("Cards, wonders and tokens") {
            names.forEachIndexed { i, name ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$name: ${points(game.picked(i))}", Modifier.weight(1f))
                    OutlinedButton({ picking = i; changing = true }, Modifier.semantics { contentDescription = "Change $name's cards" }) { Text("Change") }
                }
            }
        }
        Section("Military", accent = Accent.PINK) {
            Text("Points for the player the conflict pawn favors.", style = MaterialTheme.typography.bodySmall)
            Chips(listOf(0), { it == game.military }, { "Even" }, accent = Accent.PINK) { saved = game.copy(military = it) }
            listOf(1, -1).forEachIndexed { i, side ->
                Chips(listOf(2, 5, 10), { it * side == game.military }, { "${names[i]} +$it" }, accent = Accent.PINK) { saved = game.copy(military = it * side) }
            }
        }
        game.typedLines.forEach { line ->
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

/** Everything [player] has. The bar with their name stays in view. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickScreen(game: Game, player: Int, action: String, onChange: (Game) -> Unit, onDone: () -> Unit) {
    val names = game.labels
    val colors = MaterialTheme.colorScheme
    val (bar, onBar) = if (player == 0) colors.primary to colors.onPrimary else colors.tertiary to colors.onTertiary
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("${names[player]}'s cards", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(points(game.picked(player)), style = MaterialTheme.typography.bodyMedium)
                    }
                },
                navigationIcon = { MenuButton() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = bar, titleContentColor = onBar, navigationIconContentColor = onBar),
            )
        },
    ) { padding ->
        Form(action, enabled = true, onAction = onDone, modifier = Modifier.padding(padding)) {
            Text("Tap everything ${names[player]} has.", style = MaterialTheme.typography.titleMedium)
            if (game.expansions.isNotEmpty()) {
                Text("Only base game pieces are listed. The score sheet has lines for the rest.", style = MaterialTheme.typography.bodyMedium)
            }
            game.kinds.forEach { kind ->
                Section(kind.title, accent = kind.line?.accent) {
                    if (kind.line == null) {
                        val guilds = game.owners.keys.filter { it.counts == kind }
                        Text("Needed for the ${guilds.joinToString { it.title }}.", style = MaterialTheme.typography.bodySmall)
                    }
                    Chips(
                        Piece.entries.filter { it.kind == kind }, { game.owners[it] == player },
                        { piece -> piece.title + (game.owners[piece]?.takeIf { it != player }?.let { " (${names[it]}'s)" } ?: "") },
                        accent = kind.line?.accent,
                    ) { onChange(game.tapped(it, player)) }
                    if (kind == Kind.GUILD) game.owners.filter { (piece, owner) -> piece.kind == kind && owner == player }.keys.forEach {
                        Text(guildNote(it, game.counted(it)), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

private fun points(points: Int) = if (points == 1) "1 point" else "$points points"

/** What [guild] scores for, or what is missing if nothing. */
private fun guildNote(guild: Piece, counted: Int): String {
    val noun = guild.counts?.noun
    return guild.title + ": " + when {
        counted > 0 -> "${points(guild.points * counted)}, for $counted " + if (noun == null) "× 3 coins" else noun + if (counted == 1) "" else "s"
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
