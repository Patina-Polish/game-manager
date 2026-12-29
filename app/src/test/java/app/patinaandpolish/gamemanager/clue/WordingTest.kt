package app.patinaandpolish.gamemanager.clue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WordingTest {
    private val cards = listOf("Chef White", "Rope", "Library")
    private fun knowledge(vararg s: Suggestion, hand: Set<String> = setOf("Study")) =
        Knowledge(Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), hand, s.toList()))

    @Test fun iAmAlwaysYou() {
        val k = knowledge(Suggestion(1, cards, ME), Suggestion(ME, cards, 2, "Rope"))
        assertEquals("You disproved it, but cannot hold any of these cards", k.game.describe(k.entries[0]))
        assertEquals("#2 You suggested", k.game.title(k.entries[1]))
        assertEquals("Passed: Bob", k.game.passed(k.entries[0].suggestion))
        assertEquals("Passed: You", k.game.passed(Suggestion(2, cards, 1)))
        assertNull(k.game.passed(Suggestion(1, cards, 2)))
    }

    @Test fun evidenceTellsTheWholeSuggestion() {
        val k = knowledge(Suggestion(ME, cards, 2, "Rope"))
        assertEquals("#1 You suggested Chef White, Rope, Library. Certain: Bob showed you Rope. Passed: Ann.", k.evidence(1))
    }

    @Test fun cardsAreLabelledWithWhatIsKnown() {
        val k = knowledge(Suggestion(ME, cards, 2, "Rope"), Suggestion(ME, cards, 1, "Rope"))
        assertEquals("Rope · Bob?", k.labelled("Rope"))
        assertEquals("In doubt: Bob has Rope", k.spokenFact("Rope"))
        assertEquals("Study · yours", k.labelled("Study"))
        assertEquals("Study is yours", k.spokenFact("Study"))
        assertNull(k.fact("Kitchen"))
        assertEquals("Rope ★", knowledge(Suggestion(ME, cards, null)).labelled("Rope"))
    }

    @Test fun chancesNeverLookCertain() {
        assertEquals(listOf("1%", "50%", "99%"), listOf(0.0001, 0.5, 0.9999).map(::share))
        assertEquals("Under 1%", odds(0.004))
    }

    @Test fun badgesAreShortButDistinct() {
        assertEquals(listOf("Me", "A", "B"), badges(listOf("Me", "Ann", "Bob")))
        assertEquals(listOf("Me", "An", "Am", "Ma"), badges(listOf("Me", "Ann", "amy", "Mary")).map { it.replaceFirstChar(Char::uppercase) })
        assertEquals(listOf("Me", "Ann", "Anna"), badges(listOf("Me", "Ann", "Anna")))
    }

    @Test fun marksAreShownAndSpoken() {
        fun both(mark: Mark) = mark.symbol to mark.spoken
        assertEquals("" to "certain, holds it", both(Mark(true)))
        assertEquals("?" to "in doubt, holds it", both(Mark(true, doubtful = true)))
        assertEquals("✗" to "certain, does not hold it", both(Mark(false)))
        assertEquals("✗?" to "in doubt, does not hold it", both(Mark(false, doubtful = true)))
        assertEquals("40%" to "uncertain, 40%", both(Mark(null, chance = 0.4)))
        assertEquals("·" to "unknown", both(Mark(null)))
        assertEquals("✗" to "can't be the solution", solutionSymbol(0.0) to solutionSpoken(0.0))
        assertEquals("1%" to "1% chance of being the solution", solutionSymbol(0.001) to solutionSpoken(0.001))
    }

    @Test fun cardNamesAreSpoken() {
        assertEquals("Rope, solution", CardStatus.Solution(false).spoken("Rope"))
        assertEquals("Rope, in doubt, may be the solution", CardStatus.Solution(true).spoken("Rope"))
        assertEquals("Rope, not the solution", CardStatus.Held(1, false).spoken("Rope"))
        assertEquals(null, CardStatus.Held(1, true).spoken("Rope"))
        assertEquals(null, CardStatus.Open(0.5).spoken("Rope"))
    }

    @Test fun adviceSaysWhereToLook() {
        assertEquals(null, knowledge().advice())
        val two = knowledge(Suggestion(ME, cards, 1, "Rope"), Suggestion(ME, cards, 2, "Rope"))
        assertEquals("${two.contradiction}\nCheck #1 or #2 in History.", two.advice())
    }

    @Test fun accusationsNeverLookCertainUnlessTheyAre() {
        assertEquals("Certain. Make your accusation!", Accusation(cards, 1.0).verdict)
        assertEquals("Under 1% likely to be right", Accusation(cards, 0.001).verdict)
        assertEquals(listOf("Certain", "40%", "About 99%", "About under 1%"), listOf(closeness(ME, 1.0), closeness(ME, 0.4), closeness(1, 1.0), closeness(1, 0.001)))
    }
}
