package com.lilott8apps.cluevalidator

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
) : Serializable {
    operator fun plus(s: Suggestion) = copy(suggestions = suggestions + s)

    /** Whose turn it probably is: the player after the last one to suggest, or me at the start. */
    val nextSuggester get() = suggestions.lastOrNull()?.let { (it.suggester + 1) % players.size } ?: ME

    /** Suggestions are numbered from 1, the way people see them. */
    fun with(number: Int, s: Suggestion) = copy(suggestions = suggestions.mapIndexed { i, old -> if (i + 1 == number) s else old })
    fun without(vararg numbers: Int) = copy(suggestions = suggestions.filterIndexed { i, _ -> i + 1 !in numbers })

    /** Whether any suggestion involves the player, who then can't be removed. */
    fun mentions(player: Int) = suggestions.any { it.suggester == player || it.disprover == player }

    /** Corrects the setup. [seats]: each new player's old index, or null if they are new. Suggestions follow their players. */
    fun reseat(players: List<String>, seats: List<Int?>, hand: Set<String>, firstDealt: Int?, sizes: List<Int>?): Game {
        fun moved(old: Int) = seats.indexOf(old).also { require(it >= 0) { "Player $old is in a suggestion" } }
        return copy(
            players = players, hand = hand, firstDealt = firstDealt, sizes = sizes,
            suggestions = suggestions.map { it.copy(suggester = moved(it.suggester), disprover = it.disprover?.let(::moved)) },
        )
    }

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
 * hand. [doubtful]: as in [Mark].
 */
data class Explanation(
    val verdict: String, val reason: String, val entries: List<Int> = emptyList(), val hand: Boolean = false, val doubtful: Boolean = false,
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
 * Everything that follows from a game's hand and suggestions, recomputed from scratch each time.
 *
 * Simple rules come first, because they can say why. Counting the deals that remain then finds whatever they miss.
 *
 * While the entries contradict each other, whatever holds without the suspects is certain, and what only follows with
 * them is in doubt. [mark], [status], [explain] and [entries] all go by that, so they agree.
 *
 * @param ignored numbers of suggestions to leave out. The rest keep their numbers.
 * @param unsaved the number of a suggestion still being entered, which [contradiction] then calls "this guess".
 */
class Knowledge private constructor(val game: Game, private val ignored: Set<Int>, private val unsaved: Int?) {
    constructor(game: Game, unsaved: Int? = null) : this(game, emptySet(), unsaved)

    /** The suggestions that count, by number. */
    private val used = game.suggestions.withIndex().associate { (i, s) -> i + 1 to s } - ignored

    private val players = game.players.indices
    private val categories = game.cardSet.categories
    private val facts = mutableMapOf<Pair<Int, String>, Fact>()
    private val solutions = mutableMapOf<List<String>, Solved>()

    /** The first reason the rules found why the entries cannot all be right. */
    private var clash: String? = null

    /** The deals that fit, unless the rules already found a clash. */
    private val deals: Deals? by lazy { if (clash != null) null else deals() }

    /** [solution]: cards to take as the solution. */
    private fun deals(solution: List<String> = emptyList()) =
        Deals(
            categories.map { it.second },
            // A hand that fits no even deal can only come from an older save, so don't hold it against the entries.
            handSizes(players.count(), game.firstDealt, game.sizes).filter { it[ME] == game.hand.size },
            categories.flatMap { (_, cards) -> cards.map { card -> card to places(card, cards).filter { it == SOLUTION || card !in solution } } }.toMap(),
            used.values.mapNotNull { s ->
                if (s.disprover == null || s.shown != null) null else s.disprover to s.cards.filter { rule(s.disprover, it) != false }.toSet()
            },
        )

    /** Where the rules allow a card to be. */
    private fun places(card: String, category: List<String>): List<Int> =
        ruledHolder(card)?.let(::listOf)
            ?: (players.filter { rule(it, card) == null } + listOf(SOLUTION).filter { (solutions[category]?.card ?: card) == card })

    /** Why the entries cannot all be right, citing them as #1, #2... where possible, or null. */
    val contradiction: String? by lazy {
        clash ?: "No way of dealing the cards fits all of these entries.".takeIf { !deals!!.any }
    }

    val conflict get() = contradiction != null

    /** Numbers of the suggestions that, if wrong, would each explain the contradiction on their own. */
    val suspects: List<Int> by lazy {
        if (!conflict) emptyList()
        else used.keys.filter { !without(listOf(it)).conflict }
    }

    private fun without(numbers: Collection<Int>) = Knowledge(game, ignored + numbers, unsaved)

    /** What is left when every suspect is ignored, or every suggestion if no single one explains the contradiction. */
    private val settled: Knowledge by lazy { if (!conflict) this else without(suspects.ifEmpty { used.keys }) }

    fun mark(player: Int, card: String): Mark {
        val known = known(player, card)
        if (known.holds != null || settled.pointingAt(player, card).isEmpty()) return known
        return known.copy(chance = settled.counted?.share(player, card))
    }

    /** The [mark] without its chance. */
    private fun known(player: Int, card: String): Mark =
        settled.proven(player, card)?.let { Mark(it) } ?: rule(player, card)?.let { Mark(it, doubtful = true) } ?: Mark(null)

    fun status(card: String): CardStatus {
        val holder = players.firstOrNull { known(it, card).holds == true }
        return when {
            settled.provenSolution(card) -> CardStatus.Solution(doubtful = false)
            holder != null -> CardStatus.Held(holder, known(holder, card).doubtful)
            isRivalSolution(card) -> CardStatus.Solution(doubtful = true)
            else -> CardStatus.Open(settled.counted?.share(SOLUTION, card))
        }
    }

    /** Whether the card is only the solution if the suspects are right, and no other is for certain. */
    private fun isRivalSolution(card: String) =
        solutions.any { (category, solved) -> solved.card == card && category.none { settled.provenSolution(it) } }

    /** What these entries prove, without regard to a contradiction. */
    private fun proven(player: Int, card: String): Boolean? = rule(player, card) ?: counted?.certain(player, card)

    private fun provenSolution(card: String) = solutions.values.any { it.card == card } || counted?.certain(SOLUTION, card) == true

    /** The deals, if any fit. */
    private val counted get() = deals?.takeIf { it.any }

    /** What the rules alone say, for use while they are still running. */
    private fun rule(player: Int, card: String): Boolean? = facts[player to card]?.value

    private fun ruledHolder(card: String): Int? = players.firstOrNull { rule(it, card) == true }

    /** Holders and solution cards worked out or no longer in doubt since [old], leaving out cards I was simply shown. */
    fun deducedSince(old: Knowledge): List<String> {
        if (conflict) return emptyList()
        val seen = game.suggestions.map { it.disprover to it.shown }.toSet()
        return game.cardSet.cards.mapNotNull { card ->
            val status = status(card)
            when {
                status == old.status(card) -> null
                status is CardStatus.Solution -> solutionIs(card)
                status is CardStatus.Held && (status.by to card) !in seen -> game.has(status.by, card)
                else -> null
            }
        }
    }

    /** One per suggestion, in order. */
    val entries: List<Entry> by lazy { used.map { (number, s) -> Entry(number, s, outcome(s), number in suspects) } }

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

    /** Numbers of the disproofs by the player that may have shown the card. */
    private fun pointingAt(player: Int, card: String): List<Int> =
        entries.filter { it.suggestion.disprover == player && it.outcome is Outcome.Maybe && card in it.outcome.cards }.map { it.number }

    /** The chance (0..1) that these cards are the whole solution, counted exactly, or null if no deal fits. */
    fun accusationChance(cards: List<String>): Double? = counted?.let { deals(cards).total.toDouble() / it.total }

    /** Why [mark] says what it does, or what is known if it can't say. */
    fun explain(player: Int, card: String): Explanation {
        val mark = known(player, card)
        if (mark.holds != null) {
            val verdict = if (mark.holds) game.has(player, card) else game.lacks(player, card)
            val fact = (if (mark.doubtful) this else settled).facts[player to card]
            return explanation(verdict, fact?.reason?.invoke(), fact?.why, mark.doubtful)
        }
        val pointing = settled.pointingAt(player, card)
        return Explanation(
            "${game.name(player)} may have $card",
            listOfNotNull(
                settled.counted?.share(player, card)?.let { "That's so in ${share(it)} of the deals that fit." },
                "It may be the card shown in ${either(pointing.map { "#$it" })}.".takeIf { pointing.isNotEmpty() },
            ).joinToString(" "),
            pointing,
        )
    }

    /** Whether the card is the solution, and why. */
    fun explainSolution(card: String): Explanation = when (val status = status(card)) {
        is CardStatus.Solution -> (if (status.doubtful) this else settled).solutions.values.find { it.card == card }
            .let { explanation(solutionIs(card), it?.reason, it?.why, status.doubtful) }
        is CardStatus.Held -> explain(status.by, card).let { it.copy(verdict = "$card isn't the solution", reason = "${it.verdict}. ${it.reason}") }
        is CardStatus.Open -> when (status.chance) {
            null -> Explanation("$card may be the solution", "The entries contradict each other, so there are no chances to show.")
            0.0 -> Explanation("$card isn't the solution", COUNTED)
            else -> Explanation("$card may be the solution", "That's so in ${share(status.chance)} of the deals that fit.")
        }
    }

    /** Without a [reason], it was found by counting. */
    private fun explanation(verdict: String, reason: String?, why: Set<Int>?, doubtful: Boolean) =
        Explanation(verdict, reason ?: COUNTED, (why.orEmpty() - HAND).sorted(), HAND in why.orEmpty(), doubtful)

    /** Random deals that fit, as in [Deals.sample], or null if none do. */
    fun sample(count: Int, random: Random): List<Deal>? = counted?.sample(count, random)

    init {
        game.cardSet.cards.forEach { learn(ME, it, it in game.hand, setOf(HAND)) { if (it in game.hand) "It's in your hand." else "It isn't in your hand." } }
        for ((number, s) in used) {
            for (p in s.passers(players.count())) s.cards.forEach { learn(p, it, false, setOf(number)) { "${game.name(p)} passed on ${called(number)}." } }
            if (s.disprover != null && s.shown != null) {
                learn(s.disprover, s.shown, true, setOf(number)) { "${game.name(s.disprover)} showed it to you in ${called(number)}." }
            }
        }
        do {
            val before = facts.size + solutions.size
            used.forEach { (number, s) -> narrow(number, s) }
            categories.forEach { (title, cards) -> solve(title, cards) }
        } while (facts.size + solutions.size > before)
    }

    private fun learn(player: Int, card: String, value: Boolean, why: Set<Int>, reason: () -> String) {
        val old = facts.putIfAbsent(player to card, Fact(value, why, reason))
        if (old != null) {
            if (old.value != value) {
                val (has, hasNot) = if (value) why to old.why else old.why to why
                contradict("${game.name(player)} must have $card (${cite(has)}), but can't (${cite(hasNot)}).")
            }
        } else if (value) {
            players.filter { it != player }.forEach { learn(it, card, false, why) { "${game.has(player, "it")}." } }
        }
    }

    private fun narrow(number: Int, s: Suggestion) {
        val disprover = s.disprover ?: return
        val (left, out) = s.cards.partition { rule(disprover, it) != false }
        if (left.isEmpty()) {
            val reasons = out.map { "$it (${cite(why(disprover, it))})" }
            contradict("${game.name(disprover)} disproved ${called(number)}, but can't have ${either(reasons)}.")
        }
        if (left.size == 1) {
            learn(disprover, left.single(), true, out.flatMap { why(disprover, it) }.toSet() + number) {
                "${game.name(disprover)} disproved ${called(number)}, but can't have ${either(out)}."
            }
        }
    }

    private fun solve(title: String, category: List<String>) {
        val held = category.filter { ruledHolder(it) != null }
        val unholdable = category.filter { card -> players.all { rule(it, card) == false } }
        val heldWhy = held.flatMap { why(ruledHolder(it)!!, it) }.toSet()
        fun nobodyWhy(card: String) = players.flatMap { why(it, card) }.toSet()

        if (held.size == category.size) {
            contradict("All the ${title.lowercase()} are in someone's hand (${cite(heldWhy)}), leaving none for the solution.")
        }
        if (unholdable.size > 1) {
            val reasons = unholdable.map { "$it (${cite(nobodyWhy(it))})" }
            contradict("Nobody can have ${either(reasons)}, but only one of them can be the solution.")
        }

        val solved = solutions[category]
            ?: unholdable.firstOrNull()?.let { Solved(it, nobodyWhy(it), "Nobody can have it.") }
            ?: (category - held.toSet()).singleOrNull()?.let { Solved(it, heldWhy, "All the other ${title.lowercase()} are in someone's hand.") }
            ?: return
        solutions[category] = solved
        val (found, foundWhy) = solved
        players.forEach { learn(it, found, false, foundWhy) { "It's the solution." } }
        // Every other card in the category was dealt to someone.
        for (card in category - found) {
            val (able, unable) = players.partition { rule(it, card) != false }
            able.singleOrNull()?.let { p -> learn(p, card, true, foundWhy + unable.flatMap { why(it, card) }) { "It isn't the solution, and nobody else can have it." } }
        }
    }

    private fun why(player: Int, card: String) = facts[player to card]?.why.orEmpty()

    private fun called(number: Int) = if (number == unsaved) "this guess" else "#$number"

    private fun cite(why: Set<Int>) =
        ((why - HAND).sorted().map(::called) + listOfNotNull("your hand".takeIf { HAND in why })).joinToString()

    private fun contradict(text: String) {
        if (clash == null) clash = text
    }

    /** [why]: the numbers of the suggestions it follows from, counting from 1, and [HAND]. */
    private class Fact(val value: Boolean, val why: Set<Int>, val reason: () -> String)

    /** [why]: as in [Fact]. */
    private data class Solved(val card: String, val why: Set<Int>, val reason: String)

    private companion object {
        const val HAND = 0
        const val COUNTED = "No other way of dealing the cards fits all the entries together."
    }
}
