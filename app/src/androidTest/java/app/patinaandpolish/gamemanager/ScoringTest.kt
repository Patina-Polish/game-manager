package app.patinaandpolish.gamemanager

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ScoringTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun open() {
        erase()
        rule.setContent { GameManagerApp() }
    }

    @After fun erase() = listOf("open", "sevenwonders", "sevenwondersduel").forEach { save(rule.activity, it, null) }

    private fun back() = rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
    private fun open(game: String) = rule.onNode(hasText(game) and !isSelectable()).performClick()
    private fun tap(text: String) = rule.onNodeWithText(text).performClick()
    private fun enter(field: String, text: String) = rule.onNodeWithContentDescription(field).performScrollTo().performTextInput(text)

    @Test
    fun scoresSevenWondersAndKeepsTheGame() {
        open("7 Wonders")
        rule.onNodeWithText("Player 1").performTextInput("Ann")
        rule.onNodeWithText("Leaders").performScrollTo().performClick()
        tap("Enter totals")

        enter("Military, Ann", "3")
        rule.onNodeWithContentDescription("Change sign of Military, Ann").performClick()
        enter("Coins, Ann", "7")
        enter("Leaders, Player 2", "4")
        listOf("Tablet", "Compass").forEach { enter("$it, Ann", "1") }
        enter("Any, Ann", "1")
        rule.onAllNodesWithText("Aristotle").onFirst().performClick()
        rule.onNodeWithText("13 points").assertExists()

        tap("Results")
        rule.onNodeWithText("Ann wins").assertExists()
        rule.onNodeWithText("12").assertExists() // -3 military, 2 coins, 13 science

        back() // to the sheet
        listOf("7 Wonders Duel", "7 Wonders").forEach {
            rule.onNodeWithContentDescription("Open menu").performClick()
            rule.onNode(hasText(it) and isSelectable()).performClick()
        }
        rule.onNodeWithContentDescription("Military, Ann").assertTextEquals("-3")

        rule.onNodeWithContentDescription("More options").performClick()
        tap("Edit setup")
        rule.onNodeWithText("Ann").assertExists()
        tap("Enter totals")
        rule.onNodeWithContentDescription("Military, Ann").assertTextEquals("-3")

        rule.onNodeWithContentDescription("More options").performClick()
        tap("New game")
        rule.onNode(hasText("New game") and hasAnyAncestor(isDialog())).performClick()
        rule.onNodeWithText("Leaders").assertIsSelected()
        tap("Enter totals")
        rule.onNodeWithContentDescription("Military, Ann").assertTextEquals("")
    }

    @Test
    fun picksSevenWondersCardsInSeatingOrder() {
        open("7 Wonders")
        listOf("Ann", "Bob", "Cat").forEachIndexed { i, name -> rule.onNodeWithText("Player ${i + 1}").performTextInput(name) }
        tap("Pick cards")

        listOf("Gizah", "Stage 3 (7 points)", "Palace", "Magistrates Guild", "Study").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        tap("Next: Bob's cards")
        listOf("Gizah (Ann's)", "Palace (Ann's)").forEach { rule.onNodeWithText(it).performScrollTo().assertIsNotEnabled() }
        rule.onNodeWithText("Altar").performScrollTo().performClick()
        rule.onNodeWithText("Arena").performScrollTo().performClick()
        rule.onNodeWithText("3").performScrollTo().performClick()
        tap("Next: Cat's cards")
        back()
        rule.onNodeWithText("Bob's cards").assertExists()
        tap("Next: Cat's cards")
        tap("Done with Cat")

        rule.onNodeWithText("Ann: 25 points").assertExists()
        rule.onNodeWithText("Bob: 6 points").assertExists()
        rule.onNodeWithContentDescription("Civilian (blue), Ann").assertDoesNotExist()
        rule.onNodeWithContentDescription("Change Ann's cards").performClick()
        rule.onNodeWithText("Magistrates Guild: 1 point, counting your neighbors' blue cards").assertExists()
        tap("Done with Ann")
        enter("3 points, Ann", "2")
        enter("Defeats, Ann", "1")
        enter("Gear, Ann", "1")
        tap("Results")
        rule.onNodeWithText("Ann wins").assertExists()
        rule.onNodeWithText("Military 5 · Wonder 15 · Civilian (blue) 8 · Guilds (purple) 1 · Science 4").assertExists()
    }

    @Test
    fun picksLeadersAndBlackCards() {
        open("7 Wonders")
        listOf("Leaders", "Cities").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        tap("Pick cards")

        listOf("Abu Simbel", "Night", "Stage 1 (buried leader)").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        enter("Cost of the leader buried at stage 1, Player 1", "5")
        listOf("Capitol", "Darius").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        enter("Other black cards, Player 1", "2")
        rule.onNodeWithText("Darius: 3 points, counting your black cards").assertExists()
        tap("Next: Player 2's cards")
        rule.onNodeWithText("Capitol (Player 1's)").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("Alexander").performScrollTo().performClick()
        tap("Next: Player 3's cards")
        tap("Done with Player 3")

        enter("1 point, Player 2", "2")
        rule.onNodeWithContentDescription("Black cards, Player 1").assertDoesNotExist()
        rule.onNodeWithText("Aristotle").assertDoesNotExist()
        tap("Results")
        rule.onNodeWithText("Wonder 10 · Leaders 3 · Black cards 8").assertExists()
        rule.onNodeWithText("Military 2 · Leaders 2").assertExists()
    }

    @Test
    fun picksArmadaAndEdificePieces() {
        open("7 Wonders")
        listOf("Armada", "Edifice").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        tap("Pick cards")

        listOf("Port Customs", "Dry Hold", "Royal Archipelago", "4 (6 points)", "5 (level 3)").forEach {
            rule.onNodeWithText(it).performScrollTo().performClick()
        }
        rule.onNodeWithText("Port Customs: 6 points, double your commercial level").assertExists()
        rule.onAllNodesWithText("1 pawn")[1].performScrollTo().performClick() // from age II
        tap("Next: Player 2's cards")
        rule.onNodeWithText("Dry Hold (Player 1's)").performScrollTo().assertIsNotEnabled()
        tap("Next: Player 3's cards")
        // One stage at a time, so that each adds its halves to what is on screen.
        listOf("Carthage", "Night", "Stage 1", "Coins and 4 points", "Stage 2", "Science symbol").forEach {
            rule.onNodeWithText(it).performScrollTo().performClick()
        }
        tap("Done with Player 3")

        rule.onNodeWithText("Player 3: 5 points").assertExists()
        rule.onNodeWithText("Player 1: 19 points").assertExists()
        rule.onNodeWithText("Amphitheater").performScrollTo().performClick()
        rule.onNodeWithText("Amphitheater was finished").performScrollTo().performClick()
        rule.onNodeWithText("Player 1: 20 points").assertExists()
        rule.onNodeWithContentDescription("Islands, Player 1").assertDoesNotExist()
        enter("Edifice debt, Player 1", "2")
        tap("Results")
        rule.onNodeWithText("Commercial (yellow) 6 · Shipyard 6 · Islands 7 · Edifice 1 · Edifice debt -2").assertExists()
    }

    @Test
    fun scoresDuelByPointsAndBySupremacy() {
        open("7 Wonders Duel")
        rule.onNodeWithText("Agora").performClick()
        rule.onNodeWithText("Pantheon").performClick()
        tap("Enter totals")

        rule.onNodeWithText("Player 2 +5").performScrollTo().performClick()
        enter("Civilian (blue), Player 1", "6")
        rule.onAllNodesWithText("2").onLast().performScrollTo().performClick() // Player 2's temples
        tap("Results")
        rule.onNodeWithText("Player 2 wins").assertExists()
        rule.onNodeWithText("17").assertExists()

        back()
        rule.onNodeWithText("Political").performScrollTo().performClick()
        tap("Results")
        rule.onNodeWithText("Player 1 wins by political supremacy").assertExists()
    }

    @Test
    fun picksDuelCardsOnePlayerAtATime() {
        open("7 Wonders Duel")
        rule.onNodeWithText("Player 1").performTextInput("Ann")
        rule.onNodeWithText("Player 2").performTextInput("Bob")
        tap("Pick cards")

        rule.onNodeWithText("Ann's cards").assertExists()
        listOf("Palace", "Magistrates Guild").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        rule.onNodeWithText("Magistrates Guild: 1 point, for 1 blue card").assertExists()
        tap("Next: Bob's cards")
        rule.onNodeWithText("Bob's cards").assertExists()
        rule.onNodeWithText("Palace (Ann's)").performScrollTo().performClick() // takes it
        rule.onNodeWithText("Altar").performScrollTo().performClick()
        back()
        rule.onNodeWithText("Ann's cards").assertExists()
        tap("Next: Bob's cards")
        tap("Done with Bob")

        rule.onNodeWithText("Ann: 2 points").assertExists()
        rule.onNodeWithText("Bob: 10 points").assertExists()
        rule.onNodeWithContentDescription("Civilian (blue), Bob").assertDoesNotExist()
        rule.onNodeWithContentDescription("Change Ann's cards").performClick()
        tap("Done with Ann")
        enter("Coins, Bob", "3")
        tap("Results")
        rule.onNodeWithText("Bob wins").assertExists()
        rule.onNodeWithText("Civilian (blue) 10 · Coins 1").assertExists()
    }
}
