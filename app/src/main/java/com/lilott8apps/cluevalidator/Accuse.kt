package com.lilott8apps.cluevalidator

import kotlin.random.Random

/** [chance] (0..1) is that all three [cards] are right; exactly 1 means certain. */
data class Accusation(val cards: List<String>, val chance: Double)

/**
 * The accusation most likely to be right, or null if the entries contradict each other.
 *
 * ponytail: random deals pick the candidates, so with many near-equal ones another may be a hair better. The chance
 * itself is exact.
 */
fun bestAccusation(game: Game, knowledge: Knowledge): Accusation? {
    val cards = game.cardSet.categories.flatMap { it.second }
    return knowledge.sample(4000, Random(1))
        ?.groupingBy { deal -> cards.filterIndexed { i, _ -> deal[i] == SOLUTION } }?.eachCount()
        ?.entries?.sortedByDescending { it.value }?.take(8)
        ?.map { Accusation(it.key, knowledge.accusationChance(it.key)!!) }
        ?.maxBy { it.chance }
}

/**
 * Roughly how likely another player would be to accuse correctly now, if they noticed everything; null if the entries
 * contradict each other.
 *
 * Imagines random deals that fit what I know. Each one gives them a hand and the cards they were shown, and then
 * [Knowledge] works out the rest from where they sit.
 *
 * ponytail: multiplies the best chance in each category, as if they were independent, and averages few deals because
 * each is a full count. Raise [samples] if the numbers jump around.
 */
fun opponentChance(game: Game, knowledge: Knowledge, player: Int, samples: Int = 12): Double? {
    val random = Random(player)
    return knowledge.sample(samples, random)?.map { deal ->
        val theirs = Knowledge(game.seenBy(player, deal, random))
        game.cardSet.categories.fold(1.0) { chance, (_, cards) -> chance * cards.maxOf { theirs.solutionShare(it) ?: 0.0 } }
    }?.average()
}

/** The game as another player would have entered it, if the cards were dealt like this: they become [ME]. */
fun Game.seenBy(player: Int, deal: IntArray, random: Random): Game {
    val cards = cardSet.categories.flatMap { it.second }
    fun heldBy(holder: Int) = cards.filterIndexed { i, _ -> deal[i] == holder }.toSet()
    fun seat(old: Int) = (old - player).mod(players.size)
    fun <T> List<T>.turned() = drop(player) + take(player)
    return copy(
        players = players.turned(),
        hand = heldBy(player),
        suggestions = suggestions.map { s ->
            val shown = s.disprover?.takeIf { s.suggester == player }?.let { (s.cards intersect heldBy(it)).random(random) }
            Suggestion(seat(s.suggester), s.cards, s.disprover?.let(::seat), shown)
        },
        firstDealt = firstDealt?.let(::seat),
        sizes = sizes?.turned(),
    )
}
