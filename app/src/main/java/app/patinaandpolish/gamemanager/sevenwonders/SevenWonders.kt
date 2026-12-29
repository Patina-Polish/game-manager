package app.patinaandpolish.gamemanager.sevenwonders

import app.patinaandpolish.gamemanager.scoring.Score
import app.patinaandpolish.gamemanager.scoring.label
import java.io.Serializable

enum class Expansion(val title: String) { LEADERS("Leaders"), CITIES("Cities"), ARMADA("Armada"), EDIFICE("Edifice") }

/** A line of the score pad that is one number. Science has its own entry. [extra]: only when picking cards. */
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
    EDIFICE_DEBT("Edifice debt", "Enter the points lost to Edifice debt tokens. They are subtracted.", Expansion.EDIFICE, extra = true);

    /** Whether its points are worked out when picking cards. */
    val pickable get() = this == MILITARY || this == WONDER || this == FLEET || this == EDIFICE || Kind.entries.any { it.line == this }

    fun points(entered: Int) = when (this) {
        COINS -> entered / 3
        DEBT, EDIFICE_DEBT -> -entered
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
    /** What the leader buried at each stage cost. */
    val buried: Map<Int, Int> = emptyMap(),
    val stages: Int = 0,
    val finished: Boolean = false,
    val tokens: Map<Token, Int> = emptyMap(),
    /** How many black cards, leaders and islands they have that aren't listed. */
    val others: Map<Kind, Int> = emptyMap(),
    /** The spaces their fleets reached, up to [LAST_SPACE]. */
    val blueFleet: Int = 0,
    val yellowFleet: Int = 0,
    /** How many participation pawns they have from each of the [AGES]. */
    val pawns: Map<Int, Int> = emptyMap(),
) : Serializable {
    val commercialLevel get() = COMMERCIAL_LEVELS[yellowFleet]
    val coins get() = values[Line.COINS] ?: 0
    fun count(token: Token) = tokens[token] ?: 0
    val victories get() = (Token.entries - Token.DEFEAT).sumOf(::count)
    fun count(kind: Kind) = cards.count { it.kind == kind } + (others[kind] ?: 0)

    /** How many complete sets of [kinds] they have. */
    fun sets(vararg kinds: Kind) = kinds.minOf(::count)

    /** The stages built that score. */
    private val scoring
        get() = wonder?.stages(night).orEmpty().filterIndexed { i, stage -> i in built && (stage.halves == null || halves[i] == true) }
    val wonderPoints get() = if (wonder == null) values[Line.WONDER] ?: 0 else scoring.sumOf { it.points } + 2 * buried.filterKeys { it in built }.values.sum()
    val wonderSymbols get() = scoring.count { it.symbol }
    val stagesBuilt get() = if (wonder == null) stages else built.size
    val wholeWonder get() = if (wonder == null) finished else built.size == wonder.stages(night).size
    val military get() = tokens.entries.sumOf { (token, count) -> token.points * count }

    /** With this wonder and side. Nothing is built on it yet, unless it is the same one. */
    fun choosing(wonder: Wonder?, night: Boolean) =
        if (wonder == this.wonder && night == this.night) this else copy(wonder = wonder, night = night, built = emptySet(), halves = emptyMap(), buried = emptyMap())

    /** Builds up to [stage], or takes it back if it was the last. */
    fun tapped(stage: Int) = copy(
        built = when {
            stage in built && (wonder?.anyOrder == true || stage == built.max()) -> built - stage
            wonder?.anyOrder == true -> built + stage
            else -> (0..stage).toSet()
        },
    )
}

/** The last space of a fleet's track. */
const val LAST_SPACE = 6

/** What each space of the blue fleet's track is worth, and the commercial level at each of the yellow fleet's. */
val FLEET_POINTS = listOf(0, 1, 2, 4, 6, 8, 10)
val COMMERCIAL_LEVELS = listOf(0, 1, 1, 2, 2, 3, 4)

/** [players] are in seating order. */
data class Game(
    val players: List<Player> = List(MIN_PLAYERS) { Player() },
    val expansions: Set<Expansion> = emptySet(),
    /** Whether the [pickable][Line.pickable] lines and science come from picked cards, wonders and tokens, not from what was typed. */
    val byCards: Boolean = false,
    /** The edifice of each of the [AGES], once chosen. */
    val edifices: Map<Int, Edifice> = emptyMap(),
    /** The ages whose edifice was finished. */
    val finished: Set<Int> = emptySet(),
    /** Whether setup is done. */
    val started: Boolean = false,
) : Serializable {
    val labels get() = players.mapIndexed { i, it -> label(it.name, i) }
    val lines
        get() = Line.entries.filter { (it.expansion == null || it.expansion in expansions) && (byCards || !it.extra) }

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
        val player = inPlay[index]
        return players.size > MIN_PLAYERS && player.cards.isEmpty() && player.others.isEmpty() &&
            player.wonder == null && player.stages == 0 && player.tokens.isEmpty() &&
            player.blueFleet == 0 && player.yellowFleet == 0 && player.pawns.isEmpty() &&
            player.symbols.isEmpty() && player.extraSymbols.isEmpty() && player.values.keys.none { it in lines }
    }

    /** The wonders in play, and any chosen before their expansion was unticked. */
    val wonders get() = Wonder.entries.filter { it.expansion == null || it.expansion in expansions || owner(it) != null }

    /** Who has [wonder]. */
    fun owner(wonder: Wonder) = players.indices.firstOrNull { players[it].wonder == wonder }
    fun canChoose(wonder: Wonder, player: Int) = owner(wonder).let { it == null || it == player }

    /** The kinds of cards in play. */
    val kinds get() = Kind.entries.filter { it.expansion == null || it.expansion in expansions }

    /** The [kind] cards in play, and any picked before a player left. */
    fun cards(kind: Kind) = Card.entries.filter {
        it.kind == kind && expansions.containsAll(it.needs) && (it.copies(players.size) > 0 || holders(it).isNotEmpty())
    }

    /** The players without what is from expansions that aren't ticked, which are kept but don't count. */
    private val inPlay
        get() = players.map { player ->
            val armada = Expansion.ARMADA in expansions
            player.copy(
                cards = player.cards.filter { expansions.containsAll(it.needs) }.toSet(),
                others = player.others.filterKeys { it in kinds },
                blueFleet = if (armada) player.blueFleet else 0,
                yellowFleet = if (armada) player.yellowFleet else 0,
                pawns = if (Expansion.EDIFICE in expansions) player.pawns else emptyMap(),
            )
        }

    private fun neighbors(player: Int) = inPlay.let { all -> listOf(-1, 1).map { all[(player + it).mod(all.size)] } }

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
        val own = inPlay[player]
        val neighbors = neighbors(player)
        card.rule?.let { return it.points(own, neighbors) }
        val cities = when (card.where) {
            Where.OWN -> listOf(own)
            Where.NEIGHBORS -> neighbors
            Where.ALL -> neighbors + own
        }
        return card.points * when {
            card.countsStages -> cities.sumOf { it.stagesBuilt }
            card.counts.isNotEmpty() -> cities.sumOf { city -> card.counts.sumOf(city::count) }
            else -> 1
        }
    }

    /** Points on [line] from what [player] picked. */
    fun picked(player: Int, line: Line) = when (line) {
        Line.MILITARY -> players[player].military
        Line.WONDER -> players[player].wonderPoints
        Line.FLEET -> FLEET_POINTS[inPlay[player].blueFleet]
        Line.EDIFICE -> AGES.sumOf { edifice(player, it) }
        else -> inPlay[player].cards.filter { it.kind.line == line }.sumOf { points(player, it) }
    }

    /** What [player]'s pawns from [age] earn. */
    fun edifice(player: Int, age: Int): Int {
        val edifice = edifices[age]?.takeIf { age in finished } ?: return 0
        val own = inPlay[player]
        val pawns = own.pawns[age] ?: 0
        return if (edifice == Edifice.AGORA) agora(player, pawns) else pawns * edifice.reward(own)
    }

    /** The best of [player]'s guilds, [times] more. The Scientists Guild gives another symbol, for what that adds to science. */
    private fun agora(player: Int, times: Int): Int {
        val guilds = inPlay[player].cards.filter { it.kind == Kind.GUILD }
        val best = guilds.maxOfOrNull { points(player, it) } ?: 0
        val symbols = if (Card.SCIENTISTS_GUILD in guilds) 0..times else 0..0
        return symbols.maxOf { science(player, more = it) - science(player) + (times - it) * best }
    }

    /** All the points [player] has from what they picked but [Line.MILITARY], with science. */
    fun picked(player: Int) = (lines - Line.MILITARY).sumOf { picked(player, it) } + science(player)

    /** [more]: extra symbols of the player's choice. */
    fun science(index: Int, more: Int = 0): Int {
        val player = inPlay[index]
        fun count(symbol: Symbol) = if (!byCards) player.symbols[symbol] ?: 0 else {
            (player.extraSymbols[symbol] ?: 0) + player.cards.count { it.symbol == symbol } + if (symbol == Symbol.ANY) player.wonderSymbols else 0
        }
        val aristotle = if (byCards) Card.ARISTOTLE in player.cards else player.aristotle && Expansion.LEADERS in expansions
        val cards = if (byCards) player.cards else emptySet()
        return science(
            count(Symbol.TABLET), count(Symbol.COMPASS), count(Symbol.GEAR), count(Symbol.ANY) + more, perSet = if (aristotle) 10 else 7,
            copies = listOf(Card.PIGEONHOLE, Card.BAND_OF_SPIES, Card.TORTURE_CHAMBER).count { it in cards },
            copyable = neighbors(index).flatMap { it.cards }.filter { it.kind == Kind.SCIENCE }.mapNotNull { it.symbol }.toSet(),
            swap = Card.AGANICE in cards, most = MOST_SYMBOLS.count { it in cards },
        )
    }

    fun scores() = players.mapIndexed { i, player ->
        val parts = lines.map { it.title to if (byCards && it.pickable) picked(i, it) else it.points(player.values[it] ?: 0) } + ("Science" to science(i))
        Score(labels[i], parts, tiebreak = player.values[Line.COINS] ?: 0)
    }

    /** A new game with the same players and expansions. */
    fun again() = Game(players.map { Player(it.name) }, expansions)
}

private const val MIN_PLAYERS = 3

/** Each adds a symbol its owner has the most of. */
private val MOST_SYMBOLS =
    listOf(Card.ENHEDUANIA, Card.CABINET_OF_EXPLORERS, Card.NAVIGATION_FIRM, Card.CIRCLE_OF_CAPTAINS, Card.EMERALD_ARCHIPELAGO)

/**
 * The squares of the counts, plus [perSet] for each set of three, with these symbols where they score most:
 * [any]: of the player's choice. [copies]: each one of the [copyable] symbols. [swap]: one symbol may become another.
 * [most]: each one more of a symbol there is the most of, added last.
 */
fun science(
    tablets: Int, compasses: Int, gears: Int, any: Int = 0, perSet: Int = 7,
    copies: Int = 0, copyable: Set<Symbol> = emptySet(), swap: Boolean = false, most: Int = 0,
): Int {
    val all = 0..2 // tablet, compass, gear
    fun List<Int>.plus(symbol: Int, count: Int = 1) = mapIndexed { i, it -> if (i == symbol) it + count else it }

    /** Every way the counts could end up. */
    var ways = (0..any).flatMap { t -> (0..any - t).map { c -> listOf(tablets + t, compasses + c, gears + any - t - c) } }.toSet()
    if (copyable.isNotEmpty()) repeat(copies) { ways = ways.flatMap { way -> copyable.map { way.plus(it.ordinal) } }.toSet() }
    if (swap) ways = ways + ways.flatMap { way -> all.filter { way[it] > 0 }.flatMap { from -> all.map { way.plus(from, -1).plus(it) } } }
    repeat(most) { ways = ways.flatMap { way -> all.filter { way[it] == way.max() }.map { way.plus(it) } }.toSet() }
    return ways.maxOf { way -> way.sumOf { it * it } + perSet * way.min() }
}
