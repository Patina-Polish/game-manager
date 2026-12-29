package app.patinaandpolish.gamemanager.clue

import kotlin.math.ln
import kotlin.random.Random

/** A guess I could make. [gain]: the share (0..1) of what is unknown about the solution that it should clear up on average. */
data class Recommendation(val cards: List<String>, val gain: Double)

/** What to recommend, or why there is nothing. */
sealed interface Advice {
    /** The entries contradict each other. */
    data object Contradiction : Advice

    /** I know the solution. */
    data object Solved : Advice

    /** Every guess I could make, best first. */
    data class Guesses(val all: List<Recommendation>) : Advice {
        /** The few that should tell me most, in the [room] if there is one; empty if none should tell me anything. */
        fun best(room: String?): List<Recommendation> = all.filter { (room == null || it.cards.last() == room) && it.gain >= 0.005 }.take(3)
    }
}

/**
 * Ranks every guess I could make.
 *
 * Tries each guess on random deals that fit. The answer, who shows me which card or that nobody can, changes how
 * likely each card is to be the solution. The best guess leaves the least uncertainty (entropy) on average. Someone
 * with several of the cards is taken to show any of them equally often.
 *
 * ponytail: an estimate, so near-equal guesses may swap places; raise [samples] if that matters. It ignores what the
 * guess gives away to the others.
 */
fun recommend(knowledge: Knowledge, samples: Int = 4000): Advice {
    // Seeded, to give the same answer every time. The places themselves, since this looks at them millions of times.
    val deals = knowledge.sample(samples, Random(1))?.map { it.places } ?: return Advice.Contradiction
    val categories = knowledge.game.cardSet.categories.map { it.second }
    val starts = categories.runningFold(0) { start, cards -> start + cards.size }
    val solutions = deals.map { deal -> deal.indices.filter { deal[it] == SOLUTION }.toIntArray() }

    /** The uncertainty left in all categories. [weights]: how often each card is the solution, adding up to [total] per category. */
    fun entropy(weights: DoubleArray, total: Double) =
        -weights.sumOf { if (it <= 0) 0.0 else it / total * ln(it / total) }

    val now = DoubleArray(starts.last()).also { all -> solutions.forEach { cards -> cards.forEach { all[it] += 1.0 } } }
    val before = entropy(now, deals.size.toDouble())
    if (before < 1e-9) return Advice.Solved

    fun gain(guess: IntArray): Double {
        // The first answer is that nobody can disprove it. Then come three per player, one for each card they may show.
        val weights = Array(1 + 3 * knowledge.game.players.size) { DoubleArray(starts.last()) }
        val totals = DoubleArray(weights.size)
        deals.forEachIndexed { d, deal ->
            var disprover = Int.MAX_VALUE // the first other player with a card, as I am 0 and ask in seat order
            for (card in guess) if (deal[card] in 1 until disprover) disprover = deal[card]
            val could = guess.count { deal[it] == disprover }
            fun add(answer: Int, weight: Double) {
                totals[answer] += weight
                for (card in solutions[d]) weights[answer][card] += weight
            }
            if (could == 0) add(0, 1.0)
            else guess.forEachIndexed { i, card -> if (deal[card] == disprover) add(1 + 3 * disprover + i, 1.0 / could) }
        }
        val after = weights.indices.sumOf { if (totals[it] == 0.0) 0.0 else totals[it] / deals.size * entropy(weights[it], totals[it]) }
        return ((before - after) / before).coerceIn(0.0, 1.0)
    }

    val (suspects, weapons, rooms) = categories
    return Advice.Guesses(suspects.indices.flatMap { s ->
        weapons.indices.flatMap { w ->
            rooms.indices.map { r ->
                Recommendation(listOf(suspects[s], weapons[w], rooms[r]), gain(intArrayOf(starts[0] + s, starts[1] + w, starts[2] + r)))
            }
        }
    }.sortedByDescending { it.gain })
}
