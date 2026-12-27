package com.lilott8apps.cluevalidator

import java.io.Serializable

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

/** [players] are in seat (turn) order. */
data class Game(
    val cardSet: CardSet,
    val players: List<String>,
    val hand: Set<String>,
    val suggestions: List<Suggestion> = emptyList(),
) : Serializable {
    fun without(index: Int) = copy(suggestions = suggestions.filterIndexed { i, _ -> i != index })

    private companion object { const val serialVersionUID = 1L }
}

/**
 * Everything that follows from a game's hand and suggestions, recomputed from scratch each time.
 *
 * ponytail: applies simple rules until nothing changes. It never states a wrong fact, but can miss ones that
 * need hand sizes or combining several uncertain disproofs; enumerate deals if that matters.
 */
class Knowledge(private val game: Game) {
    private val players = game.players.indices
    private val categories = game.cardSet.categories
    private val facts = mutableMapOf<Pair<Int, String>, Fact>()
    private val solutions = mutableMapOf<List<String>, Pair<String, Set<Int>>>()

    /** The first reason found why the entries cannot all be right, citing them as #1, #2..., or null. */
    var contradiction: String? = null
        private set

    val conflict get() = contradiction != null

    /** Numbers of the suggestions that, if wrong, would each explain the contradiction on their own. */
    val suspects: List<Int> by lazy {
        if (!conflict) emptyList()
        else game.suggestions.indices.filter { !Knowledge(game.without(it)).conflict }.map { it + 1 }
    }

    val solution: Collection<String> get() = solutions.values.map { it.first }

    /** true: certainly holds it. false: certainly does not. null: not certain. */
    fun holds(player: Int, card: String): Boolean? = facts[player to card]?.value

    /** The player certain to hold this card, or null. */
    fun holder(card: String): Int? = players.firstOrNull { holds(it, card) == true }

    /** Holders and solution cards worked out since [old], leaving out cards I was simply shown. */
    fun deducedSince(old: Knowledge): List<String> {
        if (conflict) return emptyList()
        val seen = game.suggestions.map { it.disprover to it.shown }.toSet()
        return categories.flatMap { it.second }.mapNotNull { card ->
            val holder = holder(card)
            when {
                card in solution -> "$card is the solution".takeIf { card !in old.solution }
                holder == null || holder == old.holder(card) || (holder to card) in seen -> null
                else -> "${name(holder)} has $card"
            }
        }
    }

    /** Cards the disprover may have shown, or empty if the disproof tells us nothing beyond the certain facts. */
    fun possible(s: Suggestion): List<String> = when {
        s.disprover == null || s.shown != null || s.cards.any { holds(s.disprover, it) == true } -> emptyList()
        else -> s.cards.filter { holds(s.disprover, it) == null }
    }

    /** Even share (0..1) of the best uncertain disproof pointing at this card, or null if there is none. */
    fun confidence(player: Int, card: String): Double? = game.suggestions
        .filter { it.disprover == player }
        .map(::possible)
        .filter { card in it }
        .maxOfOrNull { 1.0 / it.size }

    init {
        categories.flatMap { it.second }.forEach { learn(ME, it, it in game.hand, setOf(HAND)) }
        game.suggestions.forEachIndexed { i, s ->
            for (p in s.passers(players.count())) s.cards.forEach { learn(p, it, false, setOf(i + 1)) }
            if (s.disprover != null && s.shown != null) learn(s.disprover, s.shown, true, setOf(i + 1))
        }
        do {
            val before = facts.size + solutions.size
            game.suggestions.forEachIndexed { i, s -> narrow(i + 1, s) }
            categories.forEach { (title, cards) -> solve(title, cards) }
        } while (facts.size + solutions.size > before)
    }

    private fun learn(player: Int, card: String, value: Boolean, why: Set<Int>) {
        val old = facts.putIfAbsent(player to card, Fact(value, why))
        if (old != null) {
            if (old.value != value) {
                val (has, hasNot) = if (value) why to old.why else old.why to why
                contradict("${name(player)} must have $card (${cite(has)}), but can't (${cite(hasNot)}).")
            }
        } else if (value) {
            players.filter { it != player }.forEach { learn(it, card, false, why) }
        }
    }

    private fun narrow(number: Int, s: Suggestion) {
        val disprover = s.disprover ?: return
        val (left, out) = s.cards.partition { holds(disprover, it) != false }
        if (left.isEmpty()) {
            val reasons = out.map { "$it (${cite(why(disprover, it))})" }
            contradict("${name(disprover)} disproved #$number, but can't have ${either(reasons)}.")
        }
        if (left.size == 1) learn(disprover, left.single(), true, out.flatMap { why(disprover, it) }.toSet() + number)
    }

    private fun solve(title: String, category: List<String>) {
        val held = category.filter { holder(it) != null }
        val unholdable = category.filter { card -> players.all { holds(it, card) == false } }
        val heldWhy = held.flatMap { why(holder(it)!!, it) }.toSet()
        fun nobodyWhy(card: String) = players.flatMap { why(it, card) }.toSet()

        if (held.size == category.size) {
            contradict("All the ${title.lowercase()} are in someone's hand (${cite(heldWhy)}), leaving none for the solution.")
        }
        if (unholdable.size > 1) {
            val reasons = unholdable.map { "$it (${cite(nobodyWhy(it))})" }
            contradict("Nobody can have ${either(reasons)}, but only one of them can be the solution.")
        }

        val (found, foundWhy) = solutions[category]
            ?: unholdable.firstOrNull()?.let { it to nobodyWhy(it) }
            ?: (category - held.toSet()).singleOrNull()?.let { it to heldWhy }
            ?: return
        solutions[category] = found to foundWhy
        players.forEach { learn(it, found, false, foundWhy) }
        // Every other card in the category was dealt to someone.
        for (card in category - found) {
            val (able, unable) = players.partition { holds(it, card) != false }
            able.singleOrNull()?.let { p -> learn(p, card, true, foundWhy + unable.flatMap { why(it, card) }) }
        }
    }

    private fun why(player: Int, card: String) = facts[player to card]?.why.orEmpty()

    private fun name(player: Int) = if (player == ME) "You" else game.players[player]

    private fun cite(why: Set<Int>) =
        ((why - HAND).sorted().map { "#$it" } + listOfNotNull("your hand".takeIf { HAND in why })).joinToString()

    private fun contradict(text: String) {
        if (contradiction == null) contradiction = text
    }

    /** [why]: the numbers of the suggestions it follows from, counting from 1, and [HAND]. */
    private class Fact(val value: Boolean, val why: Set<Int>)

    private companion object { const val HAND = 0 }
}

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
