package app.patinaandpolish.gamemanager.sevenwonders

import org.junit.Assert.*
import org.junit.Test

class SevenWondersTest {
    @Test fun scienceScoresSquaresAndSets() {
        assertEquals(0, science(0, 0, 0))
        assertEquals(16, science(2, 2, 1))
        assertEquals(100, science(10, 0, 0))
    }

    @Test fun anySymbolsGoWhereTheyScoreMost() {
        assertEquals(16, science(0, 3, 0, any = 1)) // a fourth of a kind
        assertEquals(10, science(1, 1, 0, any = 1)) // a set
        assertEquals(26, science(4, 1, 0, any = 1))
        assertEquals(28, science(4, 1, 0, any = 1, perSet = 10)) // Aristotle makes the set better
    }

    @Test fun totalsCountOnlyTheExpansionsPlayed() {
        val ann = Player("Ann", mapOf(Line.MILITARY to -3, Line.COINS to 11, Line.CIVILIAN to 20, Line.BLACK to 6, Line.DEBT to 4, Line.EDIFICE to -5),
            symbols = mapOf(Symbol.TABLET to 1, Symbol.COMPASS to 1, Symbol.GEAR to 1), aristotle = true)
        fun total(vararg e: Expansion) = Game(listOf(ann), e.toSet()).scores().single().total
        assertEquals(-3 + 3 + 20 + 10, total())
        assertEquals(30 + 2, total(Expansion.CITIES))
        assertEquals(30 - 5, total(Expansion.EDIFICE))
        assertEquals(30 + 3, total(Expansion.LEADERS))
    }

    @Test fun coinsBreakTies() {
        assertEquals(11, Game(listOf(Player("Ann", mapOf(Line.COINS to 11)))).scores().single().tiebreak)
    }

    @Test fun playerCountDependsOnExpansions() {
        fun game(n: Int, vararg e: Expansion) = Game(List(n) { Player() }, e.toSet())
        assertNull(game(3).problem)
        assertNull(game(7).problem)
        assertFalse(game(7).canAdd)
        assertTrue(game(7, Expansion.CITIES).canAdd)
        assertNull(game(8, Expansion.ARMADA).problem)
        assertNotNull(game(8).problem)
        assertNotNull(game(8, Expansion.ARMADA, Expansion.EDIFICE).problem)
        assertFalse(game(3).canRemove(0))
        assertTrue(game(4).canRemove(0))
    }

    @Test fun onlyScoresInViewKeepAPlayer() {
        val players = List(4) { Player(values = mapOf(Line.BLACK to 1)) }
        assertTrue(Game(players).canRemove(0))
        assertFalse(Game(players, setOf(Expansion.CITIES)).canRemove(0))
    }

    @Test fun newGameKeepsNamesAndExpansions() {
        val old = Game(listOf(Player("Ann", mapOf(Line.COINS to 3))), setOf(Expansion.CITIES), started = true)
        assertEquals(Game(listOf(Player("Ann")), setOf(Expansion.CITIES)), old.again())
    }
}
