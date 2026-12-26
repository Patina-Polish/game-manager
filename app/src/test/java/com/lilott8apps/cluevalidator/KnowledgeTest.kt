package com.lilott8apps.cluevalidator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream

class KnowledgeTest {
    private val ann = 1
    private val bob = 2
    private val cat = 3
    private val cards = listOf("Chef White", "Rope", "Library")

    private fun game(vararg s: Suggestion, hand: Set<String> = setOf("Study")) =
        Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob", "Cat"), hand, s.toList())

    @Test fun cardSetsAreComplete() = CardSet.entries.forEach { set ->
        assertEquals(listOf(6, 6, 9), set.categories.map { it.second.size })
        assertEquals(21, set.categories.flatMap { it.second }.toSet().size)
    }

    @Test fun cardShownToMeIsCertain() {
        val k = Knowledge(game(Suggestion(ME, cards, bob, "Rope")))
        assertEquals(true, k.holds(bob, "Rope"))
        assertEquals(false, k.holds(cat, "Rope"))
        assertNull(k.holds(bob, "Library"))
        assertNull(k.confidence(bob, "Library"))
        cards.forEach { assertEquals(false, k.holds(ann, it)) } // Ann passed
    }

    @Test fun someoneElsesDisproofIsUncertainAndNarrows() {
        val s = Suggestion(ann, cards, bob)
        val three = Knowledge(game(s))
        assertNull(three.holds(bob, "Rope"))
        assertEquals(1.0 / 3, three.confidence(bob, "Rope")!!, 1e-9)

        val two = Knowledge(game(s, hand = setOf("Library")))
        assertEquals(listOf("Chef White", "Rope"), two.possible(s))
        assertEquals(0.5, two.confidence(bob, "Rope")!!, 1e-9)

        val one = Knowledge(game(s, hand = setOf("Library", "Rope")))
        assertEquals(true, one.holds(bob, "Chef White"))
        assertNull(one.confidence(bob, "Chef White"))
    }

    @Test fun laterFactNarrowsEarlierDisproof() {
        val k = Knowledge(
            game(
                Suggestion(ann, cards, bob),
                Suggestion(ME, listOf("Mayor Green", "Rope", "Library"), cat, "Rope"), // Bob passed
            )
        )
        assertEquals(true, k.holds(bob, "Chef White"))
    }

    @Test fun disproofByKnownHolderAddsNothing() {
        val k = Knowledge(game(Suggestion(ME, cards, bob, "Rope"), Suggestion(ann, cards, bob)))
        assertNull(k.confidence(bob, "Library"))
    }

    @Test fun highestShareWins() {
        val k = Knowledge(
            game(
                Suggestion(ann, cards, bob),
                Suggestion(ann, listOf("Mayor Green", "Rope", "Study"), bob),
            )
        )
        assertEquals(0.5, k.confidence(bob, "Rope")!!, 1e-9)
    }

    @Test fun passersWrapAroundTheTable() {
        assertEquals(listOf(cat, ME), Suggestion(bob, cards, ann).passers(4))
        assertEquals(listOf(cat, ME, ann), Suggestion(bob, cards, null).passers(4))
    }

    @Test fun undisprovedSuggestionSolvesOnlyCardsTheSuggesterCannotHold() {
        assertEquals(cards.toSet(), Knowledge(game(Suggestion(ME, cards, null))).solution.toSet())
        // Ann may have named her own cards.
        assertTrue(Knowledge(game(Suggestion(ann, cards, null))).solution.isEmpty())
    }

    @Test fun lastCardInCategoryIsTheSolution() {
        val k = Knowledge(game(hand = CardSet.CLASSIC.weapons.toSet() - "Rope"))
        assertEquals(listOf("Rope"), k.solution.toList())
        assertEquals(false, k.holds(ann, "Rope"))
    }

    @Test fun holderIsKnownOnlyWhenCertain() {
        val k = Knowledge(game(Suggestion(ME, cards, bob, "Rope"), Suggestion(ann, listOf("Mayor Green", "Dagger", "Hall"), cat)))
        assertEquals(ME, k.holder("Study"))
        assertEquals(bob, k.holder("Rope"))
        assertNull(k.holder("Dagger")) // Cat may have shown it
        assertNull(k.holder("Kitchen"))
        assertNull(Knowledge(game(Suggestion(ME, cards, null))).holder("Rope")) // the solution has no holder
    }

    @Test fun contradictionsAreFlagged() {
        assertFalse(Knowledge(game(Suggestion(ann, cards, bob))).conflict)
        assertTrue(Knowledge(game(Suggestion(ME, cards, bob, "Rope"), Suggestion(ME, cards, cat, "Rope"))).conflict)
        assertTrue(Knowledge(game(Suggestion(ann, cards, bob), hand = cards.toSet())).conflict)
    }

    @Test fun gameSurvivesSaving() {
        val g = game(Suggestion(ME, cards, bob, "Rope"), Suggestion(ann, cards, null))
        val bytes = ByteArrayOutputStream().also { ObjectOutputStream(it).writeObject(g) }.toByteArray()
        assertEquals(g, ObjectInputStream(ByteArrayInputStream(bytes)).readObject())
    }
}
