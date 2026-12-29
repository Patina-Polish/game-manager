package app.patinaandpolish.gamemanager.sevenwonders

import app.patinaandpolish.gamemanager.sevenwonders.Card.*
import org.junit.Assert.*
import org.junit.Test

class ArmadaEdificeTest {
    private val all = Expansion.entries.toSet()
    private fun player(vararg cards: Card) = Player(cards = cards.toSet())
    private fun game(vararg players: Player, expansions: Set<Expansion> = all) =
        Game(players.toList() + List(maxOf(0, 3 - players.size)) { Player() }, expansions, byCards = true)
    private fun total(vararg players: Player) = game(*players).scores().first().total

    /** Everyone's game with these edifices finished. */
    private fun built(vararg edifices: Edifice, players: List<Player>) =
        game(*players.toTypedArray()).copy(edifices = edifices.associateBy { it.age }, finished = edifices.map { it.age }.toSet())

    @Test fun listsEveryPiece() {
        val armada = Card.entries.filter { Expansion.ARMADA in it.needs && it.kind != Kind.ISLAND }
        assertEquals(mapOf(Kind.CIVILIAN to 6, Kind.COMMERCIAL to 6, Kind.MILITARY to 6, Kind.SCIENCE to 6), armada.groupingBy { it.kind }.eachCount())
        assertEquals(27 - 18, Card.entries.count { it.kind == Kind.ISLAND }) // the other 18 don't score
        assertEquals(listOf(5, 5, 5), (0..2).map { age -> Edifice.entries.count { it.age == age } })
    }

    @Test fun armadaCardsComeWithTheExpansionOneOfEach() {
        fun yellow(players: Int, vararg e: Expansion) = Game(List(players) { Player() }, e.toSet(), byCards = true).cards(Kind.COMMERCIAL)
        assertFalse(PORT_CUSTOMS in yellow(4))
        assertTrue(PORT_CUSTOMS in yellow(3, Expansion.ARMADA))
        assertFalse(EASTERN_EMPORIUM in yellow(3, Expansion.ARMADA))
        assertTrue(EASTERN_EMPORIUM in yellow(4, Expansion.ARMADA))
        val eight = Game(List(8) { if (it == 0) player(PIRATE_CREW) else Player() }, setOf(Expansion.ARMADA), byCards = true)
        assertFalse(eight.canTap(PIRATE_CREW, 1))
    }

    @Test fun armadaCardsCountAsTheirColor() {
        assertEquals(5 + 2, total(player(NAVAL_HEADQUARTERS, DRY_HOLD, NEBUCHADNEZZAR)))
        assertEquals(1, game(player(SPIES_GUILD), player(PIER)).picked(0, Line.GUILDS))
        assertEquals(0, game(player(NEBUCHADNEZZAR, DRY_HOLD), expansions = setOf(Expansion.LEADERS)).picked(0, Line.LEADERS))
    }

    @Test fun fleetsScoreTheirSpace() {
        fun fleet(blue: Int) = game(Player(blueFleet = blue)).picked(0, Line.FLEET)
        assertEquals(listOf(0, 1, 2, 4, 6, 8, 10), (0..6).map(::fleet))
        fun customs(yellow: Int) = game(player(PORT_CUSTOMS).copy(yellowFleet = yellow)).picked(0, Line.COMMERCIAL)
        assertEquals(listOf(0, 2, 2, 4, 4, 6, 8), (0..6).map(::customs))
    }

    @Test fun islandsScore() {
        fun islands(player: Player) = game(player).picked(0, Line.ISLANDS)
        assertEquals(3 + 5 + 3 + 7, islands(player(INHABITED_ISLAND, OASIS_OF_STATUES, PIRATE_OASIS, ROYAL_ARCHIPELAGO)))
        assertEquals(2 * 4 + 7, islands(player(SHELTERED_ARCHIPELAGO, ROYAL_ARCHIPELAGO).copy(others = mapOf(Kind.ISLAND to 2))))
        assertEquals(6, islands(player(LUSH_ARCHIPELAGO).copy(yellowFleet = 5)))
        assertEquals(3, islands(player(RAINBOW_ARCHIPELAGO, WALLS, PIER, CIRCUS, PALACE)))
        assertEquals(4, islands(player(RAINBOW_ARCHIPELAGO, WALLS).copy(others = mapOf(Kind.BLACK to 4, Kind.LEADER to 9))))
    }

    @Test fun armadaSymbolsJoinScience() {
        assertEquals(16, total(player(SCHOOL, LIBRARY, NAVIGATION_FIRM, EMERALD_ARCHIPELAGO)))
        assertEquals(10, total(player(SCHOOL, LODGE, GOLDEN_ARCHIPELAGO)))
        // Green cards without a symbol have nothing to copy.
        assertEquals(1, total(player(PIGEONHOLE, SCHOOL), player(CABINET_OF_EXPLORERS)))
    }

    @Test fun finishedEdificesRewardEachPawn() {
        val ann = player(QUARRY, MINE, LOOM, PALACE, ALTAR).copy(stages = 3, pawns = mapOf(0 to 1, 1 to 2, 2 to 1))
        fun points(vararg e: Edifice) = built(*e, players = listOf(ann, player(TEMPLE))).picked(0, Line.EDIFICE)
        assertEquals(3, points(Edifice.BELVEDERE))
        assertEquals(3, points(Edifice.ARTISAN_DISTRICT))
        assertEquals(2 * 2, points(Edifice.AMPHITHEATER))
        assertEquals(3, points(Edifice.ARCHIVES))
        assertEquals(0, points(Edifice.OUTPOST, Edifice.FACTORY, Edifice.MILITARY_SCHOOL))
        assertEquals(3 + 4 + 3, points(Edifice.BELVEDERE, Edifice.AMPHITHEATER, Edifice.ARCHIVES))
    }

    @Test fun anUnfinishedEdificeGivesNothing() {
        val game = built(Edifice.BELVEDERE, players = listOf(Player(stages = 3, pawns = mapOf(0 to 1)), Player(stages = 3)))
        assertEquals(3, game.picked(0, Line.EDIFICE))
        assertEquals(0, game.picked(1, Line.EDIFICE)) // no pawn
        assertEquals(0, game.copy(finished = emptySet()).picked(0, Line.EDIFICE))
    }

    @Test fun agoraRepeatsTheBestGuild() {
        fun agora(player: Player, vararg others: Player) = built(Edifice.AGORA, players = listOf(player.copy(pawns = mapOf(2 to 1)), *others)).picked(0, Line.EDIFICE)
        assertEquals(0, agora(player(PALACE)))
        assertEquals(5, agora(player(FORGERS_GUILD, SPIES_GUILD), player(WALLS)))
        // Another symbol of any kind: 2 of a kind and one other become a set, or three of a kind.
        val scientist = player(SCIENTISTS_GUILD, SCHOOL)
        assertEquals(science(1, 0, 0, any = 2) - science(1, 0, 0, any = 1), agora(scientist))
        assertEquals(6, agora(scientist))
    }

    @Test fun engineersNeedsAPawnFromEachAge() {
        val ann = player(ENGINEERS_GUILD).copy(pawns = mapOf(0 to 1, 1 to 1, 2 to 1))
        assertEquals(7, game(ann).picked(0, Line.GUILDS))
        assertEquals(0, game(ann.copy(pawns = mapOf(0 to 2, 1 to 1))).picked(0, Line.GUILDS))
    }

    @Test fun debtIsTypedAndSubtracted() {
        val ann = Player(values = mapOf(Line.EDIFICE to 4, Line.EDIFICE_DEBT to 5), stages = 3, pawns = mapOf(0 to 1))
        val game = built(Edifice.BELVEDERE, players = listOf(ann))
        assertEquals(3 - 5, game.scores().first().total)
        assertEquals(4, game.copy(byCards = false).scores().first().total)
        assertTrue(Line.EDIFICE_DEBT in game.typedLines)
        assertFalse(Line.EDIFICE in game.typedLines)
        assertFalse(Line.EDIFICE_DEBT in game.copy(byCards = false).lines)
        assertEquals(listOf(Line.NAVAL), game(expansions = setOf(Expansion.ARMADA)).typedLines.filter { it.expansion != null })
    }

    @Test fun uncheckedExpansionsDoNotCount() {
        val ann = Player(blueFleet = 6, stages = 3, pawns = mapOf(0 to 1))
        val game = built(Edifice.BELVEDERE, players = listOf(ann, Player(), Player(), Player()))
        assertEquals(10 + 3, game.picked(0))
        assertFalse(game.canRemove(0))
        val none = game.copy(expansions = emptySet())
        assertEquals(0, none.picked(0))
        assertEquals(0, none.scores().first().total)
        assertTrue(none.copy(players = none.players.map { it.copy(stages = 0) }).canRemove(0))
    }
}
