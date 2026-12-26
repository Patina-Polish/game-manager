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
    private val categories = game.cardSet.categories.map { it.second }
    private val facts = mutableMapOf<Pair<Int, String>, Boolean>()
    private val solutions = mutableMapOf<List<String>, String>()

    /** True when the recorded entries cannot all be right. */
    var conflict = false
        private set

    val solution: Collection<String> get() = solutions.values

    /** true: certainly holds it. false: certainly does not. null: not certain. */
    fun holds(player: Int, card: String): Boolean? = facts[player to card]

    /** The player certain to hold this card, or null. */
    fun holder(card: String): Int? = players.firstOrNull { holds(it, card) == true }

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
        categories.flatten().forEach { learn(ME, it, it in game.hand) }
        for (s in game.suggestions) {
            for (p in s.passers(players.count())) s.cards.forEach { learn(p, it, false) }
            if (s.disprover != null && s.shown != null) learn(s.disprover, s.shown, true)
        }
        do {
            val before = facts.size + solutions.size
            game.suggestions.forEach(::narrow)
            categories.forEach(::solve)
        } while (facts.size + solutions.size > before)
    }

    private fun learn(player: Int, card: String, value: Boolean) {
        val old = facts.putIfAbsent(player to card, value)
        if (old != null) {
            if (old != value) conflict = true
        } else if (value) {
            players.filter { it != player }.forEach { learn(it, card, false) }
        }
    }

    private fun narrow(s: Suggestion) {
        val disprover = s.disprover ?: return
        val left = s.cards.filter { holds(disprover, it) != false }
        if (left.isEmpty()) conflict = true
        if (left.size == 1) learn(disprover, left.single(), true)
    }

    private fun solve(category: List<String>) {
        val held = category.filter { card -> players.any { holds(it, card) == true } }
        val unholdable = category.filter { card -> players.all { holds(it, card) == false } }
        if (held.size == category.size || unholdable.size > 1) conflict = true

        val found = solutions[category]
            ?: unholdable.firstOrNull()
            ?: (category - held.toSet()).singleOrNull()
            ?: return
        solutions[category] = found
        players.forEach { learn(it, found, false) }
        // Every other card in the category was dealt to someone.
        for (card in category - found) {
            players.filter { holds(it, card) != false }.singleOrNull()?.let { learn(it, card, true) }
        }
    }
}
