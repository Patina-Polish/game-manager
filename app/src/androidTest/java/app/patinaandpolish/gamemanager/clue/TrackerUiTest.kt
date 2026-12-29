package app.patinaandpolish.gamemanager.clue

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
        rule.onNodeWithText("Me").assertIsSelected() // starts the turn order
        rule.onAllNodesWithText("Ann").onFirst().performClick()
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
        rule.onAllNodesWithText("Bob").onFirst().assertIsSelected() // after Ann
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
        rule.onAllNodesWithText("Ann").onFirst().performClick()
        listOf("Miss Scarlett", "Rope", "Hall").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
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
    fun setupTakesCardCountsOrWhoWasDealtFirst() {
        var game by mutableStateOf<Game?>(null)
        rule.setContent { TrackerApp(game) { game = it } }
        rule.onAllNodesWithText("Player 2").onFirst().performTextInput("Ann")
        rule.onAllNodesWithText("Player 3").onFirst().performTextInput("Bob")
        rule.onNodeWithText("Use who was dealt first").assertDoesNotExist() // six each

        rule.onNodeWithText("Add player").performScrollTo().performClick()
        rule.onAllNodesWithText("Player 4").onFirst().performScrollTo().performTextInput("Cat")
        listOf("Rope", "Hall", "Study", "Kitchen", "Library").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        rule.onNodeWithText("Give out 2 more cards under Cards per player.").assertExists()
        listOf("Me", "Cat").forEach { rule.onNodeWithContentDescription("More cards for $it").performScrollTo().performClick() }
        rule.onNodeWithText("Start").assertIsEnabled()

        rule.onNodeWithText("Use who was dealt first").performScrollTo().performClick()
        rule.onNodeWithText("Start").assertIsNotEnabled()
        rule.onNodeWithContentDescription("More cards for Me").assertIsNotEnabled()
        rule.onAllNodes(hasText("Bob") and isSelectable()).onFirst().performScrollTo().performClick()
        rule.onNodeWithText("You should have 4 cards.").assertExists()

        rule.onNodeWithText("Use who was dealt first").performScrollTo().performClick()
        rule.onNodeWithText("Start").performClick()
        rule.runOnIdle {
            assertEquals(listOf(5, 4, 4, 5), game!!.sizes)
            assertEquals(null, game!!.firstDealt)
        }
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
        rule.onNodeWithContentDescription("Reorder player 3").performScrollTo().performTouchInput {
            down(center)
            repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(0f, -height / 6f)) }
            up()
        }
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
        rule.onAllNodesWithText("Ann").onFirst().performClick()
        listOf("Miss Scarlett", "Rope", "Hall").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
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
    fun recommendedGuessFillsInTheForm() {
        val hand = setOf("Rope", "Hall", "Study", "Kitchen", "Library", "Lounge")
        rule.setContent { TrackerApp(Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), hand, sizes = listOf(6, 6, 6))) {} }
        rule.onNodeWithText("Suggest").performClick()
        rule.onNodeWithText("Ballroom").performScrollTo().performClick()
        rule.onNodeWithText("Recommended in Ballroom").assertExists()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Tap one", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText(" · ", substring = true).onFirst().performScrollTo().performClick()
        rule.onNodeWithText("Nobody").performScrollTo().performClick()
        rule.onNodeWithText("Save").assertIsEnabled() // the suspect and weapon are filled in
        rule.onAllNodesWithText("Ann").onFirst().performScrollTo().performClick()
        rule.onNodeWithText("Recommended", substring = true).assertDoesNotExist() // only for my own guesses
    }

    @Test
    fun marksAreExplainedWhenTapped() {
        val seen = Suggestion(ME, listOf("Miss Scarlett", "Dagger", "Hall"), 2, "Dagger")
        rule.setContent { TrackerApp(Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), setOf("Rope"), listOf(seen))) {} }
        rule.onNodeWithContentDescription("Ann, Dagger: certain, does not hold it").performClick()
        rule.onNodeWithText("Ann doesn't have Dagger").assertExists()
        rule.onNodeWithText("Ann passed on #1.").assertExists()
        rule.onNodeWithText("#1 You suggested Miss Scarlett, Dagger, Hall.", substring = true).assertExists()
        rule.onNodeWithText("Close").performClick()
        rule.onNodeWithContentDescription("Dagger, not the solution").performClick()
        rule.onNodeWithText("Bob has Dagger. Bob showed it to you in #1.").assertExists()
    }

    @Test
    fun accuseShowsTheSolutionAndEveryonesChances() {
        val hand = setOf("Rope", "Hall", "Study", "Kitchen", "Library", "Lounge")
        val nobody = Suggestion(ME, listOf("Miss Scarlett", "Dagger", "Ballroom"), null)
        rule.setContent { TrackerApp(Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), hand, listOf(nobody), sizes = listOf(6, 6, 6))) {} }
        rule.onNodeWithText("Accuse").performClick()
        rule.waitUntil(20_000) { rule.onAllNodesWithContentDescription("Bob: About", substring = true).fetchSemanticsNodes().isNotEmpty() }
        // Worked out separately, so it may come later.
        rule.waitUntil(20_000) { rule.onAllNodesWithText("Certain. Make your accusation!").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Miss Scarlett").assertExists()
        rule.onNodeWithContentDescription("Me: Certain").assertExists()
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

    @Test
    fun ownDeductionsAreMarkedAndRemoved() {
        var game by mutableStateOf<Game?>(Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), setOf("Rope")))
        rule.setContent { TrackerApp(game) { game = it } }
        rule.onNodeWithContentDescription("Ann, Dagger: unknown").performClick()
        rule.onNodeWithText("Has it").performClick()
        rule.runOnIdle { assertEquals(listOf(Deduction(1, "Dagger", true)), game!!.deductions) }
        rule.onNodeWithContentDescription("Ann, Dagger: certain, holds it").performClick()
        rule.onNodeWithText("You marked this yourself.").assertExists()
        rule.onNodeWithText("Has it").assertDoesNotExist()
        rule.onNodeWithText("Remove your deduction").performClick()
        rule.onNodeWithContentDescription("Ann, Dagger: unknown").assertExists()

        rule.onNodeWithText("Miss Scarlett").performClick()
        rule.onNodeWithText("Isn't the solution").performClick()
        rule.onNodeWithText("History").performClick()
        rule.onNodeWithText("Miss Scarlett isn't the solution").assertExists()
        rule.onNodeWithContentDescription("Remove deduction: Miss Scarlett isn't the solution").performClick()
        rule.onNodeWithText("Your deductions").assertDoesNotExist()
        rule.runOnIdle { assertEquals(emptyList<Deduction>(), game!!.deductions) }
    }

    @Test
    fun tappingACardAssignsItsHolder() {
        var game by mutableStateOf<Game?>(Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), setOf("Rope")))
        rule.setContent { TrackerApp(game) { game = it } }
        rule.onNodeWithText("Dagger").performClick()
        rule.onNodeWithText("Who has it?").assertExists()
        rule.onAllNodesWithText("Me").assertCountEquals(1) // only the column: my hand is already known
        rule.onNodeWithText("Isn't the solution").performClick()
        rule.onNodeWithText("Dagger").performClick() // still nobody's, so it can be assigned
        rule.onAllNodesWithText("Ann").onLast().performClick()
        rule.runOnIdle { assertEquals(listOf(Deduction(SOLUTION, "Dagger", false), Deduction(1, "Dagger", true)), game!!.deductions) }
        rule.onNodeWithContentDescription("Ann, Dagger: certain, holds it").assertExists()

        rule.onNodeWithContentDescription("Dagger, not the solution").performClick()
        rule.onNodeWithText("Who has it?").assertDoesNotExist()
        rule.onNodeWithText("Remove your deduction").performClick()
        rule.runOnIdle { assertEquals(listOf(Deduction(SOLUTION, "Dagger", false)), game!!.deductions) }
    }
}
