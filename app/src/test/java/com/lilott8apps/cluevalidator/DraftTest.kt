package com.lilott8apps.cluevalidator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftTest {
    private val ann = 1
    private val bob = 2
    private val hand = setOf("Rope")
    private val cards = listOf("Chef White", "Rope", "Library")
    private val mine = Suggestion(ME, cards, ann, "Library")

    private fun Draft.pickAll() = this@DraftTest.cards.foldIndexed(this) { i, draft, card -> draft.pick(i, card) }

    @Test fun completeOnlyWhenEverythingIsAnswered() {
        val draft = Draft().suggestedBy(bob).pickAll()
        assertNull(draft.suggestion(hand)) // not answered yet, which is not the same as nobody
        assertEquals(Suggestion(bob, cards, null), draft.disprovedBy(null).suggestion(hand))
        assertEquals(Suggestion(bob, cards, ann), draft.disprovedBy(ann).suggestion(hand))

        val own = Draft().suggestedBy(ME).pickAll().disprovedBy(ann)
        assertNull(own.suggestion(hand))
        assertEquals(mine, own.saw("Library").suggestion(hand))
    }

    @Test fun repeatingAChoiceClearsNothing() {
        val draft = Draft(mine)
        assertEquals(draft, draft.suggestedBy(ME))
        assertEquals(draft, draft.disprovedBy(ann))
        assertEquals(draft, draft.pick(2, "Library"))
        assertEquals(mine, draft.suggestion(hand))
    }

    @Test fun changingAChoiceClearsWhatDependsOnIt() {
        val draft = Draft(mine)
        assertNull(draft.disprovedBy(bob).shown)
        assertNull(draft.pick(2, "Hall").shown)
        assertEquals("Library", draft.pick(0, "Miss Scarlett").shown)

        val byAnn = draft.suggestedBy(ann) // she can't disprove her own suggestion
        assertFalse(byAnn.answered)
        assertNull(byAnn.shown)
        assertTrue(draft.suggestedBy(bob).answered)
    }

    @Test fun nobodyCanShowMeMyOwnCard() {
        assertEquals(listOf("Chef White", "Library"), Draft(mine).showable(hand))
        assertTrue(Draft(mine.copy(suggester = bob, shown = null)).showable(hand).isEmpty()) // I don't see it
        assertTrue(Draft(mine.copy(disprover = null, shown = null)).showable(hand).isEmpty())
        // An older entry may claim it; it has to be answered again.
        assertNull(Draft(mine.copy(shown = "Rope")).suggestion(hand))
    }
}
