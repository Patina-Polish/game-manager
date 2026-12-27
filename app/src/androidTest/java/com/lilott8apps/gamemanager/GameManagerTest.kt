package com.lilott8apps.gamemanager

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.lilott8apps.gamemanager.clue.CardSet
import com.lilott8apps.gamemanager.clue.Game
import com.lilott8apps.gamemanager.clue.saveGame
import org.junit.After
import org.junit.Rule
import org.junit.Test

class GameManagerTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @After fun erase() = saveGame(rule.activity, null)

    /** Waits first, so that the screen's Back steps match what it shows. */
    private fun back() = rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun backLeavesClueForTheListAndKeepsTheGame() {
        saveGame(rule.activity, Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), setOf("Rope")))
        rule.setContent { GameManagerApp() }

        rule.onNodeWithText("Clue").performClick()
        rule.onNodeWithText("Suggest").performClick()
        back() // Clue's own step, to the grid
        rule.onNodeWithText("Grid").assertIsSelected()
        back()
        rule.onNodeWithText("Game Manager").assertExists()

        rule.onNodeWithText("Clue").performClick()
        rule.onNodeWithText("Grid").assertIsSelected()
    }

    @Test
    fun backLeavesNewGameSetupForTheList() {
        saveGame(rule.activity, null)
        rule.setContent { GameManagerApp() }

        rule.onNodeWithText("Clue").performClick()
        rule.onNodeWithText("Game Manager").assertDoesNotExist()
        back()
        rule.onNodeWithText("Game Manager").assertExists()
    }
}
