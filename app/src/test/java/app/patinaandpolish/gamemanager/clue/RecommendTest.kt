package app.patinaandpolish.gamemanager.clue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RecommendTest {
    private val hand = setOf("Rope", "Mayor Green", "Hall", "Study", "Kitchen", "Library")
    private fun game(vararg s: Suggestion) =
        Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), hand, s.toList(), sizes = listOf(6, 6, 6))

    private fun guesses(game: Game) = (recommend(Knowledge(game)) as Advice.Guesses).all

    @Test fun samplesMatchTheExactChances() {
        val game = game(Suggestion(1, listOf("Chef White", "Dagger", "Lounge"), 2), Suggestion(2, listOf("Chef White", "Wrench", "Ballroom"), 1))
        val k = Knowledge(game)
        val deals = k.sample(20_000, Random(1))!!
        for (card in CardSet.CLASSIC.cards) {
            val exact = (k.status(card) as? CardStatus.Open)?.chance ?: continue
            assertEquals(card, exact, deals.count { card in it.at(SOLUTION) } / 20_000.0, 0.015)
        }
        for (deal in deals.take(500)) {
            for (p in 0..2) assertEquals(6, deal.at(p).size)
            assertTrue(listOf("Chef White", "Dagger", "Lounge").any { it in deal.at(2) })
        }
    }

    @Test fun guessingOnlyMyOwnCardsTellsNothing() {
        val all = guesses(game())
        assertEquals(6 * 6 * 9, all.size)
        assertEquals(0.0, all.single { it.cards == listOf("Mayor Green", "Rope", "Hall") }.gain, 1e-9)
        assertTrue(all.first().gain > 0.05)
    }

    @Test fun bestGuessIsolatesWhatIsLeftToSolve() {
        // Nobody had these, and the Rope is mine, so only the weapon is open.
        val game = game(Suggestion(ME, listOf("Chef White", "Rope", "Ballroom"), null))
        val (suspect, weapon, room) = guesses(game).first().cards
        assertTrue(weapon != "Rope")
        assertTrue(suspect, suspect in hand + "Chef White") // nobody can show it instead of the weapon
        assertTrue(room, room in hand + "Ballroom")
    }

    @Test fun nothingToRecommendOnceSolvedOrContradictory() {
        val solved = game(Suggestion(ME, listOf("Chef White", "Dagger", "Ballroom"), null))
        assertEquals(Advice.Solved, recommend(Knowledge(solved)))
        val wrong = game(Suggestion(1, listOf("Chef White", "Rope", "Ballroom"), null)) // the Rope is mine
        assertEquals(Advice.Contradiction, recommend(Knowledge(wrong)))
    }

    @Test fun bestGuessesAreFewUsefulAndInTheRoom() {
        fun guess(room: String, gain: Double) = Recommendation(listOf("Chef White", "Dagger", room), gain)
        val guesses = Advice.Guesses(listOf(0.4, 0.3, 0.2, 0.1).map { guess("Hall", it) } + guess("Study", 0.05) + guess("Library", 0.004))
        assertEquals(listOf(0.4, 0.3, 0.2), guesses.best(null).map { it.gain })
        assertEquals(listOf(guess("Study", 0.05)), guesses.best("Study"))
        assertTrue(guesses.best("Library").isEmpty())
    }
}
