package app.patinaandpolish.gamemanager.clue

import java.io.Serializable
import kotlin.random.Random

enum class CardSet(val title: String, val suspects: List<String>, val weapons: List<String>, val rooms: List<String>) {
    CLASSIC(
        "Classic Clue (2023)",
        listOf("Miss Scarlett", "Colonel Mustard", "Chef White", "Mayor Green", "Solicitor Peacock", "Professor Plum"),
        listOf("Candlestick", "Dagger", "Lead Pipe", "Revolver", "Rope", "Wrench"),
        listOf("Hall", "Lounge", "Dining Room", "Kitchen", "Ballroom", "Conservatory", "Billiard Room", "Library", "Study"),
    ),
    WINERY(
        "Murder at the Winery",
        listOf("Lady Rosé", "Lord Malbec", "Mayor Merlot", "Professor Prosecco", "Colonel Cabernet", "Chef Chardonnay"),
        listOf("Corkscrew", "Wine Bottle", "Garden Stake", "Grape Vine", "Cheese Knife", "Pruning Shears"),
        listOf("Greenhouse", "Terrace", "Tasting Room", "Barrel Room", "Wine Cellar", "Bottling Room", "Dining Room", "Lounge", "Grand Hall"),
    );

    val categories get() = listOf("Suspects" to suspects, "Weapons" to weapons, "Rooms" to rooms)

    /** All of them, in the order of the categories. */
    val cards get() = suspects + weapons + rooms
}

/** The user is always player 0. */
const val ME = 0

/** Players are indexes into [Game.players]. [shown] is only known when I made the suggestion. */
data class Suggestion(val suggester: Int, val cards: List<String>, val disprover: Int?, val shown: String? = null) : Serializable {
    /** Everyone asked before the disprover, or everyone else if nobody disproved. */
    fun passers(playerCount: Int): List<Int> =
        (1 until playerCount).map { (suggester + it) % playerCount }.takeWhile { it != disprover }

    private companion object { const val serialVersionUID = 1L }
}

/** Something I worked out myself: whether the card is at [place], a player or [SOLUTION]. */
data class Deduction(val place: Int, val card: String, val holds: Boolean) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}

/**
 * [players] are in seat (turn) order. [sizes] is how many cards each has; if null, [firstDealt] got the first card of an
 * even deal, or nobody remembers who did.
 */
data class Game(
    val cardSet: CardSet,
    val players: List<String>,
    val hand: Set<String>,
    val suggestions: List<Suggestion> = emptyList(),
    val firstDealt: Int? = null, // missing in older saves
    val sizes: List<Int>? = null, // missing in older saves
    val deductions: List<Deduction> = emptyList(), // missing in older saves, see readResolve
) : Serializable {
    operator fun plus(s: Suggestion) = copy(suggestions = suggestions + s)

    /** Whose turn it probably is: the player after the last one to suggest, or me at the start. */
    val nextSuggester get() = suggestions.lastOrNull()?.let { (it.suggester + 1) % players.size } ?: ME

    /** Suggestions are numbered from 1, the way people see them. */
    fun with(number: Int, s: Suggestion) = copy(suggestions = suggestions.mapIndexed { i, old -> if (i + 1 == number) s else old })
    fun without(vararg numbers: Int) = copy(suggestions = suggestions.filterIndexed { i, _ -> i + 1 !in numbers })

    /** Adds my deduction, instead of any other about the same place and card. */
    fun deduce(d: Deduction) = copy(deductions = deductions.filter { it.place != d.place || it.card != d.card } + d)
    fun forget(d: Deduction) = copy(deductions = deductions - d)

    /** Whether any suggestion or deduction involves the player, who then can't be removed. */
    fun mentions(player: Int) =
        suggestions.any { it.suggester == player || it.disprover == player } || deductions.any { it.place == player }

    /** Corrects the setup. [seats]: each new player's old index, or null if they are new. Suggestions and deductions follow their players. */
    fun reseat(players: List<String>, seats: List<Int?>, hand: Set<String>, firstDealt: Int?, sizes: List<Int>?): Game {
        fun moved(old: Int) = seats.indexOf(old).also { require(it >= 0) { "Player $old is in a suggestion or deduction" } }
        return copy(
            players = players, hand = hand, firstDealt = firstDealt, sizes = sizes,
            suggestions = suggestions.map { it.copy(suggester = moved(it.suggester), disprover = it.disprover?.let(::moved)) },
            deductions = deductions.map { if (it.place == SOLUTION) it else it.copy(place = moved(it.place)) },
        )
    }

    /** Loading an older save leaves null where it had no deductions, whatever the type says. */
    @Suppress("SENSELESS_COMPARISON", "unused")
    private fun readResolve(): Any = if (deductions == null) copy(deductions = emptyList()) else this

    private companion object { const val serialVersionUID = 1L }
}

/** The solution is set aside and everything else is dealt out. */
const val DEALT = 18

/**
 * Every possible number of cards per player: the [exact] ones if given, or else whoever is dealt first, and those after
 * them, get the extras.
 */
fun handSizes(players: Int, firstDealt: Int?, exact: List<Int>? = null): List<List<Int>> =
    exact?.let(::listOf) ?: (firstDealt?.let(::listOf) ?: (0 until players)).map { first ->
        List(players) { DEALT / players + if ((it - first).mod(players) < DEALT % players) 1 else 0 }
    }.distinct()

/** What one suggestion tells us. */
sealed interface Outcome {
    data object Undisproved : Outcome
    data object Mine : Outcome // I disproved it
    data class Shown(val card: String, val doubtful: Boolean) : Outcome // to me
    data class Holds(val certain: List<String>, val doubtful: List<String>) : Outcome // so the disproof is explained
    data class Maybe(val cards: List<String>) : Outcome // showed one of these
    data object Impossible : Outcome // the disprover can't have any of them
}

/** One suggestion as people see it: numbered from 1. [suspect]: see [Knowledge.suspects]. */
data class Entry(val number: Int, val suggestion: Suggestion, val outcome: Outcome, val suspect: Boolean)

/**
 * Why a mark says what it does. [entries]: the numbers of the suggestions it rests on. [hand]: whether it rests on my
 * hand. [doubtful]: as in [Mark]. [deductions]: those of mine it rests on.
 */
data class Explanation(
    val verdict: String, val reason: String, val entries: List<Int> = emptyList(), val hand: Boolean = false, val doubtful: Boolean = false,
    val deductions: List<Deduction> = emptyList(),
)

/**
 * What is known about whether a player has a card: they do, they don't, or null if it can't be worked out.
 *
 * [doubtful]: it can't be worked out without a suggestion that may be the mistake behind a contradiction.
 * [chance] (0..1): how likely they have it, only if that is open and a disproof points at the card.
 */
data class Mark(val holds: Boolean?, val doubtful: Boolean = false, val chance: Double? = null)

/** What follows about a card. [doubtful]: as in [Mark]. */
sealed interface CardStatus {
    val doubtful: Boolean

    data class Solution(override val doubtful: Boolean) : CardStatus
    data class Held(val by: Int, override val doubtful: Boolean) : CardStatus

    /**
     * [chance] (0..1) is that it's the solution, or null if no deal fits. Exactly 0 means it can't be, though its holder
     * is unknown.
     */
    data class Open(val chance: Double?) : CardStatus { override val doubtful = false }
}

/**
 * What a game's entries tell us, even while they contradict each other. Whatever holds without the suspects is then
 * certain, and what only follows with them is in doubt. Every answer goes by that, so they agree.
 *
 * @param unsaved the number of a suggestion still being entered, which [contradiction] then calls "this guess".
 */
class Knowledge(val game: Game, private val unsaved: Int? = null) {
    private val players = game.players.indices
    private val numbered = game.suggestions.withIndex().associate { (i, s) -> i + 1 to s }

    /** What follows if every entry is right. */
    private val all = Proof(game, numbered, unsaved)

    /** Why the entries cannot all be right, citing them as #1, #2... where possible, or null. */
    val contradiction: String? get() = all.contradiction

    val conflict get() = contradiction != null

    /** Numbers of the suggestions that, if wrong, would each explain the contradiction on their own. */
    val suspects: List<Int> by lazy {
        if (!conflict) emptyList()
        else numbered.keys.filter { without(listOf(it)).contradiction == null }
    }

    private fun without(numbers: Collection<Int>) = Proof(game, numbered - numbers.toSet(), unsaved)

    /** What follows without any suspect, or from my hand and deductions alone if no single one explains the contradiction. */
    private val certain: Proof by lazy { if (!conflict) all else without(suspects.ifEmpty { numbered.keys }) }

    fun mark(player: Int, card: String): Mark {
        val known = known(player, card)
        if (known.holds != null || certain.pointingAt(player, card).isEmpty()) return known
        return known.copy(chance = certain.chance(player, card))
    }

    /** The [mark] without its chance. */
    private fun known(player: Int, card: String): Mark =
        certain.holds(player, card)?.let { Mark(it) } ?: all.rule(player, card)?.let { Mark(it, doubtful = true) } ?: Mark(null)

    fun status(card: String): CardStatus {
        val holder = players.firstOrNull { known(it, card).holds == true }
        return when {
            certain.isSolution(card) -> CardStatus.Solution(doubtful = false)
            holder != null -> CardStatus.Held(holder, known(holder, card).doubtful)
            isRivalSolution(card) -> CardStatus.Solution(doubtful = true)
            else -> CardStatus.Open(certain.chance(SOLUTION, card))
        }
    }

    /** Whether the card is only the solution if the suspects are right, and no other is for certain. */
    private fun isRivalSolution(card: String) =
        all.ruledSolution(card) && game.cardSet.categories.first { card in it.second }.second.none(certain::isSolution)

    /** Holders and solution cards worked out or no longer in doubt since [old], leaving out cards I was simply shown or deduced myself. */
    fun deducedSince(old: Knowledge): List<String> {
        if (conflict) return emptyList()
        val seen = game.suggestions.map { it.disprover to it.shown }.toSet()
        val mine = game.deductions.filter { it.holds }.map { it.place to it.card }.toSet()
        return game.cardSet.cards.mapNotNull { card ->
            val status = status(card)
            when {
                status == old.status(card) -> null
                status is CardStatus.Solution && (SOLUTION to card) !in mine -> solutionIs(card)
                status is CardStatus.Held && (status.by to card) !in seen + mine -> game.has(status.by, card)
                else -> null
            }
        }
    }

    /** One per suggestion, in order. */
    val entries: List<Entry> by lazy { numbered.map { (number, s) -> Entry(number, s, outcome(s), number in suspects) } }

    private fun outcome(s: Suggestion): Outcome {
        if (s.disprover == null) return Outcome.Undisproved
        if (s.shown != null) return Outcome.Shown(s.shown, known(s.disprover, s.shown).doubtful)
        if (s.disprover == ME && s.cards.any { it in game.hand }) return Outcome.Mine
        val marks = s.cards.associateWith { known(s.disprover, it) }
        val (doubtful, certain) = s.cards.filter { marks.getValue(it).holds == true }.partition { marks.getValue(it).doubtful }
        val open = s.cards.filter { marks.getValue(it).holds == null }
        return when {
            certain.isNotEmpty() || doubtful.isNotEmpty() -> Outcome.Holds(certain, doubtful)
            open.isNotEmpty() -> Outcome.Maybe(open)
            else -> Outcome.Impossible
        }
    }

    /** The chance (0..1) that these cards are the whole solution, counted exactly, or null if no deal fits. */
    fun accusationChance(cards: List<String>): Double? = all.solutionChance(cards)

    /** Whether it is still open if the card is at [place], a player or [SOLUTION], so that I may add a [Deduction]. */
    fun canDeduce(place: Int, card: String): Boolean =
        if (place == SOLUTION) (status(card) as? CardStatus.Open)?.let { it.chance != 0.0 } == true
        else known(place, card).holds == null

    /** Why [mark] says what it does, or what is known if it can't say. */
    fun explain(player: Int, card: String): Explanation {
        val mark = known(player, card)
        if (mark.holds != null) {
            val verdict = if (mark.holds) game.has(player, card) else game.lacks(player, card)
            return explanation(verdict, proof(mark.doubtful).reason(player, card), mark.doubtful)
        }
        val pointing = certain.pointingAt(player, card)
        return Explanation(game.mayHave(player, card), openReason(certain.chance(player, card), pointing), pointing)
    }

    /** Whether the card is the solution, and why. */
    fun explainSolution(card: String): Explanation = when (val status = status(card)) {
        is CardStatus.Solution -> explanation(solutionIs(card), proof(status.doubtful).solutionReason(card), status.doubtful)
        is CardStatus.Held -> explain(status.by, card).let { it.copy(verdict = solutionIsNot(card), reason = "${it.verdict}. ${it.reason}") }
        is CardStatus.Open ->
            if (status.chance == 0.0) explanation(solutionIsNot(card), certain.ruledOutReason(card), doubtful = false)
            else Explanation(solutionMayBe(card), openReason(status.chance))
    }

    /** Where to look for the reason behind something [doubtful], or certain. */
    private fun proof(doubtful: Boolean) = if (doubtful) all else certain

    /** Without a [reason], it was found by counting. */
    private fun explanation(verdict: String, reason: Reason?, doubtful: Boolean): Explanation {
        val why = reason?.why.orEmpty()
        val deductions = game.deductions.filterIndexed { i, _ -> deduction(i) in why }
        return Explanation(verdict, reason?.text ?: COUNTED, why.filter { it > HAND }.sorted(), HAND in why, doubtful, deductions)
    }

    /** Random deals that fit, as in [Deals.sample], or null if none do. */
    fun sample(count: Int, random: Random): List<Deal>? = all.sample(count, random)
}
