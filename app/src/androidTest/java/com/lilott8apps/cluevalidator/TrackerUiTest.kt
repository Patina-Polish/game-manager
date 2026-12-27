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
        listOf("Chef White ★", "Rope", "Hall").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        rule.onNodeWithText("Already known: Chef White is the solution, Rope is yours").assertExists()
        rule.onNodeWithContentDescription("Rope is yours").assertExists()
        rule.onNodeWithContentDescription("Ann has Dagger").performScrollTo().performClick()
        rule.onNodeWithText("Already known: Chef White is the solution, Ann has Dagger").assertExists()

        rule.onNodeWithText("History").performClick()
        rule.onNodeWithText("Dagger · Ann", substring = true).assertExists()
        rule.onNodeWithText("Rope · yours", substring = true).assertExists()
    }

    @Test
    fun contradictionIsNamedAndFixedByEditing() {
        val wrong = Suggestion(ME, listOf("Miss Scarlett", "Dagger", "Hall"), 2, "Hall") // Ann passed
        val later = Suggestion(2, listOf("Miss Scarlett", "Dagger", "Hall"), 1)
        var game by mutableStateOf<Game?>(Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), setOf("Rope"), listOf(wrong, later)))
        rule.setContent { TrackerApp(game) { game = it } }
        rule.onNodeWithText("Ann disproved #2, but can't have", substring = true).assertExists()

        rule.onNodeWithText("History").performClick()
        rule.onNodeWithText("#1 You suggested", substring = true).performClick()
        rule.onNodeWithText("Edit #1").assertExists()
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithText("#1 You suggested", substring = true).performClick()
        rule.onAllNodesWithText("Ann").onLast().performScrollTo().performClick()
        rule.onNodeWithText("Save").assertIsNotEnabled() // the shown card belonged to Bob
        rule.onAllNodesWithText("Hall", substring = true).onLast().performScrollTo().performClick()
        rule.onNodeWithText("Save").performClick()

        rule.runOnIdle { assertEquals(listOf(wrong.copy(disprover = 1), later), game!!.suggestions) }
        rule.onNodeWithText("disproved #2", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Edit #1").assertDoesNotExist()
    }

    @Test
    fun deductionIsAnnouncedAfterSaving() {
        var game by mutableStateOf<Game?>(Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), setOf("Rope", "Hall")))
        rule.setContent { TrackerApp(game) { game = it } }
        rule.onNodeWithText("Suggest").performClick()
        listOf("Ann", "Miss Scarlett", "Rope", "Hall").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        rule.onAllNodesWithText("Bob").onLast().performScrollTo().performClick()
        rule.onNodeWithText("Save").performClick()

        rule.onNodeWithText("Worked out:\nBob has Miss Scarlett").assertExists()
        rule.onNodeWithContentDescription("Bob, Miss Scarlett: certain, holds it").assertExists()
        // Moving on clears it, so it can't cover the next Save.
        rule.onNodeWithText("Suggest").performClick()
        rule.onNodeWithText("Worked out", substring = true).assertDoesNotExist()
    }

    @Test
    fun marksRestingOnASuspectAreQuestioned() {
        val nobody = Suggestion(ME, listOf("Chef White", "Rope", "Study"), null)
        val annShowed = Suggestion(ME, listOf("Miss Scarlett", "Rope", "Hall"), 1, "Rope")
        val bobShowed = Suggestion(ME, listOf("Colonel Mustard", "Dagger", "Hall"), 2, "Dagger")
        val hand = setOf("Study")
        rule.setContent { TrackerApp(Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), hand, listOf(nobody, annShowed, bobShowed))) {} }
        rule.onNodeWithText("★? Rope").assertExists()
        rule.onNodeWithContentDescription("Bob, Rope: in doubt, does not hold it").assertExists()
        rule.onNodeWithContentDescription("Bob, Dagger: certain, holds it").assertExists()
        rule.onNodeWithText("? in doubt", substring = true).assertExists()

        rule.onNodeWithText("Suggest").performClick()
        rule.onNodeWithContentDescription("In doubt: Rope is the solution").performScrollTo().performClick()
        rule.onNodeWithText("Already known", substring = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("Bob has Dagger").performScrollTo().performClick()
        rule.onNodeWithText("Already known: Bob has Dagger").assertExists()

        rule.onNodeWithText("History").performClick()
        rule.onAllNodesWithText("Rope ★?").onFirst().assertExists()
    }

    @Test
    fun setupAsksWhoWasDealtFirstOnlyWhenUneven() {
        var game by mutableStateOf<Game?>(null)
        rule.setContent { TrackerApp(game) { game = it } }
        rule.onNodeWithText("Player 2").performTextInput("Ann")
        rule.onNodeWithText("Player 3").performTextInput("Bob")
        rule.onNodeWithText("Who was dealt the first card?").assertDoesNotExist() // six each

        rule.onNodeWithText("Add player").performScrollTo().performClick()
        rule.onAllNodesWithText("Player 4").onFirst().performScrollTo().performTextInput("Cat")
        listOf("Rope", "Hall", "Study", "Kitchen").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        rule.onNodeWithText("Start").assertIsEnabled() // four or five
        rule.onAllNodesWithText("Me").onLast().performScrollTo().performClick()
        rule.onNodeWithText("You should have 5 cards.").assertExists()
        rule.onNodeWithText("Start").assertIsNotEnabled()
        rule.onNodeWithText("Library").performScrollTo().performClick()
        rule.onNodeWithText("Start").performClick()
        rule.runOnIdle { assertEquals(ME, game!!.firstDealt) }
    }

    @Test
    fun setupCanBeCorrectedMidGame() {
        val hand = setOf("Rope", "Hall", "Study", "Kitchen", "Library", "Lounge")
        val guess = Suggestion(1, listOf("Miss Scarlett", "Dagger", "Ballroom"), null)
        var game by mutableStateOf<Game?>(Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), hand, listOf(guess)))
        rule.setContent { TrackerApp(game) { game = it } }
        rule.onAllNodesWithContentDescription("chance of being the solution", substring = true).onFirst().assertExists()

        fun edit() {
            rule.onNodeWithContentDescription("More options").performClick()
            rule.onNodeWithText("Edit setup").performClick()
        }
        edit()
        rule.onNodeWithText("Lounge").performScrollTo().performClick()
        rule.onNodeWithText("Save").assertIsNotEnabled() // one card short
        rule.onNodeWithText("Cancel").performClick()
        rule.runOnIdle { assertEquals(hand, game!!.hand) }

        edit()
        rule.onAllNodesWithText("Remove").assertCountEquals(1) // Ann is in a guess
        rule.onNodeWithContentDescription("Move player 3 up").performScrollTo().performClick()
        listOf("Lounge", "Wrench").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        rule.onNodeWithText("Save").performClick()
        rule.runOnIdle {
            assertEquals(listOf("Me", "Bob", "Ann"), game!!.players)
            assertEquals(hand - "Lounge" + "Wrench", game!!.hand)
            assertEquals(listOf(guess.copy(suggester = 2)), game!!.suggestions)
        }
    }

    @Test
    fun suggestionThatDoesNotFitIsWarnedAboutButCanBeSaved() {
        var game by mutableStateOf<Game?>(Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), setOf("Rope")))
        rule.setContent { TrackerApp(game) { game = it } }
        rule.onNodeWithText("Suggest").performClick()
        listOf("Ann", "Miss Scarlett", "Rope", "Hall").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        rule.onNodeWithText("This doesn't fit", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Nobody").performScrollTo().performClick()
        rule.onNodeWithText("This doesn't fit: You must have Rope (your hand), but can't (this guess).").assertExists()
        rule.onAllNodesWithText("Bob").onLast().performScrollTo().performClick()
        rule.onNodeWithText("This doesn't fit", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Nobody").performScrollTo().performClick()
        rule.onNodeWithText("Save").performClick()
        rule.runOnIdle { assertEquals(1, game!!.suggestions.size) }
    }

    @Test
    fun ownCardsAreNotOfferedAsShown() {
        rule.setContent { TrackerApp(Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), setOf("Rope", "Hall", "Dagger", "Chef White"))) {} }
        rule.onNodeWithText("Suggest").performClick()
        rule.onNodeWithText("Me").performClick()
        listOf("Miss Scarlett", "Rope", "Hall").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        rule.onAllNodesWithText("Ann").onLast().performScrollTo().performClick()
        rule.onNodeWithText("Which card did you see?").assertExists()
        rule.onAllNodesWithText("Rope").assertCountEquals(1) // only the weapon choice
        rule.onAllNodesWithText("Miss Scarlett").onLast().performScrollTo().performClick()
        rule.onNodeWithText("Save").assertIsEnabled()
        rule.onAllNodesWithText("Me").onFirst().performScrollTo().performClick() // already chosen
        rule.onNodeWithText("Save").assertIsEnabled()

        rule.onNodeWithText("Chef White").performScrollTo().performClick()
        rule.onNodeWithText("You hold all three cards, so nobody could disprove it.").assertExists()
        rule.onNodeWithText("Save").assertIsNotEnabled()
    }
}
