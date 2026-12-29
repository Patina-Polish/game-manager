package app.patinaandpolish.gamemanager.clue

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

    private fun game(vararg s: Suggestion) = Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), hand, s.toList())

    @Test fun newSuggestionIsAdded() {
        val game = game(mine)
        val drafting = Drafting(Knowledge(game))
        val blank = drafting.check(drafting.start)
        assertEquals(ann, blank.draft.suggester) // her turn
        assertNull(blank.saved)
        assertNull(blank.hint)
        val done = drafting.check(blank.draft.pickAll().disprovedBy(null))
        assertEquals("Already known: Rope is yours, Ann has Library", done.hint)
        assertEquals(game + Suggestion(ann, cards, null), done.saved)
    }

    @Test fun correctionReplacesTheOldVersionAndForgetsWhatItSaid() {
        val other = Suggestion(bob, cards, null)
        val game = game(mine, other)
        val drafting = Drafting(Knowledge(game), 1)
        assertEquals(Draft(mine), drafting.start)
        assertEquals(game, drafting.check(drafting.start).saved)
        assertEquals("Already known: Rope is yours", Drafting(Knowledge(game(mine)), 1).let { it.check(it.start) }.hint) // not that Ann has the Library
        assertEquals(game(mine.copy(shown = "Chef White"), other), drafting.check(drafting.start.saw("Chef White")).saved)
    }

    @Test fun misfitIsAWarningThatCanBeSaved() {
        val drafting = Drafting(Knowledge(game(mine)))
        val checked = drafting.check(Draft(Suggestion(bob, cards, null))) // but Ann has the Library
        assertTrue(checked.warning!!, checked.warning!!.startsWith("This doesn't fit: ") && "this guess" in checked.warning!!)
        assertEquals(2, checked.saved!!.suggestions.size)

        // People are already told that these clash.
        val clashing = Knowledge(game(mine, Suggestion(bob, cards, null)))
        assertNull(Drafting(clashing).let { it.check(Draft(Suggestion(ann, cards, null))) }.warning)
        // Correcting the mistake removes the warning, though the game still has it.
        val fixing = Drafting(clashing, 2)
        assertTrue(fixing.check(fixing.start).warning != null)
        assertNull(fixing.check(fixing.start.disprovedBy(ME)).warning) // I have the Rope
    }

    @Test fun nobodyCanDisproveMyOwnThreeCards() {
        val drafting = Drafting(Knowledge(game().copy(hand = cards.toSet())))
        val checked = drafting.check(Draft().suggestedBy(ME).pickAll().disprovedBy(ann))
        assertEquals("You hold all three cards, so nobody could disprove it.", checked.warning)
        assertNull(checked.saved)
    }
}
