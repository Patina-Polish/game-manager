package app.patinaandpolish.gamemanager.clue

import kotlin.random.Random

/** [chance] (0..1) is that all three [cards] are right; exactly 1 means certain. */
data class Accusation(val cards: List<String>, val chance: Double)

/**
 * The accusation most likely to be right, or null if the entries contradict each other.
 *
 * ponytail: random deals pick the candidates, so with many near-equal ones another may be a hair better. The chance
 * itself is exact.
 */
fun bestAccusation(knowledge: Knowledge): Accusation? =
    knowledge.sample(4000, Random(1))
        ?.groupingBy { it.at(SOLUTION) }?.eachCount()
        ?.entries?.sortedByDescending { it.value }?.take(8)
        ?.map { Accusation(it.key, knowledge.accusationChance(it.key)!!) }
        ?.maxBy { it.chance }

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
fun opponentChance(knowledge: Knowledge, player: Int, samples: Int = 12): Double? {
    val random = Random(player)
    return knowledge.sample(samples, random)?.map { deal ->
        val theirs = Knowledge(knowledge.game.seenBy(player, deal, random))
        fun chance(card: String) = when (val status = theirs.status(card)) {
            is CardStatus.Solution -> 1.0
            is CardStatus.Held -> 0.0
            is CardStatus.Open -> status.chance ?: 0.0
        }
        theirs.game.cardSet.categories.fold(1.0) { all, (_, cards) -> all * cards.maxOf(::chance) }
    }?.average()
}

/** The game as another player would have entered it, if the cards were dealt like this: they become [ME]. */
fun Game.seenBy(player: Int, deal: Deal, random: Random): Game {
    fun seat(old: Int) = (old - player).mod(players.size)
    fun <T> List<T>.turned() = drop(player) + take(player)
    return copy(
        players = players.turned(),
        hand = deal.at(player).toSet(),
        suggestions = suggestions.map { s ->
            val shown = s.disprover?.takeIf { s.suggester == player }?.let { (s.cards intersect deal.at(it)).random(random) }
            Suggestion(seat(s.suggester), s.cards, s.disprover?.let(::seat), shown)
        },
        firstDealt = firstDealt?.let(::seat),
        sizes = sizes?.turned(),
        deductions = emptyList(), // they don't know mine
    )
}
