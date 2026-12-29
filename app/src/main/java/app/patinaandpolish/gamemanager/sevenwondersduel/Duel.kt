package app.patinaandpolish.gamemanager.sevenwondersduel

import app.patinaandpolish.gamemanager.scoring.Score
import app.patinaandpolish.gamemanager.scoring.headline
import app.patinaandpolish.gamemanager.scoring.label
import app.patinaandpolish.gamemanager.scoring.ranked
import java.io.Serializable

enum class Expansion(val title: String) { PANTHEON("Pantheon"), AGORA("Agora") }

/** A line of the score pad. [extra]: for expansion pieces, which can't be picked. */
enum class Line(val title: String, val hint: String? = null, val expansion: Expansion? = null, val extra: Boolean = false) {
    CIVILIAN("Civilian (blue)"),
    SCIENCE("Science (green)", "Points printed on the cards."),
    COMMERCIAL("Commercial (yellow)"),
    GUILDS("Guilds (purple)"),
    WONDERS("Wonders"),
    PROGRESS("Progress tokens", "Mathematics counts itself too."),
    COINS("Coins", "Enter the coins left. Every 3 are worth 1 point."),
    DIVINITIES("Divinities", "Include 1 point per coin left on Astarte.", Expansion.PANTHEON),
    SENATE("Senate", "Points of the Chambers each player controls.", Expansion.AGORA),
    EXTRA_WONDERS("Expansion wonders", "Only wonders you couldn't pick. Add 2 points for each one the Builders Guild should count.", extra = true),
    EXTRA_PROGRESS("Expansion progress tokens", "Only tokens you couldn't pick. Add 3 points for each if the player has Mathematics.", extra = true);

    /** Whether its points can come from picked cards. */
    val pickable get() = Kind.entries.any { it.line == this }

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
    /** Whether the [pickable][Line.pickable] lines come from [owners], not from what was typed. */
    val byCards: Boolean = false,
    /** Which player has each picked piece. */
    val owners: Map<Piece, Int> = emptyMap(),
    /** Whether setup is done. */
    val started: Boolean = false,
) : Serializable {
    val labels get() = players.mapIndexed { i, it -> label(it.name, i) }
    val lines
        get() = Line.entries.filter {
            if (it.extra) byCards && expansions.isNotEmpty() else it.expansion == null || it.expansion in expansions
        }

    /** The [lines] to type. */
    val typedLines get() = lines.filter { !byCards || !it.pickable }
    val supremacies get() = Supremacy.entries.filter { it.expansion == null || it.expansion in expansions }

    /** [supremacy], unless its expansion is no longer in play. */
    val won get() = supremacy?.takeIf { it in supremacies }

    /** The groups to pick from. Cards worth nothing themselves matter only to a guild. */
    val kinds get() = Kind.entries.filter { kind -> kind.line != null || owners.keys.any { it.counts == kind } }

    /** [player] takes [piece], or gives it back. */
    fun tapped(piece: Piece, player: Int) = copy(owners = if (owners[piece] == player) owners - piece else owners + (piece to player))

    private fun count(player: Int, kind: Kind) = owners.count { (piece, owner) -> owner == player && piece.kind == kind }

    /** How many things [guild] scores for: those in the city with the most. Moneylenders counts sets of 3 coins. */
    fun counted(guild: Piece) = players.indices.maxOf { guild.counts?.let { kind -> count(it, kind) } ?: (typed(it, Line.COINS) / 3) }

    /** Points on [line] from the pieces [player] picked. */
    fun picked(player: Int, line: Line) = owners.filter { (piece, owner) -> owner == player && piece.kind.line == line }.keys.sumOf {
        when {
            it.kind == Kind.GUILD -> it.points * counted(it)
            it == Piece.MATHEMATICS -> it.points * count(player, Kind.TOKEN)
            else -> it.points
        }
    }

    /** All the points [player] has from picked pieces. */
    fun picked(player: Int) = Line.entries.sumOf { picked(player, it) }

    private fun points(player: Int, line: Line) = if (byCards && line.pickable) picked(player, line) else line.points(typed(player, line))

    private fun typed(player: Int, line: Line) = players[player].values[line] ?: 0

    fun scores() = players.mapIndexed { i, player ->
        val parts = lines.map { it.title to points(i, it) } +
            ("Military" to (if (i == 0) military else -military).coerceAtLeast(0))
        val temples = if (Expansion.PANTHEON in expansions) listOf("Grand Temples" to TEMPLE_POINTS[player.temples]) else emptyList()
        Score(labels[i], parts + temples, tiebreak = points(i, Line.CIVILIAN))
    }

    fun headline() = won?.let { "${labels[supreme]} wins by ${it.title.lowercase()} supremacy" } ?: headline(ranked(scores()), "blue cards")

    /** A new game with the same players and expansions. */
    fun again() = Game(players.map { Player(it.name) }, expansions)
}
