package com.lilott8apps.cluevalidator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AccuseTest {
    private val hand = setOf("Rope", "Mayor Green", "Hall", "Study", "Kitchen", "Library")
    private val guess = listOf("Chef White", "Dagger", "Ballroom")
    private fun game(vararg s: Suggestion) =
        Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), hand, s.toList(), sizes = listOf(6, 6, 6))

    @Test fun solvedAccusationIsCertain() {
        val game = game(Suggestion(ME, guess, null))
        assertEquals(Accusation(guess, 1.0), bestAccusation(game, Knowledge(game)))
    }

    @Test fun accusationChanceIsExact() {
        // Nothing but my hand: 5 suspects, 5 weapons and 5 rooms are equally likely.
        assertEquals(1.0 / 125, bestAccusation(game(), Knowledge(game()))!!.chance, 1e-12)

        // Ann asked and nobody could answer: each card is hers or the solution.
        val game = game(Suggestion(1, guess, null))
        val k = Knowledge(game)
        val best = bestAccusation(game, k)!!
        val all = CardSet.CLASSIC.categories.map { it.second }
            .let { (s, w, r) -> s.flatMap { a -> w.flatMap { b -> r.map { listOf(a, b, it) } } } }.associateWith { k.accusationChance(it)!! }
        assertEquals(1.0, all.values.sum(), 1e-9)
        assertEquals(all.values.max(), best.chance, 1e-12)
        assertEquals(guess, best.cards)
    }

    @Test fun nothingToAccuseWhileEntriesContradict() {
        val game = game(Suggestion(1, listOf("Chef White", "Rope", "Ballroom"), null)) // the Rope is mine
        assertNull(bestAccusation(game, Knowledge(game)))
        assertNull(opponentChance(game, Knowledge(game), 1))
    }

    @Test fun otherPlayersSeeTheirOwnHandAndCards() {
        val game = game(Suggestion(1, guess, 2), Suggestion(ME, listOf("Miss Scarlett", "Wrench", "Lounge"), 2, "Wrench"))
        val cards = CardSet.CLASSIC.categories.flatMap { it.second }
        for (deal in Knowledge(game).sample(50, Random(1))!!) {
            val anns = game.seenBy(1, deal, Random(1))
            assertEquals(listOf("Ann", "Bob", "Me"), anns.players)
            assertEquals(6, anns.hand.size)
            val (own, mine) = anns.suggestions
            assertEquals(ME to 1, own.suggester to own.disprover)
            assertEquals(2, deal[cards.indexOf(own.shown)]) // a card Bob has
            assertEquals(Suggestion(2, listOf("Miss Scarlett", "Wrench", "Lounge"), 1), mine) // not which card I saw
            assertNull(Knowledge(anns).contradiction)
        }
    }

    @Test fun guesserNobodyAnsweredIsCloser() {
        val game = game(Suggestion(1, guess, null))
        val k = Knowledge(game)
        val ann = opponentChance(game, k, 1)!!
        val bob = opponentChance(game, k, 2)!!
        assertTrue("$ann $bob", ann > bob)
        assertTrue(bob > 0 && ann <= 1)
    }
}
