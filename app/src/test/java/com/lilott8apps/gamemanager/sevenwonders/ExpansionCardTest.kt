package com.lilott8apps.gamemanager.sevenwonders

import com.lilott8apps.gamemanager.sevenwonders.Card.*
import org.junit.Assert.*
import org.junit.Test

class ExpansionCardTest {
    private val both = setOf(Expansion.LEADERS, Expansion.CITIES)
    private fun player(vararg cards: Card) = Player(cards = cards.toSet())
    private fun game(vararg players: Player, expansions: Set<Expansion> = both) =
        Game(players.toList() + List(maxOf(0, 3 - players.size)) { Player() }, expansions, byCards = true)
    private fun leaders(vararg players: Player) = game(*players).picked(0, Line.LEADERS)
    private fun black(vararg players: Player) = game(*players).picked(0, Line.BLACK)

    @Test fun listsEveryCardThatScores() {
        // Of 55 leaders, 23 only help during the game. So do 18 of the 42 black cards.
        assertEquals(55 - 23, Card.entries.count { it.kind == Kind.LEADER })
        assertEquals(42 - 18, Card.entries.count { it.kind == Kind.BLACK })
        // All of those score something, or say how they do.
        Card.entries.filter { it.kind == Kind.LEADER || it.kind == Kind.BLACK }.forEach {
            assertTrue(it.title, it.points > 0 || it.symbol != null || it.rule != null)
        }
    }

    @Test fun cardsComeWithTheirExpansions() {
        fun cards(kind: Kind, vararg e: Expansion) = game(expansions = e.toSet()).cards(kind)
        assertFalse(Kind.LEADER in game(expansions = emptySet()).kinds)
        assertEquals(30, cards(Kind.LEADER, Expansion.LEADERS).size)
        assertTrue(DARIUS in cards(Kind.LEADER, Expansion.LEADERS, Expansion.CITIES))
        assertEquals(13, cards(Kind.GUILD).size) // with 3 promos
        assertTrue(SHADOW_GUILD in cards(Kind.GUILD, Expansion.CITIES))
        assertTrue(DIPLOMATS_GUILD in cards(Kind.GUILD, Expansion.LEADERS))
    }

    @Test fun uncheckedExpansionsDoNotCount() {
        val ann = player(CLEOPATRA, EUCLID, CAPITOL, PALACE).copy(others = mapOf(Kind.BLACK to 2))
        assertEquals(5 + 1 + 8 + 8, game(ann).scores().first().total)
        assertEquals(8, game(ann, expansions = emptySet()).scores().first().total)
    }

    @Test fun thereIsOneOfEach() {
        val eight = Game(List(8) { if (it == 0) player(PLATO, CAPITOL, WORKERS_GUILD) else Player() }, both, byCards = true)
        listOf(PLATO, CAPITOL, WORKERS_GUILD).forEach { assertFalse(eight.canTap(it, 1)) }
    }

    @Test fun leadersCountTheirOwnCity() {
        assertEquals(2 * 2, leaders(player(PERICLES, WALLS, CIRCUS), player(STABLES)))
        assertEquals(2 * 3, leaders(player(AMYTIS).copy(stages = 3)))
        assertEquals(3, leaders(player(DARIUS, CAPITOL).copy(others = mapOf(Kind.BLACK to 2))))
        assertEquals(3, leaders(player(MIDAS).copy(values = mapOf(Line.COINS to 11))))
        assertEquals(3 * 2, leaders(player(JUSTINIAN, PALACE, ALTAR, WALLS, STABLES, CIRCUS, STUDY, LODGE)))
        assertEquals(7, leaders(player(PLATO, MINE, LOOM, ALTAR, TAVERN, WALLS, STUDY, SPIES_GUILD)))
        assertEquals(0, leaders(player(PLATO, MINE, LOOM, ALTAR, TAVERN, WALLS, STUDY)))
    }

    @Test fun moreThanEachNeighborIsStrict() {
        val phryne = player(PHRYNE, PALACE, ALTAR)
        assertEquals(5, leaders(phryne, player(SENATE), player(TEMPLE)))
        assertEquals(0, leaders(phryne, player(SENATE), player(TEMPLE, BATHS)))
        fun coins(n: Int) = mapOf(Line.COINS to n)
        assertEquals(5, leaders(player(MAKEDA).copy(values = coins(5)), Player(values = coins(4)), Player()))
        assertEquals(0, leaders(player(MAKEDA)))
    }

    @Test fun cardsCountTokens() {
        val tokens = mapOf(Token.ONE to 2, Token.THREE to 3, Token.FIVE to 1)
        fun leader(card: Card) = leaders(player(card).copy(tokens = tokens))
        fun black(card: Card) = black(player(card).copy(tokens = tokens))
        assertEquals(6, leader(ALEXANDER))
        assertEquals(1 + 3, leader(GORGO))
        assertEquals(6, leader(CYNISCA))
        assertEquals(0, leaders(player(CYNISCA).copy(tokens = tokens + (Token.DEFEAT to 1))))
        assertEquals(listOf(4, 9, 4, 6), listOf(CELLS, GUARDHOUSE, PRISON, SLAVE_MARKET).map(::black))
    }

    @Test fun agrippinaStandsAlone() {
        assertEquals(7, leaders(player(AGRIPPINA)))
        assertEquals(0, leaders(player(AGRIPPINA).copy(others = mapOf(Kind.LEADER to 1))))
        assertEquals(2, leaders(player(AGRIPPINA, SAPPHO)))
    }

    @Test fun expansionGuildsCountTheNeighbors() {
        fun guild(card: Card, vararg others: Player) = game(player(card), *others).picked(0, Line.GUILDS)
        assertEquals(3, guild(SHADOW_GUILD, player(CAPITOL), Player(others = mapOf(Kind.BLACK to 2))))
        assertEquals(2, guild(DIPLOMATS_GUILD, player(PLATO), Player(others = mapOf(Kind.LEADER to 1))))
        assertEquals(6, guild(ARCHITECTS_GUILD, player(SPIES_GUILD), player(WORKERS_GUILD)))
        fun coins(n: Int) = Player(values = mapOf(Line.COINS to n))
        assertEquals(3, guild(GAMERS_GUILD, coins(5), coins(4))) // together
        assertEquals(10, guild(GAMERS_GUILD, coins(50), coins(4)))
    }

    @Test fun aristotleMakesSetsWorthTen() {
        val cards = arrayOf(SCHOOL, LODGE, STUDY)
        assertEquals(13, game(player(ARISTOTLE, *cards)).scores().first().total)
        assertEquals(10, game(player(*cards).copy(aristotle = true)).scores().first().total) // from the other path
    }

    @Test fun blackCardsCopyOnlyTheNeighborsGreenCards() {
        fun total(vararg neighbors: Player) = game(player(PIGEONHOLE, SCHOOL, LIBRARY, LODGE), *neighbors).scores().first().total
        assertEquals(4 + 1, total())
        assertEquals(9 + 1, total(player(SCRIPTORIUM)))
        assertEquals(4 + 1 + 1 + 7, total(player(SCRIPTORIUM), player(WORKSHOP)))
        assertEquals(4 + 1, total(player(EUCLID, SCIENTISTS_GUILD)))
    }

    @Test fun extraSymbolsGoWhereTheyScoreMost() {
        assertEquals(16, science(3, 0, 0, most = 1))
        assertEquals(9 + 1, science(2, 1, 0, most = 1)) // can't complete the set
        assertEquals(1 + 1 + 1 + 7, science(2, 1, 0, swap = true))
        assertEquals(16, science(3, 1, 0, swap = true))
        assertEquals(0, science(0, 0, 0, swap = true))
        assertEquals(16, game(player(ENHEDUANIA, SCHOOL, LIBRARY, UNIVERSITY)).scores().first().total)
        assertEquals(16, game(player(AGANICE, SCHOOL, LIBRARY, UNIVERSITY, LODGE)).scores().first().total)
    }

    @Test fun buriedLeadersScoreDoubleTheirCost() {
        val player = Player(wonder = Wonder.ABU_SIMBEL, night = true, built = setOf(0), buried = mapOf(0 to 5, 1 to 6))
        assertEquals(10, game(player).picked(0, Line.WONDER))
        assertEquals(22, game(player.copy(built = setOf(0, 1))).picked(0, Line.WONDER))
        assertEquals(0, player.choosing(Wonder.ABU_SIMBEL, false).buried.size)
    }

    @Test fun onlyArmadaAndEdificeCardsAreStillTyped() {
        fun lines(vararg e: Expansion) = game(expansions = e.toSet()).typedLines
        listOf(Line.EXTRA, Line.LEADERS, Line.BLACK).forEach { assertFalse(it in lines(Expansion.LEADERS, Expansion.CITIES)) }
        assertTrue(Line.DEBT in lines(Expansion.CITIES))
        assertTrue(Line.EXTRA in lines(Expansion.EDIFICE))
    }
}
