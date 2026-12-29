package app.patinaandpolish.gamemanager.sevenwondersduel

import org.junit.Assert.*
import org.junit.Test

class DuelTest {
    private val ann = Player("Ann", mapOf(Line.CIVILIAN to 12, Line.COINS to 8, Line.DIVINITIES to 9, Line.SENATE to 3), temples = 2)
    private val bob = Player("", mapOf(Line.CIVILIAN to 10))
    private fun totals(game: Game) = game.scores().map { it.total }

    @Test fun totalsCountOnlyTheExpansionsPlayed() {
        assertEquals(listOf(14, 10), totals(Game(listOf(ann, bob))))
        assertEquals(listOf(14 + 9 + 12, 10), totals(Game(listOf(ann, bob), setOf(Expansion.PANTHEON))))
        assertEquals(listOf(14 + 3, 10), totals(Game(listOf(ann, bob), setOf(Expansion.AGORA))))
    }

    @Test fun militaryFavorsOnePlayer() {
        assertEquals(listOf(19, 10), totals(Game(listOf(ann, bob), military = 5)))
        assertEquals(listOf(14, 20), totals(Game(listOf(ann, bob), military = -10)))
    }

    @Test fun blueCardsBreakTies() = assertEquals(listOf(12, 10), Game(listOf(ann, bob)).scores().map { it.tiebreak })

    @Test fun supremacyWinsWhateverThePoints() {
        val game = Game(listOf(ann, bob), setOf(Expansion.AGORA), supremacy = Supremacy.POLITICAL, supreme = 1)
        assertEquals("Player 2 wins by political supremacy", game.headline())
        assertEquals("Ann wins", game.copy(supremacy = null).headline())
        // Without Agora there is no Senate to control.
        assertEquals("Ann wins", game.copy(expansions = emptySet()).headline())
    }

    @Test fun newGameKeepsNamesAndExpansions() {
        val old = Game(listOf(ann, bob), setOf(Expansion.AGORA), 5, Supremacy.MILITARY, 1, started = true)
        assertEquals(Game(listOf(Player("Ann"), Player("")), setOf(Expansion.AGORA)), old.again())
    }
}
