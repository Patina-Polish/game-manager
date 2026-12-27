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

    @Test fun newDeductionsAreReportedOnce() {
        val before = Knowledge(game(hand = setOf("Library", "Rope")))
        val s = Suggestion(ann, cards, bob)
        val after = Knowledge(game(s, hand = setOf("Library", "Rope")))
        assertEquals(listOf("Bob has Chef White"), after.deducedSince(before))
        assertTrue(after.deducedSince(after).isEmpty())

        val hand = setOf("Library")
        // I saw the card myself, so there is nothing to announce.
        assertTrue(Knowledge(game(Suggestion(ME, cards, bob, "Rope"), hand = hand)).deducedSince(Knowledge(game(hand = hand))).isEmpty())
        assertEquals(
            listOf("Chef White is the solution", "Rope is the solution"),
            Knowledge(game(Suggestion(ME, cards, null), hand = hand)).deducedSince(Knowledge(game(hand = hand))),
        )
        // Nothing worked out from contradictory entries is worth announcing.
        assertTrue(Knowledge(game(s, hand = cards.toSet())).deducedSince(before).isEmpty())
    }

    @Test fun contradictionsAreFlagged() {
        assertFalse(Knowledge(game(Suggestion(ann, cards, bob))).conflict)
        assertTrue(Knowledge(game(Suggestion(ME, cards, bob, "Rope"), Suggestion(ME, cards, cat, "Rope"))).conflict)
        assertTrue(Knowledge(game(Suggestion(ann, cards, bob), hand = cards.toSet())).conflict)
    }

    @Test fun contradictionNamesTheCardsAndEntries() {
        val shown = Suggestion(ME, listOf("Mayor Green", "Wrench", "Hall"), ann, "Wrench")
        val passed = Suggestion(ME, cards, cat, "Library")
        val alsoPassed = Suggestion(ann, listOf("Miss Scarlett", "Dagger", "Kitchen"), cat)
        val impossible = Suggestion(ann, listOf("Chef White", "Wrench", "Kitchen"), bob)
        val fine = Suggestion(bob, listOf("Miss Scarlett", "Dagger", "Ballroom"), cat)

        val k = Knowledge(game(shown, passed, alsoPassed, impossible, fine))
        assertEquals("Bob disproved #4, but can't have Chef White (#2), Wrench (#1) or Kitchen (#3).", k.contradiction)
        assertEquals(listOf(1, 2, 3, 4), k.suspects) // #5 has nothing to do with it

        val fixed = Knowledge(game(shown, passed.copy(disprover = bob), alsoPassed, impossible, fine))
        assertNull(fixed.contradiction)
        assertTrue(fixed.suspects.isEmpty())
    }

    @Test fun contradictionExplainsOtherClashes() {
        assertEquals(
            "Bob must have Rope (#1), but can't (#2).",
            Knowledge(game(Suggestion(ME, cards, bob, "Rope"), Suggestion(ME, cards, cat, "Rope"))).contradiction,
        )
        assertEquals(
            "You must have Rope (your hand), but can't (#1).",
            Knowledge(game(Suggestion(cat, cards, ann), hand = setOf("Rope"))).contradiction,
        )
        assertEquals(
            "Bob disproved #1, but can't have Chef White (your hand), Rope (your hand) or Library (your hand).",
            Knowledge(game(Suggestion(ann, cards, bob), hand = cards.toSet())).contradiction,
        )
        assertEquals(
            "All the weapons are in someone's hand (your hand), leaving none for the solution.",
            Knowledge(game(hand = CardSet.CLASSIC.weapons.toSet())).contradiction,
        )
        assertEquals(
            "Nobody can have Chef White (#1, your hand) or Mayor Green (#2, your hand), but only one of them can be the solution.",
            Knowledge(game(Suggestion(ME, cards, null), Suggestion(ME, listOf("Mayor Green", "Rope", "Library"), null))).contradiction,
        )
    }

    @Test fun badgesAreShortButDistinct() {
        assertEquals(listOf("Me", "A", "B"), badges(listOf("Me", "Ann", "Bob")))
        assertEquals(listOf("Me", "An", "Am", "Ma"), badges(listOf("Me", "Ann", "amy", "Mary")).map { it.replaceFirstChar(Char::uppercase) })
        assertEquals(listOf("Me", "Ann", "Anna"), badges(listOf("Me", "Ann", "Anna")))
    }

    @Test fun gameSurvivesSaving() {
        val g = game(Suggestion(ME, cards, bob, "Rope"), Suggestion(ann, cards, null))
        val bytes = ByteArrayOutputStream().also { ObjectOutputStream(it).writeObject(g) }.toByteArray()
        assertEquals(g, ObjectInputStream(ByteArrayInputStream(bytes)).readObject())
    }
}
