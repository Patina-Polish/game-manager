package app.patinaandpolish.gamemanager.sevenwonders

import app.patinaandpolish.gamemanager.sevenwonders.Card.*
import app.patinaandpolish.gamemanager.sevenwonders.Wonder.*
import org.junit.Assert.*
import org.junit.Test

class WonderTest {
    private fun built(wonder: Wonder, night: Boolean = false, vararg stages: Int) = Player(wonder = wonder, night = night, built = stages.toSet())
    private fun game(vararg players: Player, expansions: Set<Expansion> = emptySet()) =
        Game(players.toList() + List(3 - players.size) { Player() }, expansions, byCards = true)

    @Test fun everyWonderHasItsStages() {
        assertEquals(7, Wonder.entries.count { it.expansion == null })
        assertEquals(14, Wonder.entries.size)
        fun counts(night: Boolean) = Wonder.entries.associateWith { it.stages(night).size }
        assertEquals(setOf(ROMA), counts(false).filterValues { it != 3 }.keys)
        assertEquals(setOf(BABYLON, RHODOS, BYZANTIUM, PETRA, ABU_SIMBEL, CARTHAGE), counts(true).filterValues { it == 2 }.keys)
        assertEquals(4, GIZAH.stages(true).size)
    }

    @Test fun stagesScoreOnlyOnceBuilt() {
        fun points(player: Player) = game(player).picked(0, Line.WONDER)
        assertEquals(0, points(built(GIZAH)))
        assertEquals(8, points(built(GIZAH, false, 0, 1)))
        assertEquals(20, points(built(GIZAH, true, 0, 1, 2, 3)))
        assertEquals(17, points(built(PETRA, true, 0, 1)))
    }

    @Test fun anotherWonderIsTyped() {
        val player = Player(values = mapOf(Line.WONDER to 9), stages = 2)
        assertEquals(9, game(player).scores().first().total)
        assertEquals(0, game(player.copy(wonder = GIZAH)).scores().first().total)
    }

    @Test fun symbolStagesCountUnderScience() {
        assertEquals(3 + 1, game(built(BABYLON, false, 0, 1)).scores().first().total)
        val cards = setOf(SCHOOL, LODGE)
        assertEquals(10, game(built(BABYLON, true, 0, 1).copy(cards = cards)).scores().first().total)
    }

    @Test fun carthageScoresOnlyTheChosenHalf() {
        val player = built(CARTHAGE, true, 0, 1)
        fun total(vararg halves: Pair<Int, Boolean>) = game(player.copy(halves = mapOf(*halves))).scores().first().total
        assertEquals(0, total())
        assertEquals(4 + 1, total(0 to true, 1 to true))
        assertEquals(1, total(0 to false, 1 to true))
        assertEquals(0, game(player.copy(built = emptySet(), halves = mapOf(0 to true))).scores().first().total)
    }

    @Test fun stagesAreBuiltInOrder() {
        val player = built(GIZAH).tapped(1)
        assertEquals(setOf(0, 1), player.built)
        assertEquals(setOf(0), player.tapped(1).built)
        assertEquals(setOf(0), player.tapped(0).built)
        assertEquals(emptySet<Int>(), player.tapped(0).tapped(0).built)
        assertEquals(setOf(2, 0), built(SIRACUSA).tapped(2).tapped(0).built)
        assertEquals(setOf(0), built(SIRACUSA).tapped(2).tapped(0).tapped(2).built)
    }

    @Test fun cardsCountTheStagesBuilt() {
        val ann = built(GIZAH, false, 0, 1, 2).copy(cards = setOf(ARENA, DECORATORS_GUILD, BUILDERS_GUILD))
        val game = game(ann, built(BABYLON, true, 0), Player(stages = 3))
        assertEquals(3, game.picked(0, Line.COMMERCIAL))
        assertEquals(7 + 3 + 1 + 3, game.picked(0, Line.GUILDS))
        assertEquals(0, game(built(GIZAH, true, 0, 1, 2).copy(cards = setOf(DECORATORS_GUILD))).picked(0, Line.GUILDS))
    }

    @Test fun aWonderHasOneOwnerAndComesWithItsExpansion() {
        val game = game(built(GIZAH))
        assertTrue(game.canChoose(GIZAH, 0))
        assertFalse(game.canChoose(GIZAH, 1))
        assertFalse(PETRA in game.wonders)
        assertTrue(PETRA in game.copy(expansions = setOf(Expansion.CITIES)).wonders)
        assertTrue(PETRA in game(built(PETRA)).wonders) // after its expansion was unticked
    }

    @Test fun anotherSideOrWonderStartsUnbuilt() {
        val player = built(CARTHAGE, true, 0).copy(halves = mapOf(0 to true))
        assertEquals(built(CARTHAGE), player.choosing(CARTHAGE, false))
        assertEquals(built(GIZAH, true), player.choosing(GIZAH, true))
        assertEquals(player, player.choosing(CARTHAGE, true))
    }

    @Test fun tokensMakeUpMilitaryWhenPicking() {
        val ann = Player(values = mapOf(Line.MILITARY to 2), tokens = mapOf(Token.ONE to 2, Token.THREE to 1, Token.FIVE to 2, Token.DEFEAT to 3))
        val game = game(ann)
        assertEquals(2 + 3 + 10 - 3, game.scores().first().total)
        assertEquals(2, game.copy(byCards = false).scores().first().total)
        assertEquals(0, game.picked(0)) // typed on the sheet, so not part of what was picked
        assertFalse(Line.MILITARY in game.typedLines)
        assertFalse(Line.WONDER in game.typedLines)
    }

    @Test fun aPlayerWithAWonderOrTokensStays() {
        val game = Game(listOf(built(GIZAH), Player(tokens = mapOf(Token.ONE to 1)), Player(), Player()))
        assertEquals(listOf(false, false, true, true), game.players.indices.map(game::canRemove))
    }
}
