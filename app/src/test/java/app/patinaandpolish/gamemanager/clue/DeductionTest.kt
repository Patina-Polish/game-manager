package app.patinaandpolish.gamemanager.clue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import kotlin.random.Random

class DeductionTest {
    private val ann = 1
    private val bob = 2
    private val cards = listOf("Chef White", "Rope", "Library")
    private val annHasRope = Deduction(ann, "Rope", true)

    private fun game(vararg s: Suggestion, hand: Set<String> = setOf("Study")) =
        Game(CardSet.CLASSIC, listOf("Me", "Ann", "Bob", "Cat"), hand, s.toList())

    private fun Game.deducing(vararg d: Deduction) = Knowledge(d.fold(this) { game, it -> game.deduce(it) })
    private fun Knowledge.holds(player: Int, card: String) = mark(player, card).holds

    @Test fun countsAsFact() {
        val k = game(Suggestion(bob, cards, ann)).deducing(Deduction(ann, "Rope", false), Deduction(ann, "Library", false))
        assertEquals(false, k.holds(ann, "Rope"))
        assertEquals(true, k.holds(ann, "Chef White")) // all that's left to have shown
        assertEquals(listOf(Deduction(ann, "Rope", false), Deduction(ann, "Library", false)), k.explain(ann, "Chef White").deductions)
        assertEquals(CardStatus.Held(ann, false), game().deducing(annHasRope).status("Rope"))
        assertEquals("You marked this yourself.", game().deducing(annHasRope).explain(ann, "Rope").reason)
    }

    @Test fun solutionCanBeMarked() {
        val k = game().deducing(Deduction(SOLUTION, "Rope", true))
        assertEquals(CardStatus.Solution(false), k.status("Rope"))
        assertEquals("You marked this yourself.", k.explainSolution("Rope").reason)
        assertEquals(CardStatus.Open(0.0), k.status("Dagger"))
        assertEquals(false, k.holds(ann, "Rope"))
        assertNull(k.contradiction)
    }

    @Test fun solutionCanBeRuledOut() {
        val not = Deduction(SOLUTION, "Rope", false)
        val k = game().deducing(not)
        assertEquals(CardStatus.Open(0.0), k.status("Rope"))
        assertEquals(Explanation("Rope isn't the solution", "You marked this yourself.", deductions = listOf(not)), k.explainSolution("Rope"))
        // Somebody has it, and only Ann can.
        val held = game().deducing(not, Deduction(bob, "Rope", false), Deduction(3, "Rope", false))
        assertEquals(true, held.holds(ann, "Rope"))
        assertEquals(3, held.explain(ann, "Rope").deductions.size)
        // Every weapon but one is ruled out.
        val rest = game().deducing(*(CardSet.CLASSIC.weapons - "Wrench").map { Deduction(SOLUTION, it, false) }.toTypedArray())
        assertEquals(CardStatus.Solution(false), rest.status("Wrench"))
        assertNull(rest.contradiction)
    }

    @Test fun onlySuggestionsAreSuspects() {
        val k = game(Suggestion(ME, cards, bob, "Rope")).deducing(annHasRope)
        assertEquals("Ann must have Rope (your deduction), but can't (#1).", k.contradiction)
        assertEquals(listOf(1), k.suspects)
        assertEquals(CardStatus.Held(ann, false), k.status("Rope"))
        assertTrue(k.advice()!!.endsWith("Check #1 or your deductions in History."))

        val nobody = game(Suggestion(ME, cards, null)).deducing(Deduction(SOLUTION, "Rope", false))
        assertEquals("Nobody can have Rope (#1, your hand), but it isn't the solution (your deduction).", nobody.contradiction)
        // My hand is at odds with a deduction, whatever the suggestions say.
        val mine = game(hand = setOf("Rope")).deducing(annHasRope)
        assertTrue(mine.conflict)
        assertTrue(mine.suspects.isEmpty())
        assertTrue(mine.advice()!!.contains("your deductions"))
    }

    @Test fun twoSolutionsInACategoryClash() =
        assertTrue(game().deducing(Deduction(SOLUTION, "Rope", true), Deduction(SOLUTION, "Dagger", true)).conflict)

    @Test fun onlyOpenMarksCanBeDeduced() {
        val k = Knowledge(game(Suggestion(ME, cards, bob, "Rope")))
        assertTrue(k.canDeduce(bob, "Dagger"))
        assertTrue(k.canDeduce(SOLUTION, "Dagger"))
        for ((place, card) in listOf(bob to "Rope", ann to "Library", ME to "Dagger", SOLUTION to "Rope", SOLUTION to "Study")) assertFalse(k.canDeduce(place, card))
        assertFalse(game().deducing(Deduction(SOLUTION, "Dagger", false)).canDeduce(SOLUTION, "Dagger"))
    }

    @Test fun announcesOnlyWhatElseFollows() {
        val g = game(Suggestion(ann, cards, bob), hand = setOf("Library"))
        val new = g.deduce(Deduction(bob, "Rope", false))
        assertEquals(listOf("Bob has Chef White"), Knowledge(new).deducedSince(Knowledge(g)))
        for (d in listOf(annHasRope, Deduction(SOLUTION, "Dagger", true))) {
            assertTrue(Knowledge(game().deduce(d)).deducedSince(Knowledge(game())).isEmpty())
        }
    }

    @Test fun canBeChangedAndForgotten() {
        val g = game().deduce(annHasRope).deduce(annHasRope.copy(holds = false))
        assertEquals(listOf(annHasRope.copy(holds = false)), g.deductions)
        assertEquals(game(), g.forget(annHasRope.copy(holds = false)))
    }

    @Test fun followsItsPlayerToANewSeat() {
        val solution = Deduction(SOLUTION, "Dagger", true)
        val g = game().deduce(annHasRope).deduce(solution)
        assertTrue(g.mentions(ann))
        assertFalse(g.mentions(bob))
        val new = g.reseat(listOf("Me", "Bob", "Ann"), listOf(ME, bob, ann), g.hand, null, null)
        assertEquals(listOf(annHasRope.copy(place = 2), solution), new.deductions)
    }

    @Test fun othersDontKnowMine() {
        val g = game(hand = setOf("Study", "Hall", "Lounge", "Kitchen")).deduce(annHasRope)
        val deal = Knowledge(g).sample(1, Random(1))!!.single()
        assertTrue("Rope" in deal.at(ann))
        assertTrue(g.seenBy(bob, deal, Random(1)).deductions.isEmpty())
    }

    @Test fun survivesSaving() {
        val g = game().deduce(annHasRope)
        val bytes = ByteArrayOutputStream().also { ObjectOutputStream(it).writeObject(g) }.toByteArray()
        assertEquals(g, ObjectInputStream(ByteArrayInputStream(bytes)).readObject())
    }
}
