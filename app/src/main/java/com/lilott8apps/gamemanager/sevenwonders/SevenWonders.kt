package com.lilott8apps.gamemanager.sevenwonders

import com.lilott8apps.gamemanager.scoring.Score
import com.lilott8apps.gamemanager.scoring.label
import java.io.Serializable

enum class Expansion(val title: String) { LEADERS("Leaders"), CITIES("Cities"), ARMADA("Armada"), EDIFICE("Edifice") }

/** A line of the score pad that is entered as one number. Science has its own entry. */
enum class Line(val title: String, val hint: String? = null, val expansion: Expansion? = null, val negative: Boolean = false) {
    MILITARY("Military", "Victory tokens minus defeat tokens.", negative = true),
    COINS("Coins", "Enter the coins left. Every 3 are worth 1 point."),
    WONDER("Wonder", "Points on the stages built."),
    CIVILIAN("Civilian (blue)"),
    COMMERCIAL("Commercial (yellow)"),
    GUILDS("Guilds (purple)"),
    LEADERS("Leaders", "Leave out Aristotle and leaders' science symbols, which count under Science.", Expansion.LEADERS),
    BLACK("Black cards", expansion = Expansion.CITIES),
    DEBT("Debt", "Enter the points lost to Cities debt tokens. They are subtracted.", Expansion.CITIES),
    NAVAL("Naval conflict", "Victory tokens minus defeat tokens.", Expansion.ARMADA, negative = true),
    FLEET("Shipyard", "Points your fleets reached.", Expansion.ARMADA),
    ISLANDS("Islands", expansion = Expansion.ARMADA),
    EDIFICE("Edifice", "Participation pawns minus Edifice debt tokens.", Expansion.EDIFICE, negative = true);

    fun points(entered: Int) = when (this) {
        COINS -> entered / 3
        DEBT -> -entered
        else -> entered
    }
}

/** [ANY]: a symbol its owner may choose. */
enum class Symbol(val title: String) { TABLET("Tablet"), COMPASS("Compass"), GEAR("Gear"), ANY("Any") }

data class Player(
    val name: String = "",
    val values: Map<Line, Int> = emptyMap(),
    val symbols: Map<Symbol, Int> = emptyMap(),
    /** Has the leader who makes each science set worth 10. */
    val aristotle: Boolean = false,
) : Serializable

data class Game(
    val players: List<Player> = List(MIN_PLAYERS) { Player() },
    val expansions: Set<Expansion> = emptySet(),
    /** Whether setup is done. */
    val started: Boolean = false,
) : Serializable {
    val lines get() = Line.entries.filter { it.expansion == null || it.expansion in expansions }

    /** The boxes with an eighth wonder allow 8, but Edifice has pawns for 7. */
    private val maxPlayers
        get() = if (Expansion.EDIFICE !in expansions && (Expansion.CITIES in expansions || Expansion.ARMADA in expansions)) 8 else 7

    val problem
        get() = when {
            players.size <= maxPlayers -> null
            Expansion.EDIFICE in expansions -> "Edifice can be played by up to 7."
            else -> "8 players need Cities or Armada."
        }
    val canAdd get() = players.size < maxPlayers

    /** A player with scores on the sheet stays. */
    fun canRemove(index: Int): Boolean {
        val player = players[index]
        return players.size > MIN_PLAYERS && player.symbols.isEmpty() && player.values.keys.none { it in lines }
    }

    fun science(player: Player): Int {
        fun count(symbol: Symbol) = player.symbols[symbol] ?: 0
        val perSet = if (player.aristotle && Expansion.LEADERS in expansions) 10 else 7
        return science(count(Symbol.TABLET), count(Symbol.COMPASS), count(Symbol.GEAR), count(Symbol.ANY), perSet)
    }

    fun scores() = players.mapIndexed { i, player ->
        val parts = lines.map { it.title to it.points(player.values[it] ?: 0) } + ("Science" to science(player))
        Score(label(player.name, i), parts, tiebreak = player.values[Line.COINS] ?: 0)
    }

    /** A new game with the same players and expansions. */
    fun again() = Game(players.map { Player(it.name) }, expansions)
}

private const val MIN_PLAYERS = 3

/** The squares of the counts, plus [perSet] for each set of three, with [any] symbols where they score most. */
fun science(tablets: Int, compasses: Int, gears: Int, any: Int = 0, perSet: Int = 7): Int =
    (0..any).maxOf { t ->
        (0..any - t).maxOf { c ->
            val counts = listOf(tablets + t, compasses + c, gears + any - t - c)
            counts.sumOf { it * it } + perSet * counts.min()
        }
    }
