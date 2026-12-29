package app.patinaandpolish.gamemanager.sevenwondersduel

import app.patinaandpolish.gamemanager.sevenwondersduel.Piece.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PieceTest {
    private val ann = 0
    private val bob = 1
    private fun game(vararg owners: Pair<Piece, Int>) = Game(byCards = true, owners = mapOf(*owners))

    @Test fun listsTheWholeBaseGame() {
        val counts = Piece.entries.groupingBy { it.kind }.eachCount()
        assertEquals(
            mapOf(Kind.CIVILIAN to 14, Kind.SCIENCE to 12, Kind.COMMERCIAL to 13, Kind.GUILD to 7, Kind.RESOURCE to 13, Kind.MILITARY to 14,
                Kind.WONDER to 12, Kind.TOKEN to 10),
            counts,
        )
        assertEquals(73, counts.filterKeys { it != Kind.WONDER && it != Kind.TOKEN }.values.sum())
    }

    @Test fun onlyTheChosenPathCounts() {
        val game = game(PALACE to ann, ALTAR to ann, SENATE to bob).run { copy(players = players.map { it.copy(values = mapOf(Line.CIVILIAN to 2)) }) }
        assertEquals(10, game.picked(ann))
        assertEquals(listOf(10, 5), game.scores().map { it.total })
        assertEquals(listOf(10, 5), game.scores().map { it.tiebreak })
        assertEquals(listOf(2, 2), game.copy(byCards = false).scores().map { it.total })
    }

    @Test fun expansionPiecesHaveTheirOwnLinesWhenPicking() {
        val typed = Player(values = mapOf(Line.WONDERS to 9, Line.EXTRA_WONDERS to 3))
        val game = game(SPHINX to ann).copy(players = listOf(typed, Player()), expansions = setOf(Expansion.AGORA))
        assertEquals(6 + 3, game.scores().first().total)
        assertEquals(9, game.copy(byCards = false).scores().first().total)
        assertFalse(Line.WONDERS in game.typedLines)
        assertTrue(Line.EXTRA_WONDERS in game.typedLines)
        assertFalse(Line.EXTRA_WONDERS in game.copy(expansions = emptySet()).typedLines)
    }

    @Test fun guildsCountTheCityWithTheMost() {
        val game = game(MAGISTRATES_GUILD to ann, PALACE to ann, ALTAR to bob, SENATE to bob, BUILDERS_GUILD to bob, PYRAMIDS to ann, SPHINX to ann)
        assertEquals(2, game.picked(ann, Line.GUILDS)) // Bob's two blue cards
        assertEquals(4, game.picked(bob, Line.GUILDS)) // 2 for each of Ann's wonders
    }

    @Test fun shipownersCountsBrownAndGrayInOneCity() {
        assertEquals(2, game(SHIPOWNERS_GUILD to ann, QUARRY to ann, PRESS to ann, CLAY_PIT to bob).picked(ann, Line.GUILDS))
    }

    @Test fun moneylendersCountsTheRichestCity() {
        val game = game(MONEYLENDERS_GUILD to ann).copy(players = listOf(Player(values = mapOf(Line.COINS to 2)), Player(values = mapOf(Line.COINS to 11))))
        assertEquals(3, game.picked(ann, Line.GUILDS))
    }

    @Test fun mathematicsCountsItself() {
        assertEquals(3 * 3 + 7, game(MATHEMATICS to ann, PHILOSOPHY to ann, LAW to ann, STRATEGY to bob).picked(ann, Line.PROGRESS))
    }

    @Test fun tappingTakesMovesAndReturnsAPiece() {
        val taken = Game().tapped(PALACE, ann)
        assertEquals(mapOf(PALACE to ann), taken.owners)
        assertEquals(mapOf(PALACE to bob), taken.tapped(PALACE, bob).owners)
        assertEquals(emptyMap<Piece, Int>(), taken.tapped(PALACE, ann).owners)
    }

    @Test fun cardsWorthNothingShowOnlyForTheirGuild() {
        assertFalse(Kind.MILITARY in Game().kinds)
        assertTrue(Kind.MILITARY in game(TACTICIANS_GUILD to bob).kinds)
        assertFalse(Kind.RESOURCE in game(TACTICIANS_GUILD to bob).kinds)
        assertTrue(Kind.RESOURCE in game(SHIPOWNERS_GUILD to bob).kinds)
    }

    @Test fun newGameReturnsEveryPiece() = assertEquals(Game(), game(PALACE to ann).again())
}
