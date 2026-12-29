package app.patinaandpolish.gamemanager.clue

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class DealsTest {
    private val categories = listOf(listOf("a", "b", "c"), listOf("d", "e", "f"), listOf("g", "h", "i"))
    private val cards = categories.flatten()

    /** Every way to pick a solution and hand out the rest, checked one by one. */
    private fun bruteForce(sizes: List<List<Int>>, places: Map<String, List<Int>>, disproofs: List<Pair<Int, Set<String>>>): List<Map<String, Int>> {
        var deals = listOf(emptyMap<String, Int>())
        for (card in cards) deals = deals.flatMap { deal -> places.getValue(card).map { deal + (card to it) } }
        return deals.filter { deal ->
            categories.all { category -> category.count { deal[it] == SOLUTION } == 1 } &&
                (sizes.isEmpty() || (0..2).map { p -> deal.values.count { it == p } } in sizes) &&
                disproofs.all { (p, shown) -> shown.any { deal[it] == p } }
        }
    }

    @Test fun countsMatchBruteForce() {
        val random = Random(7)
        repeat(60) { round ->
            val sizes = listOf(listOf(listOf(2, 2, 2)), listOf(listOf(3, 2, 1), listOf(1, 2, 3)), emptyList())[round % 3]
            val places = cards.associateWith { listOf(SOLUTION) + (0..2).filter { random.nextInt(5) > 0 } }
            val disproofs = List(random.nextInt(4)) { random.nextInt(3) to categories.map { it.random(random) }.toSet() }
            val expected = bruteForce(sizes, places, disproofs)
            val deals = Deals(categories, sizes, places, disproofs)
            assertEquals(expected.isNotEmpty(), deals.any)
            if (deals.any) for (card in cards) for (place in SOLUTION..2) {
                assertEquals(expected.count { it[card] == place }.toDouble() / expected.size, deals.share(place, card), 1e-12)
            }
        }
    }
}
