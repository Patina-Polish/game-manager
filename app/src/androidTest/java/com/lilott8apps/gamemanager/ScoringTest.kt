package com.lilott8apps.gamemanager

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
        tap("Score")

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
        tap("Score")
        rule.onNodeWithContentDescription("Military, Ann").assertTextEquals("-3")

        rule.onNodeWithContentDescription("More options").performClick()
        tap("New game")
        rule.onNode(hasText("New game") and hasAnyAncestor(isDialog())).performClick()
        rule.onNodeWithText("Leaders").assertIsSelected()
        tap("Score")
        rule.onNodeWithContentDescription("Military, Ann").assertTextEquals("")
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
