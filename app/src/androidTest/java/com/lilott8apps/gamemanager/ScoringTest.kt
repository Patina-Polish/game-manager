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

    @After fun erase() = listOf("sevenwonders", "sevenwondersduel").forEach { save(rule.activity, it, null) }

    private fun back() = rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
    private fun tap(text: String) = rule.onNodeWithText(text).performClick()
    private fun enter(field: String, text: String) = rule.onNodeWithContentDescription(field).performScrollTo().performTextInput(text)

    @Test
    fun scoresSevenWondersAndKeepsTheGame() {
        tap("7 Wonders")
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
        back() // to the list
        tap("7 Wonders")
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
        tap("7 Wonders Duel")
        rule.onNodeWithText("Agora").performClick()
        rule.onNodeWithText("Pantheon").performClick()
        tap("Score")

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
    fun pickedDuelCardsFillTheSheet() {
        tap("7 Wonders Duel")
        tap("Score")
        tap("Pick cards, wonders and tokens")
        listOf("Palace", "Magistrates Guild").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        tap("Player 2")
        rule.onNodeWithText("Palace · Player 1").performScrollTo().performClick() // moves it
        rule.onNodeWithText("Altar").performScrollTo().performClick()
        rule.onNodeWithText("Magistrates Guild: 2 points, for 2 blue cards").assertExists()
        tap("Done")

        enter("Civilian (blue), Player 2", "1")
        rule.onNodeWithText("Plus picked: Player 1 0 · Player 2 10").assertExists()
        tap("Results")
        rule.onNodeWithText("Player 2 wins").assertExists()
        rule.onNodeWithText("Civilian (blue) 11").assertExists()
        rule.onNodeWithText("Guilds (purple) 2").assertExists()
    }
}
