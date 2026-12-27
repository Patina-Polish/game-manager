package com.lilott8apps.cluevalidator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RecommendTest {
    private val hand = setOf("Rope", "Mayor Green", "Hall", "Study", "Kitchen", "Library")
    private fun game(vararg s: Suggestion) =
        Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), hand, s.toList(), sizes = listOf(6, 6, 6))

    @Test fun samplesMatchTheExactChances() {
        val game = game(Suggestion(1, listOf("Chef White", "Dagger", "Lounge"), 2), Suggestion(2, listOf("Chef White", "Wrench", "Ballroom"), 1))
        val k = Knowledge(game)
        val deals = k.sample(20_000, Random(1))!!
        val cards = CardSet.CLASSIC.categories.flatMap { it.second }
        cards.forEachIndexed { i, card ->
            val exact = k.solutionChance(card) ?: return@forEachIndexed
            assertEquals(card, exact, deals.count { it[i] == SOLUTION } / 20_000.0, 0.015)
        }
        for (deal in deals.take(500)) {
            for (p in 0..2) assertEquals(6, deal.count { it == p })
            assertTrue(listOf("Chef White", "Dagger", "Lounge").any { deal[cards.indexOf(it)] == 2 })
        }
    }

    @Test fun guessingOnlyMyOwnCardsTellsNothing() {
        val all = recommend(game(), Knowledge(game()))
        assertEquals(6 * 6 * 9, all.size)
        assertEquals(0.0, all.single { it.cards == listOf("Mayor Green", "Rope", "Hall") }.gain, 1e-9)
        assertTrue(all.first().gain > 0.05)
    }

    @Test fun bestGuessIsolatesWhatIsLeftToSolve() {
        // Nobody had these, and the Rope is mine, so only the weapon is open.
        val game = game(Suggestion(ME, listOf("Chef White", "Rope", "Ballroom"), null))
        val (suspect, weapon, room) = recommend(game, Knowledge(game)).first().cards
        assertTrue(weapon != "Rope")
        assertTrue(suspect, suspect in hand + "Chef White") // nobody can show it instead of the weapon
        assertTrue(room, room in hand + "Ballroom")
    }

    @Test fun nothingToRecommendOnceSolvedOrContradictory() {
        val solved = game(Suggestion(ME, listOf("Chef White", "Dagger", "Ballroom"), null))
        assertEquals(emptyList<Recommendation>(), recommend(solved, Knowledge(solved)))
        val wrong = game(Suggestion(1, listOf("Chef White", "Rope", "Ballroom"), null)) // the Rope is mine
        assertEquals(emptyList<Recommendation>(), recommend(wrong, Knowledge(wrong)))
    }
}
