package com.lilott8apps.gamemanager.sevenwondersduel

import com.lilott8apps.gamemanager.scoring.Score
import com.lilott8apps.gamemanager.scoring.headline
import com.lilott8apps.gamemanager.scoring.label
import com.lilott8apps.gamemanager.scoring.ranked
import java.io.Serializable

enum class Expansion(val title: String) { PANTHEON("Pantheon"), AGORA("Agora") }

/** A line of the score pad that is entered as one number. */
enum class Line(val title: String, val hint: String? = null, val expansion: Expansion? = null) {
    CIVILIAN("Civilian (blue)"),
    SCIENCE("Science (green)", "Points printed on the cards."),
    COMMERCIAL("Commercial (yellow)"),
    GUILDS("Guilds (purple)"),
    WONDERS("Wonders"),
    PROGRESS("Progress tokens", "Mathematics counts itself too."),
    COINS("Coins", "Enter the coins left. Every 3 are worth 1 point."),
    DIVINITIES("Divinities", "Include 1 point per coin left on Astarte.", Expansion.PANTHEON),
    SENATE("Senate", "Points of the Chambers each player controls.", Expansion.AGORA);

    fun points(entered: Int) = if (this == COINS) entered / 3 else entered
}

/** A way to win outright. */
enum class Supremacy(val title: String, val expansion: Expansion? = null) {
    MILITARY("Military"), SCIENTIFIC("Scientific"), POLITICAL("Political", Expansion.AGORA)
}

data class Player(val name: String = "", val values: Map<Line, Int> = emptyMap(), val temples: Int = 0) : Serializable

/** What 0, 1, 2 and 3 Grand Temples are worth. */
val TEMPLE_POINTS = listOf(0, 5, 12, 21)

data class Game(
    val players: List<Player> = List(2) { Player() },
    val expansions: Set<Expansion> = emptySet(),
    /** Points for the conflict pawn: the first player's if above 0, the second's if below. */
    val military: Int = 0,
    val supremacy: Supremacy? = null,
    /** Who won by [supremacy]. */
    val supreme: Int = 0,
    /** Whether setup is done. */
    val started: Boolean = false,
) : Serializable {
    val labels get() = players.mapIndexed { i, it -> label(it.name, i) }
    val lines get() = Line.entries.filter { it.expansion == null || it.expansion in expansions }
    val supremacies get() = Supremacy.entries.filter { it.expansion == null || it.expansion in expansions }

    /** [supremacy], unless its expansion is no longer in play. */
    val won get() = supremacy?.takeIf { it in supremacies }

    fun scores() = players.mapIndexed { i, player ->
        val parts = lines.map { it.title to it.points(player.values[it] ?: 0) } +
            ("Military" to (if (i == 0) military else -military).coerceAtLeast(0))
        val temples = if (Expansion.PANTHEON in expansions) listOf("Grand Temples" to TEMPLE_POINTS[player.temples]) else emptyList()
        Score(labels[i], parts + temples, tiebreak = player.values[Line.CIVILIAN] ?: 0)
    }

    fun headline() = won?.let { "${labels[supreme]} wins by ${it.title.lowercase()} supremacy" } ?: headline(ranked(scores()), "blue cards")

    /** A new game with the same players and expansions. */
    fun again() = Game(players.map { Player(it.name) }, expansions)
}
