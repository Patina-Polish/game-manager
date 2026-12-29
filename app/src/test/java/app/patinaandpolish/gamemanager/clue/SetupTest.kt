package app.patinaandpolish.gamemanager.clue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.ObjectOutputStream

class SetupTest {
    private val cards = CardSet.CLASSIC.cards
    private fun Setup.name(vararg names: String) = names.foldIndexed(this) { i, setup, name -> setup.named(setup.seats[i + 1].key, name) }
    private fun Setup.pick(count: Int) = cards.take(count).fold(this) { setup, card -> setup.toggled(card) }
    private fun Setup.count(vararg counts: Int) = counts.foldIndexed(this) { i, setup, n -> setup.counted(setup.seats[i].key, n) }

    @Test fun evenGameNeedsNamesAndAHand() {
        val blank = Setup()
        assertEquals("Give every player a different name.", blank.problem)
        assertEquals("Give every player a different name.", blank.name("Ann", " ann ").problem)
        assertEquals("Give every player a different name.", blank.name("Ann", "me").problem)
        val named = blank.name("Ann ", "Bob")
        assertEquals("Select the cards in your hand.", named.problem)
        assertEquals("You should have 6 cards.", named.pick(5).problem)
        assertNull(named.pick(5).game())
        assertEquals(Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), cards.take(6).toSet(), sizes = listOf(6, 6, 6)), named.pick(6).game())
    }

    @Test fun countsHaveToAddUp() {
        val four = Setup().added().name("Ann", "Bob", "Cat").pick(5)
        assertEquals("Give out 2 more cards under Cards per player.", four.problem)
        assertEquals("Give out 1 more card under Cards per player.", four.count(5).problem)
        assertEquals("Cards per player adds up to 1 too many.", four.count(5, 5, 5).problem)
        assertEquals(listOf(5, 4, 4, 5), four.count(5, 4, 4, 5).game()!!.sizes)
    }

    @Test fun whoWasDealtFirstReplacesTheCounts() {
        val four = Setup().added().name("Ann", "Bob", "Cat").pick(4).knowingFirst(true)
        assertEquals("Choose who was dealt the first card.", four.problem)
        assertEquals(listOf(4, 5), four.possible[1])
        val game = four.dealtFirst(2).game()!!
        assertEquals(2, game.firstDealt)
        assertNull(game.sizes)
        assertEquals("You should have 5 cards.", four.dealtFirst(ME).problem)
        // It moves with the player, and no longer matters once the deal is even.
        assertEquals(1, four.dealtFirst(2).moved(four.seats[2].key, -1).first)
        val three = four.dealtFirst(2).removed(four.seats[3])
        assertFalse(three.byFirst)
        assertNull(three.first)
    }

    @Test fun newPlayerDoesNotInheritBeingDealtFirst() {
        val five = Setup().added().added().knowingFirst(true).dealtFirst(4)
        assertEquals(4, five.first)
        assertNull(five.removed(five.seats[4]).added().first)
    }

    @Test fun iStayFirst() {
        val setup = Setup().name("Ann", "Bob")
        val (me, ann, bob) = setup.seats.map { it.key }
        assertEquals(listOf("Me", "Bob", "Ann"), setup.moved(bob, -1).seats.map { it.name })
        assertEquals(setup, setup.moved(ann, -1))
        assertEquals(setup, setup.moved(bob, 1))
        assertEquals(setup, setup.moved(me, 1))
    }

    @Test fun playersAreLimited() {
        assertTrue(Setup().canRemove(Setup().seats[1]))
        assertFalse(Setup().canRemove(Setup().seats[ME]))
        val two = Setup().removed(Setup().seats[2])
        assertFalse(two.canRemove(two.seats[1]))
        assertEquals(listOf(9, 9), two.seats.map { it.cards })
        assertFalse(Setup().added().added().added().canAdd)
    }

    @Test fun anotherCardSetClearsTheHand() {
        assertTrue(Setup().pick(3).using(CardSet.WINERY).hand.isEmpty())
        assertEquals(3, Setup().pick(3).using(CardSet.CLASSIC).hand.size)
    }

    @Test fun correctingAGameKeepsItsGuesses() {
        val guess = Suggestion(1, listOf("Miss Scarlett", "Dagger", "Hall"), null)
        val old = Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), cards.take(6).toSet(), listOf(guess), sizes = listOf(6, 6, 6))
        val setup = Setup(old)
        assertEquals(old, setup.game())
        assertTrue(setup.anyInAGuess)
        assertFalse(setup.canRemove(setup.seats[1]))
        assertTrue(setup.canRemove(setup.seats[2]))
        val moved = setup.moved(setup.seats[2].key, -1).game()!!
        assertEquals(listOf("Me", "Bob", "Ann"), moved.players)
        assertEquals(listOf(guess.copy(suggester = 2)), moved.suggestions)
    }

    @Test fun olderSaveTakesMyCountFromMyHand() {
        val old = Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob", "Cat"), cards.take(5).toSet())
        assertEquals(listOf(5, 4, 4, 4), Setup(old).seats.map { it.cards })
        assertEquals("Give out 1 more card under Cards per player.", Setup(old).problem)
        assertEquals(old.copy(firstDealt = ME), Setup(old.copy(firstDealt = ME)).game())
    }

    /** The screen keeps it through a rotation. */
    @Test fun canBeKept() {
        val old = Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob"), cards.take(6).toSet())
        for (setup in listOf(Setup(), Setup(old).added())) ObjectOutputStream(ByteArrayOutputStream()).writeObject(setup)
    }
}
