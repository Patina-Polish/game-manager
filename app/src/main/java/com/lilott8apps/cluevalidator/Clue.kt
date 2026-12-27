package com.lilott8apps.cluevalidator

import java.io.Serializable
import kotlin.math.roundToInt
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

/** Every possible number of cards per player: whoever is dealt first, and those after them, get the extras. */
fun handSizes(players: Int, firstDealt: Int?): List<List<Int>> =
    (firstDealt?.let(::listOf) ?: (0 until players)).map { first ->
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

/** Why a mark says what it does. [entries]: the numbers of the suggestions it rests on. [hand]: whether it rests on my hand. */
data class Explanation(val verdict: String, val reason: String, val entries: List<Int> = emptyList(), val hand: Boolean = false)

/** What follows about a card. [doubtful]: it rests on a suggestion that may be the mistake behind a contradiction. */
sealed interface CardStatus {
    val doubtful: Boolean

    data class Solution(override val doubtful: Boolean) : CardStatus
    data class Held(val by: Int, override val doubtful: Boolean) : CardStatus
    data object Open : CardStatus { override val doubtful = false }
}

/**
 * Everything that follows from a game's hand and suggestions, recomputed from scratch each time.
 *
 * Simple rules come first, because they can say why. Counting the deals that remain then finds whatever they miss.
 */
class Knowledge(private val game: Game) {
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
            (game.sizes?.let(::listOf) ?: handSizes(players.count(), game.firstDealt)).filter { it[ME] == game.hand.size },
            categories.flatMap { (_, cards) -> cards.map { card -> card to places(card, cards).filter { it == SOLUTION || card !in solution } } }.toMap(),
            game.suggestions.mapNotNull { s ->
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
        else (1..game.suggestions.size).filter { !Knowledge(game.without(it)).conflict }
    }

    /** What is left when every suspect is ignored, or every suggestion if no single one explains the contradiction. */
    private val settled: Knowledge by lazy {
        if (!conflict) this
        else Knowledge(game.without(*suspects.ifEmpty { (1..game.suggestions.size).toList() }.toIntArray()))
    }

    fun status(card: String): CardStatus {
        val holder = holder(card)
        return when {
            isSolution(card) -> CardStatus.Solution(doubtful = !settled.isSolution(card))
            holder != null -> CardStatus.Held(holder, isDoubtful(holder, card))
            else -> CardStatus.Open
        }
    }

    /** Whether what [holds] says rests on a suspect. */
    fun isDoubtful(player: Int, card: String): Boolean =
        holds(player, card).let { it != null && it != settled.holds(player, card) }

    /** true: holds it. false: does not. null: not certain. See [isDoubtful]. */
    fun holds(player: Int, card: String): Boolean? = rule(player, card) ?: counted?.certain(player, card)

    private fun isSolution(card: String) = solutions.values.any { it.card == card } || counted?.certain(SOLUTION, card) == true

    private fun holder(card: String): Int? = players.firstOrNull { holds(it, card) == true }

    /** The deals, if any fit. */
    private val counted get() = deals?.takeIf { it.any }

    /** What the rules alone say, for use while they are still running. */
    private fun rule(player: Int, card: String): Boolean? = facts[player to card]?.value

    private fun ruledHolder(card: String): Int? = players.firstOrNull { rule(it, card) == true }

    /** Holders and solution cards worked out or no longer in doubt since [old], leaving out cards I was simply shown. */
    fun deducedSince(old: Knowledge): List<String> {
        if (conflict) return emptyList()
        val seen = game.suggestions.map { it.disprover to it.shown }.toSet()
        return categories.flatMap { it.second }.mapNotNull { card ->
            val status = status(card)
            when {
                status == old.status(card) -> null
                status is CardStatus.Solution -> "$card is the solution"
                status is CardStatus.Held && (status.by to card) !in seen -> "${name(status.by)} has $card"
                else -> null
            }
        }
    }

    /** One per suggestion, in order. */
    val entries: List<Entry> by lazy {
        game.suggestions.mapIndexed { i, s -> Entry(i + 1, s, outcome(s), i + 1 in suspects) }
    }

    private fun outcome(s: Suggestion): Outcome {
        if (s.disprover == null) return Outcome.Undisproved
        if (s.shown != null) return Outcome.Shown(s.shown, isDoubtful(s.disprover, s.shown))
        if (s.disprover == ME && s.cards.any { it in game.hand }) return Outcome.Mine
        val (doubtful, certain) = s.cards.filter { holds(s.disprover, it) == true }.partition { isDoubtful(s.disprover, it) }
        val open = s.cards.filter { holds(s.disprover, it) == null }
        return when {
            certain.isNotEmpty() || doubtful.isNotEmpty() -> Outcome.Holds(certain, doubtful)
            open.isNotEmpty() -> Outcome.Maybe(open)
            else -> Outcome.Impossible
        }
    }

    /**
     * The chance (0..1) that the player has the card, if a disproof points at it and nothing is certain; otherwise null.
     * Leaves out the suspects while the entries contradict each other.
     */
    fun chance(player: Int, card: String): Double? {
        if (holds(player, card) != null || !settled.pointsAt(player, card)) return null
        return settled.counted?.share(player, card)
    }

    /**
     * The chance (0..1) that an open card is the solution, or null if it isn't open or no deal fits. Exactly 0 means it
     * can't be, though its holder is unknown. Leaves out the suspects while the entries contradict each other.
     */
    fun solutionChance(card: String): Double? =
        if (status(card) != CardStatus.Open) null else settled.counted?.share(SOLUTION, card)

    /** The chance (0..1) that these cards are the whole solution, counted exactly, or null if no deal fits. */
    fun accusationChance(cards: List<String>): Double? = counted?.let { deals(cards).total.toDouble() / it.total }

    /** The chance (0..1) that the card is the solution, 1 if that is certain, or null if no deal fits. */
    fun solutionShare(card: String): Double? = counted?.share(SOLUTION, card)

    /** Why [holds] says what it does, or what is known if it can't say. */
    fun explain(player: Int, card: String): Explanation {
        val holds = holds(player, card)
        val verdict = "${name(player)} ${if (player == ME) "have" else "has"} $card".takeIf { holds == true }
            ?: "${name(player)} ${if (player == ME) "don't" else "doesn't"} have $card".takeIf { holds == false }
        val fact = facts[player to card]
        if (verdict != null) return if (fact == null) Explanation(verdict, COUNTED) else explanation(verdict, fact.reason(), fact.why)

        val pointing = entries.filter { it.suggestion.disprover == player && it.outcome is Outcome.Maybe && card in it.outcome.cards }.map { it.number }
        return Explanation(
            "${name(player)} may have $card",
            listOfNotNull(
                settled.counted?.share(player, card)?.let { "That's so in ${share(it)} of the deals that fit." },
                "It may be the card shown in ${either(pointing.map { "#$it" })}.".takeIf { pointing.isNotEmpty() },
            ).joinToString(" "),
            pointing,
        )
    }

    /** Whether the card is the solution, and why. */
    fun explainSolution(card: String): Explanation = when (val status = status(card)) {
        is CardStatus.Solution -> solutions.values.find { it.card == card }
            ?.let { explanation("$card is the solution", it.reason, it.why) } ?: Explanation("$card is the solution", COUNTED)
        is CardStatus.Held -> explain(status.by, card).let { it.copy(verdict = "$card isn't the solution", reason = "${it.verdict}. ${it.reason}") }
        CardStatus.Open -> when (val chance = solutionChance(card)) {
            null -> Explanation("$card may be the solution", "The entries contradict each other, so there are no chances to show.")
            0.0 -> Explanation("$card isn't the solution", COUNTED)
            else -> Explanation("$card may be the solution", "That's so in ${share(chance)} of the deals that fit.")
        }
    }

    private fun explanation(verdict: String, reason: String, why: Set<Int>) =
        Explanation(verdict, reason, (why - HAND).sorted(), HAND in why)

    /** Random deals that fit, as in [Deals.sample], or null if none do. */
    fun sample(count: Int, random: Random): List<IntArray>? = counted?.sample(count, random)

    private fun pointsAt(player: Int, card: String) =
        holds(player, card) == null && entries.any { it.suggestion.disprover == player && it.outcome is Outcome.Maybe && card in it.outcome.cards }

    init {
        categories.flatMap { it.second }.forEach { learn(ME, it, it in game.hand, setOf(HAND)) { if (it in game.hand) "It's in your hand." else "It isn't in your hand." } }
        game.suggestions.forEachIndexed { i, s ->
            for (p in s.passers(players.count())) s.cards.forEach { learn(p, it, false, setOf(i + 1)) { "${name(p)} passed on #${i + 1}." } }
            if (s.disprover != null && s.shown != null) learn(s.disprover, s.shown, true, setOf(i + 1)) { "${name(s.disprover)} showed it to you in #${i + 1}." }
        }
        do {
            val before = facts.size + solutions.size
            game.suggestions.forEachIndexed { i, s -> narrow(i + 1, s) }
            categories.forEach { (title, cards) -> solve(title, cards) }
        } while (facts.size + solutions.size > before)
    }

    private fun learn(player: Int, card: String, value: Boolean, why: Set<Int>, reason: () -> String) {
        val old = facts.putIfAbsent(player to card, Fact(value, why, reason))
        if (old != null) {
            if (old.value != value) {
                val (has, hasNot) = if (value) why to old.why else old.why to why
                contradict("${name(player)} must have $card (${cite(has)}), but can't (${cite(hasNot)}).")
            }
        } else if (value) {
            players.filter { it != player }.forEach { learn(it, card, false, why) { "${name(player)} ${if (player == ME) "have" else "has"} it." } }
        }
    }

    private fun narrow(number: Int, s: Suggestion) {
        val disprover = s.disprover ?: return
        val (left, out) = s.cards.partition { rule(disprover, it) != false }
        if (left.isEmpty()) {
            val reasons = out.map { "$it (${cite(why(disprover, it))})" }
            contradict("${name(disprover)} disproved #$number, but can't have ${either(reasons)}.")
        }
        if (left.size == 1) {
            learn(disprover, left.single(), true, out.flatMap { why(disprover, it) }.toSet() + number) {
                "${name(disprover)} disproved #$number, but can't have ${either(out)}."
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

    private fun name(player: Int) = if (player == ME) "You" else game.players[player]

    private fun cite(why: Set<Int>) =
        ((why - HAND).sorted().map { "#$it" } + listOfNotNull("your hand".takeIf { HAND in why })).joinToString()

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

/** A chance as a percentage: never 0% or 100%, which would look certain. */
fun share(chance: Double) = "${(chance * 100).roundToInt().coerceIn(1, 99)}%"

/** "a", "a or b", "a, b or c". */
fun either(items: List<String>) =
    if (items.size < 2) items.joinToString() else items.dropLast(1).joinToString() + " or " + items.last()

/** Shortest start of each name that no other player shares; [ME] stays whole. */
fun badges(players: List<String>): List<String> = players.mapIndexed { i, name ->
    if (i == ME) name
    else (1..name.length).map(name::take).firstOrNull { start ->
        players.indices.none { it != i && players[it].startsWith(start, ignoreCase = true) }
    } ?: name
}
