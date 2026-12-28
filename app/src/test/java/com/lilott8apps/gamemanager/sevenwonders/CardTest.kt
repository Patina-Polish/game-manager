package com.lilott8apps.gamemanager.sevenwonders

import com.lilott8apps.gamemanager.sevenwonders.Card.*
import org.junit.Assert.*
import org.junit.Test

class CardTest {
    /** A game by cards, with a player for each set, in seating order. */
    private fun game(vararg cards: Set<Card>) = Game(cards.map { Player(cards = it) }, byCards = true)

    @Test fun copiesFillEveryHand() {
        for (players in 3..7) {
            val copies = Card.entries.filter { !it.kind.unique }.sumOf { it.copies(players) }
            assertEquals(3 * 7 * players, copies + players + 2) // and the guilds
        }
        assertEquals(10, Card.entries.count { it.kind == Kind.GUILD && it.needs.isEmpty() && !it.promo })
    }

    @Test fun onlyTheChosenPathCounts() {
        val ann = Player(
            values = mapOf(Line.CIVILIAN to 2, Line.WONDER to 3), symbols = mapOf(Symbol.GEAR to 1),
            cards = setOf(PALACE, STUDY, WORKSHOP), extraSymbols = mapOf(Symbol.GEAR to 1),
        )
        val game = Game(listOf(ann, Player(), Player()), byCards = true)
        assertEquals(3 + 8 + 9, game.scores().first().total)
        assertEquals(3 + 2 + 1, game.copy(byCards = false).scores().first().total)
        assertFalse(Line.CIVILIAN in game.typedLines)
        assertTrue(Line.CIVILIAN in game.copy(byCards = false).typedLines)
    }

    @Test fun expansionCardsAreTypedWhenPicking() {
        val game = game(setOf(), setOf(), setOf())
        assertFalse(Line.EXTRA in game.typedLines)
        assertTrue(Line.EXTRA in game.copy(expansions = setOf(Expansion.ARMADA)).typedLines)
        assertFalse(Line.EXTRA in game.copy(expansions = setOf(Expansion.ARMADA), byCards = false).typedLines)
    }

    @Test fun yellowCardsCountTheirOwnCity() {
        val game = game(setOf(LIGHTHOUSE, TAVERN, CHAMBER_OF_COMMERCE, LOOM, PRESS, HAVEN, QUARRY, LUDUS), setOf(BARRACKS, FORUM), setOf())
        assertEquals(5 + 2 * 2 + 1 + 0, game.picked(0, Line.COMMERCIAL))
        val arena = Game(listOf(Player(cards = setOf(ARENA), stages = 3), Player(stages = 2), Player()), byCards = true)
        assertEquals(3, arena.picked(0, Line.COMMERCIAL))
    }

    @Test fun guildsCountOnlyTheNeighbors() {
        val blue = setOf(PALACE, ALTAR)
        val game = game(setOf(MAGISTRATES_GUILD, SENATE), blue, blue, setOf(TEMPLE)) // the third is across the table
        assertEquals(3, game.picked(0, Line.GUILDS))
        assertEquals(4, game(setOf(CRAFTSMENS_GUILD), setOf(LOOM), setOf(PRESS)).picked(0, Line.GUILDS))
        // The last player sits next to the first.
        assertEquals(1, game(setOf(SAWMILL), setOf(), setOf(), setOf(WORKERS_GUILD)).picked(3, Line.GUILDS))
    }

    @Test fun shipownersCountsItsOwnCityAndItself() =
        assertEquals(4, game(setOf(SHIPOWNERS_GUILD, SPIES_GUILD, QUARRY, LOOM), setOf(MINE), setOf()).picked(0, Line.GUILDS))

    @Test fun buildersCountsAllThreeWonders() {
        val players = listOf(Player(cards = setOf(BUILDERS_GUILD), stages = 3), Player(stages = 2), Player(stages = 4), Player(stages = 1))
        assertEquals(6, Game(players, byCards = true).picked(0, Line.GUILDS))
    }

    @Test fun decoratorsNeedsTheWholeWonder() {
        fun points(finished: Boolean) =
            Game(listOf(Player(cards = setOf(DECORATORS_GUILD), finished = finished), Player(), Player())).picked(0, Line.GUILDS)
        assertEquals(0, points(false))
        assertEquals(7, points(true))
    }

    @Test fun scientistsSymbolGoesWhereItScoresMost() =
        assertEquals(10, game(setOf(SCIENTISTS_GUILD, SCHOOL, LODGE), setOf(), setOf()).scores().first().total)

    @Test fun aCardRunsOutAndCanBeGivenBack() {
        val game = game(setOf(PALACE), setOf(), setOf())
        assertTrue(game.canTap(PALACE, 0))
        assertFalse(game.canTap(PALACE, 1))
        assertEquals(game, game.tapped(PALACE, 1))
        assertEquals(emptySet<Card>(), game.tapped(PALACE, 0).players[0].cards)
        val seven = game.copy(players = game.players + List(4) { Player() })
        assertTrue(seven.canTap(PALACE, 1))
        assertFalse(seven.tapped(PALACE, 1).canTap(PALACE, 2))
        assertTrue(game(*Array(8) { if (it < 7) setOf(PALACE) else setOf() }).canTap(PALACE, 7))
    }

    @Test fun listsCardsInPlayAndAnyAlreadyPicked() {
        assertFalse(WELL in game(setOf(), setOf(), setOf()).cards(Kind.CIVILIAN))
        assertTrue(WELL in game(setOf(), setOf(), setOf(), setOf()).cards(Kind.CIVILIAN))
        assertTrue(WELL in game(setOf(WELL), setOf(), setOf()).cards(Kind.CIVILIAN)) // after a player left
    }

    @Test fun aPlayerWithCardsStays() {
        val game = game(setOf(PALACE), setOf(), setOf(), setOf())
        assertFalse(game.canRemove(0))
        assertTrue(game.canRemove(1))
    }

    @Test fun newGameReturnsEveryCard() = assertEquals(Game(), game(setOf(PALACE), setOf(), setOf()).again())
}
