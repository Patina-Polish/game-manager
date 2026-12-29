package app.patinaandpolish.gamemanager

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.patinaandpolish.gamemanager.clue.CardSet
import app.patinaandpolish.gamemanager.clue.Game
import app.patinaandpolish.gamemanager.clue.saveGame
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class GameManagerTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun start() {
        erase()
        saveGame(rule.activity, Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), setOf("Rope")))
    }

    @After fun erase() = listOf("open", "clue", "sevenwonders", "sevenwondersduel").forEach { save(rule.activity, it, null) }

    /** Waits first, so that the screen's Back steps match what it shows. */
    private fun back() = rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
    private fun menuItem(game: String) = rule.onNode(hasText(game) and isSelectable())

    private fun listItem(game: String) = rule.onNode(hasText(game) and !isSelectable())

    private fun switchTo(game: String) {
        rule.onNodeWithContentDescription("Open menu").performClick()
        menuItem(game).performClick()
    }

    @Test
    fun menuSwitchesGamesAndEachKeepsItsPlace() {
        rule.setContent { GameManagerApp() }
        listItem("Clue").performClick()
        rule.onNodeWithText("Suggest").performClick()
        rule.onNodeWithText("Hall").performScrollTo().performClick()

        switchTo("7 Wonders Duel")
        menuItem("7 Wonders Duel").assertIsSelected()
        rule.onNodeWithText("Pick cards").performClick()
        rule.onNodeWithText("Next: Player 2's cards").performClick()

        switchTo("Clue")
        rule.onNodeWithText("Hall").assertIsSelected()
        switchTo("7 Wonders Duel")
        rule.onNodeWithText("Player 2's cards").assertExists()
    }

    @Test
    fun opensOnTheLastGame() {
        save(rule.activity, "sevenwonders", null)
        val restoration = StateRestorationTester(rule)
        restoration.setContent { GameManagerApp() }
        listItem("7 Wonders").performClick()
        switchTo("Clue")
        restoration.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("Grid").assertIsSelected()
    }

    @Test
    fun backClosesTheMenuThenStepsBackThenLeaves() {
        rule.setContent { GameManagerApp() }
        listItem("Clue").performClick()
        rule.onNodeWithText("Suggest").performClick()
        rule.onNodeWithContentDescription("Open menu").performClick()
        menuItem("7 Wonders").assertIsDisplayed()

        back()
        menuItem("7 Wonders").assertIsNotDisplayed()
        rule.onNodeWithText("Suggest").assertIsSelected()
        back() // Clue's own step, to the grid
        rule.onNodeWithText("Grid").assertIsSelected()
        rule.runOnIdle { assertFalse(rule.activity.isFinishing) }
        back()
        rule.runOnIdle { assertTrue(rule.activity.isFinishing) }
    }

    @Test
    fun menuIsOnEveryScreen() {
        fun check() = rule.onNodeWithContentDescription("Open menu").assertIsDisplayed()
        fun tap(text: String) {
            rule.onNodeWithText(text).performClick()
            check()
        }
        fun more(item: String) {
            rule.onNodeWithContentDescription("More options").performClick()
            tap(item)
        }
        rule.setContent { GameManagerApp() }
        check()

        switchTo("Clue") // from the opening list
        check()
        listOf("Suggest", "Accuse", "History", "Grid").forEach(::tap)
        more("Edit setup")

        switchTo("7 Wonders Duel")
        check()
        tap("Pick cards")
        tap("Next: Player 2's cards")
        tap("Done with Player 2")
        tap("Results")

        switchTo("7 Wonders")
        check()
        tap("Enter totals")
        tap("Results")
        back()
        more("Edit setup")
    }
}
