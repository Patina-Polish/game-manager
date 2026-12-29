package app.patinaandpolish.gamemanager.scoring

import org.junit.Assert.assertEquals
import org.junit.Test

class RankingTest {
    private fun score(name: String, total: Int, tiebreak: Int) = Score(name, listOf("All" to total), tiebreak)
    private fun headline(vararg s: Score) = headline(ranked(s.toList()), "coins")

    @Test fun ranksByTotalThenTiebreakAndSharesPlaces() {
        val ranked = ranked(listOf(score("A", 40, 9), score("B", 50, 1), score("C", 50, 2), score("D", 40, 9), score("E", 3, 0)))
        assertEquals(listOf("C" to 1, "B" to 2, "A" to 3, "D" to 3, "E" to 5), ranked.map { it.score.name to it.place })
    }

    @Test fun headlineSaysHowItWasWon() {
        assertEquals("A wins", headline(score("A", 5, 0), score("B", 4, 9)))
        assertEquals("B wins the tie on coins", headline(score("A", 5, 0), score("B", 5, 1)))
        assertEquals("A and B share the victory", headline(score("A", 5, 1), score("B", 5, 1), score("C", 1, 1)))
        assertEquals("A, B and C share the victory", headline(score("A", 5, 1), score("B", 5, 1), score("C", 5, 1)))
    }
}
