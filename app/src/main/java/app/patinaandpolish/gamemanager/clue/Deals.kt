package app.patinaandpolish.gamemanager.clue

import kotlin.random.Random

/** Where a card can be, besides with a player (0, 1...). */
const val SOLUTION = -1

/** The most cards [Deals] can count for one player. */
const val MAX_CARDS = 15

/** One way the cards could lie. [places]: where each of [cards] is, a player or [SOLUTION], in the same order. */
class Deal(private val cards: List<String>, val places: IntArray) {
    /** The cards a player has, or with [SOLUTION] the solution. */
    fun at(place: Int): List<String> = cards.filterIndexed { i, _ -> places[i] == place }
}

/**
 * Counts every deal that fits, exactly.
 *
 * Places the cards one at a time and merges positions that leave the same choices open, so it never lists the deals
 * themselves.
 *
 * @param categories exactly one card of each is the solution.
 * @param handSizes the possible numbers of cards per player, each at most [MAX_CARDS], or empty if unknown.
 * @param places where each card may be.
 * @param disproofs a player and the cards of which they have at least one.
 */
class Deals(
    categories: List<List<String>>,
    handSizes: List<List<Int>>,
    private val places: Map<String, List<Int>>,
    disproofs: List<Pair<Int, Set<String>>>,
) {
    /** [room]: 4 bits per player for the cards they still need. [met]: bits of the open disproofs already satisfied. */
    private data class State(val room: Int, val solved: Boolean, val met: Long)

    private val cards = categories.flatten()
    private val lastOfCategory = categories.map { it.last() }.toSet()
    private val limited = handSizes.isNotEmpty()

    // One that contains another adds nothing.
    // ponytail: only the first 64 count, which no real game reaches; use a BitSet if one does.
    private val disproofs = disproofs.distinct()
        .filter { (p, cards) -> disproofs.none { (q, other) -> q == p && other.size < cards.size && cards.containsAll(other) } }
        .take(64)

    /** The last card placed of each disproof. */
    private val lastCard = this.disproofs.map { (_, shown) -> cards.last { it in shown } }

    private val counts: Map<String, Map<Int, Long>>

    /** How many deals fit. */
    val total: Long

    /** The ways to finish from each position, before placing each card. */
    private val finishes: List<Map<State, Long>>

    /** Whether any deal fits. */
    val any get() = total > 0

    init {
        val starts = if (limited) handSizes.map { sizes -> sizes.foldIndexed(0) { p, room, size -> room or (size shl 4 * p) } } else listOf(0)
        // layers[i]: the ways to reach each position before placing card i.
        val layers = mutableListOf(starts.distinct().associate { State(it, false, 0) to 1L })
        for (i in cards.indices) {
            val next = HashMap<State, Long>()
            for ((state, ways) in layers[i]) for (place in places.getValue(cards[i])) {
                next.merge(place(i, state, place) ?: continue, ways, Long::plus)
            }
            layers += next
        }
        total = layers.last().values.sum()

        // Walk back, counting the ways to finish from each position.
        val counts = mutableMapOf<String, Map<Int, Long>>()
        var finish: Map<State, Long> = layers.last().mapValues { 1L }
        val finishes = mutableListOf(finish)
        for (i in cards.indices.reversed()) {
            val before = HashMap<State, Long>()
            val count = HashMap<Int, Long>()
            for ((state, ways) in layers[i]) for (place in places.getValue(cards[i])) {
                val ends = finish[place(i, state, place) ?: continue] ?: continue
                before.merge(state, ends, Long::plus)
                count.merge(place, ways * ends, Long::plus)
            }
            counts[cards[i]] = count
            finish = before
            finishes += finish
        }
        this.counts = counts
        this.finishes = finishes.asReversed()
    }

    /** The position after putting card [i] at [place], or null if that can't work. */
    private fun place(i: Int, state: State, place: Int): State? {
        val card = cards[i]
        var (room, solved, met) = state
        if (place == SOLUTION) {
            if (solved) return null
            solved = true
        } else if (limited) {
            if (room shr 4 * place and 15 == 0) return null
            room -= 1 shl 4 * place
        }
        disproofs.forEachIndexed { d, (player, shown) ->
            val bit = 1L shl d
            if (player == place && card in shown) met = met or bit
            if (card == lastCard[d]) {
                if (met and bit == 0L) return null
                met = met and bit.inv() // settled, so forget it
            }
        }
        if (card in lastOfCategory) {
            if (!solved) return null
            solved = false
        }
        return State(room, solved, met)
    }

    /** Deals picked at random, each equally likely. Needs [any]. */
    fun sample(count: Int, random: Random): List<Deal> = List(count) {
        var state = pick(finishes[0], random)
        Deal(cards, IntArray(cards.size) { i ->
            val next = places.getValue(cards[i]).mapNotNull { place -> place(i, state, place)?.let { place to it } }
            val (place, after) = pick(next.associateWith { finishes[i + 1][it.second] ?: 0L }, random)
            state = after
            place
        })
    }

    /** One of the keys, as likely as its share of the values. */
    private fun <T> pick(ways: Map<T, Long>, random: Random): T {
        var left = random.nextLong(ways.values.sum())
        return ways.entries.first { left -= it.value; left < 0 }.key
    }

    /** The share (0..1) of deals with the card there. */
    fun share(place: Int, card: String): Double = count(place, card).toDouble() / total

    /** Whether the card is there in every deal (true), in none (false), or it varies (null). */
    fun certain(place: Int, card: String): Boolean? = when (count(place, card)) {
        total -> true
        0L -> false
        else -> null
    }

    private fun count(place: Int, card: String) = counts.getValue(card)[place] ?: 0L
}
