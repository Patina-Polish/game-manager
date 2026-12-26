package com.lilott8apps.cluevalidator

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TrackerUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun draftSurvivesTabSwitchAndClearsOnSave() {
        var game by mutableStateOf<Game?>(Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), setOf("Rope")))
        rule.setContent { TrackerApp(game) { game = it } }

        rule.onNodeWithText("Suggest").performClick()
        rule.onNodeWithText("Ann").performClick()
        listOf("Miss Scarlett", "Dagger", "Hall").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }

        // Back returns to the grid; the draft is still there afterwards.
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithText("Save").assertDoesNotExist()
        rule.onNodeWithText("Suggest").performClick()
        rule.onNodeWithText("Hall").assertIsSelected()

        rule.onNodeWithText("Nobody").performScrollTo().performClick()
        rule.onNodeWithText("Save").performClick()
        rule.runOnIdle {
            assertEquals(listOf(Suggestion(1, listOf("Miss Scarlett", "Dagger", "Hall"), null)), game!!.suggestions)
        }
        rule.onNodeWithText("Suggest").performClick()
        rule.onNodeWithText("Hall").assertIsNotSelected()
    }

    @Test
    fun knownCardsAreLabelled() {
        val seen = Suggestion(ME, listOf("Miss Scarlett", "Dagger", "Hall"), 1, "Dagger")
        val nobody = Suggestion(ME, listOf("Chef White", "Rope", "Study"), null)
        val game = Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), setOf("Rope"), listOf(seen, nobody))
        rule.setContent { TrackerApp(game) {} }
        rule.onNodeWithContentDescription("Dagger, not the solution").assertExists()

        rule.onNodeWithText("Suggest").performClick()
        rule.onNodeWithText("Already known", substring = true).assertDoesNotExist()
        listOf("Chef White ★", "Rope · yours", "Hall").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        rule.onNodeWithText("Already known: Chef White is the solution, Rope is yours").assertExists()
        rule.onNodeWithText("Dagger · Ann").performScrollTo().performClick()
        rule.onNodeWithText("Already known: Chef White is the solution, Ann has Dagger").assertExists()

        rule.onNodeWithText("History").performClick()
        rule.onNodeWithText("Dagger · Ann", substring = true).assertExists()
        rule.onNodeWithText("Rope · yours", substring = true).assertExists()
    }
}
