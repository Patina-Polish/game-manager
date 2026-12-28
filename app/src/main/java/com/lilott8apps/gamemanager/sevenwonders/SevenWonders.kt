package com.lilott8apps.gamemanager.sevenwonders

import com.lilott8apps.gamemanager.scoring.Score
import com.lilott8apps.gamemanager.scoring.label
import java.io.Serializable

enum class Expansion(val title: String) { LEADERS("Leaders"), CITIES("Cities"), ARMADA("Armada"), EDIFICE("Edifice") }

/** A line of the score pad that is one number. Science has its own entry. [extra]: for expansion cards, which can't be picked. */
enum class Line(
    val title: String, val hint: String? = null, val expansion: Expansion? = null, val negative: Boolean = false, val extra: Boolean = false,
) {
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
    EDIFICE("Edifice", "Participation pawns minus Edifice debt tokens.", Expansion.EDIFICE, negative = true),
    EXTRA("Expansion cards", "Blue, yellow and purple cards you couldn't pick. Add what picked cards score for any cards you couldn't pick.", extra = true);

    /** Whether its points are worked out when picking cards. */
    val pickable get() = this == MILITARY || this == WONDER || Kind.entries.any { it.line == this }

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
    /** The cards picked. */
    val cards: Set<Card> = emptySet(),
    /** Symbols that aren't from picked cards or [wonder]. */
    val extraSymbols: Map<Symbol, Int> = emptyMap(),
    /** Null for one that isn't listed. Then its points are typed, and [stages] and [finished] say what is built. */
    val wonder: Wonder? = null,
    val night: Boolean = false,
    /** Which stages of [wonder] are built, from 0. */
    val built: Set<Int> = emptySet(),
    /** For stages with halves, whether the first was built. */
    val halves: Map<Int, Boolean> = emptyMap(),
    val stages: Int = 0,
    val finished: Boolean = false,
    val tokens: Map<Token, Int> = emptyMap(),
) : Serializable {
    /** The stages built that score. */
    private val scoring
        get() = wonder?.stages(night).orEmpty().filterIndexed { i, stage -> i in built && (stage.halves == null || halves[i] == true) }
    val wonderPoints get() = if (wonder == null) values[Line.WONDER] ?: 0 else scoring.sumOf { it.points }
    val wonderSymbols get() = scoring.count { it.symbol }
    val stagesBuilt get() = if (wonder == null) stages else built.size
    val wholeWonder get() = if (wonder == null) finished else built.size == wonder.stages(night).size
    val military get() = tokens.entries.sumOf { (token, count) -> token.points * count }

    /** With this wonder and side. Nothing is built on it yet, unless it is the same one. */
    fun choosing(wonder: Wonder?, night: Boolean) =
        if (wonder == this.wonder && night == this.night) this else copy(wonder = wonder, night = night, built = emptySet(), halves = emptyMap())

    /** Builds up to [stage], or takes it back if it was the last. */
    fun tapped(stage: Int) = copy(
        built = when {
            stage in built && (wonder?.anyOrder == true || stage == built.max()) -> built - stage
            wonder?.anyOrder == true -> built + stage
            else -> (0..stage).toSet()
        },
    )
}

/** [players] are in seating order. */
data class Game(
    val players: List<Player> = List(MIN_PLAYERS) { Player() },
    val expansions: Set<Expansion> = emptySet(),
    /** Whether the [pickable][Line.pickable] lines and science come from picked cards, wonders and tokens, not from what was typed. */
    val byCards: Boolean = false,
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

    /** A player with cards, a wonder or with scores on the sheet stays. */
    fun canRemove(index: Int): Boolean {
        val player = players[index]
        return players.size > MIN_PLAYERS && player.cards.isEmpty() && player.wonder == null && player.stages == 0 && player.tokens.isEmpty() &&
            player.symbols.isEmpty() && player.extraSymbols.isEmpty() && player.values.keys.none { it in lines }
    }

    /** The wonders in play, and any chosen before their expansion was unticked. */
    val wonders get() = Wonder.entries.filter { it.expansion == null || it.expansion in expansions || owner(it) != null }

    /** Who has [wonder]. */
    fun owner(wonder: Wonder) = players.indices.firstOrNull { players[it].wonder == wonder }
    fun canChoose(wonder: Wonder, player: Int) = owner(wonder).let { it == null || it == player }

    /** The [kind] cards in play, and any picked before a player left. */
    fun cards(kind: Kind) = Card.entries.filter { it.kind == kind && (it.copies(players.size) > 0 || holders(it).isNotEmpty()) }

    /** Who has [card]. */
    fun holders(card: Card) = players.indices.filter { card in players[it].cards }

    /** Whether [player] can take [card] or give it back. */
    fun canTap(card: Card, player: Int) = holders(card).let { player in it || it.size < card.copies(players.size) }

    /** [player] takes [card], or gives it back. */
    fun tapped(card: Card, player: Int) = if (!canTap(card, player)) this else copy(
        players = players.mapIndexed { i, it -> if (i == player) it.copy(cards = if (card in it.cards) it.cards - card else it.cards + card) else it },
    )

    /** What [player] has from [card]. */
    fun points(player: Int, card: Card): Int {
        val own = listOf(players[player])
        val neighbors = listOf(-1, 1).map { players[(player + it).mod(players.size)] }
        val cities = when (card.where) {
            Where.OWN -> own
            Where.NEIGHBORS -> neighbors
            Where.ALL -> own + neighbors
        }
        return card.points * when {
            card == Card.DECORATORS_GUILD -> if (players[player].wholeWonder) 1 else 0
            card.countsStages -> cities.sumOf { it.stagesBuilt }
            card.counts.isNotEmpty() -> cities.sumOf { city -> city.cards.count { it.kind in card.counts } }
            else -> 1
        }
    }

    /** Points on [line] from what [player] picked. */
    fun picked(player: Int, line: Line) = when (line) {
        Line.MILITARY -> players[player].military
        Line.WONDER -> players[player].wonderPoints
        else -> players[player].cards.filter { it.kind.line == line }.sumOf { points(player, it) }
    }

    /** All the points [player] has from cards and the wonder, with science. */
    fun picked(player: Int) = (Line.entries - Line.MILITARY).sumOf { picked(player, it) } + science(players[player])

    fun science(player: Player): Int {
        fun count(symbol: Symbol) = if (!byCards) player.symbols[symbol] ?: 0 else {
            (player.extraSymbols[symbol] ?: 0) + player.cards.count { it.symbol == symbol } + if (symbol == Symbol.ANY) player.wonderSymbols else 0
        }
        val perSet = if (player.aristotle && Expansion.LEADERS in expansions) 10 else 7
        return science(count(Symbol.TABLET), count(Symbol.COMPASS), count(Symbol.GEAR), count(Symbol.ANY), perSet)
    }

    fun scores() = players.mapIndexed { i, player ->
        val parts = lines.map { it.title to if (byCards && it.pickable) picked(i, it) else it.points(player.values[it] ?: 0) } + ("Science" to science(player))
        Score(labels[i], parts, tiebreak = player.values[Line.COINS] ?: 0)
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
